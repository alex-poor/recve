package com.recve.app.data.repository

import com.recve.app.data.local.DismissedVulnDao
import com.recve.app.data.local.DismissedVulnEntity
import com.recve.app.data.local.FeedCacheDao
import com.recve.app.data.local.FeedCacheEntity
import com.recve.app.data.local.WatchDao
import com.recve.app.data.local.WatchItemEntity
import com.recve.app.data.local.WatchKind
import com.recve.app.data.remote.EpssApi
import com.recve.app.data.remote.KevApi
import com.recve.app.data.remote.NvdApi
import com.recve.app.data.remote.NvdCve
import com.recve.app.data.remote.OsvApi
import com.recve.app.data.remote.OsvBatchRequest
import com.recve.app.data.remote.OsvPackage
import com.recve.app.data.remote.OsvQueryRequest
import com.recve.app.data.remote.OsvVuln
import com.recve.app.data.remote.VulnCheckApi
import com.recve.app.domain.model.Ecosystem
import com.recve.app.domain.model.VulnSource
import com.recve.app.domain.model.Vulnerability
import com.recve.app.domain.ranking.CvssCalculator
import com.recve.app.domain.ranking.RankingEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive

/**
 * Single source of truth for vulnerability data.
 *
 *  - PACKAGE watch items resolve through OSV (version-range matching for open-source deps).
 *  - PRODUCT watch items resolve through NVD by CPE (nginx, OS, Docker, hardware, …).
 *
 * Both paths map to [Vulnerability] and share one ranking step: EPSS (exploit probability)
 * and CISA KEV (confirmed exploitation) enrich each CVE before it is scored by [RankingEngine].
 */
class VulnRepository(
    private val osv: OsvApi,
    private val nvd: NvdApi,
    private val epssApi: EpssApi,
    private val kevApi: KevApi,
    private val vulnCheckApi: VulnCheckApi,
    private val watchDao: WatchDao,
    private val feedCacheDao: FeedCacheDao,
    private val dismissedDao: DismissedVulnDao,
    private val json: Json,
    private val nvdApiKey: String?,
    private val vulnCheckToken: String?,
) {
    val watchItems: Flow<List<WatchItemEntity>> = watchDao.observeAll()

    suspend fun watchSnapshot(): List<WatchItemEntity> = watchDao.getAll()

    // --- dismissed ("not affected") vulnerabilities --------------------------

    /** Ids the user has confirmed don't affect them; the feed filters these out. */
    val dismissedIds: Flow<List<String>> = dismissedDao.observeIds()

    /** Full dismissed records (id + when), newest first — for the "Dismissed" management list. */
    val dismissedItems: Flow<List<DismissedVulnEntity>> = dismissedDao.observeAll()

    /** Mark a vulnerability as not affecting the user, removing it from the feed. */
    suspend fun dismiss(vulnId: String) = dismissedDao.insert(DismissedVulnEntity(vulnId = vulnId))

    /** Undo a dismissal, letting the vulnerability reappear in the feed. */
    suspend fun restore(vulnId: String) = dismissedDao.delete(vulnId)

    // --- persisted feed cache -----------------------------------------------

    private val feedSerializer = ListSerializer(Vulnerability.serializer())

    /** Last ranked feed persisted by [feed], or null if none has been computed yet. */
    suspend fun cachedFeed(): List<Vulnerability>? =
        feedCacheDao.get()?.let { runCatching { json.decodeFromString(feedSerializer, it.json) }.getOrNull() }

    private suspend fun saveFeed(feed: List<Vulnerability>) {
        runCatching {
            feedCacheDao.put(FeedCacheEntity(json = json.encodeToString(feedSerializer, feed)))
        }
    }

    // --- watchlist mutations -------------------------------------------------

    suspend fun addWatch(ecosystem: Ecosystem, name: String, version: String?) {
        watchDao.insert(
            WatchItemEntity(
                ecosystem = ecosystem.name,
                packageName = name.trim(),
                version = version?.trim()?.ifBlank { null },
                kind = WatchKind.PACKAGE,
            ),
        )
    }

    suspend fun addProductWatch(match: CpeMatch) {
        watchDao.insert(
            WatchItemEntity(
                ecosystem = "NVD",
                packageName = "${match.vendor}:${match.product}",
                version = match.version,
                kind = WatchKind.PRODUCT,
                cpeName = match.cpeName,
                displayName = match.display,
            ),
        )
    }

    suspend fun removeWatch(id: Long) = watchDao.deleteById(id)

    // --- package (OSV) -------------------------------------------------------

    suspend fun lookup(ecosystem: Ecosystem, name: String, version: String?): List<Vulnerability> {
        val resp = osv.query(
            OsvQueryRequest(
                version = version?.trim()?.ifBlank { null },
                pkg = OsvPackage(name = name.trim(), ecosystem = ecosystem.osv),
            ),
        )
        return rank(resp.vulns.map { it.toBase() })
    }

    // --- product (NVD / CPE) -------------------------------------------------

    suspend fun searchProducts(query: String): List<CpeMatch> {
        if (query.isBlank()) return emptyList()
        val resp = nvd.cpes(nvdApiKey?.ifBlank { null }, query.trim())
        return resp.products
            .asSequence()
            .map { it.cpe }
            .filterNot { it.deprecated }
            .mapNotNull { Cpe.parse(it) }
            .distinctBy { it.cpeName }
            .sortedWith(compareBy({ it.product }, { it.version ?: "" }))
            .toList()
    }

    suspend fun productVulns(cpeName: String): List<Vulnerability> = rank(productBase(cpeName))

    private suspend fun productBase(cpeName: String): List<Vulnerability> {
        val resp = nvd.cves(nvdApiKey?.ifBlank { null }, cpeName)
        return resp.vulnerabilities.map { it.cve.toBase() }
    }

    // --- aggregated feed -----------------------------------------------------

    /**
     * Build the ranked cross-watchlist feed.
     *
     * PACKAGE items are resolved through OSV's `querybatch` endpoint: instead of one HTTP
     * request per package (which is O(watchlist) and dominates latency for large GitHub
     * imports), every package is sent in a handful of batched requests that return the union
     * of affected vulnerability ids. Each *unique* id is then hydrated once, in parallel, and
     * the combined set is ranked a single time (so EPSS/KEV are fetched once, not per item).
     */
    suspend fun feed(items: List<WatchItemEntity>): List<Vulnerability> {
        val (products, packages) = items.partition { it.kind == WatchKind.PRODUCT }

        val packageBase = packageBase(packages)
        val productBase = products.flatMap { item ->
            runCatching {
                item.cpeName?.let { cpe ->
                    productBase(cpe).map { it.copy(sources = listOf(item.toProductSource())) }
                } ?: emptyList()
            }.getOrDefault(emptyList())
        }

        // One CVE can surface from several packages, repos or products — merge their
        // provenance instead of dropping duplicates, so a card can show every repo it hits.
        val merged = (packageBase + productBase)
            .groupBy { it.id }
            .map { (_, group) ->
                group.first().copy(sources = group.flatMap { it.sources }.distinct())
            }
        return rank(merged).also { saveFeed(it) }
    }

    /**
     * Resolve many PACKAGE watch items through OSV querybatch + parallel detail hydration,
     * tagging each resulting vulnerability with the watch items (package + repo) it came from.
     */
    private suspend fun packageBase(packages: List<WatchItemEntity>): List<Vulnerability> {
        if (packages.isEmpty()) return emptyList()

        // Collapse identical (ecosystem, name, version) packages into a single OSV query: a
        // shared dependency tracked across many repos is queried once, then fanned back out to
        // every source so provenance is preserved. Halves+ the query volume for large imports.
        val groups = LinkedHashMap<String, MutableList<WatchItemEntity>>()
        packages.forEach { item ->
            val name = item.packageName.trim()
            val version = item.version?.trim()?.ifBlank { null }
            val osvEcosystem = Ecosystem.fromName(item.ecosystem).osv
            val key = "$osvEcosystem\u0000$name\u0000${version.orEmpty()}"
            groups.getOrPut(key) { mutableListOf() }.add(item)
        }

        val groupItems = groups.values.toList()
        val queries = groupItems.map { group ->
            val item = group.first()
            OsvQueryRequest(
                version = item.version?.trim()?.ifBlank { null },
                pkg = OsvPackage(name = item.packageName.trim(), ecosystem = Ecosystem.fromName(item.ecosystem).osv),
            )
        }

        // vuln id -> the watch items it affects. querybatch is positional: results[i] ↔ queries[i],
        // so we fan each affected id back to every item in that query's group (all its repos).
        val idToItems = LinkedHashMap<String, MutableList<WatchItemEntity>>()
        var offset = 0
        queries.chunked(OSV_BATCH_MAX).forEach { chunk ->
            val results = runCatching { osv.queryBatch(OsvBatchRequest(chunk)) }.getOrNull()?.results
            results?.forEachIndexed { i, result ->
                val items = groupItems[offset + i]
                result.vulns.forEach { stub ->
                    idToItems.getOrPut(stub.id) { mutableListOf() }.addAll(items)
                }
            }
            offset += chunk.size
        }
        if (idToItems.isEmpty()) return emptyList()

        // Hydrate each unique id once, with bounded concurrency, attaching its sources.
        val gate = Semaphore(OSV_HYDRATE_CONCURRENCY)
        return coroutineScope {
            idToItems.entries.map { (id, srcItems) ->
                async {
                    gate.withPermit { runCatching { osv.vuln(id) }.getOrNull() }
                        ?.toBase()
                        ?.copy(sources = srcItems.map { it.toPackageSource() })
                }
            }.awaitAll()
        }.filterNotNull()
    }

    private fun WatchItemEntity.toPackageSource() = VulnSource(
        ecosystem = Ecosystem.fromName(ecosystem),
        name = packageName,
        version = version,
        repo = sourceRepo.ifBlank { null },
    )

    private fun WatchItemEntity.toProductSource() = VulnSource(
        ecosystem = null,
        name = displayName ?: packageName,
        version = version,
        repo = null,
    )

    // --- shared ranking ------------------------------------------------------

    private suspend fun rank(base: List<Vulnerability>): List<Vulnerability> {
        if (base.isEmpty()) return emptyList()
        val kev = exploitedSet()

        val cveIds = base.mapNotNull { it.cveId }.distinct()
        val epssMap: Map<String, Double?> = if (cveIds.isNotEmpty()) {
            runCatching {
                epssApi.epss(cveIds.joinToString(","))
                    .data.associate { it.cve to it.epss?.toDoubleOrNull() }
            }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        return base.map { v ->
            val epss = v.cveId?.let { epssMap[it] }
            val inKev = v.cveId != null && kev.contains(v.cveId)
            val score = RankingEngine.score(v.cvssScore, epss, inKev)
            v.copy(
                epss = epss,
                inKev = inKev,
                importance = score,
                tier = RankingEngine.tier(score, inKev),
            )
        }.sortedByDescending { it.importance }
    }

    @Volatile private var kevCache: Set<String> = emptySet()
    @Volatile private var kevFetchedAt: Long = 0

    private suspend fun kevSet(): Set<String> {
        val now = System.currentTimeMillis()
        if (kevCache.isNotEmpty() && now - kevFetchedAt < KEV_TTL_MS) return kevCache
        val fetched = runCatching {
            kevApi.catalog().vulnerabilities.map { it.cveId }.toSet()
        }.getOrDefault(kevCache)
        if (fetched.isNotEmpty()) {
            kevCache = fetched
            kevFetchedAt = now
        }
        return fetched
    }

    @Volatile private var vcKevCache: Set<String> = emptySet()
    @Volatile private var vcKevFetchedAt: Long = 0

    /** The combined known-exploited set: CISA KEV plus (when a token is set) VulnCheck KEV. */
    private suspend fun exploitedSet(): Set<String> = kevSet() + vulnCheckKevSet()

    /**
     * VulnCheck Community KEV — broader than CISA KEV. No-ops to an empty set when no token is
     * configured. Paged through `_meta.total_pages` and cached like CISA KEV.
     */
    private suspend fun vulnCheckKevSet(): Set<String> {
        val token = vulnCheckToken?.trim().orEmpty()
        if (token.isEmpty()) return emptySet()

        val now = System.currentTimeMillis()
        if (vcKevCache.isNotEmpty() && now - vcKevFetchedAt < KEV_TTL_MS) return vcKevCache

        val fetched = runCatching {
            val auth = "Bearer $token"
            val ids = LinkedHashSet<String>()
            var page = 1
            while (page <= VC_MAX_PAGES) {
                val resp = vulnCheckApi.kev(auth, page = page)
                resp.data.forEach { ids.addAll(it.cve) }
                val total = resp.meta?.totalPages ?: page
                if (page >= total) break
                page++
            }
            ids.toSet()
        }.getOrDefault(vcKevCache)

        if (fetched.isNotEmpty()) {
            vcKevCache = fetched
            vcKevFetchedAt = now
        }
        return fetched
    }

    // --- mappers -------------------------------------------------------------

    private fun OsvVuln.toBase(): Vulnerability {
        val cve = aliases.firstOrNull { it.startsWith("CVE-") }
            ?: id.takeIf { it.startsWith("CVE-") }
        // Prefer CVSS v3 (keeps existing scores stable); fall back to v4 when v3 is absent.
        val sev = severity.firstOrNull { it.type.contains("V3") }
            ?: severity.firstOrNull { it.type.contains("V4") }
        val vector = sev?.score
        val base = CvssCalculator.baseScore(vector)
        val label = (databaseSpecific?.get("severity") as? JsonPrimitive)?.content
        val ranges = affected.flatMap { aff ->
            aff.ranges.flatMap { r ->
                r.events.map { ev -> ev.entries.joinToString(" ") { "${it.key} ${it.value}" } }
            }
        }
        return Vulnerability(
            id = id,
            cveId = cve,
            summary = summary ?: details?.take(140) ?: id,
            details = details ?: summary ?: "",
            cvssScore = base,
            cvssVector = vector,
            severityLabel = label,
            epss = null,
            inKev = false,
            published = published,
            modified = modified,
            references = references.map { it.url },
            affectedRanges = ranges,
        )
    }

    private fun NvdCve.toBase(): Vulnerability {
        val metric = metrics?.cvssMetricV31?.firstOrNull()
            ?: metrics?.cvssMetricV30?.firstOrNull()
            ?: metrics?.cvssMetricV2?.firstOrNull()
        val base = metric?.cvssData?.baseScore
        val vector = metric?.cvssData?.vectorString
        val label = metric?.baseSeverity ?: metric?.cvssData?.baseSeverity
        val desc = descriptions.firstOrNull { it.lang == "en" }?.value
            ?: descriptions.firstOrNull()?.value
            ?: id
        return Vulnerability(
            id = id,
            cveId = id,
            summary = desc.take(160),
            details = desc,
            cvssScore = base,
            cvssVector = vector,
            severityLabel = label,
            epss = null,
            inKev = false,
            published = published,
            modified = lastModified,
            references = references.map { it.url },
            affectedRanges = emptyList(),
        )
    }

    private companion object {
        private const val KEV_TTL_MS = 6 * 60 * 60 * 1000L

        /** Safety cap on VulnCheck KEV pagination (1000 entries/page). */
        private const val VC_MAX_PAGES = 50

        /** OSV querybatch accepts at most 1000 queries per request. */
        private const val OSV_BATCH_MAX = 1000

        /**
         * Parallel in-flight detail hydrations. Hydration dominates feed-refresh latency, so
         * this is the main throughput lever; kept bounded to stay polite to OSV. Must not
         * exceed the OkHttp client's per-host cap (see ServiceLocator) or requests queue.
         */
        private const val OSV_HYDRATE_CONCURRENCY = 32
    }
}

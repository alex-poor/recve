package com.recve.app.data.repository

import com.recve.app.data.local.WatchDao
import com.recve.app.data.local.WatchItemEntity
import com.recve.app.data.remote.EpssApi
import com.recve.app.data.remote.KevApi
import com.recve.app.data.remote.OsvApi
import com.recve.app.data.remote.OsvPackage
import com.recve.app.data.remote.OsvQueryRequest
import com.recve.app.data.remote.OsvVuln
import com.recve.app.domain.model.Ecosystem
import com.recve.app.domain.model.Vulnerability
import com.recve.app.domain.ranking.CvssCalculator
import com.recve.app.domain.ranking.RankingEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonPrimitive

/**
 * Single source of truth for vulnerability data. Queries OSV for matches, then enriches
 * each record with EPSS (exploit probability) and CISA KEV (confirmed exploitation) before
 * ranking. The KEV catalogue is cached in memory for [KEV_TTL_MS] to avoid re-downloading it.
 */
class VulnRepository(
    private val osv: OsvApi,
    private val epssApi: EpssApi,
    private val kevApi: KevApi,
    private val watchDao: WatchDao,
) {
    val watchItems: Flow<List<WatchItemEntity>> = watchDao.observeAll()

    suspend fun watchSnapshot(): List<WatchItemEntity> = watchDao.getAll()

    suspend fun addWatch(ecosystem: Ecosystem, name: String, version: String?) {
        watchDao.insert(
            WatchItemEntity(
                ecosystem = ecosystem.name,
                packageName = name.trim(),
                version = version?.trim()?.ifBlank { null },
            ),
        )
    }

    suspend fun removeWatch(id: Long) = watchDao.deleteById(id)

    /** Vulnerabilities for a single package+version, ranked by importance. */
    suspend fun lookup(ecosystem: Ecosystem, name: String, version: String?): List<Vulnerability> {
        val resp = osv.query(
            OsvQueryRequest(
                version = version?.trim()?.ifBlank { null },
                pkg = OsvPackage(name = name.trim(), ecosystem = ecosystem.osv),
            ),
        )
        return enrich(resp.vulns)
    }

    /** Aggregated, de-duplicated, ranked feed across every watchlist entry. */
    suspend fun feed(items: List<WatchItemEntity>): List<Vulnerability> {
        val all = items.flatMap { item ->
            runCatching {
                lookup(Ecosystem.fromName(item.ecosystem), item.packageName, item.version)
            }.getOrDefault(emptyList())
        }
        return all.distinctBy { it.id }.sortedByDescending { it.importance }
    }

    private suspend fun enrich(vulns: List<OsvVuln>): List<Vulnerability> {
        if (vulns.isEmpty()) return emptyList()

        val kev = kevSet()
        val base = vulns.map { it.toBase() }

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

    private fun OsvVuln.toBase(): Vulnerability {
        val cve = aliases.firstOrNull { it.startsWith("CVE-") }
            ?: id.takeIf { it.startsWith("CVE-") }
        val v3 = severity.firstOrNull { it.type.contains("V3") }
        val vector = v3?.score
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

    companion object {
        private const val KEV_TTL_MS = 6 * 60 * 60 * 1000L
    }
}

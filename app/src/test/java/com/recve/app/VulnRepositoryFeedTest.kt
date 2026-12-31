package com.recve.app

import com.recve.app.data.local.DismissedVulnDao
import com.recve.app.data.local.DismissedVulnEntity
import com.recve.app.data.local.FeedCacheDao
import com.recve.app.data.local.FeedCacheEntity
import com.recve.app.data.local.WatchDao
import com.recve.app.data.local.WatchItemEntity
import com.recve.app.data.local.WatchKind
import com.recve.app.data.remote.EpssApi
import com.recve.app.data.remote.EpssResponse
import com.recve.app.data.remote.KevApi
import com.recve.app.data.remote.KevCatalog
import com.recve.app.data.remote.NvdApi
import com.recve.app.data.remote.NvdCpeResponse
import com.recve.app.data.remote.NvdCveResponse
import com.recve.app.data.remote.OsvApi
import com.recve.app.data.remote.OsvBatchRequest
import com.recve.app.data.remote.OsvBatchResponse
import com.recve.app.data.remote.OsvBatchResult
import com.recve.app.data.remote.OsvQueryRequest
import com.recve.app.data.remote.OsvQueryResponse
import com.recve.app.data.remote.OsvVuln
import com.recve.app.data.remote.OsvVulnStub
import com.recve.app.data.remote.VulnCheckApi
import com.recve.app.data.remote.VulnCheckKevItem
import com.recve.app.data.remote.VulnCheckKevResponse
import com.recve.app.data.remote.VulnCheckMeta
import com.recve.app.data.repository.VulnRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/**
 * Verifies the feed resolves PACKAGE items through OSV `querybatch` + deduped parallel
 * hydration, rather than one query per package.
 */
class VulnRepositoryFeedTest {

    private class FakeOsv(
        private val stubsPerQuery: List<List<String>>,
        private val details: Map<String, OsvVuln>,
    ) : OsvApi {
        val batchCalls = AtomicInteger(0)
        val queriesSeen = AtomicInteger(0)
        val hydrated = mutableListOf<String>()

        override suspend fun query(body: OsvQueryRequest): OsvQueryResponse =
            error("feed must not use per-package query()")

        override suspend fun queryBatch(body: OsvBatchRequest): OsvBatchResponse {
            batchCalls.incrementAndGet()
            val results = body.queries.map { _ ->
                val idx = queriesSeen.getAndIncrement()
                val ids = stubsPerQuery.getOrElse(idx) { emptyList() }
                OsvBatchResult(vulns = ids.map { OsvVulnStub(id = it) })
            }
            return OsvBatchResponse(results = results)
        }

        override suspend fun vuln(id: String): OsvVuln {
            synchronized(hydrated) { hydrated.add(id) }
            return details[id] ?: OsvVuln(id = id)
        }
    }

    private object EmptyNvd : NvdApi {
        override suspend fun cves(apiKey: String?, cpeName: String, resultsPerPage: Int) =
            NvdCveResponse()
        override suspend fun cpes(apiKey: String?, keyword: String, resultsPerPage: Int) =
            NvdCpeResponse()
    }

    private object EmptyEpss : EpssApi {
        override suspend fun epss(cves: String) = EpssResponse()
    }

    private object EmptyKev : KevApi {
        override suspend fun catalog() = KevCatalog()
    }

    private object EmptyVulnCheck : VulnCheckApi {
        override suspend fun kev(authorization: String, page: Int, limit: Int) = VulnCheckKevResponse()
    }

    /** VulnCheck KEV fake: returns [cves] across [pages] pages (page-based pagination). */
    private class FakeVulnCheck(private val cves: List<String>, private val pages: Int = 1) : VulnCheckApi {
        val calls = AtomicInteger(0)
        override suspend fun kev(authorization: String, page: Int, limit: Int): VulnCheckKevResponse {
            calls.incrementAndGet()
            val data = if (page == 1) cves.map { VulnCheckKevItem(cve = listOf(it)) } else emptyList()
            return VulnCheckKevResponse(meta = VulnCheckMeta(page = page, totalPages = pages), data = data)
        }
    }

    private object NoopDao : WatchDao {
        override fun observeAll(): Flow<List<WatchItemEntity>> = flowOf(emptyList())
        override suspend fun getAll(): List<WatchItemEntity> = emptyList()
        override suspend fun insert(item: WatchItemEntity): Long = 0
        override suspend fun deleteById(id: Long) {}
        override suspend fun deleteBySourceRepo(repo: String): Int = 0
        override suspend fun deleteImportedReposNotIn(keepRepos: List<String>): Int = 0
    }

    private object NoopFeedCache : FeedCacheDao {
        override suspend fun get(): FeedCacheEntity? = null
        override suspend fun put(entity: FeedCacheEntity) {}
        override suspend fun clear() {}
    }

    private object NoopDismissed : DismissedVulnDao {
        override fun observeIds(): Flow<List<String>> = flowOf(emptyList())
        override fun observeAll(): Flow<List<DismissedVulnEntity>> = flowOf(emptyList())
        override suspend fun insert(entity: DismissedVulnEntity) {}
        override suspend fun delete(vulnId: String) {}
    }

    private val testJson = Json { ignoreUnknownKeys = true }

    /** A DismissedVulnDao backed by an in-memory set, for dismiss/restore assertions. */
    private class StoringDismissed : DismissedVulnDao {
        private val entities = MutableStateFlow<List<DismissedVulnEntity>>(emptyList())
        override fun observeIds(): Flow<List<String>> =
            entities.map { list -> list.map { it.vulnId } }
        override fun observeAll(): Flow<List<DismissedVulnEntity>> = entities
        override suspend fun insert(entity: DismissedVulnEntity) {
            entities.value = (entities.value.filterNot { it.vulnId == entity.vulnId } + entity)
        }
        override suspend fun delete(vulnId: String) {
            entities.value = entities.value.filterNot { it.vulnId == vulnId }
        }
    }

    /** A FeedCacheDao that actually stores the single row, for round-trip assertions. */
    private class StoringFeedCache : FeedCacheDao {
        var row: FeedCacheEntity? = null
        override suspend fun get(): FeedCacheEntity? = row
        override suspend fun put(entity: FeedCacheEntity) { row = entity }
        override suspend fun clear() { row = null }
    }

    private fun pkg(name: String, repo: String = "") = WatchItemEntity(
        ecosystem = "NPM",
        packageName = name,
        version = "1.0.0",
        kind = WatchKind.PACKAGE,
        sourceRepo = repo,
    )

    private fun vuln(id: String, cve: String) = OsvVuln(id = id, summary = id, aliases = listOf(cve))

    @Test
    fun feed_batches_all_packages_and_hydrates_unique_ids_once() = runBlocking {
        // Three packages; the first two share CVE-2021-1, the third has CVE-2021-2.
        val osv = FakeOsv(
            stubsPerQuery = listOf(
                listOf("GHSA-a"),
                listOf("GHSA-a"),
                listOf("GHSA-b"),
            ),
            details = mapOf(
                "GHSA-a" to vuln("GHSA-a", "CVE-2021-1"),
                "GHSA-b" to vuln("GHSA-b", "CVE-2021-2"),
            ),
        )
        val repo = VulnRepository(osv, EmptyNvd, EmptyEpss, EmptyKev, EmptyVulnCheck, NoopDao, NoopFeedCache, NoopDismissed, testJson, null, null)

        val feed = repo.feed(
            listOf(
                pkg("left-pad", repo = "acme/web"),
                pkg("lodash", repo = "acme/api"),
                pkg("express", repo = "acme/api"),
            ),
        )

        assertEquals("one batch call for 3 packages", 1, osv.batchCalls.get())
        assertEquals("each unique id hydrated once", listOf("GHSA-a", "GHSA-b"), osv.hydrated.sorted())
        assertEquals("deduped to two vulns", 2, feed.size)
        assertTrue(feed.any { it.id == "GHSA-a" } && feed.any { it.id == "GHSA-b" })

        // Provenance: GHSA-a comes from two packages across two repos; merged, not dropped.
        val a = feed.first { it.id == "GHSA-a" }
        assertEquals("GHSA-a attributed to both source packages", 2, a.sources.size)
        assertEquals(setOf("acme/web", "acme/api"), a.sources.mapNotNull { it.repo }.toSet())
        assertEquals(setOf("left-pad", "lodash"), a.sources.map { it.name }.toSet())
    }

    @Test
    fun feed_collapses_identical_packages_into_one_query_keeping_all_repos() = runBlocking {
        // Same package+version in two repos → one OSV query, fanned back to both repos.
        val osv = FakeOsv(
            stubsPerQuery = listOf(listOf("GHSA-z")),
            details = mapOf("GHSA-z" to vuln("GHSA-z", "CVE-2022-9")),
        )
        val repo = VulnRepository(osv, EmptyNvd, EmptyEpss, EmptyKev, EmptyVulnCheck, NoopDao, NoopFeedCache, NoopDismissed, testJson, null, null)

        val feed = repo.feed(listOf(pkg("lodash", repo = "acme/web"), pkg("lodash", repo = "acme/api")))

        assertEquals("duplicate package deduped to a single query", 1, osv.queriesSeen.get())
        assertEquals("hydrated once", listOf("GHSA-z"), osv.hydrated)
        assertEquals(1, feed.size)
        assertEquals(
            "both repos preserved on the shared vuln",
            setOf("acme/web", "acme/api"),
            feed.first().sources.mapNotNull { it.repo }.toSet(),
        )
    }

    @Test
    fun feed_chunks_queries_above_batch_limit() = runBlocking {
        val packages = (1..1001).map { pkg("pkg$it") }
        val osv = FakeOsv(stubsPerQuery = emptyList(), details = emptyMap())
        val repo = VulnRepository(osv, EmptyNvd, EmptyEpss, EmptyKev, EmptyVulnCheck, NoopDao, NoopFeedCache, NoopDismissed, testJson, null, null)

        val feed = repo.feed(packages)

        assertEquals("1001 queries split into two batch calls", 2, osv.batchCalls.get())
        assertEquals("1001 queries dispatched", 1001, osv.queriesSeen.get())
        assertTrue(feed.isEmpty())
    }

    @Test
    fun vulncheckKevMarksVulnExploitedWhenTokenPresent() = runBlocking {
        val osv = FakeOsv(
            stubsPerQuery = listOf(listOf("GHSA-x")),
            details = mapOf("GHSA-x" to vuln("GHSA-x", "CVE-2020-7")),
        )
        // CISA KEV empty, but VulnCheck KEV lists the CVE → should still be flagged exploited.
        val vc = FakeVulnCheck(cves = listOf("CVE-2020-7"))
        val repo = VulnRepository(osv, EmptyNvd, EmptyEpss, EmptyKev, vc, NoopDao, NoopFeedCache, NoopDismissed, testJson, null, "a-token")

        val feed = repo.feed(listOf(pkg("left-pad")))

        assertEquals(1, feed.size)
        assertTrue("VulnCheck KEV marks it exploited", feed.first().inKev)
        assertTrue("VulnCheck was queried", vc.calls.get() >= 1)
    }

    @Test
    fun vulncheckSkippedWithoutToken() = runBlocking {
        val osv = FakeOsv(
            stubsPerQuery = listOf(listOf("GHSA-x")),
            details = mapOf("GHSA-x" to vuln("GHSA-x", "CVE-2020-7")),
        )
        val vc = FakeVulnCheck(cves = listOf("CVE-2020-7"))
        val repo = VulnRepository(osv, EmptyNvd, EmptyEpss, EmptyKev, vc, NoopDao, NoopFeedCache, NoopDismissed, testJson, null, null)

        val feed = repo.feed(listOf(pkg("left-pad")))

        assertTrue("not flagged without a token", !feed.first().inKev)
        assertEquals("VulnCheck not called without a token", 0, vc.calls.get())
    }

    @Test
    fun feed_persists_and_cachedFeed_round_trips() = runBlocking {
        val osv = FakeOsv(
            stubsPerQuery = listOf(listOf("GHSA-r")),
            details = mapOf("GHSA-r" to vuln("GHSA-r", "CVE-2023-5")),
        )
        val cache = StoringFeedCache()
        val repo = VulnRepository(osv, EmptyNvd, EmptyEpss, EmptyKev, EmptyVulnCheck, NoopDao, cache, NoopDismissed, testJson, null, null)

        // Nothing cached before the first feed build.
        assertEquals(null, repo.cachedFeed())

        val feed = repo.feed(listOf(pkg("left-pad")))
        assertEquals(1, feed.size)

        // feed() persisted its result; cachedFeed() returns an equal list.
        val cached = repo.cachedFeed()
        assertEquals("cache round-trips the ranked feed", feed.map { it.id }, cached?.map { it.id })
        assertEquals(feed.first().cveId, cached?.first()?.cveId)
    }

    @Test
    fun dismiss_and_restore_update_dismissedIds() = runBlocking {
        val dismissed = StoringDismissed()
        val repo = VulnRepository(
            FakeOsv(emptyList(), emptyMap()), EmptyNvd, EmptyEpss, EmptyKev, EmptyVulnCheck,
            NoopDao, NoopFeedCache, dismissed, testJson, null, null,
        )

        assertTrue("starts empty", repo.dismissedIds.first().isEmpty())

        repo.dismiss("GHSA-x")
        assertEquals(listOf("GHSA-x"), repo.dismissedIds.first())

        repo.restore("GHSA-x")
        assertTrue("restored", repo.dismissedIds.first().isEmpty())
    }
}

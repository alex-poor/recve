package com.recve.app

import com.recve.app.domain.model.Ecosystem
import com.recve.app.domain.model.VulnSource
import com.recve.app.domain.model.Vulnerability
import com.recve.app.ui.feed.FeedFilters
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedFiltersTest {

    private fun v(id: String, cve: String?, summary: String, sources: List<VulnSource>) =
        Vulnerability(
            id = id, cveId = cve, summary = summary, details = "",
            cvssScore = null, cvssVector = null, severityLabel = null,
            epss = null, inKev = false, published = null, modified = null,
            references = emptyList(), affectedRanges = emptyList(), sources = sources,
        )

    private fun src(name: String, eco: Ecosystem?, repo: String?) =
        VulnSource(ecosystem = eco, name = name, version = "1.0.0", repo = repo)

    private val feed = listOf(
        v("A", "CVE-2021-1", "prototype pollution in lodash", listOf(src("lodash", Ecosystem.NPM, "acme/web"))),
        v("B", "CVE-2021-2", "rust crate issue", listOf(src("tokio", Ecosystem.CARGO, "acme/engine"))),
        v(
            "C", "CVE-2021-3", "shared dep",
            listOf(src("left-pad", Ecosystem.NPM, "acme/web"), src("left-pad", Ecosystem.NPM, "acme/api")),
        ),
    )

    @Test
    fun repos_and_ecosystems_are_distinct_and_sorted() {
        assertEquals(listOf("acme/api", "acme/engine", "acme/web"), FeedFilters.repos(feed))
        assertEquals(listOf("CARGO", "NPM"), FeedFilters.ecosystems(feed))
    }

    @Test
    fun repo_filter_matches_any_source_repo() {
        val r = FeedFilters.apply(feed, query = "", repo = "acme/web", ecosystem = null)
        assertEquals(setOf("A", "C"), r.map { it.id }.toSet())
    }

    @Test
    fun ecosystem_filter_narrows_to_that_ecosystem() {
        val r = FeedFilters.apply(feed, query = "", repo = null, ecosystem = "CARGO")
        assertEquals(listOf("B"), r.map { it.id })
    }

    @Test
    fun text_query_matches_cve_summary_and_package_name() {
        assertEquals(listOf("A"), FeedFilters.apply(feed, "lodash", null, null).map { it.id })
        assertEquals(listOf("A"), FeedFilters.apply(feed, "cve-2021-1", null, null).map { it.id })
        assertEquals(listOf("B"), FeedFilters.apply(feed, "rust", null, null).map { it.id })
    }

    @Test
    fun facets_and_query_combine_conjunctively() {
        val r = FeedFilters.apply(feed, query = "left", repo = "acme/web", ecosystem = "NPM")
        assertEquals(listOf("C"), r.map { it.id })
    }
}

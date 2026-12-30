package com.recve.app.ui.feed

import com.recve.app.domain.model.Vulnerability

/**
 * Pure, testable filtering of the loaded (already-ranked) feed. Kept free of Android/ViewModel
 * types so the matching rules can be unit-tested directly.
 */
object FeedFilters {

    /** Distinct repos present across the feed, for the repo filter control. */
    fun repos(vulns: List<Vulnerability>): List<String> =
        vulns.flatMap { it.sources }.mapNotNull { it.repo }.distinct().sorted()

    /** Distinct package ecosystems present across the feed, for the ecosystem filter control. */
    fun ecosystems(vulns: List<Vulnerability>): List<String> =
        vulns.flatMap { it.sources }.mapNotNull { it.ecosystem?.name }.distinct().sorted()

    /**
     * Narrow the feed. [repo] and [ecosystem] are exact-match facets (null = any); [query] is a
     * free-text match across CVE id, summary, and each source's package / version / repo.
     */
    fun apply(
        vulns: List<Vulnerability>,
        query: String,
        repo: String?,
        ecosystem: String?,
    ): List<Vulnerability> {
        val q = query.trim().lowercase()
        return vulns.filter { v ->
            (repo == null || v.sources.any { it.repo == repo }) &&
                (ecosystem == null || v.sources.any { it.ecosystem?.name == ecosystem }) &&
                (q.isEmpty() || v.matches(q))
        }
    }

    private fun Vulnerability.matches(q: String): Boolean =
        cveId?.lowercase()?.contains(q) == true ||
            id.lowercase().contains(q) ||
            summary.lowercase().contains(q) ||
            sources.any { s ->
                s.name.lowercase().contains(q) ||
                    s.version?.lowercase()?.contains(q) == true ||
                    s.repo?.lowercase()?.contains(q) == true
            }
}

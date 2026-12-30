package com.recve.app.data.repository

import com.recve.app.BuildConfig
import com.recve.app.data.local.WatchDao
import com.recve.app.data.local.WatchItemEntity
import com.recve.app.data.remote.DeviceCodeResponse
import com.recve.app.data.remote.GithubApi
import com.recve.app.data.remote.GithubAuthApi
import com.recve.app.data.remote.GithubRepo

sealed interface PollResult {
    data object Pending : PollResult
    data class SlowDown(val interval: Int) : PollResult
    data object Success : PollResult
    data object Denied : PollResult
    data object Expired : PollResult
    data class Error(val message: String) : PollResult
}

/** Outcome of listing the repos the app can see via its GitHub App installation(s). */
sealed interface RepoListResult {
    /** Signed in, but the GitHub App isn't installed on any repo yet — prompt an install. */
    data object NotInstalled : RepoListResult
    data class Installed(val repos: List<GithubRepo>) : RepoListResult
}

data class ImportResult(
    val added: Int,
    val packagesFound: Int,
    val reposProcessed: Int,
    val reposSkipped: Int,
    val removed: Int = 0,
)

/**
 * GitHub import: OAuth device flow for auth, then the dependency-graph SBOM of each selected
 * repo is turned into watchlist entries. Keeps our own OSV + EPSS + KEV ranking as the
 * value-add rather than deferring to GitHub's built-in alerts.
 */
class GithubRepository(
    private val authApi: GithubAuthApi,
    private val api: GithubApi,
    private val tokenStore: GithubTokenStore,
    private val watchDao: WatchDao,
) {
    private val clientId: String = BuildConfig.GITHUB_CLIENT_ID

    fun isConfigured(): Boolean = clientId.isNotBlank()

    fun isSignedIn(): Boolean = tokenStore.token != null

    fun signOut() = tokenStore.clear()

    /** URL to install the GitHub App on (and pick) repositories. */
    val installUrl: String get() = "https://github.com/apps/$APP_SLUG/installations/new"

    /** URL to review or change which repositories the app can access. */
    val manageReposUrl: String get() = "https://github.com/settings/installations"

    // A GitHub App derives access from its installation + permissions, not from OAuth scopes,
    // so the device-code request carries no scope.
    suspend fun startDeviceFlow(): DeviceCodeResponse = authApi.deviceCode(clientId, "")

    suspend fun poll(deviceCode: String): PollResult {
        val resp = runCatching { authApi.accessToken(clientId, deviceCode) }
            .getOrElse { return PollResult.Error(it.message ?: "Network error") }
        return when {
            resp.accessToken != null -> {
                tokenStore.token = resp.accessToken
                PollResult.Success
            }
            resp.error == "authorization_pending" -> PollResult.Pending
            resp.error == "slow_down" -> PollResult.SlowDown(resp.interval ?: 5)
            resp.error == "access_denied" -> PollResult.Denied
            resp.error == "expired_token" -> PollResult.Expired
            else -> PollResult.Error(resp.errorDescription ?: resp.error ?: "Unknown error")
        }
    }

    /**
     * The repositories the app can actually see — the union of every GitHub App installation's
     * selected repos. This is the real "which repos" control: it reflects exactly what the user
     * granted at install time (revocable on GitHub), not every repo the account can read.
     */
    suspend fun listAccessibleRepos(): RepoListResult {
        val auth = bearer()
        val installations = runCatching { api.installations(auth).installations }.getOrDefault(emptyList())
        if (installations.isEmpty()) return RepoListResult.NotInstalled

        val repos = LinkedHashMap<String, GithubRepo>()
        for (installation in installations) {
            var page = 1
            while (page <= MAX_PAGES) {
                val batch = runCatching { api.installationRepos(auth, installation.id, page = page) }
                    .getOrNull()?.repositories ?: emptyList()
                batch.forEach { repos[it.fullName] = it }
                if (batch.size < PER_PAGE) break
                page++
            }
        }
        return RepoListResult.Installed(
            repos.values.filterNot { it.archived }.sortedBy { it.fullName.lowercase() },
        )
    }

    /**
     * Import (and re-sync) the selected repos' dependencies.
     *
     * Each repo is **replaced**: its existing rows are removed and re-inserted from the current
     * SBOM, so changed or removed dependencies don't leave stale entries. A repo whose SBOM can't
     * be fetched (no dependency graph, transient error) is left untouched rather than wiped.
     * Finally, imported rows for repos no longer in [accessibleRepos] are pruned. Manually-added
     * items and NVD products (sourceRepo = "") are never affected.
     */
    suspend fun importRepos(
        fullNames: List<String>,
        accessibleRepos: List<String> = emptyList(),
        onProgress: (String) -> Unit = {},
    ): ImportResult {
        val auth = bearer()
        var skipped = 0
        var added = 0
        var removed = 0
        var packagesFound = 0

        for (fullName in fullNames) {
            onProgress(fullName)
            val slash = fullName.indexOf('/')
            if (slash <= 0) {
                skipped++
                continue
            }
            val owner = fullName.substring(0, slash)
            val repo = fullName.substring(slash + 1)
            val sbom = runCatching { api.sbom(auth, owner, repo) }.getOrNull()
            if (sbom == null) {
                skipped++
                continue
            }
            // Replace this repo's rows so removed/changed deps don't linger.
            val oldCount = watchDao.deleteBySourceRepo(fullName)
            // Dedup within a repo; the same package in another repo is tracked separately so
            // the feed can attribute each vulnerability to every repo it affects.
            val candidates = LinkedHashSet<WatchCandidate>()
            sbom.sbom.packages.forEach { pkg ->
                val locator = pkg.externalRefs
                    .firstOrNull { it.referenceType.equals("purl", ignoreCase = true) }
                    ?.referenceLocator
                val parsed = Purl.parse(locator) ?: return@forEach
                // Require a concrete version: GitHub's SBOM lists a dependency both as a pinned
                // lockfile entry (pkg:cargo/tokio@1.54.1) and as a manifest range
                // (pkg:cargo/tokio, versionInfo ">= 1.0.0, < 2.0.0"). Importing the latter
                // version-less made OSV report every historical CVE for the package.
                val version = Purl.resolveVersion(parsed.version, pkg.versionInfo) ?: return@forEach
                candidates += parsed.copy(version = version)
            }
            packagesFound += candidates.size
            var insertedThisRepo = 0
            for (c in candidates) {
                val rowId = watchDao.insert(
                    WatchItemEntity(
                        ecosystem = c.ecosystem.name,
                        packageName = c.name,
                        version = c.version,
                        sourceRepo = fullName,
                    ),
                )
                if (rowId != -1L) {
                    added++
                    insertedThisRepo++
                }
            }
            // Count only a genuine net reduction for this repo, not the replace churn.
            removed += maxOf(0, oldCount - insertedThisRepo)
        }

        // Drop rows for repos the app can no longer see (removed from the installation).
        if (accessibleRepos.isNotEmpty()) {
            removed += watchDao.deleteImportedReposNotIn(accessibleRepos)
        }

        return ImportResult(
            added = added,
            packagesFound = packagesFound,
            reposProcessed = fullNames.size - skipped,
            reposSkipped = skipped,
            removed = removed,
        )
    }

    private fun bearer(): String {
        val token = tokenStore.token ?: error("Not signed in to GitHub")
        return "Bearer $token"
    }

    private companion object {
        const val APP_SLUG = "recve"
        const val PER_PAGE = 100
        const val MAX_PAGES = 10
    }
}

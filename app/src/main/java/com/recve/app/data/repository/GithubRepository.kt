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

data class ImportResult(
    val added: Int,
    val packagesFound: Int,
    val reposProcessed: Int,
    val reposSkipped: Int,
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

    suspend fun startDeviceFlow(): DeviceCodeResponse = authApi.deviceCode(clientId, SCOPE)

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

    suspend fun listRepos(): List<GithubRepo> {
        val auth = bearer()
        val all = mutableListOf<GithubRepo>()
        var page = 1
        while (page <= MAX_PAGES) {
            val batch = api.repos(auth, page = page)
            all += batch
            if (batch.size < PER_PAGE) break
            page++
        }
        return all.filterNot { it.archived }.sortedBy { it.fullName.lowercase() }
    }

    suspend fun importRepos(
        fullNames: List<String>,
        onProgress: (String) -> Unit = {},
    ): ImportResult {
        val auth = bearer()
        var skipped = 0
        var added = 0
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
            // Dedup within a repo; the same package in another repo is tracked separately so
            // the feed can attribute each vulnerability to every repo it affects.
            val candidates = LinkedHashSet<WatchCandidate>()
            sbom.sbom.packages.forEach { pkg ->
                val locator = pkg.externalRefs
                    .firstOrNull { it.referenceType.equals("purl", ignoreCase = true) }
                    ?.referenceLocator
                Purl.parse(locator)?.let { candidates += it }
            }
            packagesFound += candidates.size
            for (c in candidates) {
                val rowId = watchDao.insert(
                    WatchItemEntity(
                        ecosystem = c.ecosystem.name,
                        packageName = c.name,
                        version = c.version,
                        sourceRepo = fullName,
                    ),
                )
                if (rowId != -1L) added++
            }
        }

        return ImportResult(
            added = added,
            packagesFound = packagesFound,
            reposProcessed = fullNames.size - skipped,
            reposSkipped = skipped,
        )
    }

    private fun bearer(): String {
        val token = tokenStore.token ?: error("Not signed in to GitHub")
        return "Bearer $token"
    }

    private companion object {
        const val SCOPE = "repo read:org"
        const val PER_PAGE = 100
        const val MAX_PAGES = 10
    }
}

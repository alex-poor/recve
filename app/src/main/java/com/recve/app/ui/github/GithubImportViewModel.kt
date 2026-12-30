package com.recve.app.ui.github

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.recve.app.data.remote.DeviceCodeResponse
import com.recve.app.data.remote.GithubRepo
import com.recve.app.data.repository.ImportResult
import com.recve.app.data.repository.PollResult
import com.recve.app.data.repository.RepoListResult
import com.recve.app.di.ServiceLocator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface GithubUiState {
    data object NotConfigured : GithubUiState
    data object SignedOut : GithubUiState
    data class AwaitingAuth(val userCode: String, val verificationUri: String) : GithubUiState
    /** Signed in, but the GitHub App isn't installed on any repo — offer to install it. */
    data class NotInstalled(val installUrl: String) : GithubUiState
    data class Repos(
        val repos: List<GithubRepo>,
        val selected: Set<String> = emptySet(),
        val loading: Boolean = false,
        val manageReposUrl: String = "",
    ) : GithubUiState
    data class Importing(val current: String) : GithubUiState
    data class Done(val result: ImportResult) : GithubUiState
    data class Error(val message: String) : GithubUiState
}

class GithubImportViewModel : ViewModel() {
    private val repo = ServiceLocator.githubRepository

    private val _state = MutableStateFlow<GithubUiState>(GithubUiState.SignedOut)
    val state: StateFlow<GithubUiState> = _state.asStateFlow()

    private var pollJob: Job? = null

    init {
        when {
            !repo.isConfigured() -> _state.value = GithubUiState.NotConfigured
            repo.isSignedIn() -> loadRepos()
            else -> _state.value = GithubUiState.SignedOut
        }
    }

    fun connect() {
        viewModelScope.launch {
            _state.value = GithubUiState.AwaitingAuth("…", "https://github.com/login/device")
            runCatching { repo.startDeviceFlow() }
                .onSuccess {
                    _state.value = GithubUiState.AwaitingAuth(it.userCode, it.verificationUri)
                    startPolling(it)
                }
                .onFailure { _state.value = GithubUiState.Error(it.message ?: "Could not start GitHub sign-in") }
        }
    }

    private fun startPolling(code: DeviceCodeResponse) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            var interval = code.interval.coerceAtLeast(1)
            var consecutiveErrors = 0
            val deadline = System.currentTimeMillis() + code.expiresIn * 1000L
            while (System.currentTimeMillis() < deadline) {
                delay(interval * 1000L)
                when (val result = repo.poll(code.deviceCode)) {
                    is PollResult.Success -> { loadRepos(); return@launch }
                    is PollResult.Pending -> consecutiveErrors = 0
                    is PollResult.SlowDown -> interval = result.interval.coerceAtLeast(interval + 5)
                    is PollResult.Denied -> {
                        _state.value = GithubUiState.Error("Authorization was denied.")
                        return@launch
                    }
                    is PollResult.Expired -> {
                        _state.value = GithubUiState.Error("The code expired — try again.")
                        return@launch
                    }
                    is PollResult.Error -> {
                        // Transient (e.g. the app was network-restricted while backgrounded for
                        // authorization). Keep waiting and retry rather than aborting the flow;
                        // only give up after many consecutive failures.
                        if (++consecutiveErrors >= MAX_CONSECUTIVE_POLL_ERRORS) {
                            _state.value = GithubUiState.Error(result.message)
                            return@launch
                        }
                    }
                }
            }
            _state.value = GithubUiState.Error("The code expired — try again.")
        }
    }

    private fun loadRepos() {
        viewModelScope.launch {
            _state.value = GithubUiState.Repos(emptyList(), loading = true)
            runCatching { repo.listAccessibleRepos() }
                .onSuccess { result ->
                    _state.value = when (result) {
                        is RepoListResult.NotInstalled -> GithubUiState.NotInstalled(repo.installUrl)
                        is RepoListResult.Installed ->
                            GithubUiState.Repos(result.repos, loading = false, manageReposUrl = repo.manageReposUrl)
                    }
                }
                .onFailure { _state.value = GithubUiState.Error(it.message ?: "Could not list repositories") }
        }
    }

    /** Re-check installation + repo access, e.g. after returning from the GitHub install page. */
    fun recheck() {
        if (repo.isSignedIn()) loadRepos() else _state.value = GithubUiState.SignedOut
    }

    fun toggle(fullName: String) {
        val s = _state.value as? GithubUiState.Repos ?: return
        val selected = s.selected.toMutableSet().apply { if (!add(fullName)) remove(fullName) }
        _state.value = s.copy(selected = selected)
    }

    fun setAll(select: Boolean) {
        val s = _state.value as? GithubUiState.Repos ?: return
        _state.value = s.copy(selected = if (select) s.repos.map { it.fullName }.toSet() else emptySet())
    }

    fun import() {
        val s = _state.value as? GithubUiState.Repos ?: return
        if (s.selected.isEmpty()) return
        viewModelScope.launch {
            _state.value = GithubUiState.Importing("")
            runCatching {
                repo.importRepos(
                    fullNames = s.selected.toList(),
                    accessibleRepos = s.repos.map { it.fullName },
                ) { name ->
                    _state.value = GithubUiState.Importing(name)
                }
            }
                .onSuccess { _state.value = GithubUiState.Done(it) }
                .onFailure { _state.value = GithubUiState.Error(it.message ?: "Import failed") }
        }
    }

    fun signOut() {
        pollJob?.cancel()
        repo.signOut()
        _state.value = GithubUiState.SignedOut
    }

    fun reset() {
        pollJob?.cancel()
        if (repo.isSignedIn()) loadRepos() else _state.value = GithubUiState.SignedOut
    }

    private companion object {
        /** Tolerate transient network failures while polling before giving up (~1–2 min). */
        private const val MAX_CONSECUTIVE_POLL_ERRORS = 15
    }
}

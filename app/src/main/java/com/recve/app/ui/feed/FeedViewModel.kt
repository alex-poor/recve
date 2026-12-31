package com.recve.app.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.recve.app.di.ServiceLocator
import com.recve.app.domain.model.Vulnerability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FeedState(
    /** True only before the first feed is available (nothing cached yet) — shows the spinner. */
    val loading: Boolean = false,
    /** A background refresh is in flight while existing content stays on screen. */
    val refreshing: Boolean = false,
    /** Full ranked feed as fetched; dismissed ids are subtracted when deriving [vulns]. */
    val all: List<Vulnerability> = emptyList(),
    /** Ids the user confirmed don't affect them; filtered out of the feed. */
    val dismissed: Set<String> = emptySet(),
    val vulns: List<Vulnerability> = emptyList(),
    /** Count of non-dismissed items (what the feed shows), for the summary line. */
    val total: Int = 0,
    val watchCount: Int = 0,
    val error: String? = null,
    val query: String = "",
    val repoFilter: String? = null,
    val ecosystemFilter: String? = null,
    val repos: List<String> = emptyList(),
    val ecosystems: List<String> = emptyList(),
    /** Set briefly after a dismissal so the UI can offer an Undo; a one-shot signal. */
    val lastDismissed: Vulnerability? = null,
) {
    val filterActive: Boolean
        get() = query.isNotBlank() || repoFilter != null || ecosystemFilter != null
}

class FeedViewModel : ViewModel() {
    private val repo = ServiceLocator.repository

    private val _state = MutableStateFlow(FeedState())
    val state: StateFlow<FeedState> = _state.asStateFlow()

    init {
        load()
        observeDismissed()
    }

    /**
     * Recompute everything that derives from [all] and the active filters: drop dismissed
     * items, rebuild the repo/ecosystem facets from what's left (dropping selections that no
     * longer exist), and apply the search + facet filters.
     */
    private fun FeedState.derived(): FeedState {
        val visible = if (dismissed.isEmpty()) all else all.filterNot { it.id in dismissed }
        val repos = FeedFilters.repos(visible)
        val ecosystems = FeedFilters.ecosystems(visible)
        val rf = repoFilter?.takeIf { it in repos }
        val ef = ecosystemFilter?.takeIf { it in ecosystems }
        return copy(
            total = visible.size,
            repos = repos,
            ecosystems = ecosystems,
            repoFilter = rf,
            ecosystemFilter = ef,
            vulns = FeedFilters.apply(visible, query, rf, ef),
        )
    }

    private fun observeDismissed() {
        viewModelScope.launch {
            repo.dismissedIds.collect { ids ->
                _state.update { it.copy(dismissed = ids.toSet()).derived() }
            }
        }
    }

    /**
     * Show the last persisted feed immediately (so a cold start never lands on a blank
     * spinner when we have something to show), then kick off a background refresh. The
     * full-screen spinner only appears when there is genuinely nothing cached yet.
     */
    private fun load() {
        viewModelScope.launch {
            val cached = runCatching { repo.cachedFeed() }.getOrNull()
            if (!cached.isNullOrEmpty()) {
                val count = runCatching { repo.watchSnapshot().size }.getOrDefault(cached.size)
                _state.update { it.copy(loading = false, all = cached, watchCount = count).derived() }
            } else {
                _state.update { it.copy(loading = true) }
            }
            refresh()
        }
    }

    fun refresh() {
        viewModelScope.launch {
            // Keep whatever is on screen; only flag a background refresh (unless the very
            // first load, which is still showing the spinner via `loading`).
            _state.update { it.copy(refreshing = true, error = null) }
            val items = runCatching { repo.watchSnapshot() }.getOrDefault(emptyList())
            val result = runCatching { repo.feed(items) }
            _state.update { st ->
                result.fold(
                    onSuccess = { all ->
                        st.copy(loading = false, refreshing = false, all = all, watchCount = items.size)
                            .derived()
                    },
                    onFailure = {
                        // A failed refresh must not wipe content we are already showing.
                        st.copy(
                            loading = false,
                            refreshing = false,
                            error = if (st.all.isEmpty()) it.message ?: "Failed to load" else null,
                            watchCount = items.size,
                        )
                    },
                )
            }
        }
    }

    /** Mark a vulnerability as not affecting the user; it leaves the feed (with Undo offered). */
    fun dismiss(vuln: Vulnerability) {
        _state.update { it.copy(lastDismissed = vuln) }
        viewModelScope.launch { repo.dismiss(vuln.id) }
    }

    /** Undo the most recent dismissal. */
    fun undoDismiss() {
        val v = _state.value.lastDismissed ?: return
        _state.update { it.copy(lastDismissed = null) }
        viewModelScope.launch { repo.restore(v.id) }
    }

    /** Acknowledge the Undo signal once shown, so it doesn't fire again. */
    fun clearDismissSignal() = _state.update { it.copy(lastDismissed = null) }

    fun setQuery(query: String) = _state.update { it.copy(query = query).derived() }

    fun setRepoFilter(repo: String?) = _state.update { it.copy(repoFilter = repo).derived() }

    fun setEcosystemFilter(ecosystem: String?) =
        _state.update { it.copy(ecosystemFilter = ecosystem).derived() }

    fun clearFilters() =
        _state.update { it.copy(query = "", repoFilter = null, ecosystemFilter = null).derived() }
}

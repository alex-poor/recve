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
    /** Full ranked feed; [vulns] is this with the active filters applied. */
    val all: List<Vulnerability> = emptyList(),
    val vulns: List<Vulnerability> = emptyList(),
    val watchCount: Int = 0,
    val error: String? = null,
    val query: String = "",
    val repoFilter: String? = null,
    val ecosystemFilter: String? = null,
    val repos: List<String> = emptyList(),
    val ecosystems: List<String> = emptyList(),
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
                _state.update { st ->
                    val repos = FeedFilters.repos(cached)
                    val ecosystems = FeedFilters.ecosystems(cached)
                    st.copy(
                        loading = false,
                        all = cached,
                        watchCount = count,
                        repos = repos,
                        ecosystems = ecosystems,
                        vulns = FeedFilters.apply(cached, st.query, st.repoFilter, st.ecosystemFilter),
                    )
                }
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
                        val repos = FeedFilters.repos(all)
                        val ecosystems = FeedFilters.ecosystems(all)
                        // Drop facet selections that no longer exist after the refresh.
                        val repoFilter = st.repoFilter?.takeIf { it in repos }
                        val ecosystemFilter = st.ecosystemFilter?.takeIf { it in ecosystems }
                        st.copy(
                            loading = false,
                            refreshing = false,
                            all = all,
                            watchCount = items.size,
                            repos = repos,
                            ecosystems = ecosystems,
                            repoFilter = repoFilter,
                            ecosystemFilter = ecosystemFilter,
                            vulns = FeedFilters.apply(all, st.query, repoFilter, ecosystemFilter),
                        )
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

    fun setQuery(query: String) = _state.update {
        it.copy(query = query, vulns = FeedFilters.apply(it.all, query, it.repoFilter, it.ecosystemFilter))
    }

    fun setRepoFilter(repo: String?) = _state.update {
        it.copy(repoFilter = repo, vulns = FeedFilters.apply(it.all, it.query, repo, it.ecosystemFilter))
    }

    fun setEcosystemFilter(ecosystem: String?) = _state.update {
        it.copy(ecosystemFilter = ecosystem, vulns = FeedFilters.apply(it.all, it.query, it.repoFilter, ecosystem))
    }

    fun clearFilters() = _state.update {
        it.copy(query = "", repoFilter = null, ecosystemFilter = null, vulns = it.all)
    }
}

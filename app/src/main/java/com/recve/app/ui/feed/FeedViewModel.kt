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
    val loading: Boolean = false,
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
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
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
                        st.copy(
                            loading = false,
                            error = it.message ?: "Failed to load",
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

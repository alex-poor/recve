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
    val vulns: List<Vulnerability> = emptyList(),
    val watchCount: Int = 0,
    val error: String? = null,
)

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
                    onSuccess = { st.copy(loading = false, vulns = it, watchCount = items.size) },
                    onFailure = { st.copy(loading = false, error = it.message ?: "Failed to load", watchCount = items.size) },
                )
            }
        }
    }
}

package com.recve.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.recve.app.di.ServiceLocator
import com.recve.app.domain.model.Ecosystem
import com.recve.app.domain.model.Vulnerability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchState(
    val ecosystem: Ecosystem = Ecosystem.NPM,
    val name: String = "",
    val version: String = "",
    val loading: Boolean = false,
    val searched: Boolean = false,
    val results: List<Vulnerability> = emptyList(),
    val error: String? = null,
    val message: String? = null,
)

class SearchViewModel : ViewModel() {
    private val repo = ServiceLocator.repository

    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()

    fun setEcosystem(value: Ecosystem) = _state.update { it.copy(ecosystem = value, message = null) }
    fun setName(value: String) = _state.update { it.copy(name = value, message = null) }
    fun setVersion(value: String) = _state.update { it.copy(version = value, message = null) }

    fun scan() {
        val s = _state.value
        if (s.name.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, message = null) }
            val result = runCatching { repo.lookup(s.ecosystem, s.name, s.version) }
            _state.update { st ->
                result.fold(
                    onSuccess = { st.copy(loading = false, searched = true, results = it) },
                    onFailure = { st.copy(loading = false, searched = true, results = emptyList(), error = it.message ?: "Lookup failed") },
                )
            }
        }
    }

    fun watch() {
        val s = _state.value
        if (s.name.isBlank()) return
        viewModelScope.launch {
            runCatching { repo.addWatch(s.ecosystem, s.name, s.version) }
                .onSuccess { _state.update { it.copy(message = "Added to watchlist") } }
                .onFailure { e -> _state.update { it.copy(error = e.message ?: "Could not add") } }
        }
    }
}

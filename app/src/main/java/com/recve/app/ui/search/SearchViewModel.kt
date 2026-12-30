package com.recve.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.recve.app.data.repository.CpeMatch
import com.recve.app.di.ServiceLocator
import com.recve.app.domain.model.Ecosystem
import com.recve.app.domain.model.Vulnerability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ScanMode { PACKAGE, PRODUCT }

data class SearchState(
    val mode: ScanMode = ScanMode.PACKAGE,
    // package mode
    val ecosystem: Ecosystem = Ecosystem.NPM,
    val name: String = "",
    val version: String = "",
    // product mode
    val productQuery: String = "",
    val searchingProducts: Boolean = false,
    val productMatches: List<CpeMatch> = emptyList(),
    val selectedCpe: CpeMatch? = null,
    // shared results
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

    fun setMode(mode: ScanMode) = _state.update {
        it.copy(mode = mode, results = emptyList(), searched = false, error = null, message = null)
    }

    // package mode ------------------------------------------------------------

    fun setEcosystem(value: Ecosystem) = _state.update { it.copy(ecosystem = value, message = null) }
    fun setName(value: String) = _state.update { it.copy(name = value, message = null) }
    fun setVersion(value: String) = _state.update { it.copy(version = value, message = null) }

    fun scan() {
        val s = _state.value
        if (s.name.isBlank()) return
        launchLookup { repo.lookup(s.ecosystem, s.name, s.version) }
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

    // product mode ------------------------------------------------------------

    fun setProductQuery(value: String) = _state.update { it.copy(productQuery = value, message = null) }

    fun searchProducts() {
        val s = _state.value
        if (s.productQuery.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(searchingProducts = true, error = null, message = null, selectedCpe = null) }
            runCatching { repo.searchProducts(s.productQuery) }
                .onSuccess { matches -> _state.update { it.copy(searchingProducts = false, productMatches = matches) } }
                .onFailure { e -> _state.update { it.copy(searchingProducts = false, productMatches = emptyList(), error = e.message ?: "Product search failed") } }
        }
    }

    fun selectCpe(match: CpeMatch) = _state.update {
        it.copy(selectedCpe = match, message = null, results = emptyList(), searched = false)
    }

    fun scanProduct() {
        val cpe = _state.value.selectedCpe ?: return
        launchLookup { repo.productVulns(cpe.cpeName) }
    }

    fun watchProduct() {
        val cpe = _state.value.selectedCpe ?: return
        viewModelScope.launch {
            runCatching { repo.addProductWatch(cpe) }
                .onSuccess { _state.update { it.copy(message = "Added to watchlist") } }
                .onFailure { e -> _state.update { it.copy(error = e.message ?: "Could not add") } }
        }
    }

    // shared ------------------------------------------------------------------

    private fun launchLookup(block: suspend () -> List<Vulnerability>) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, message = null) }
            runCatching { block() }
                .onSuccess { r -> _state.update { it.copy(loading = false, searched = true, results = r) } }
                .onFailure { e -> _state.update { it.copy(loading = false, searched = true, results = emptyList(), error = e.message ?: "Lookup failed") } }
        }
    }
}

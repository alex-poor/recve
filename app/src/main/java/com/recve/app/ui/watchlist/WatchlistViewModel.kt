package com.recve.app.ui.watchlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.recve.app.data.local.WatchItemEntity
import com.recve.app.di.ServiceLocator
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class WatchlistViewModel : ViewModel() {
    private val repo = ServiceLocator.repository

    val items: StateFlow<List<WatchItemEntity>> = repo.watchItems.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    fun remove(id: Long) {
        viewModelScope.launch { repo.removeWatch(id) }
    }
}

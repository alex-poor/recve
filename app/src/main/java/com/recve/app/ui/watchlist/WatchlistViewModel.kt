package com.recve.app.ui.watchlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.recve.app.data.local.DismissedVulnEntity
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

    /** CVEs the user dismissed as "not affected", newest first — restorable here. */
    val dismissed: StateFlow<List<DismissedVulnEntity>> = repo.dismissedItems.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    fun remove(id: Long) {
        viewModelScope.launch { repo.removeWatch(id) }
    }

    /** Un-dismiss a CVE so it can appear in the feed again. */
    fun restore(vulnId: String) {
        viewModelScope.launch { repo.restore(vulnId) }
    }
}

package com.recve.app.ui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recve.app.ui.components.VulnCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(viewModel: FeedViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showFilters by remember { mutableStateOf(false) }

    // Offer an Undo when something is dismissed, so a mis-tap on "Not affected" is recoverable.
    val justDismissed = state.lastDismissed
    LaunchedEffect(justDismissed) {
        if (justDismissed != null) {
            val label = justDismissed.cveId ?: justDismissed.id
            val result = snackbarHostState.showSnackbar(
                message = "Dismissed $label",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoDismiss()
            else viewModel.clearDismissSignal()
        }
    }

    // No app bar: the feed is a feed. MainTabs already offsets for the status bar, so this
    // Scaffold adds no window insets of its own (which would double the top gap).
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        if (state.loading && state.all.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
            return@Scaffold
        }

        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            when {
                state.all.isNotEmpty() -> Column(modifier = Modifier.fillMaxSize()) {
                    SearchRow(
                        state = state,
                        viewModel = viewModel,
                        onOpenFilters = { showFilters = true },
                    )

                    if (state.vulns.isEmpty()) {
                        ScrollableCenterMessage("No matches for the current filters.")
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(state.vulns, key = { it.id }) { vuln ->
                                VulnCard(
                                    vuln = vuln,
                                    onRepoClick = { viewModel.setRepoFilter(it) },
                                    onDismiss = { viewModel.dismiss(vuln) },
                                )
                            }
                        }
                    }
                }

                state.error != null -> ScrollableCenterMessage(
                    "Couldn't load feed.\n${state.error}",
                )

                state.watchCount == 0 -> ScrollableCenterMessage(
                    "Nothing watched yet.\nUse the Scan tab to add packages you depend on.",
                )

                else -> ScrollableCenterMessage(
                    "No known vulnerabilities across your ${state.watchCount} watched item(s). 🎉",
                )
            }
        }
    }

    if (showFilters) {
        FilterSheet(
            state = state,
            viewModel = viewModel,
            onDismiss = { showFilters = false },
        )
    }
}

/** Inline search field + a Filters button that opens the facet sheet. */
@Composable
private fun SearchRow(state: FeedState, viewModel: FeedViewModel, onOpenFilters: () -> Unit) {
    val hasFacets = state.repos.isNotEmpty() || state.ecosystems.isNotEmpty()
    val facetActive = state.repoFilter != null || state.ecosystemFilter != null

    Column(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                singleLine = true,
                label = { Text("Search…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotBlank()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            )
            if (hasFacets) {
                IconButton(onClick = onOpenFilters) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = "Filters",
                        tint = if (facetActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }

        // Only surface a count line while a filter narrows the feed — otherwise just show cards.
        if (state.filterActive) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Showing ${state.vulns.size} of ${state.total}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
                TextButton(onClick = { viewModel.clearFilters() }) { Text("Clear") }
            }
        } else {
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** Bottom sheet holding the Repo / Ecosystem facet dropdowns. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(state: FeedState, viewModel: FeedViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Filters",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (state.repoFilter != null || state.ecosystemFilter != null) {
                    TextButton(onClick = { viewModel.clearFilters() }) { Text("Clear all") }
                }
            }
            if (state.repos.isNotEmpty()) {
                FacetDropdown(
                    label = "Repo",
                    selected = state.repoFilter,
                    options = state.repos,
                    onSelect = viewModel::setRepoFilter,
                )
            }
            if (state.ecosystems.isNotEmpty()) {
                FacetDropdown(
                    label = "Ecosystem",
                    selected = state.ecosystemFilter,
                    options = state.ecosystems,
                    onSelect = viewModel::setEcosystemFilter,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FacetDropdown(
    label: String,
    selected: String?,
    options: List<String>,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val allLabel = "All ${label.lowercase()}s"

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = selected ?: allLabel,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(allLabel) },
                onClick = { onSelect(null); expanded = false },
            )
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(opt) },
                    onClick = { onSelect(opt); expanded = false },
                )
            }
        }
    }
}

/**
 * A centered message that is vertically scrollable, so it still accepts the pull-to-refresh
 * gesture even though it has no list to scroll.
 */
@Composable
private fun ScrollableCenterMessage(text: String) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
        )
    }
}

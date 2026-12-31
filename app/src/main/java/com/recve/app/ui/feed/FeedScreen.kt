package com.recve.app.ui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Important for you") },
                actions = {
                    TextButton(onClick = { viewModel.refresh() }) { Text("Refresh") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        // First-ever load (nothing cached) shows a centered spinner; every later refresh keeps
        // the current feed on screen and surfaces progress through the pull-to-refresh indicator.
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
                    FilterBar(state = state, viewModel = viewModel)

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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterBar(state: FeedState, viewModel: FeedViewModel) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::setQuery,
            singleLine = true,
            label = { Text("Search CVE, package, version…") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (state.filterActive) {
                    IconButton(onClick = { viewModel.clearFilters() }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear filters")
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (state.repos.isNotEmpty() || state.ecosystems.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.repos.isNotEmpty()) {
                    FacetDropdown(
                        label = "Repo",
                        selected = state.repoFilter,
                        options = state.repos,
                        onSelect = viewModel::setRepoFilter,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (state.ecosystems.isNotEmpty()) {
                    FacetDropdown(
                        label = "Ecosystem",
                        selected = state.ecosystemFilter,
                        options = state.ecosystems,
                        onSelect = viewModel::setEcosystemFilter,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Text(
            text = if (state.filterActive) {
                "Showing ${state.vulns.size} of ${state.total}"
            } else {
                "${state.total} across ${state.watchCount} watched item(s)"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        )
        Spacer(Modifier.height(2.dp))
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
        modifier = modifier,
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

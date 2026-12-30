@file:OptIn(ExperimentalMaterial3Api::class)

package com.recve.app.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recve.app.data.repository.CpeMatch
import com.recve.app.domain.model.Ecosystem
import com.recve.app.ui.components.VulnCard

@Composable
fun SearchScreen(viewModel: SearchViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                "Pick what you use — get only the CVEs that matter",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.mode == ScanMode.PACKAGE,
                    onClick = { viewModel.setMode(ScanMode.PACKAGE) },
                    label = { Text("Package / library") },
                )
                FilterChip(
                    selected = state.mode == ScanMode.PRODUCT,
                    onClick = { viewModel.setMode(ScanMode.PRODUCT) },
                    label = { Text("Product / tool") },
                )
            }
        }

        item {
            when (state.mode) {
                ScanMode.PACKAGE -> PackageForm(state, viewModel)
                ScanMode.PRODUCT -> ProductForm(state, viewModel)
            }

            state.message?.let {
                Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
            }
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
            }
            if (state.loading) {
                CircularProgressIndicator(Modifier.padding(top = 16.dp))
            }
        }

        if (state.mode == ScanMode.PRODUCT && state.productMatches.isNotEmpty()) {
            item {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("Select the product/version to scan:", style = MaterialTheme.typography.labelLarge)
            }
            items(state.productMatches, key = { it.cpeName }) { match ->
                CpeRow(
                    match = match,
                    selected = state.selectedCpe?.cpeName == match.cpeName,
                    onClick = { viewModel.selectCpe(match) },
                )
            }
        }

        if (state.results.isNotEmpty()) {
            item {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
            }
            items(state.results, key = { it.id }) { vuln -> VulnCard(vuln) }
        } else if (state.searched && !state.loading && state.error == null) {
            item {
                Text(
                    "No known vulnerabilities for that selection.",
                    modifier = Modifier.padding(top = 8.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
private fun PackageForm(state: SearchState, viewModel: SearchViewModel) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.padding(top = 8.dp),
        ) {
            OutlinedTextField(
                value = state.ecosystem.label,
                onValueChange = {},
                readOnly = true,
                label = { Text("Ecosystem") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier.menuAnchor().fillMaxWidth(),
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                Ecosystem.entries.forEach { eco ->
                    DropdownMenuItem(
                        text = { Text(eco.label) },
                        onClick = {
                            viewModel.setEcosystem(eco)
                            expanded = false
                        },
                    )
                }
            }
        }

        OutlinedTextField(
            value = state.name,
            onValueChange = viewModel::setName,
            label = { Text("Package / name") },
            placeholder = { Text(state.ecosystem.example, fontFamily = FontFamily.Monospace) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        OutlinedTextField(
            value = state.version,
            onValueChange = viewModel::setVersion,
            label = { Text("Version (optional)") },
            placeholder = { Text("e.g. 1.2.3") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        ScanWatchRow(
            enabled = state.name.isNotBlank(),
            loading = state.loading,
            onScan = viewModel::scan,
            onWatch = viewModel::watch,
        )
    }
}

@Composable
private fun ProductForm(state: SearchState, viewModel: SearchViewModel) {
    Column {
        OutlinedTextField(
            value = state.productQuery,
            onValueChange = viewModel::setProductQuery,
            label = { Text("Product / tool") },
            placeholder = { Text("e.g. nginx, openssl, ubuntu, docker") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        Button(
            onClick = viewModel::searchProducts,
            enabled = state.productQuery.isNotBlank() && !state.searchingProducts,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            Text(if (state.searchingProducts) "Searching NVD…" else "Search products")
        }
        state.selectedCpe?.let { cpe ->
            Text(
                "Selected: ${cpe.display}",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 8.dp),
            )
            ScanWatchRow(
                enabled = true,
                loading = state.loading,
                onScan = viewModel::scanProduct,
                onWatch = viewModel::watchProduct,
            )
        }
    }
}

@Composable
private fun ScanWatchRow(
    enabled: Boolean,
    loading: Boolean,
    onScan: () -> Unit,
    onWatch: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(
            onClick = onScan,
            enabled = enabled && !loading,
            modifier = Modifier.weight(1f),
        ) { Text("Scan now") }
        OutlinedButton(
            onClick = onWatch,
            enabled = enabled,
            modifier = Modifier.weight(1f),
        ) { Text("Watch") }
    }
}

@Composable
private fun CpeRow(match: CpeMatch, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(match.display, style = MaterialTheme.typography.bodyMedium)
            Text(
                "${match.vendor}:${match.product}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
    }
}

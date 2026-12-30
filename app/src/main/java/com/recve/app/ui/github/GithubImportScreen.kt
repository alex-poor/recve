package com.recve.app.ui.github

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recve.app.data.remote.GithubRepo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GithubImportScreen(
    onBack: () -> Unit,
    viewModel: GithubImportViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val openUrl: (String) -> Unit = { url ->
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Import from GitHub") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    // Only meaningful once a GitHub token exists (signed-in states).
                    if (state is GithubUiState.Repos || state is GithubUiState.NotInstalled) {
                        TextButton(onClick = viewModel::signOut) { Text("Sign out") }
                    }
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val s = state) {
                is GithubUiState.NotConfigured -> Centered {
                    Text(
                        "GitHub import isn't configured.\n\nRegister a GitHub App (Settings → Developer settings → GitHub Apps) with \"Enable Device Flow\" ticked and Contents: read-only, then build with:\n\nGITHUB_CLIENT_ID=<client id>",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                is GithubUiState.SignedOut -> Centered {
                    Text(
                        "Connect your GitHub account to import the dependencies of your repos as a watchlist.",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Button(onClick = viewModel::connect, modifier = Modifier.padding(top = 16.dp)) {
                        Text("Connect GitHub")
                    }
                }

                is GithubUiState.AwaitingAuth -> AwaitingAuth(s)

                is GithubUiState.NotInstalled -> Centered {
                    Text(
                        "Choose which repositories recve can see.\n\nInstall the recve GitHub App and pick \"Only select repositories\" — the app only ever reads the repos you grant, and you can change them on GitHub anytime.",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Button(
                        onClick = { openUrl(s.installUrl) },
                        modifier = Modifier.padding(top = 16.dp),
                    ) { Text("Choose repositories on GitHub") }
                    TextButton(
                        onClick = viewModel::recheck,
                        modifier = Modifier.padding(top = 4.dp),
                    ) { Text("I've installed it — refresh") }
                }

                is GithubUiState.Repos -> RepoPicker(
                    state = s,
                    onToggle = viewModel::toggle,
                    onSelectAll = { viewModel.setAll(true) },
                    onSelectNone = { viewModel.setAll(false) },
                    onImport = viewModel::import,
                    onManage = { openUrl(s.manageReposUrl) },
                    onRefresh = viewModel::recheck,
                )

                is GithubUiState.Importing -> Centered {
                    CircularProgressIndicator()
                    Text(
                        "Importing…\n${s.current}",
                        textAlign = TextAlign.Center,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }

                is GithubUiState.Done -> Centered {
                    Text(
                        "Synced ${s.result.added} package(s)\nfrom ${s.result.reposProcessed} repo(s).",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (s.result.removed > 0) {
                        Text(
                            "${s.result.removed} stale entry(ies) removed.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    if (s.result.reposSkipped > 0) {
                        Text(
                            "${s.result.reposSkipped} repo(s) skipped (no dependency graph).",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    Button(onClick = onBack, modifier = Modifier.padding(top = 16.dp)) { Text("Done") }
                }

                is GithubUiState.Error -> Centered {
                    Text(
                        s.message,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Button(onClick = viewModel::reset, modifier = Modifier.padding(top = 16.dp)) {
                        Text("Try again")
                    }
                }
            }
        }
    }
}

@Composable
private fun AwaitingAuth(state: GithubUiState.AwaitingAuth) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Centered {
        Text("Enter this code on GitHub:", style = MaterialTheme.typography.bodyLarge)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.padding(top = 12.dp),
        ) {
            Text(
                text = state.userCode,
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }
        Row(modifier = Modifier.padding(top = 8.dp)) {
            TextButton(onClick = { clipboard.setText(AnnotatedString(state.userCode)) }) {
                Text("Copy code")
            }
            Button(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, state.verificationUri.toUri()))
                    }
                },
                modifier = Modifier.padding(start = 8.dp),
            ) { Text("Open GitHub") }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 20.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.padding(end = 12.dp))
            Text("Waiting for authorization…", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun RepoPicker(
    state: GithubUiState.Repos,
    onToggle: (String) -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onImport: () -> Unit,
    onManage: () -> Unit,
    onRefresh: () -> Unit,
) {
    if (state.loading) {
        Centered { CircularProgressIndicator() }
        return
    }
    if (state.repos.isEmpty()) {
        Centered {
            Text(
                "The recve GitHub App is installed, but no repositories are selected.",
                textAlign = TextAlign.Center,
            )
            Button(onClick = onManage, modifier = Modifier.padding(top = 16.dp)) {
                Text("Choose repositories on GitHub")
            }
            TextButton(onClick = onRefresh, modifier = Modifier.padding(top = 4.dp)) {
                Text("Refresh")
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${state.selected.size} of ${state.repos.size} selected",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onSelectAll) { Text("All") }
            TextButton(onClick = onSelectNone) { Text("None") }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Only the repositories you granted on GitHub appear here.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onManage) { Text("Manage repos") }
            TextButton(onClick = onRefresh) { Text("Refresh") }
        }

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(state.repos, key = { it.fullName }) { repo ->
                RepoRow(
                    repo = repo,
                    checked = repo.fullName in state.selected,
                    onToggle = { onToggle(repo.fullName) },
                )
            }
        }

        Button(
            onClick = onImport,
            enabled = state.selected.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        ) {
            Text("Import ${state.selected.size} repo(s)")
        }
    }
}

@Composable
private fun RepoRow(repo: GithubRepo, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Text(
            text = repo.fullName,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f),
        )
        if (repo.isPrivate) {
            Text(
                "private",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun Centered(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

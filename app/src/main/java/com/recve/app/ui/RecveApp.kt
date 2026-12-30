package com.recve.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.recve.app.di.ServiceLocator
import com.recve.app.ui.feed.FeedScreen
import com.recve.app.ui.github.GithubImportScreen
import com.recve.app.ui.search.SearchScreen
import com.recve.app.ui.setup.SetupScreen
import com.recve.app.ui.watchlist.WatchlistScreen

private sealed class Dest(val route: String, val label: String, val icon: ImageVector) {
    data object Feed : Dest("feed", "Feed", Icons.AutoMirrored.Filled.List)
    data object Search : Dest("search", "Scan", Icons.Filled.Search)
    data object Watchlist : Dest("watchlist", "Watching", Icons.Filled.Star)
}

@Composable
fun RecveApp() {
    // First-run gate: show Setup until there is something to watch (or the user opts to add manually).
    val items by ServiceLocator.repository.watchItems.collectAsState(initial = null)
    var addManually by rememberSaveable { mutableStateOf(false) }

    when {
        items == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        items!!.isEmpty() && !addManually -> SetupScreen(onAddManually = { addManually = true })
        else -> MainTabs(startRoute = if (items!!.isEmpty()) Dest.Search.route else Dest.Feed.route)
    }
}

@Composable
private fun MainTabs(startRoute: String) {
    val nav = rememberNavController()
    val destinations = listOf(Dest.Feed, Dest.Search, Dest.Watchlist)

    Scaffold(
        bottomBar = {
            NavigationBar {
                val backStackEntry by nav.currentBackStackEntryAsState()
                val current = backStackEntry?.destination
                destinations.forEach { dest ->
                    val selected = current?.hierarchy?.any { it.route == dest.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            nav.navigate(dest.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(dest.icon, contentDescription = dest.label) },
                        label = { Text(dest.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = startRoute,
            modifier = Modifier.padding(padding),
        ) {
            composable(Dest.Feed.route) { FeedScreen() }
            composable(Dest.Search.route) { SearchScreen() }
            composable(Dest.Watchlist.route) {
                WatchlistScreen(onOpenGithubImport = { nav.navigate("github") })
            }
            composable("github") {
                GithubImportScreen(onBack = { nav.popBackStack() })
            }
        }
    }
}

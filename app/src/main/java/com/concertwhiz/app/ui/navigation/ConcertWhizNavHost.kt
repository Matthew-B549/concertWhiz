package com.concertwhiz.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.concertwhiz.app.ui.artists.MyArtistsScreen
import com.concertwhiz.app.ui.home.HomeScreen
import com.concertwhiz.app.ui.search.SearchScreen
import com.concertwhiz.app.ui.settings.SettingsScreen

enum class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    FOR_YOU("for_you", "For You", Icons.Default.AutoAwesome),
    SEARCH("search", "Search", Icons.Default.Search),
    MY_DATA("my_data", "My Data", Icons.Default.LibraryMusic),
    SETTINGS("settings", "Settings", Icons.Default.Settings)
}

@Composable
fun ConcertWhizNavHost() {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    fun navigateToTab(destination: TopLevelDestination) {
        if (currentDestination?.route == destination.route) return
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = destination != TopLevelDestination.FOR_YOU
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = currentDestination?.hierarchy?.any {
                        it.route == destination.route
                    } == true

                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateToTab(destination) },
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = destination.label
                            )
                        },
                        label = { Text(destination.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.FOR_YOU.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(TopLevelDestination.FOR_YOU.route) {
                HomeScreen(
                    onNavigateToSettings = { navigateToTab(TopLevelDestination.SETTINGS) },
                    onNavigateToArtists = { navigateToTab(TopLevelDestination.MY_DATA) }
                )
            }
            composable(TopLevelDestination.SEARCH.route) {
                SearchScreen()
            }
            composable(TopLevelDestination.MY_DATA.route) {
                MyArtistsScreen()
            }
            composable(TopLevelDestination.SETTINGS.route) {
                SettingsScreen()
            }
        }
    }
}

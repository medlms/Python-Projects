package com.omnioutdoors.trail.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.omnioutdoors.trail.TrailGraph
import com.omnioutdoors.trail.ui.conditions.ReportConditionScreen
import com.omnioutdoors.trail.ui.detail.TrailDetailScreen
import com.omnioutdoors.trail.ui.discover.DiscoverScreen
import com.omnioutdoors.trail.ui.offline.OfflineMapsScreen
import com.omnioutdoors.trail.ui.record.RecordScreen
import com.omnioutdoors.trail.ui.safety.LifelineScreen
import com.omnioutdoors.trail.ui.trips.TripLogScreen

/**
 * Four destinations, not ten.
 *
 * Discover, Map, Record and Safety. Everything else is reached from inside
 * one of those, because a hiking app is used with cold hands, one thumb, and
 * often in the rain — and because promoting Safety to a top-level tab is the
 * only way people find it before they need it rather than after.
 */
private sealed class Destination(val route: String, val label: String, val icon: ImageVector) {
    data object Discover : Destination("discover", "Discover", Icons.Filled.Search)
    data object Maps : Destination("maps", "Maps", Icons.Filled.Map)
    data object Record : Destination("record", "Record", Icons.Filled.Hiking)
    data object Safety : Destination("safety", "Safety", Icons.Filled.Shield)
}

private val TABS = listOf(
    Destination.Discover,
    Destination.Maps,
    Destination.Record,
    Destination.Safety,
)

@Composable
fun TrailNavHost(
    graph: TrailGraph,
    hasLocationPermission: Boolean,
    onRequestLocation: () -> Unit,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val current = backStack?.destination?.route

    Scaffold(
        bottomBar = {
            NavigationBar {
                for (tab in TABS) {
                    NavigationBarItem(
                        selected = current == tab.route,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(Destination.Discover.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Destination.Discover.route,
            modifier = Modifier.padding(padding),
        ) {
            composable(Destination.Discover.route) {
                DiscoverScreen(
                    repository = graph.trailRepository,
                    onOpenTrail = { navController.navigate("trail/$it") },
                )
            }
            composable(Destination.Maps.route) {
                OfflineMapsScreen(manager = graph.offlineMapManager, downloader = graph.tileDownloader)
            }
            composable(Destination.Record.route) {
                RecordScreen(
                    recorder = graph.trackRecorder,
                    hasLocationPermission = hasLocationPermission,
                    onRequestLocation = onRequestLocation,
                    onFinished = { trailId -> trailId?.let { navController.navigate("report/$it") } },
                )
            }
            composable(Destination.Safety.route) {
                LifelineScreen(manager = graph.lifelineManager, safety = graph.database.safety())
            }
            composable("trail/{trailId}") { entry ->
                TrailDetailScreen(
                    trailId = entry.arguments?.getString("trailId").orEmpty(),
                    repository = graph.trailRepository,
                    conditions = graph.conditionsRepository,
                    weather = graph.weather,
                    offline = graph.offlineMapManager,
                    onRecord = { navController.navigate(Destination.Record.route) },
                )
            }
            composable("report/{trailId}") { entry ->
                ReportConditionScreen(
                    trailId = entry.arguments?.getString("trailId").orEmpty(),
                    conditions = graph.conditionsRepository,
                    onDone = { navController.popBackStack() },
                )
            }
            composable("trips") {
                TripLogScreen(tracks = graph.database.tracks())
            }
        }
    }
}

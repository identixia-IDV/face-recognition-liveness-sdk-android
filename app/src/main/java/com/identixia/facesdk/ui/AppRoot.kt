package com.identixia.facesdk.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import com.identixia.facesdk.ui.screens.AboutScreen
import com.identixia.facesdk.ui.screens.ActiveLivenessScreen
import com.identixia.facesdk.ui.screens.AnalyzeScreen
import com.identixia.facesdk.ui.screens.CompareScreen
import com.identixia.facesdk.ui.screens.EnrollScreen
import com.identixia.facesdk.ui.screens.FrameLabScreen
import com.identixia.facesdk.ui.screens.HomeScreen
import com.identixia.facesdk.ui.screens.IdentifyScreen
import com.identixia.facesdk.ui.screens.ImportScreen
import com.identixia.facesdk.ui.screens.MatchesScreen
import com.identixia.facesdk.ui.screens.IpCameraScreen
import com.identixia.facesdk.ui.screens.LabScreen
import com.identixia.facesdk.ui.screens.LicenseScreen
import com.identixia.facesdk.ui.screens.LivenessScreen
import com.identixia.facesdk.ui.screens.PeopleScreen
import com.identixia.facesdk.ui.screens.PersonScreen
import com.identixia.facesdk.ui.screens.SettingsScreen
import com.identixia.facesdk.ui.screens.TrackerScreen

object Routes {
    const val HOME = "home"
    const val PEOPLE = "people"
    const val IDENTIFY = "identify"
    const val LAB = "lab"
    const val SETTINGS = "settings"

    const val ENROLL = "enroll"
    const val IMPORT = "import"
    const val MATCHES = "matches"
    const val PERSON = "person/{id}"
    fun person(id: Long) = "person/$id"

    const val LIVENESS = "lab/liveness"
    const val ACTIVE_LIVENESS = "lab/active-liveness"
    const val ANALYZE = "lab/analyze"
    const val COMPARE = "lab/compare"
    const val TRACKER = "lab/tracker"
    const val FRAME = "lab/frame"
    const val IP_CAMERA = "lab/ip-camera"

    const val LICENSE = "license"
    const val ABOUT = "about"
}

private data class Tab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val icon: ImageVector,
)

private val tabs = listOf(
    Tab(Routes.HOME, "Overview", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    Tab(Routes.PEOPLE, "People", Icons.Rounded.Groups, Icons.Outlined.Groups),
    Tab(Routes.IDENTIFY, "Identify", Icons.Rounded.TravelExplore, Icons.Outlined.TravelExplore),
    Tab(Routes.LAB, "SDK lab", Icons.Rounded.Science, Icons.Outlined.Science),
    Tab(Routes.SETTINGS, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
)

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = route in tabs.map { it.route }

    Scaffold(
        bottomBar = {
            AnimatedVisibility(
                visible = showBar,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 0.dp,
                ) {
                    tabs.forEach { tab ->
                        val selected = entry?.destination?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { nav.switchTab(tab.route) },
                            icon = {
                                Icon(
                                    if (selected) tab.selectedIcon else tab.icon,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(bottom = if (showBar) padding.calculateBottomPadding() else 0.dp)) {
            NavHost(navController = nav, startDestination = Routes.HOME) {
                composable(Routes.HOME) { HomeScreen(nav) }
                composable(Routes.PEOPLE) { PeopleScreen(nav) }
                composable(Routes.IDENTIFY) { IdentifyScreen(nav) }
                composable(Routes.LAB) { LabScreen(nav) }
                composable(Routes.SETTINGS) { SettingsScreen(nav) }

                composable(Routes.ENROLL) { EnrollScreen(nav) }
                composable(Routes.IMPORT) { ImportScreen(nav) }
                composable(Routes.MATCHES) { MatchesScreen(nav) }
                composable(
                    Routes.PERSON,
                    arguments = listOf(navArgument("id") { type = NavType.LongType }),
                ) { backStackEntry ->
                    PersonScreen(nav, backStackEntry.arguments?.getLong("id") ?: -1L)
                }

                composable(Routes.LIVENESS) { LivenessScreen(nav) }
                composable(Routes.ACTIVE_LIVENESS) { ActiveLivenessScreen(nav) }
                composable(Routes.ANALYZE) { AnalyzeScreen(nav) }
                composable(Routes.COMPARE) { CompareScreen(nav) }
                composable(Routes.TRACKER) { TrackerScreen(nav) }
                composable(Routes.FRAME) { FrameLabScreen(nav) }
                composable(Routes.IP_CAMERA) { IpCameraScreen(nav) }

                composable(Routes.LICENSE) { LicenseScreen(nav) }
                composable(Routes.ABOUT) { AboutScreen(nav) }
            }
        }
    }
}

/** Tab switching that keeps each tab's own back stack and never stacks duplicates. */
private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

package org.pianojockl.netmap

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.pianojockl.netmap.data.NetRepository
import org.pianojockl.netmap.data.settings.AppSettings
import org.pianojockl.netmap.ui.components.MainTab
import org.pianojockl.netmap.ui.device.DeviceDetailScreen
import org.pianojockl.netmap.ui.history.HistoryDetailScreen
import org.pianojockl.netmap.ui.history.HistoryScreen
import org.pianojockl.netmap.ui.scan.ScanScreen
import org.pianojockl.netmap.ui.settings.SettingsScreen
import org.pianojockl.netmap.ui.tools.InterfacesScreen
import org.pianojockl.netmap.ui.tools.ServicesScreen
import org.pianojockl.netmap.ui.tools.ToolsScreen
import org.pianojockl.netmap.ui.tools.TracerouteScreen

@Composable
fun NetMapApp(
    repository: NetRepository,
    settings: AppSettings,
) {
    val navController = rememberNavController()
    val settingsState by settings.state.collectAsStateWithLifecycle()

    val navigateTab: (MainTab) -> Unit = { tab ->
        val route = when (tab) {
            MainTab.SCAN -> ROUTE_SCAN
            MainTab.HISTORY -> ROUTE_HISTORY
            MainTab.TOOLS -> ROUTE_TOOLS
            MainTab.SETTINGS -> ROUTE_SETTINGS
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = ROUTE_SCAN,
    ) {
        composable(ROUTE_SCAN) {
            ScanScreen(
                repository = repository,
                onDeviceClick = { ip ->
                    navController.navigate("device/${Uri.encode(ip)}")
                },
                onNavigateTab = navigateTab,
            )
        }
        composable(ROUTE_HISTORY) {
            HistoryScreen(
                repository = repository,
                onSessionClick = { sessionId ->
                    navController.navigate("historyDetail/$sessionId")
                },
                onNavigateTab = navigateTab,
            )
        }
        composable(ROUTE_TOOLS) {
            ToolsScreen(
                onTracerouteClick = { navController.navigate(ROUTE_TRACEROUTE_BASE) },
                onServicesClick = { navController.navigate(ROUTE_SERVICES) },
                onInterfacesClick = { navController.navigate(ROUTE_INTERFACES) },
                onNavigateTab = navigateTab,
            )
        }
        composable(ROUTE_SETTINGS) {
            SettingsScreen(
                settings = settings,
                state = settingsState,
                onNavigateTab = navigateTab,
            )
        }
        composable(
            route = ROUTE_DEVICE,
            arguments = listOf(navArgument(ARG_IP) { type = NavType.StringType }),
        ) { entry ->
            val rawIp = entry.arguments?.getString(ARG_IP).orEmpty()
            val ip = remember(rawIp) { Uri.decode(rawIp) }
            DeviceDetailScreen(
                repository = repository,
                ip = ip,
                defaultPreset = settingsState.defaultPortPreset,
                onBack = { navController.popBackStack() },
                onTraceroute = { target ->
                    navController.navigate("traceroute?target=${Uri.encode(target)}")
                },
            )
        }
        composable(
            route = ROUTE_HISTORY_DETAIL,
            arguments = listOf(navArgument(ARG_SESSION_ID) { type = NavType.LongType }),
        ) { entry ->
            val sessionId = entry.arguments?.getLong(ARG_SESSION_ID) ?: 0L
            HistoryDetailScreen(
                repository = repository,
                sessionId = sessionId,
                onBack = { navController.popBackStack() },
                onDeviceClick = { ip ->
                    navController.navigate("device/${Uri.encode(ip)}")
                },
            )
        }
        composable(
            route = ROUTE_TRACEROUTE,
            arguments = listOf(
                navArgument(ARG_TARGET) {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            val rawTarget = entry.arguments?.getString(ARG_TARGET).orEmpty()
            val target = remember(rawTarget) { Uri.decode(rawTarget) }
            TracerouteScreen(
                repository = repository,
                initialTarget = target,
                onBack = { navController.popBackStack() },
            )
        }
        composable(ROUTE_SERVICES) {
            ServicesScreen(
                repository = repository,
                onBack = { navController.popBackStack() },
            )
        }
        composable(ROUTE_INTERFACES) {
            InterfacesScreen(
                repository = repository,
                onBack = { navController.popBackStack() },
            )
        }
    }
}

private const val ROUTE_SCAN = "scan"
private const val ROUTE_HISTORY = "history"
private const val ROUTE_TOOLS = "tools"
private const val ROUTE_SETTINGS = "settings"
private const val ARG_IP = "ip"
private const val ROUTE_DEVICE = "device/{$ARG_IP}"
private const val ARG_SESSION_ID = "sessionId"
private const val ROUTE_HISTORY_DETAIL = "historyDetail/{$ARG_SESSION_ID}"
private const val ARG_TARGET = "target"
private const val ROUTE_TRACEROUTE_BASE = "traceroute"
private const val ROUTE_TRACEROUTE = "$ROUTE_TRACEROUTE_BASE?target={$ARG_TARGET}"
private const val ROUTE_SERVICES = "services"
private const val ROUTE_INTERFACES = "interfaces"

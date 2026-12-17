package com.example.shieldguard.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.ui.components.AppBackground
import com.example.shieldguard.ui.dashboard.DashboardScreen
import com.example.shieldguard.ui.privacy.PrivacyAuditorScreen
import com.example.shieldguard.ui.quarantine.QuarantineScreen
import com.example.shieldguard.ui.ransomware.RansomwareScreen
import com.example.shieldguard.ui.scan.ScanResultsScreen
import com.example.shieldguard.ui.settings.SettingsScreen
import com.example.shieldguard.ui.theme.Palette
import com.example.shieldguard.ui.wifi.WifiInspectorScreen
import com.example.shieldguard.ui.wireguard.WireGuardScreen

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Home", Icons.Filled.Shield),
    WIFI("wifi", "Wi-Fi", Icons.Filled.Wifi),
    PRIVACY("privacy", "Privacy", Icons.Filled.PrivacyTip),
    SETTINGS("settings", "Settings", Icons.Filled.Settings),
}

private const val RESULTS_ROUTE = "results"
private const val WIREGUARD_ROUTE = "wireguard"
private const val RANSOMWARE_ROUTE = "ransomware"
private const val QUARANTINE_ROUTE = "quarantine"

@Composable
fun AppNavigation(container: AppContainer) {
    val nav = rememberNavController()
    val currentRoute = nav.currentBackStackEntryAsState().value?.destination?.route

    AppBackground {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                NavigationBar(containerColor = Palette.Surface.copy(alpha = 0.96f), tonalElevation = 0.dp) {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                if (currentRoute != tab.route) {
                                    nav.navigate(tab.route) {
                                        popUpTo(nav.graph.startDestinationId) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, fontWeight = FontWeight.SemiBold) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Palette.Bg,
                                selectedTextColor = Palette.Cyan,
                                indicatorColor = Palette.Cyan,
                                unselectedIconColor = Palette.Muted,
                                unselectedTextColor = Palette.Muted,
                            ),
                        )
                    }
                }
            },
        ) { padding ->
            NavHost(nav, startDestination = Tab.HOME.route, modifier = Modifier.padding(padding)) {
                composable(Tab.HOME.route) {
                    DashboardScreen(container, onOpenResults = { nav.navigate(RESULTS_ROUTE) })
                }
                composable(RESULTS_ROUTE) {
                    ScanResultsScreen(container, onBack = { nav.popBackStack() })
                }
                composable(Tab.WIFI.route) { WifiInspectorScreen(container) }
                composable(Tab.PRIVACY.route) { PrivacyAuditorScreen(container) }
                composable(Tab.SETTINGS.route) {
                    SettingsScreen(
                        container = container,
                        onOpenWireGuard = { nav.navigate(WIREGUARD_ROUTE) },
                        onOpenRansomware = { nav.navigate(RANSOMWARE_ROUTE) },
                        onOpenQuarantine = { nav.navigate(QUARANTINE_ROUTE) },
                    )
                }
                composable(WIREGUARD_ROUTE) {
                    WireGuardScreen(container, onBack = { nav.popBackStack() })
                }
                composable(QUARANTINE_ROUTE) {
                    QuarantineScreen(container, onBack = { nav.popBackStack() })
                }
                composable(RANSOMWARE_ROUTE) {
                    RansomwareScreen(onBack = { nav.popBackStack() })
                }
            }
        }
    }
}

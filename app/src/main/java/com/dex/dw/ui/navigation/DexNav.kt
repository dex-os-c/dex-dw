package com.dex.dw.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.ui.graphics.vector.ImageVector

enum class DexDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val showInBottomBar: Boolean = true
) {
    HOME("home", "Home", Icons.Outlined.Home, Icons.Filled.Home),
    APPS("apps", "Apps", Icons.Outlined.Apps, Icons.Filled.Apps),
    FOCUS("focus", "Focus", Icons.Outlined.Timer, Icons.Filled.Timer),
    CHALLENGES("challenges", "Challenges", Icons.Outlined.Flag, Icons.Filled.Flag),
    INSIGHTS("insights", "Insights", Icons.Outlined.BarChart, Icons.Filled.BarChart),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings, Icons.Filled.Settings, showInBottomBar = false);

    companion object {
        val bottomBarDestinations: List<DexDestination> = entries.filter { it.showInBottomBar }
    }
}

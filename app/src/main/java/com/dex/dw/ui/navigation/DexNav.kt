package com.dex.dw.ui.navigation

import androidx.compose.material.icons.Icons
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
    val showInBottomBar: Boolean = true
) {
    HOME("home", "Home", Icons.Outlined.Home),
    APPS("apps", "Apps", Icons.Outlined.Apps),
    FOCUS("focus", "Focus", Icons.Outlined.Timer),
    CHALLENGES("challenges", "Challenges", Icons.Outlined.Flag),
    INSIGHTS("insights", "Insights", Icons.Outlined.BarChart),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings, showInBottomBar = false);

    companion object {
        val bottomBarDestinations: List<DexDestination> = entries.filter { it.showInBottomBar }
    }
}

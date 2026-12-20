package com.dex.dw

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dex.dw.core.designsystem.DexTheme
import com.dex.dw.data.local.DexUserPreferences
import com.dex.dw.ui.DexViewModelFactory
import com.dex.dw.ui.apps.AppsScreen
import com.dex.dw.ui.apps.AppsViewModel
import com.dex.dw.ui.challenges.ChallengesScreen
import com.dex.dw.ui.challenges.ChallengesViewModel
import com.dex.dw.ui.focus.FocusScreen
import com.dex.dw.ui.focus.FocusViewModel
import com.dex.dw.ui.home.HomeScreen
import com.dex.dw.ui.home.HomeViewModel
import com.dex.dw.ui.insights.InsightsScreen
import com.dex.dw.ui.insights.InsightsViewModel
import com.dex.dw.ui.navigation.DexDestination
import com.dex.dw.ui.settings.SettingsScreen
import com.dex.dw.ui.settings.SettingsViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as DexApplication).container
        val factory = DexViewModelFactory(container)

        setContent {
            val prefs by container.preferencesRepository.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = DexUserPreferences())

            DexTheme(themeMode = prefs.themeMode) {
                DexAppScaffold(factory = factory)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DexAppScaffold(factory: DexViewModelFactory) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentDest = DexDestination.entries.firstOrNull { it.route == currentRoute } ?: DexDestination.HOME
    val isSettings = currentDest == DexDestination.SETTINGS

    fun navigateTo(destination: DexDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Crossfade(
                            targetState = if (currentDest == DexDestination.HOME) "Dex DW" else currentDest.label,
                            animationSpec = tween(220),
                            label = "topBarTitle"
                        ) { titleText ->
                            Text(
                                text = titleText,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    navigationIcon = {
                        if (isSettings) {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        }
                    },
                    actions = {
                        if (!isSettings) {
                            IconButton(onClick = { navigateTo(DexDestination.SETTINGS) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = "Settings",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        },
        bottomBar = {
            if (!isSettings) {
                Column {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        DexDestination.bottomBarDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                icon = {
                                    val iconScale by animateFloatAsState(
                                        targetValue = if (selected) 1.12f else 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        ),
                                        label = "navIconScale"
                                    )
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.icon,
                                        contentDescription = dest.label,
                                        modifier = Modifier.graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = DexDestination.HOME.route,
            modifier = Modifier.padding(innerPadding),
            enterTransition = {
                if (targetState.destination.route == DexDestination.SETTINGS.route) {
                    slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { it / 5 } +
                        fadeIn(tween(260))
                } else {
                    fadeIn(tween(280, delayMillis = 70)) +
                        slideInVertically(tween(340, easing = FastOutSlowInEasing)) { it / 28 }
                }
            },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(260, delayMillis = 60)) },
            popExitTransition = {
                slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { it / 5 } +
                    fadeOut(tween(220))
            }
        ) {
            composable(DexDestination.HOME.route) {
                val vm: HomeViewModel = viewModel(factory = factory)
                HomeScreen(
                    viewModel = vm,
                    onNavigateToApps = { navigateTo(DexDestination.APPS) },
                    onNavigateToFocus = { navigateTo(DexDestination.FOCUS) },
                    onNavigateToSettings = { navigateTo(DexDestination.SETTINGS) }
                )
            }
            composable(DexDestination.APPS.route) {
                val vm: AppsViewModel = viewModel(factory = factory)
                AppsScreen(viewModel = vm)
            }
            composable(DexDestination.FOCUS.route) {
                val vm: FocusViewModel = viewModel(factory = factory)
                FocusScreen(viewModel = vm)
            }
            composable(DexDestination.CHALLENGES.route) {
                val vm: ChallengesViewModel = viewModel(factory = factory)
                ChallengesScreen(viewModel = vm)
            }
            composable(DexDestination.INSIGHTS.route) {
                val vm: InsightsViewModel = viewModel(factory = factory)
                InsightsScreen(viewModel = vm)
            }
            composable(DexDestination.SETTINGS.route) {
                val vm: SettingsViewModel = viewModel(factory = factory)
                SettingsScreen(viewModel = vm)
            }
        }
    }
}

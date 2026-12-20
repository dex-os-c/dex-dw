package com.dex.dw

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dex.dw.core.designsystem.DexAvatar
import com.dex.dw.core.designsystem.DexPill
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

    val semantic = DexTheme.semantic
    val targetBackground = when (currentDest) {
        DexDestination.HOME -> semantic.bgHome
        DexDestination.APPS, DexDestination.FOCUS -> semantic.bgControl
        DexDestination.CHALLENGES, DexDestination.INSIGHTS -> semantic.bgStats
        DexDestination.SETTINGS -> semantic.bgMe
    }
    val background by animateColorAsState(
        targetValue = targetBackground,
        animationSpec = tween(500, easing = FastOutSlowInEasing),
        label = "screenBackground"
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = background,
        topBar = {
            DexTopBar(
                title = if (currentDest == DexDestination.HOME) "Daily check in" else currentDest.label,
                showSparkle = currentDest == DexDestination.HOME,
                isSettings = isSettings,
                onBack = { navController.popBackStack() },
                onSettings = { navigateTo(DexDestination.SETTINGS) }
            )
        },
        bottomBar = {
            if (!isSettings) {
                DexNavPill(
                    currentRoute = currentRoute,
                    onSelect = { navigateTo(it) }
                )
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

@Composable
private fun RoundIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.45f),
        modifier = Modifier.size(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}

@Composable
private fun DexTopBar(
    title: String,
    showSparkle: Boolean,
    isSettings: Boolean,
    onBack: () -> Unit,
    onSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (isSettings) {
            RoundIconButton(onClick = onBack, contentDescription = "Back") {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        } else {
            DexAvatar(size = 40.dp, background = Color.White.copy(alpha = 0.55f))
        }
        DexPill(
            text = title,
            leading = if (showSparkle) {
                {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else null
        )
        if (isSettings) {
            Box(modifier = Modifier.size(40.dp))
        } else {
            RoundIconButton(onClick = onSettings, contentDescription = "Settings") {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

/** Floating black pill with a white circle behind the selected tab, as in the reference nav. */
@Composable
private fun DexNavPill(
    currentRoute: String?,
    onSelect: (DexDestination) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(top = 8.dp, bottom = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(shape = CircleShape, color = DexTheme.semantic.ink) {
            Row(
                modifier = Modifier.padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DexDestination.bottomBarDestinations.forEach { dest ->
                    val selected = currentRoute == dest.route
                    val circle by animateColorAsState(
                        targetValue = if (selected) Color.White else Color.Transparent,
                        animationSpec = tween(350, easing = FastOutSlowInEasing),
                        label = "navCircle"
                    )
                    val tint by animateColorAsState(
                        targetValue = if (selected) Color(0xFF111111) else Color.White,
                        animationSpec = tween(350, easing = FastOutSlowInEasing),
                        label = "navTint"
                    )
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(circle)
                            .clickable { onSelect(dest) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = dest.label,
                            tint = tint
                        )
                    }
                }
            }
        }
    }
}

package com.dex.dw

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dex.dw.core.designsystem.Bento
import com.dex.dw.core.designsystem.BentoCenteredHeader
import com.dex.dw.core.designsystem.BentoRoundButton
import com.dex.dw.core.designsystem.DexPose
import com.dex.dw.core.designsystem.DexTheme
import com.dex.dw.core.designsystem.LocalBentoToast
import com.dex.dw.core.designsystem.bentoClickable
import com.dex.dw.core.designsystem.bt
import com.dex.dw.core.util.Formatters
import com.dex.dw.data.local.DexUserPreferences
import com.dex.dw.domain.model.MetricValue
import com.dex.dw.ui.DexViewModelFactory
import com.dex.dw.ui.apps.AppsScreen
import com.dex.dw.ui.apps.AppsViewModel
import com.dex.dw.ui.challenges.ChallengesScreen
import com.dex.dw.ui.challenges.ChallengesViewModel
import com.dex.dw.ui.dex.DexContext
import com.dex.dw.ui.dex.MrDexSheet
import com.dex.dw.ui.focus.FocusScreen
import com.dex.dw.ui.focus.FocusViewModel
import com.dex.dw.ui.home.HomeScreen
import com.dex.dw.ui.home.HomeViewModel
import com.dex.dw.ui.insights.InsightsScreen
import com.dex.dw.ui.insights.InsightsViewModel
import com.dex.dw.ui.navigation.DexDestination
import com.dex.dw.ui.settings.SettingsScreen
import com.dex.dw.ui.settings.SettingsViewModel
import kotlinx.coroutines.delay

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

    // Shared across the scaffold so the nav chip and Mr. Dex see live data.
    val homeVm: HomeViewModel = viewModel(factory = factory)
    val focusVm: FocusViewModel = viewModel(factory = factory)
    val homeState by homeVm.uiState.collectAsStateWithLifecycle()
    val focusState by focusVm.uiState.collectAsStateWithLifecycle()

    var dexOpen by rememberSaveable { mutableStateOf(true) } // Dex greets you on launch

    // Toast
    var toastText by remember { mutableStateOf("") }
    var toastTick by remember { mutableIntStateOf(0) }
    var toastVisible by remember { mutableStateOf(false) }
    val showToast: (String) -> Unit = remember {
        { msg: String ->
            toastText = msg
            toastTick += 1
        }
    }
    LaunchedEffect(toastTick) {
        if (toastTick > 0) {
            toastVisible = true
            delay(2300)
            toastVisible = false
        }
    }

    val darkShell = currentDest == DexDestination.HOME
    val shellColor by animateColorAsState(
        targetValue = when {
            isSettings -> MaterialTheme.colorScheme.background
            darkShell -> Bento.Black
            else -> Color.White
        },
        animationSpec = tween(350),
        label = "shellColor"
    )

    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val lightBars = if (dexOpen) false else if (isSettings) shellColor.luminanceIsHigh() else !darkShell
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = lightBars
        }
    }

    val pickups = when (val p = homeState.todayUsage.pickupCount) {
        is MetricValue.Available -> p.value
        else -> null
    }
    val topApp = homeState.topApps.firstOrNull()
    val gamif = homeState.gamification
    val dexContext = remember(homeState) {
        DexContext(
            hasUsage = homeState.todayUsage.hasUsagePermission,
            spentMinutes = homeState.todayUsage.totalForegroundMillis / 60_000L,
            goalMinutes = homeState.todayUsage.dailyGoalMinutes,
            topAppName = topApp?.appName,
            topAppMinutes = (topApp?.foregroundMillis ?: 0L) / 60_000L,
            pickups = pickups,
            level = gamif?.levelProgress?.level ?: 1,
            xp = gamif?.levelProgress?.totalXp ?: 0,
            streakDays = gamif?.streaks?.let {
                if (it.currentDailyGoalStreak > 0) it.currentDailyGoalStreak else it.currentFocusStreak
            } ?: 0
        )
    }

    CompositionLocalProvider(LocalBentoToast provides showToast) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(shellColor)
        ) {
            NavHost(
                navController = navController,
                startDestination = DexDestination.HOME.route,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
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
                    HomeScreen(
                        viewModel = homeVm,
                        onNavigateToApps = { navigateTo(DexDestination.APPS) },
                        onNavigateToFocus = { navigateTo(DexDestination.FOCUS) },
                        onNavigateToInsights = { navigateTo(DexDestination.INSIGHTS) },
                        onNavigateToChallenges = { navigateTo(DexDestination.CHALLENGES) },
                        onNavigateToSettings = { navigateTo(DexDestination.SETTINGS) }
                    )
                }
                composable(DexDestination.APPS.route) {
                    val vm: AppsViewModel = viewModel(factory = factory)
                    AppsScreen(viewModel = vm)
                }
                composable(DexDestination.FOCUS.route) {
                    FocusScreen(viewModel = focusVm)
                }
                composable(DexDestination.CHALLENGES.route) {
                    val vm: ChallengesViewModel = viewModel(factory = factory)
                    ChallengesScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(DexDestination.INSIGHTS.route) {
                    val vm: InsightsViewModel = viewModel(factory = factory)
                    InsightsScreen(
                        viewModel = vm,
                        onBack = { navigateTo(DexDestination.HOME) }
                    )
                }
                composable(DexDestination.SETTINGS.route) {
                    val vm: SettingsViewModel = viewModel(factory = factory)
                    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
                        BentoCenteredHeader(
                            title = "Settings",
                            leading = {
                                BentoRoundButton(
                                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back",
                                    onClick = { navController.popBackStack() }
                                )
                            }
                        )
                        SettingsScreen(viewModel = vm)
                    }
                }
            }

            if (!isSettings) {
                BentoNav(
                    currentRoute = currentRoute,
                    darkShell = darkShell,
                    onSelect = { navigateTo(it) },
                    onDex = { dexOpen = true },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            // Running focus session chip
            val activeFocus = focusState.activeSession
            AnimatedVisibility(
                visible = activeFocus != null && currentDest != DexDestination.FOCUS && !isSettings,
                enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 2 },
                exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 90.dp)
            ) {
                FocusChip(
                    text = "Focus ${Formatters.formatCountdown(focusState.remainingMillis)}",
                    onClick = { navigateTo(DexDestination.FOCUS) }
                )
            }

            // Toast
            AnimatedVisibility(
                visible = toastVisible,
                enter = fadeIn(tween(300)) + slideInVertically(tween(350, easing = FastOutSlowInEasing)) { it / 2 },
                exit = fadeOut(tween(250)) + slideOutVertically(tween(250)) { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 92.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White)
                        .border(2.dp, Bento.Ink, RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(toastText, style = bt(14f, FontWeight.Bold))
                }
            }

            MrDexSheet(
                visible = dexOpen,
                ctx = dexContext,
                onClose = { dexOpen = false },
                onOpenFocus = { navigateTo(DexDestination.FOCUS) },
                onOpenApps = { navigateTo(DexDestination.APPS) }
            )
        }
    }
}

private fun Color.luminanceIsHigh(): Boolean = (red * 0.299f + green * 0.587f + blue * 0.114f) > 0.5f

@Composable
private fun FocusChip(text: String, onClick: () -> Unit) {
    val blink = rememberInfiniteTransition(label = "focusBlink")
    val dotAlpha by blink.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse),
        label = "focusBlinkAlpha"
    )
    Row(
        modifier = Modifier
            .bentoClickable(onClick, 0.95f)
            .clip(CircleShape)
            .background(Bento.Ink)
            .border(2.dp, Color.White, CircleShape)
            .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .size(8.dp)
                .alpha(dotAlpha)
                .clip(CircleShape)
                .background(Bento.Mint)
        )
        Text(text, style = bt(13f, FontWeight.Bold, color = Color.White))
    }
}

/** Floating pill: Home, Apps, Mr. Dex orb, Focus, Calendar. */
@Composable
private fun BentoNav(
    currentRoute: String?,
    darkShell: Boolean,
    onSelect: (DexDestination) -> Unit,
    onDex: () -> Unit,
    modifier: Modifier = Modifier
) {
    val barColor by animateColorAsState(
        targetValue = if (darkShell) Bento.NavDark else Bento.Black,
        animationSpec = tween(350),
        label = "navBar"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            .height(66.dp)
            .clip(RoundedCornerShape(33.dp))
            .background(barColor)
            .padding(horizontal = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavSlot(DexDestination.HOME, currentRoute, onSelect)
            NavSlot(DexDestination.APPS, currentRoute, onSelect)
            DexOrb(onClick = onDex)
            NavSlot(DexDestination.FOCUS, currentRoute, onSelect)
            NavSlot(DexDestination.INSIGHTS, currentRoute, onSelect)
        }
    }
}

@Composable
private fun NavSlot(
    dest: DexDestination,
    currentRoute: String?,
    onSelect: (DexDestination) -> Unit
) {
    // Challenges is reached from Home, so Home stays highlighted there (as in the reference).
    val selected = currentRoute == dest.route ||
        (dest == DexDestination.HOME && currentRoute == DexDestination.CHALLENGES.route)
    val circle by animateColorAsState(
        targetValue = if (selected) Color.White else Color.Transparent,
        animationSpec = tween(250),
        label = "navCircle"
    )
    val tint by animateColorAsState(
        targetValue = if (selected) Bento.Ink else Bento.NavIdle,
        animationSpec = tween(250),
        label = "navTint"
    )
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(circle)
            .bentoClickable(onClick = { onSelect(dest) }, pressedScale = 0.92f),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (selected) dest.selectedIcon else dest.icon,
            contentDescription = dest.label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun DexOrb(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .bentoClickable(onClick = onClick, pressedScale = 0.92f)
            .clip(CircleShape)
            .background(Bento.Mint),
        contentAlignment = Alignment.TopCenter
    ) {
        Image(
            painter = painterResource(DexPose.IDLE.res),
            contentDescription = "Open Mr. Dex",
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.9f
                    scaleY = 1.9f
                    transformOrigin = TransformOrigin(0.5f, 0.06f)
                }
        )
    }
}

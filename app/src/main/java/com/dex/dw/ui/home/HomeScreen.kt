package com.dex.dw.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.dex.dw.core.designsystem.DexMascot
import com.dex.dw.core.designsystem.DexPose
import com.dex.dw.core.designsystem.DexScreenHero
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dex.dw.core.designsystem.DexEmptyState
import com.dex.dw.core.designsystem.DexGroupedSurface
import com.dex.dw.core.designsystem.DexHairlineDivider
import com.dex.dw.core.designsystem.DexMetricColumn
import com.dex.dw.core.designsystem.DexPermissionBanner
import com.dex.dw.core.designsystem.DexRing
import com.dex.dw.core.designsystem.dexEnter
import com.dex.dw.core.designsystem.rememberAnimatedLong
import com.dex.dw.core.designsystem.DexSectionHeader
import com.dex.dw.core.designsystem.DexStatusChip
import com.dex.dw.core.designsystem.DexTheme
import com.dex.dw.core.designsystem.StatusTone
import com.dex.dw.core.util.Formatters
import com.dex.dw.domain.model.MetricValue

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToApps: () -> Unit,
    onNavigateToFocus: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val homeToday = state.todayUsage
    val homeGoalMs = homeToday.dailyGoalMinutes.toLong() * 60_000L
    val homeOver = homeGoalMs > 0L && homeToday.totalForegroundMillis > homeGoalMs
    val homeProgress = if (homeGoalMs > 0L) homeToday.totalForegroundMillis.toFloat() / homeGoalMs.toFloat() else 0f
    val homePose = when {
        !homeToday.hasUsagePermission -> DexPose.CONFUSED
        homeOver -> DexPose.SAD
        state.activeFocusSession != null -> DexPose.THINKING
        homeProgress < 0.5f -> DexPose.HAPPY
        else -> DexPose.IDLE
    }
    val greeting = remember {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    var goalText by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = DexTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.md)
    ) {
        if (!state.permissions.usageAccessGranted) {
            item {
                DexPermissionBanner(
                    icon = Icons.Outlined.AccessTime,
                    title = "Usage access required",
                    rationale = "Grants read-only local access to Android UsageStatsManager so screen time and limits reflect real device usage.",
                    actionLabel = "Open settings",
                    onActionClick = { context.startActivity(viewModel.openUsageAccessSettings()) },
                    secondaryActionLabel = if (state.permissions.isSideloaded) "Restricted help" else null,
                    onSecondaryActionClick = if (state.permissions.isSideloaded) {
                        { context.startActivity(viewModel.openAppInfoSettings()) }
                    } else null,
                    tone = StatusTone.WARNING
                )
            }
        } else if ((state.activeBlockedRulesCount > 0 || state.activeSchedulesCount > 0) &&
            !state.permissions.accessibilityEnabled
        ) {
            item {
                DexPermissionBanner(
                    icon = Icons.Outlined.Security,
                    title = "App Guard is off",
                    rationale = if (state.permissions.isSideloaded) {
                        "Android restricts Accessibility for sideloaded apps. Open App Info -> ⋮ Menu -> Allow restricted settings, then enable Dex DW App Guard."
                    } else {
                        "Enable Dex DW App Guard in Accessibility settings to enforce your ${state.activeBlockedRulesCount} rule(s)."
                    },
                    actionLabel = if (state.permissions.isSideloaded) "App Info" else "Accessibility",
                    onActionClick = {
                        context.startActivity(
                            if (state.permissions.isSideloaded) viewModel.openAppInfoSettings()
                            else viewModel.openAccessibilitySettings()
                        )
                    },
                    secondaryActionLabel = if (state.permissions.isSideloaded) "Accessibility" else null,
                    onSecondaryActionClick = if (state.permissions.isSideloaded) {
                        { context.startActivity(viewModel.openAccessibilitySettings()) }
                    } else null,
                    tone = StatusTone.INFO
                )
            }
        }

        // Hero: greeting, goal question and Dex
        item {
            DexScreenHero(
                modifier = Modifier.dexEnter(0),
                eyebrow = greeting,
                title = "What is your goal for today?",
                pose = homePose,
                mascotSize = 150.dp
            )
        }

        // Goal input
        item {
            Column(modifier = Modifier.dexEnter(1)) {
                GoalInput(onSave = { goalText = it })
                if (goalText.isNotEmpty()) {
                    Text(
                        text = "Goal: $goalText",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(start = 4.dp, top = 10.dp)
                    )
                }
            }
        }

        // App monitoring row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .dexEnter(2)
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "App Monitoring",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppTile(onClick = onNavigateToApps) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Add app",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    state.topApps.take(3).forEach { app ->
                        AppTile(onClick = onNavigateToApps) {
                            if (app.icon != null) {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = app.appName,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Text(
                                    text = app.appName.take(1).uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Action cards
        item {
            val guardOn = state.permissions.accessibilityEnabled
            Column(
                modifier = Modifier.dexEnter(3),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionCard(
                        modifier = Modifier.weight(1f),
                        color = DexTheme.semantic.pink,
                        title = if (state.activeFocusSession != null) "Focus session running" else "Set Anti-Doom Scrolling",
                        pose = DexPose.RUN1,
                        chipText = Formatters.formatDuration(state.todayFocusMillis),
                        chipIcon = Icons.Outlined.AccessTime,
                        onClick = onNavigateToFocus
                    )
                    ActionCard(
                        modifier = Modifier.weight(1f),
                        color = DexTheme.semantic.periwinkle,
                        title = if (guardOn) "App Guard is on" else "Block All Apps Now",
                        pose = DexPose.SIT,
                        chipText = "${state.activeBlockedRulesCount} rules",
                        chipIcon = Icons.Outlined.Shield,
                        onClick = onNavigateToApps
                    )
                }
                val gamif = state.gamification
                val goalStreak = gamif?.streaks?.currentDailyGoalStreak ?: 0
                val focusStreak = gamif?.streaks?.currentFocusStreak ?: 0
                val wideStreak = if (goalStreak > 0) goalStreak else focusStreak
                ActionCard(
                    modifier = Modifier.fillMaxWidth(),
                    color = DexTheme.semantic.lavender,
                    title = "Daily Streak",
                    pose = DexPose.SLEEPY,
                    minHeight = 130.dp,
                    bigNumber = "$wideStreak",
                    bigLabel = if (goalStreak > 0) "Goal Streak" else "Focus Streak",
                    onClick = onNavigateToFocus
                )
            }
        }

        // Primary Summary Block (flat, restrained, crisp hierarchy)
        item {
            val today = state.todayUsage
            val goalMs = today.dailyGoalMinutes.toLong() * 60_000L
            val spentMs = today.totalForegroundMillis
            val progress = if (goalMs > 0L) (spentMs.toFloat() / goalMs.toFloat()) else 0f
            val overBudget = spentMs > goalMs && goalMs > 0L
            val remainingMs = (goalMs - spentMs).coerceAtLeast(0L)

            val budgetTone = when {
                !today.hasUsagePermission -> StatusTone.NEUTRAL
                overBudget -> StatusTone.DANGER
                progress >= 0.85f -> StatusTone.WARNING
                else -> StatusTone.PRIMARY
            }

            val animatedSpent = rememberAnimatedLong(if (today.hasUsagePermission) spentMs else 0L)

            DexGroupedSurface(modifier = Modifier.dexEnter(0)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DexTheme.spacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Screen time today",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(
                            onClick = { viewModel.refresh() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Sync usage",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(DexTheme.spacing.sm))

                    DexRing(
                        progress = if (today.hasUsagePermission) progress else 0f,
                        tone = budgetTone
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (today.hasUsagePermission) Formatters.formatDuration(animatedSpent) else "—",
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                            Text(
                                text = "of ${Formatters.formatMinutes(today.dailyGoalMinutes)} goal",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(DexTheme.spacing.md))

                    DexStatusChip(
                        text = when {
                            !today.hasUsagePermission -> "Permission needed"
                            overBudget -> "${Formatters.formatDuration(spentMs - goalMs)} over goal"
                            else -> "${Formatters.formatDuration(remainingMs)} left today"
                        },
                        tone = budgetTone
                    )

                    Spacer(modifier = Modifier.height(DexTheme.spacing.sm))

                    val pickupText = when (val p = today.pickupCount) {
                        is MetricValue.Available -> "${p.value} pickups"
                        is MetricValue.Unavailable -> "Pickups unavailable"
                        MetricValue.PermissionRequired -> "Pickups locked"
                    }
                    Text(
                        text = pickupText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                DexHairlineDivider()

                // Inline 3-column metrics instead of 3 separate floating cards
                val gamif = state.gamification
                val streakValue = gamif?.let {
                    val goalStreak = it.streaks.currentDailyGoalStreak
                    val focusStreak = it.streaks.currentFocusStreak
                    if (goalStreak > 0) "${goalStreak}d" else "${focusStreak}d"
                } ?: "0d"
                val streakSub = gamif?.let {
                    if (it.streaks.currentDailyGoalStreak > 0) "Goal streak" else "Focus streak"
                } ?: "No streak"

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DexTheme.spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.md)
                ) {
                    DexMetricColumn(
                        label = "Focus",
                        value = Formatters.formatDuration(state.todayFocusMillis),
                        supportingText = if (state.activeFocusSession != null) "Active" else "Today",
                        tone = if (state.activeFocusSession != null) StatusTone.PRIMARY else StatusTone.NEUTRAL,
                        modifier = Modifier.weight(1f)
                    )
                    DexMetricColumn(
                        label = "Streak",
                        value = streakValue,
                        supportingText = streakSub,
                        modifier = Modifier.weight(1f)
                    )
                    DexMetricColumn(
                        label = "Level",
                        value = "${gamif?.levelProgress?.level ?: 1}",
                        supportingText = "${gamif?.levelProgress?.totalXp ?: 0} XP",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Most-used apps (single grouped list with hairline dividers)
        item {
            DexSectionHeader(
                modifier = Modifier.dexEnter(2),
                title = "Most used today",
                actionLabel = "All apps",
                onActionClick = onNavigateToApps
            )
        }

        if (!state.permissions.usageAccessGranted) {
            item {
                DexEmptyState(
                    icon = Icons.Outlined.Apps,
                    title = "Usage access unavailable",
                    description = "Grant Usage Access to view foreground durations and launch counts from this device.",
                    actionLabel = "Open settings",
                    onActionClick = onNavigateToSettings
                )
            }
        } else if (state.topApps.isEmpty()) {
            item {
                DexEmptyState(
                    icon = Icons.Outlined.Apps,
                    title = "No usage recorded yet",
                    description = "Foreground usage from Android UsageStatsManager will appear here automatically."
                )
            }
        } else {
            item {
                DexGroupedSurface(modifier = Modifier.dexEnter(3)) {
                    state.topApps.forEachIndexed { index, app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onNavigateToApps)
                                .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (app.icon != null) {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = app.appName,
                                    modifier = Modifier.size(32.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Apps,
                                    contentDescription = null,
                                    modifier = Modifier.size(32.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(DexTheme.spacing.sm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${app.category.displayName} · ${app.launchCount} opens",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(DexTheme.spacing.sm))
                            Text(
                                text = Formatters.formatDuration(app.foregroundMillis),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (index < state.topApps.lastIndex) {
                            DexHairlineDivider(modifier = Modifier.padding(start = 64.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GoalInput(onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val ink = Color(0xFF111111)
    fun submit() {
        val v = text.trim()
        if (v.isNotEmpty()) {
            onSave(v)
            text = ""
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(DexTheme.semantic.skyDeep)
            .padding(start = 18.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BasicTextField(
            value = text,
            onValueChange = { if (it.length <= 40) text = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            ),
            cursorBrush = SolidColor(ink),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) {
                        Text(
                            text = "Choose a goal",
                            style = MaterialTheme.typography.bodyLarge,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF17394F)
                        )
                    }
                    inner()
                }
            }
        )
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ink)
                .clickable { submit() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.NorthEast,
                contentDescription = "Set goal",
                tint = Color.White
            )
        }
    }
}

@Composable
private fun AppTile(onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.size(32.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) { content() }
    }
}

@Composable
private fun ActionCard(
    color: Color,
    title: String,
    pose: DexPose,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = 178.dp,
    chipText: String? = null,
    chipIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    bigNumber: String? = null,
    bigLabel: String? = null
) {
    val ink = Color(0xFF111111)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(DexTheme.spacing.cardRadius),
        color = color,
        modifier = modifier.height(minHeight)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            DexMascot(
                pose = pose,
                size = if (bigNumber != null) 96.dp else 100.dp,
                floating = true,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-8).dp, y = 20.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = ink,
                    modifier = Modifier.width(if (bigNumber != null) 150.dp else 120.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    if (bigNumber != null) {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = bigNumber,
                                fontSize = 44.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-1.5).sp,
                                color = ink
                            )
                            Text(
                                text = bigLabel.orEmpty(),
                                style = MaterialTheme.typography.labelLarge,
                                color = ink,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                    } else {
                        Surface(shape = CircleShape, color = Color.White) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (chipIcon != null) {
                                    Icon(
                                        imageVector = chipIcon,
                                        contentDescription = null,
                                        tint = ink,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = chipText.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ink
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ink),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NorthEast,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

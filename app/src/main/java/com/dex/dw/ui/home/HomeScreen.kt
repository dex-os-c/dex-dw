package com.dex.dw.ui.home

import androidx.compose.foundation.Image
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
import androidx.compose.runtime.getValue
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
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

        // Guard Status Row
        item {
            DexGroupedSurface(modifier = Modifier.dexEnter(1)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (state.activeFocusSession != null) onNavigateToFocus() else onNavigateToApps()
                        }
                        .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = if (state.permissions.accessibilityEnabled || state.activeFocusSession != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(DexTheme.spacing.sm))
                        Column {
                            Text(
                                text = state.activeFocusSession?.let {
                                    "Focus active: ${it.profileName}"
                                } ?: "App Guard",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = buildString {
                                    append("${state.activeBlockedRulesCount} rules · ${state.activeSchedulesCount} schedules")
                                    if (state.strictModeEnabled) append(" · Strict")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    DexStatusChip(
                        text = if (state.permissions.accessibilityEnabled) "Active" else "Off",
                        tone = if (state.permissions.accessibilityEnabled) StatusTone.SUCCESS else StatusTone.NEUTRAL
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

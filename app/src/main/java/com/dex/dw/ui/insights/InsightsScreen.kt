package com.dex.dw.ui.insights

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dex.dw.core.designsystem.DexEmptyState
import com.dex.dw.core.designsystem.DexEnterItem
import com.dex.dw.core.designsystem.DexGroupedSurface
import com.dex.dw.core.designsystem.DexHairlineDivider
import com.dex.dw.core.designsystem.DexMetricColumn
import com.dex.dw.core.designsystem.DexProgressBar
import com.dex.dw.core.designsystem.DexSectionHeader
import com.dex.dw.core.designsystem.DexStatusChip
import com.dex.dw.core.designsystem.DexPose
import com.dex.dw.core.designsystem.DexScreenHero
import com.dex.dw.core.designsystem.DexTheme
import com.dex.dw.core.designsystem.StatusTone
import com.dex.dw.core.util.Formatters
import com.dex.dw.data.local.entity.DailyDeviceStatsEntity
import com.dex.dw.domain.model.MetricValue

@Composable
fun InsightsScreen(viewModel: InsightsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedBarIndex by remember(state.selectedRange) { mutableIntStateOf(-1) }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) viewModel.exportCsvToUri(context, uri)
    }

    val jsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportJsonToUri(context, uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.md)
    ) {
        item {
            DexScreenHero(
                eyebrow = "Insights",
                title = "Your Time Detoxed",
                pose = DexPose.HAPPY
            )
        }
        item {
            DexEnterItem(index = 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)
                ) {
                    InsightsRange.entries.forEach { range ->
                        FilterChip(
                            selected = state.selectedRange == range,
                            onClick = { viewModel.selectRange(range) },
                            label = { Text(range.label) }
                        )
                    }
                }
            }
        }

        state.exportMessage?.let { msg ->
            item {
                DexGroupedSurface {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(msg, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = viewModel::clearMessage) { Text("Dismiss") }
                    }
                }
            }
        }

        val snap = state.snapshot
        if (snap == null || (snap.dailyTrend.isEmpty() && snap.categoryBreakdown.isEmpty())) {
            item {
                DexEmptyState(
                    icon = Icons.Outlined.BarChart,
                    title = "No historical data yet",
                    description = if (state.hasUsagePermission) {
                        "Usage trends and category breakdowns appear as Dex DW syncs daily device records."
                    } else {
                        "Grant Usage Access in Settings to collect real screen-time history."
                    }
                )
            }
        } else {
            item {
                DexGroupedSurface {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(DexTheme.spacing.md),
                        horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.md)
                    ) {
                        val wowText = when (val w = snap.weekOverWeekChangePercent) {
                            is MetricValue.Available -> if (w.value > 0) "+${w.value}%" else "${w.value}%"
                            is MetricValue.Unavailable -> "—"
                            MetricValue.PermissionRequired -> "—"
                        }
                        DexMetricColumn(
                            label = "Change",
                            value = wowText,
                            supportingText = "vs prior",
                            tone = when (val w = snap.weekOverWeekChangePercent) {
                                is MetricValue.Available -> if (w.value > 10) StatusTone.WARNING else StatusTone.SUCCESS
                                else -> StatusTone.NEUTRAL
                            },
                            modifier = Modifier.weight(1f)
                        )
                        DexMetricColumn(
                            label = "Focus",
                            value = Formatters.formatMinutes(snap.focusMinutesInRange.toInt()),
                            supportingText = state.selectedRange.label,
                            modifier = Modifier.weight(1f)
                        )
                        val resistText = when (val r = snap.resistRatePercent) {
                            is MetricValue.Available -> "${r.value}%"
                            is MetricValue.Unavailable -> "—"
                            MetricValue.PermissionRequired -> "—"
                        }
                        DexMetricColumn(
                            label = "Resisted",
                            value = resistText,
                            supportingText = "Mindful",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    DexHairlineDivider()

                    Column(modifier = Modifier.padding(DexTheme.spacing.md)) {
                        val selectedDay = snap.dailyTrend.getOrNull(selectedBarIndex)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Daily screen time",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (selectedDay != null) {
                                    "${Formatters.formatShortDateKey(selectedDay.dateKey)}: ${Formatters.formatDuration(selectedDay.totalForegroundMillis)}"
                                } else {
                                    "Tap bar for detail"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selectedDay != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(DexTheme.spacing.sm))
                        val maxMs = maxOf(
                            snap.dailyTrend.maxOf { it.totalForegroundMillis },
                            snap.dailyTrend.maxOf { it.dailyGoalMinutes * 60_000L },
                            60_000L
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(38.dp)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = Formatters.formatDuration(maxMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = Formatters.formatDuration(maxMs / 2L),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "0m",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            DailyUsageBarChart(
                                days = snap.dailyTrend,
                                maxValMillis = maxMs,
                                selectedIndex = selectedBarIndex,
                                onSelectIndex = { selectedBarIndex = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                        Spacer(modifier = Modifier.height(DexTheme.spacing.xs))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 44.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = snap.dailyTrend.firstOrNull()?.let { Formatters.formatShortDateKey(it.dateKey) } ?: "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Dashed line = goal",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = snap.dailyTrend.lastOrNull()?.let { Formatters.formatShortDateKey(it.dateKey) } ?: "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (state.topApps.isNotEmpty()) {
                item { DexSectionHeader(title = "Top apps") }
                item {
                    DexGroupedSurface {
                        Column(
                            modifier = Modifier.padding(DexTheme.spacing.md),
                            verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)
                        ) {
                            state.topApps.forEach { app ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            "${app.appName} (${app.launchCount})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            "${Formatters.formatDuration(app.totalMillis)} · ${(app.shareFraction * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    DexProgressBar(progress = app.shareFraction)
                                }
                            }
                        }
                    }
                }
            }

            if (snap.categoryBreakdown.isNotEmpty()) {
                item { DexSectionHeader(title = "Categories") }
                item {
                    DexGroupedSurface {
                        Column(
                            modifier = Modifier.padding(DexTheme.spacing.md),
                            verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)
                        ) {
                            snap.categoryBreakdown.forEach { item ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(item.category.displayName, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "${Formatters.formatDuration(item.totalMillis)} · ${(item.shareFraction * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    DexProgressBar(progress = item.shareFraction)
                                }
                            }
                        }
                    }
                }
            }

            if (snap.recommendations.isNotEmpty()) {
                item { DexSectionHeader(title = "Observations") }
                item {
                    DexGroupedSurface {
                        snap.recommendations.forEachIndexed { index, rec ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(DexTheme.spacing.md)
                            ) {
                                Text(rec.title, style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    rec.rationale,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (index < snap.recommendations.lastIndex) DexHairlineDivider()
                        }
                    }
                }
            }
        }

        if (state.recentInterventions.isNotEmpty()) {
            item { DexSectionHeader(title = "Recent mindful pauses") }
            item {
                DexGroupedSurface {
                    state.recentInterventions.forEachIndexed { index, log ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.appName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${log.intention} · ${Formatters.formatTimestamp(log.timestampMillis)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            DexStatusChip(
                                text = when (log.outcome) {
                                    "RETURNED_HOME" -> "Resisted"
                                    "PROCEEDED" -> "Opened"
                                    else -> log.outcome
                                },
                                tone = if (log.outcome == "RETURNED_HOME") StatusTone.SUCCESS else StatusTone.NEUTRAL
                            )
                        }
                        if (index < state.recentInterventions.lastIndex) DexHairlineDivider()
                    }
                }
            }
        }

        item { DexSectionHeader(title = "Export") }
        item {
            DexEnterItem(index = 1) {
                DexGroupedSurface {
                    Column(modifier = Modifier.padding(DexTheme.spacing.md)) {
                        Text(
                            "Save your local screen-time, focus, and challenge records as CSV or JSON.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(DexTheme.spacing.sm))
                        Row(horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)) {
                            OutlinedButton(onClick = { csvLauncher.launch("dex-dw-report.csv") }) {
                                Text("Export CSV")
                            }
                            OutlinedButton(onClick = { jsonLauncher.launch("dex-dw-report.json") }) {
                                Text("Export JSON")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyUsageBarChart(
    days: List<DailyDeviceStatsEntity>,
    maxValMillis: Long,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val barColor = DexTheme.semantic.chartPrimary
    val overGoalColor = DexTheme.semantic.warning
    val goalLineColor = MaterialTheme.colorScheme.outline
    val selectedColor = MaterialTheme.colorScheme.onBackground

    val chartSummary = remember(days) {
        if (days.isEmpty()) "No usage data"
        else "Screen time chart with ${days.size} days, peak ${Formatters.formatDuration(days.maxOf { it.totalForegroundMillis })}"
    }

    val grow = remember { Animatable(0f) }
    LaunchedEffect(days) {
        grow.snapTo(0f)
        grow.animateTo(1f, tween(durationMillis = 750, easing = FastOutSlowInEasing))
    }

    Canvas(
        modifier = modifier
            .semantics { contentDescription = chartSummary }
            .pointerInput(days) {
                detectTapGestures { offset ->
                    if (days.isNotEmpty() && size.width > 0) {
                        val idx = ((offset.x / size.width.toFloat()) * days.size)
                            .toInt()
                            .coerceIn(0, days.lastIndex)
                        onSelectIndex(idx)
                    }
                }
            }
    ) {
        if (days.isEmpty()) return@Canvas
        val maxVal = maxValMillis.toFloat().coerceAtLeast(60_000f)

        val avgGoalMs = days.map { it.dailyGoalMinutes * 60_000L }.average().toFloat()
        val goalY = size.height * (1f - (avgGoalMs / maxVal).coerceIn(0f, 1f))

        val dashPx = 5.dp.toPx()
        val strokePx = 1.dp.toPx()
        var x = 0f
        while (x < size.width) {
            drawLine(
                color = goalLineColor,
                start = Offset(x, goalY),
                end = Offset((x + dashPx).coerceAtMost(size.width), goalY),
                strokeWidth = strokePx
            )
            x += dashPx * 2f
        }

        val count = days.size
        val slotWidth = size.width / count
        val barWidth = (slotWidth * 0.58f).coerceIn(3.dp.toPx(), 22.dp.toPx())
        val cornerPx = 5.dp.toPx()

        days.forEachIndexed { index, day ->
            val ratio = (day.totalForegroundMillis.toFloat() / maxVal).coerceIn(0f, 1f)
            val barHeight = ratio * size.height * grow.value
            val left = index * slotWidth + (slotWidth - barWidth) / 2f
            val top = size.height - barHeight
            val isOver = day.totalForegroundMillis > day.dailyGoalMinutes * 60_000L
            val color = when {
                index == selectedIndex -> selectedColor
                isOver -> overGoalColor
                else -> barColor
            }

            if (barHeight > 0f) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                )
            }
        }
    }
}

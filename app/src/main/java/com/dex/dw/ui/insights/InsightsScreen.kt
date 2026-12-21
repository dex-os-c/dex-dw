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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.dex.dw.core.designsystem.Bento
import com.dex.dw.core.designsystem.BentoCenteredHeader
import com.dex.dw.core.designsystem.BentoLetterBadge
import com.dex.dw.core.designsystem.BentoPill
import com.dex.dw.core.designsystem.BentoRoundButton
import com.dex.dw.core.designsystem.BentoTile
import com.dex.dw.core.designsystem.MoodFace
import com.dex.dw.core.designsystem.bentoContentPadding
import com.dex.dw.core.designsystem.bt
import com.dex.dw.core.designsystem.moodColor
import com.dex.dw.core.designsystem.moodKindForUsage

private val WeekdayNames = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

private fun fmtMin(m: Long): String {
    val h = m / 60
    val r = m % 60
    return when {
        h > 0 && r > 0 -> "${h}h ${r}m"
        h > 0 -> "${h}h"
        else -> "${r}m"
    }
}

@Composable
fun InsightsScreen(viewModel: InsightsViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val cal by viewModel.calendar.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedDay by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { viewModel.loadCalendar() }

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

    val days = cal.minutesByDay
    val avgMinutes = if (days.isEmpty()) 0L else days.values.sum() / days.size
    val underGoal = days.count { (d, m) -> m <= (cal.goalByDay[d] ?: 180) }
    val disciplinePct = if (days.isEmpty()) 0 else underGoal * 100 / days.size
    val selected = if (selectedDay in days) selectedDay else 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = bentoContentPadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            BentoCenteredHeader(
                title = "Usage Calendar",
                subtitle = cal.monthLabel,
                leading = {
                    BentoRoundButton(
                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBack
                    )
                },
                trailing = {
                    BentoRoundButton(
                        icon = Icons.Outlined.CalendarMonth,
                        contentDescription = "Month summary",
                        onClick = { selectedDay = 0 }
                    )
                }
            )
        }

        // Calendar grid
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeekdayNames.forEach { name ->
                        Text(
                            text = name,
                            style = bt(10f, FontWeight.SemiBold, color = Bento.Muted),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                val cells = List(cal.firstWeekday) { 0 } + (1..cal.daysInMonth).toList()
                cells.chunked(7).forEach { week ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        week.forEach { d ->
                            val minutes = days[d]
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    d == 0 -> Unit
                                    minutes != null -> {
                                        val kind = moodKindForUsage(minutes, cal.goalByDay[d] ?: 180)
                                        val isSel = d == selected
                                        MoodFace(
                                            kind = kind,
                                            background = moodColor(kind),
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .then(
                                                    if (isSel) Modifier.border(3.dp, Bento.Ink, RoundedCornerShape(12.dp))
                                                    else Modifier
                                                )
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { selectedDay = if (isSel) 0 else d }
                                        )
                                    }
                                    else -> Box(
                                        Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Bento.Gray)
                                    )
                                }
                            }
                        }
                        repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        // Summary tile
        item {
            val goalForSel = cal.goalByDay[selected] ?: 180
            val selMinutes = days[selected]
            val tileColor: Color
            val label: String
            val headline: String
            val body: String
            if (selMinutes != null) {
                val kind = moodKindForUsage(selMinutes, goalForSel)
                tileColor = moodColor(kind)
                val date = java.time.LocalDate.of(cal.year, cal.month, selected)
                label = "${WeekdayNames[date.dayOfWeek.value % 7]}, ${cal.monthLabel.substringBefore(",").take(3)} $selected"
                headline = fmtMin(selMinutes)
                val diff = selMinutes - goalForSel
                body = if (diff > 0) "${fmtMin(diff)} over your goal. Tomorrow is a fresh start."
                else "${fmtMin(-diff)} under your goal. Nice work."
            } else {
                tileColor = Bento.Mint
                label = "Monthly Usage Summary"
                if (days.isEmpty()) {
                    headline = "No data"
                    body = "Usage shows up here once Dex has synced a day."
                } else {
                    val ratio = days.entries.sumOf { it.value.toDouble() } /
                        days.size / (cal.goalByDay.values.average().takeIf { !it.isNaN() } ?: 180.0)
                    headline = if (ratio < 0.85) "Happy" else if (ratio < 1.0) "Calm" else "Hooked"
                    body = "Under goal on $underGoal of ${days.size} days. Keep up the good vibes!"
                }
            }
            BentoTile(color = tileColor, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, style = bt(12f, FontWeight.SemiBold))
                        Text(
                            headline,
                            style = bt(34f, FontWeight.ExtraBold, -1f),
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                        Text(body, style = bt(12f, FontWeight.Medium), modifier = Modifier.widthIn(max = 190.dp))
                    }
                    Canvas(modifier = Modifier.size(width = 86.dp, height = 67.dp)) {
                        val sx = size.width / 90f
                        val stroke = Stroke(width = 6f * sx, cap = StrokeCap.Round)
                        val eyes = Path().apply {
                            moveTo(6f * sx, 16f * sx); quadraticTo(16f * sx, 26f * sx, 28f * sx, 16f * sx)
                            moveTo(54f * sx, 16f * sx); quadraticTo(64f * sx, 26f * sx, 76f * sx, 16f * sx)
                        }
                        val smile = Path().apply {
                            moveTo(8f * sx, 40f * sx); quadraticTo(45f * sx, 74f * sx, 82f * sx, 40f * sx)
                        }
                        drawPath(eyes, Color(0xFF111111), style = stroke)
                        drawPath(smile, Color(0xFF111111), style = stroke)
                    }
                }
            }
        }

        // 3 stats
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CalStat("Average", if (days.isEmpty()) "—" else fmtMin(avgMinutes), "per day", Modifier.weight(1f).fillMaxHeight())
                CalStat("Focus", "${cal.completedFocusSessions}", "sessions", Modifier.weight(1f).fillMaxHeight())
                CalStat("Discipline", if (days.isEmpty()) "—" else "$disciplinePct%", "under goal", Modifier.weight(1f).fillMaxHeight())
            }
        }

        // Top apps
        if (state.topApps.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color.White)
                        .padding(16.dp)
                ) {
                    Text(
                        "Top apps, ${state.selectedRange.label.lowercase()}",
                        style = bt(13f, FontWeight.Bold),
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    state.topApps.take(6).forEachIndexed { i, app ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.5.dp).background(Bento.Gray))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            BentoLetterBadge(
                                letter = app.appName.take(1).uppercase(),
                                color = Bento.TileCycle[i % Bento.TileCycle.size]
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.appName, style = bt(14f, FontWeight.Bold), maxLines = 1)
                                Text(
                                    "${(app.shareFraction * 100).toInt()}% of usage, ${app.launchCount} opens",
                                    style = bt(12f, FontWeight.Medium, color = Bento.Muted)
                                )
                            }
                            Text(fmtMin(app.totalMillis / 60_000L), style = bt(14f, FontWeight.Bold))
                        }
                    }
                }
            }
        }

        // Export
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                BentoPill(
                    text = "Export CSV",
                    outlined = true,
                    onClick = { csvLauncher.launch("dex-dw-usage.csv") },
                    modifier = Modifier.weight(1f)
                )
                BentoPill(
                    text = "Export JSON",
                    outlined = true,
                    onClick = { jsonLauncher.launch("dex-dw-report.json") },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        state.exportMessage?.let { msg ->
            item {
                Text(
                    text = msg,
                    style = bt(12f, FontWeight.SemiBold, color = Bento.Muted),
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .clickable { viewModel.clearMessage() }
                )
            }
        }
    }
}

@Composable
private fun CalStat(label: String, value: String, sub: String, modifier: Modifier = Modifier) {
    BentoTile(color = Bento.Gray, radius = 22.dp, padding = 14.dp, modifier = modifier) {
        Text(label, style = bt(11f, FontWeight.SemiBold, color = Bento.Muted))
        Text(
            value,
            style = bt(20f, FontWeight.ExtraBold, -0.4f),
            modifier = Modifier.padding(top = 20.dp)
        )
        Text(sub, style = bt(10f, FontWeight.Medium, color = Bento.Muted))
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

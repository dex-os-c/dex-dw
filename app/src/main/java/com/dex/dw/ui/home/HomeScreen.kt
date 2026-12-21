package com.dex.dw.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dex.dw.core.designsystem.Bento
import com.dex.dw.core.designsystem.BentoLetterBadge
import com.dex.dw.core.designsystem.BentoPill
import com.dex.dw.core.designsystem.BentoProgress
import com.dex.dw.core.designsystem.BentoRoundButton
import com.dex.dw.core.designsystem.BentoTile
import com.dex.dw.core.designsystem.DexFaceCircle
import com.dex.dw.core.designsystem.DexMascot
import com.dex.dw.core.designsystem.DexPermissionBanner
import com.dex.dw.core.designsystem.DexPose
import com.dex.dw.core.designsystem.LocalBentoToast
import com.dex.dw.core.designsystem.MoodFace
import com.dex.dw.core.designsystem.MoodKind
import com.dex.dw.core.designsystem.StatusTone
import com.dex.dw.core.designsystem.bentoClickable
import com.dex.dw.core.designsystem.bentoContentPadding
import com.dex.dw.core.designsystem.bentoDuration
import com.dex.dw.core.designsystem.bt
import com.dex.dw.domain.model.AppCategory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class MoodOption(
    val label: String,
    val kind: MoodKind,
    val color: Color,
    val reply: String
)

private val Moods = listOf(
    MoodOption("Happy", MoodKind.HAPPY, Bento.Mint, "Love that. Keep it under your goal and we are golden."),
    MoodOption("Hooked", MoodKind.ANGRY, Bento.Orange, "Noted. Want me to lock a few apps for tonight?"),
    MoodOption("Sleepy", MoodKind.SLEEPY, Bento.Sky, "Then go to bed, boss. I will guard the phone."),
    MoodOption("Bored", MoodKind.BORED, Bento.Pink, "Try a focus session. Boredom is a great fuel.")
)

private val QuickQuestions = listOf(
    "Did you open Instagram out of habit today?",
    "Did you check your phone within 5 minutes of waking up?",
    "Did you keep your phone away during a meal?",
    "Ready to lock social apps after 10 pm?"
)

private fun fmtMinutes(m: Long): String {
    val h = m / 60
    val r = m % 60
    return when {
        h > 0 && r > 0 -> "${h}h ${r}m"
        h > 0 -> "${h}h"
        else -> "${r}m"
    }
}

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToApps: () -> Unit,
    onNavigateToFocus: () -> Unit,
    onNavigateToInsights: () -> Unit,
    onNavigateToChallenges: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val toast = LocalBentoToast.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var mood by rememberSaveable { mutableIntStateOf(-1) }
    var qi by rememberSaveable { mutableIntStateOf(0) }
    val dateLabel = remember { SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date()) }

    val today = state.todayUsage
    val spentMin = today.totalForegroundMillis / 60_000L
    val goalMs = today.dailyGoalMinutes.toLong() * 60_000L
    val level = state.gamification?.levelProgress

    // "Doomscroll" level: share of the daily goal spent in feed-style categories.
    val doomCategories = setOf(AppCategory.SOCIAL, AppCategory.ENTERTAINMENT, AppCategory.PHOTO_VIDEO, AppCategory.GAMES)
    val doomMs = today.allTodayApps
        .filter { AppCategory.fromString(it.categoryName) in doomCategories }
        .sumOf { it.foregroundMillis }
    val doomRatio = if (goalMs > 0L) doomMs.toFloat() / goalMs.toFloat() else 0f
    val doomLabel = when {
        !today.hasUsagePermission -> "—"
        doomRatio < 0.3f -> "Low"
        doomRatio < 0.6f -> "Medium"
        else -> "High"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = bentoContentPadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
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

        // ---- Greeting card -------------------------------------------------
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color.White)
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(onClick = onNavigateToSettings),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DexFaceCircle(size = 40.dp, background = Bento.Lavender)
                        Column {
                            Text("Welcome back", style = bt(11f, FontWeight.SemiBold, color = Bento.Muted, lh = 1.1f))
                            Text("Boss", style = bt(15f, FontWeight.Bold))
                        }
                    }
                    BentoRoundButton(
                        icon = Icons.Outlined.Flag,
                        contentDescription = "Challenges",
                        onClick = onNavigateToChallenges
                    )
                }
                Text(
                    text = dateLabel,
                    style = bt(12f, FontWeight.SemiBold, color = Bento.Muted),
                    modifier = Modifier.padding(top = 20.dp, bottom = 6.dp)
                )
                Text(
                    text = "Hello Boss! How is your phone mood today?",
                    style = bt(30f, FontWeight.ExtraBold, -0.8f, lh = 1.12f)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Moods.forEachIndexed { i, m ->
                        val selected = mood == i
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) Color.White else Bento.Gray)
                                .border(2.dp, if (selected) Bento.Ink else Color.Transparent, CircleShape)
                                .clickable {
                                    mood = i
                                    toast(m.reply)
                                }
                                .padding(start = 5.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            MoodFace(kind = m.kind, background = m.color, modifier = Modifier.size(28.dp))
                            Text(m.label, style = bt(13f, FontWeight.SemiBold))
                        }
                    }
                }
            }
        }

        // ---- Screen time + Doomscroll -------------------------------------
        item {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BentoTile(
                    color = Bento.Peach,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = onNavigateToInsights
                ) {
                    TileLabel(icon = Icons.Outlined.PhoneAndroid, text = "Screen time")
                    // Bars: today's most-used apps, tallest highlighted.
                    val bars = today.allTodayApps
                        .map { it.foregroundMillis }
                        .sortedDescending()
                        .take(12)
                    MiniBars(
                        fractions = bars.map { if (bars.first() > 0) it.toFloat() / bars.first().toFloat() else 0f },
                        color = Bento.Peach2,
                        highlightFirst = true,
                        modifier = Modifier.padding(top = 14.dp, bottom = 12.dp)
                    )
                    if (today.hasUsagePermission) {
                        Text(text = bentoDuration(spentMin, 44f))
                    } else {
                        Text("—", style = bt(44f, FontWeight.ExtraBold, -1.5f, lh = 1f))
                    }
                }
                BentoTile(
                    color = Bento.Lavender,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = onNavigateToApps
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        MoodFace(kind = MoodKind.SHOCK, background = Color.White, modifier = Modifier.size(18.dp))
                        Text("Doomscroll", style = bt(13f, FontWeight.Bold))
                    }
                    MiniBars(
                        fractions = listOf(22f, 30f, 28f, 44f, 52f, 60f, 74f, 100f).map { it / 100f },
                        color = Bento.Lavender2,
                        highlightLast = true,
                        spacing = 5.dp,
                        modifier = Modifier.padding(top = 14.dp, bottom = 12.dp)
                    )
                    Text(doomLabel, style = bt(36f, FontWeight.ExtraBold, -1.5f, lh = 1f))
                }
            }
        }

        // ---- Dex quick check ----------------------------------------------
        item {
            BentoTile(color = Bento.Mint, modifier = Modifier.fillMaxWidth()) {
                if (qi >= QuickQuestions.size) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DexMascot(pose = DexPose.HAPPY, size = 62.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dex quick check", style = bt(13f, FontWeight.Bold))
                            Text(
                                "All done, boss.",
                                style = bt(20f, FontWeight.ExtraBold),
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        BentoPill(text = "Again", onClick = { qi = 0 }, outlined = true, small = true)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TileLabel(icon = Icons.Outlined.Info, text = "Dex quick check")
                        Text(
                            "Question ${qi + 1}/${QuickQuestions.size}",
                            style = bt(12f, FontWeight.SemiBold)
                        )
                    }
                    Text(
                        text = QuickQuestions[qi],
                        style = bt(20f, FontWeight.Bold, -0.3f, lh = 1.2f),
                        modifier = Modifier.padding(top = 18.dp, bottom = 16.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BentoPill(text = "Yes", onClick = { qi += 1 }, modifier = Modifier.weight(1f))
                        BentoPill(text = "No", onClick = { qi += 1 }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // ---- Level + App Guard --------------------------------------------
        item {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BentoTile(
                    color = Bento.Yellow,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = onNavigateToChallenges
                ) {
                    TileLabel(icon = Icons.Outlined.Star, text = "Level ${level?.level ?: 1}")
                    Text(
                        text = buildAnnotatedString {
                            val big = SpanStyle(
                                fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.9).sp
                            )
                            val small = SpanStyle(
                                fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp
                            )
                            withStyle(big) { append(String.format(Locale.US, "%,d", level?.totalXp ?: 0)) }
                            withStyle(small) { append(" XP") }
                        },
                        style = bt(30f, FontWeight.ExtraBold, color = Bento.Ink),
                        modifier = Modifier.padding(top = 22.dp)
                    )
                    BentoProgress(
                        fraction = level?.progressFraction ?: 0f,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
                BentoTile(
                    color = Bento.Sky,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = onNavigateToApps
                ) {
                    TileLabel(icon = Icons.Outlined.Shield, text = "App Guard")
                    Text(
                        text = buildAnnotatedString {
                            val big = SpanStyle(
                                fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.9).sp
                            )
                            val small = SpanStyle(
                                fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp
                            )
                            withStyle(big) { append("${state.activeBlockedRulesCount}") }
                            withStyle(small) { append(if (state.activeBlockedRulesCount == 1) " rule" else " rules") }
                        },
                        style = bt(30f, FontWeight.ExtraBold, color = Bento.Ink),
                        modifier = Modifier.padding(top = 22.dp)
                    )
                    Text(
                        text = when {
                            !state.permissions.accessibilityEnabled -> "Guard is off, tap to fix"
                            state.activeSchedulesCount == 1 -> "1 schedule, active"
                            else -> "${state.activeSchedulesCount} schedules, active"
                        },
                        style = bt(12f, FontWeight.SemiBold),
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }

        // ---- Most used today ----------------------------------------------
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White)
                    .padding(16.dp)
            ) {
                Text(
                    "Most used today",
                    style = bt(13f, FontWeight.Bold),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                if (state.topApps.isEmpty()) {
                    Text(
                        text = if (today.hasUsagePermission) "Nothing used yet today." else "Grant usage access to see your apps.",
                        style = bt(13f, FontWeight.SemiBold, color = Bento.Muted),
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                } else {
                    state.topApps.take(4).forEachIndexed { i, app ->
                        if (i > 0) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(1.5.dp)
                                    .background(Bento.Gray)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onNavigateToApps)
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (app.icon != null) {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = app.appName,
                                    modifier = Modifier.size(42.dp)
                                )
                            } else {
                                BentoLetterBadge(
                                    letter = app.appName.take(1).uppercase(),
                                    color = Bento.TileCycle[i % Bento.TileCycle.size]
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.appName, style = bt(14f, FontWeight.Bold), maxLines = 1)
                                Text(
                                    "${app.category.displayName}, ${app.launchCount} opens",
                                    style = bt(12f, FontWeight.Medium, color = Bento.Muted),
                                    maxLines = 1
                                )
                            }
                            Text(
                                fmtMinutes(app.foregroundMillis / 60_000L),
                                style = bt(14f, FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TileLabel(icon: ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = Bento.Ink, modifier = Modifier.size(17.dp))
        Text(text, style = bt(13f, FontWeight.Bold))
    }
}

/** Equal-width bars growing from the bottom, 58dp tall, like `.hrs` / `.asc` in the reference. */
@Composable
private fun MiniBars(
    fractions: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    highlightFirst: Boolean = false,
    highlightLast: Boolean = false,
    spacing: Dp = 2.dp
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.Bottom
    ) {
        if (fractions.isEmpty()) return@Row
        fractions.forEachIndexed { i, f ->
            val highlighted = (highlightFirst && i == 0) || (highlightLast && i == fractions.lastIndex)
            val barColor = when {
                highlightFirst && highlighted -> Bento.Ink
                highlighted -> color
                else -> color.copy(alpha = 0.55f)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(f.coerceIn(0.06f, 1f))
                    .clip(RoundedCornerShape(3.dp))
                    .background(barColor)
            )
        }
    }
}

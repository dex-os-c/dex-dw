package com.dex.dw.ui.focus

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dex.dw.core.designsystem.DexEmptyState
import com.dex.dw.core.designsystem.DexEnterItem
import com.dex.dw.core.designsystem.DexGroupedSurface
import com.dex.dw.core.designsystem.DexHairlineDivider
import com.dex.dw.core.designsystem.DexMetricColumn
import com.dex.dw.core.designsystem.DexRing
import com.dex.dw.core.designsystem.DexSectionHeader
import com.dex.dw.core.designsystem.DexStatusChip
import com.dex.dw.core.designsystem.DexPose
import com.dex.dw.core.designsystem.DexScreenHero
import com.dex.dw.core.designsystem.DexTheme
import com.dex.dw.core.designsystem.StatusTone
import com.dex.dw.core.util.Formatters
import com.dex.dw.data.local.entity.FocusProfileEntity
import com.dex.dw.domain.model.AppCategory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import com.dex.dw.core.designsystem.Bento
import com.dex.dw.core.designsystem.BentoChip
import com.dex.dw.core.designsystem.BentoPageHeader
import com.dex.dw.core.designsystem.BentoPill
import com.dex.dw.core.designsystem.BentoTag
import com.dex.dw.core.designsystem.BentoTile
import com.dex.dw.core.designsystem.DexMascot
import com.dex.dw.core.designsystem.LocalBentoToast
import com.dex.dw.core.designsystem.bentoContentPadding
import com.dex.dw.core.designsystem.bentoDuration
import com.dex.dw.core.designsystem.bt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusScreen(viewModel: FocusViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val toast = LocalBentoToast.current
    var showCreateProfileSheet by remember { mutableStateOf(false) }
    var pendingStartProfile by remember { mutableStateOf<FocusProfileEntity?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        pendingStartProfile?.let { profile ->
            viewModel.startFocus(context, profile)
            pendingStartProfile = null
        }
    }

    fun startWithContextualPermission(profile: FocusProfileEntity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingStartProfile = profile
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        viewModel.startFocus(context, profile)
    }

    val active = state.activeSession
    val selected = state.profiles.firstOrNull { it.id == selectedId } ?: state.profiles.firstOrNull()
    val isBreak = active?.status == "BREAK"
    val isPaused = active?.status == "PAUSED"

    val totalPhaseMillis = when {
        active == null -> ((selected?.focusMinutes ?: 25).toLong() * 60_000L).coerceAtLeast(1L)
        isBreak -> {
            val profile = state.profiles.firstOrNull { it.id == active.profileId }
            ((profile?.breakMinutes ?: 5).toLong() * 60_000L).coerceAtLeast(1L)
        }
        else -> active.plannedFocusMillis.coerceAtLeast(1L)
    }
    val shownMillis = if (active == null) totalPhaseMillis else state.remainingMillis
    val progress = if (active == null) 0f
    else 1f - (state.remainingMillis.toFloat() / totalPhaseMillis.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(900, easing = LinearEasing),
        label = "focusRing"
    )
    val subtitle = when {
        active == null -> "Ready when you are"
        isBreak -> "Break time"
        isPaused -> "Paused"
        else -> "Stay with it"
    }
    val dexPose = when {
        active == null -> DexPose.THINK_SIT
        isPaused -> DexPose.SLEEPY
        else -> DexPose.IDLE
    }
    val dexLine = when {
        active == null -> "Pick a profile and hit start."
        isBreak -> "Stretch. I am still watching."
        isPaused -> "Paused. Your seat is warm."
        else -> "Eyes up. I am guarding your apps."
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = bentoContentPadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { BentoPageHeader("Focus", "Dex guards your apps while you work") }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.profiles.forEach { profile ->
                    BentoChip(
                        text = "${profile.name} ${profile.focusMinutes}m",
                        selected = profile.id == selected?.id,
                        onClick = {
                            if (active != null) toast("End the current session to switch profile")
                            else selectedId = profile.id
                        }
                    )
                }
                BentoChip(
                    text = "+ New",
                    selected = false,
                    onClick = { showCreateProfileSheet = true }
                )
            }
        }

        item {
            BentoTile(color = Bento.Mint, padding = 16.dp, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 18.dp)
                        .size(224.dp)
                        .align(Alignment.CenterHorizontally),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 15.dp.toPx()
                        val inset = stroke / 2f
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        drawArc(
                            color = Bento.Ink.copy(alpha = 0.12f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        if (animatedProgress > 0f) {
                            drawArc(
                                color = Bento.Ink,
                                startAngle = -90f,
                                sweepAngle = 360f * animatedProgress,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = Formatters.formatCountdown(shownMillis),
                            style = bt(54f, FontWeight.ExtraBold, -1.5f, lh = 1f)
                        )
                        Text(
                            text = subtitle,
                            style = bt(12f, FontWeight.Bold),
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        active == null -> BentoPill(
                            text = "Start",
                            enabled = selected != null,
                            onClick = { selected?.let { startWithContextualPermission(it) } },
                            modifier = Modifier.weight(1f)
                        )
                        isBreak -> BentoPill(
                            text = "Finish break",
                            onClick = { viewModel.skipBreak(context) },
                            modifier = Modifier.weight(1f)
                        )
                        else -> {
                            BentoPill(
                                text = if (isPaused) "Resume" else "Pause",
                                onClick = {
                                    if (isPaused) viewModel.resumeFocus(context)
                                    else viewModel.pauseFocus(context)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            BentoPill(
                                text = "End",
                                outlined = true,
                                onClick = { viewModel.stopFocus(context) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BentoTile(
                    color = Bento.Lavender,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 150.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 5.dp))
                            .background(Color.White)
                            .padding(horizontal = 13.dp, vertical = 10.dp)
                    ) {
                        Text(dexLine, style = bt(13f, FontWeight.SemiBold))
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    DexMascot(pose = dexPose, size = 74.dp)
                }
                BentoTile(
                    color = Bento.Peach,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Text("Today", style = bt(13f, FontWeight.Bold))
                    Text(
                        text = bentoDuration(state.todayFocusMillis / 60_000L, 36f),
                        modifier = Modifier.padding(top = 22.dp)
                    )
                    Text(
                        text = "${state.completedCount} sessions" +
                            (state.completionRatePercent?.let { ", $it% rate" } ?: ""),
                        style = bt(12f, FontWeight.SemiBold),
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }

        if (selected != null && !selected.isBuiltIn && active == null) {
            item {
                BentoPill(
                    text = "Delete \"${selected.name}\" profile",
                    outlined = true,
                    small = true,
                    onClick = {
                        viewModel.deleteCustomProfile(selected.id)
                        selectedId = null
                    }
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White)
                    .padding(16.dp)
            ) {
                Text("Recent sessions", style = bt(13f, FontWeight.Bold), modifier = Modifier.padding(bottom = 4.dp))
                if (state.recentSessions.isEmpty()) {
                    Text(
                        "No sessions yet. Completed sessions are recorded here and award verified XP.",
                        style = bt(13f, FontWeight.SemiBold, color = Bento.Muted),
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                } else {
                    val shown = state.recentSessions.take(10)
                    shown.forEachIndexed { index, session ->
                        if (index > 0) {
                            Box(Modifier.fillMaxWidth().height(1.5.dp).background(Bento.Gray))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(session.profileName, style = bt(14f, FontWeight.Bold))
                                Text(
                                    "${Formatters.formatTimestamp(session.startedAtMillis)} · ${Formatters.formatDuration(session.completedFocusMillis)}",
                                    style = bt(12f, FontWeight.Medium, color = Bento.Muted)
                                )
                            }
                            BentoTag(
                                text = when (session.status) {
                                    "COMPLETED" -> "+${session.xpAwarded} XP"
                                    "CANCELLED" -> "Cancelled"
                                    "RUNNING" -> "Running"
                                    "BREAK" -> "Break"
                                    "PAUSED" -> "Paused"
                                    else -> session.status
                                },
                                dark = session.status == "COMPLETED"
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateProfileSheet) {
        ModalBottomSheet(onDismissRequest = { showCreateProfileSheet = false }) {
            CreateFocusProfileSheet(
                onCreate = { name, focusMin, breakMin, categories, strict ->
                    viewModel.createProfile(name, focusMin, breakMin, categories, strict)
                    showCreateProfileSheet = false
                },
                onDismiss = { showCreateProfileSheet = false }
            )
        }
    }
}

@Composable
private fun FocusProfileRow(
    profile: FocusProfileEntity,
    hasActiveSession: Boolean,
    onStart: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(profile.name, style = MaterialTheme.typography.titleMedium)
                if (profile.strictMode) {
                    DexStatusChip(text = "Strict", tone = StatusTone.WARNING)
                }
            }
            Text(
                "${profile.focusMinutes}m focus · ${profile.breakMinutes}m break",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Delete profile")
                }
            }
            TextButton(
                onClick = onStart,
                enabled = !hasActiveSession
            ) {
                Text("Start")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateFocusProfileSheet(
    onCreate: (String, Int, Int, Set<AppCategory>, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var focusMinText by remember { mutableStateOf("40") }
    var breakMinText by remember { mutableStateOf("10") }
    var selectedCategories by remember {
        mutableStateOf(setOf(AppCategory.SOCIAL, AppCategory.GAMES, AppCategory.ENTERTAINMENT))
    }
    var strict by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)
    ) {
        Text("New focus profile", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Name") },
            placeholder = { Text("Exam prep") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)) {
            OutlinedTextField(
                value = focusMinText,
                onValueChange = { focusMinText = it.filter(Char::isDigit).take(3) },
                label = { Text("Focus (min)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = breakMinText,
                onValueChange = { breakMinText = it.filter(Char::isDigit).take(2) },
                label = { Text("Break (min)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
        }
        Text("Block categories", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppCategory.entries.forEach { cat ->
                FilterChip(
                    selected = cat in selectedCategories,
                    onClick = {
                        selectedCategories = if (cat in selectedCategories) {
                            selectedCategories - cat
                        } else {
                            selectedCategories + cat
                        }
                    },
                    label = { Text(cat.displayName) }
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = strict, onCheckedChange = { strict = it })
            Text("Strict mode (no emergency pass)")
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = DexTheme.spacing.sm),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) { Text("Cancel") }
            Spacer(modifier = Modifier.width(DexTheme.spacing.xs))
            Button(
                enabled = name.isNotBlank() && (focusMinText.toIntOrNull() ?: 0) >= 5,
                onClick = {
                    onCreate(
                        name.trim(),
                        (focusMinText.toIntOrNull() ?: 25).coerceIn(5, 180),
                        (breakMinText.toIntOrNull() ?: 5).coerceIn(1, 60),
                        selectedCategories,
                        strict
                    )
                }
            ) {
                Text("Create")
            }
        }
    }
}

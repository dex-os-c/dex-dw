package com.dex.dw.ui.challenges

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.dex.dw.data.local.entity.ChallengeEntity
import com.dex.dw.domain.challenges.ChallengeRuleType
import com.dex.dw.domain.model.AppCategory
import com.dex.dw.domain.model.MetricValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.dex.dw.core.designsystem.Bento
import com.dex.dw.core.designsystem.BentoCenteredHeader
import com.dex.dw.core.designsystem.BentoPill
import com.dex.dw.core.designsystem.BentoProgress
import com.dex.dw.core.designsystem.BentoRoundButton
import com.dex.dw.core.designsystem.BentoTag
import com.dex.dw.core.designsystem.BentoTile
import com.dex.dw.core.designsystem.DexMascot
import com.dex.dw.core.designsystem.bentoContentPadding
import com.dex.dw.core.designsystem.bt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChallengesScreen(viewModel: ChallengesViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var showCreateSheet by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.evaluateNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val tileColors = listOf(Bento.Peach, Bento.Mint, Bento.Sky, Bento.Pink)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = bentoContentPadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            BentoCenteredHeader(
                title = "Challenges",
                leading = {
                    BentoRoundButton(
                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBack
                    )
                },
                trailing = {
                    BentoRoundButton(
                        icon = Icons.Outlined.Refresh,
                        contentDescription = "Evaluate challenges",
                        onClick = { viewModel.evaluateNow() }
                    )
                }
            )
        }

        state.gamification?.let { gamif ->
            item {
                BentoTile(color = Bento.Yellow, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DexMascot(pose = DexPose.HAPPY, size = 62.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Level ${gamif.levelProgress.level}",
                                style = bt(26f, FontWeight.ExtraBold, -0.6f)
                            )
                            val toNext = (gamif.levelProgress.xpRequiredForNextLevel -
                                gamif.levelProgress.xpIntoCurrentLevel).coerceAtLeast(0)
                            Text(
                                "${gamif.levelProgress.totalXp} XP, $toNext to next level",
                                style = bt(12f, FontWeight.SemiBold)
                            )
                        }
                    }
                    BentoProgress(
                        fraction = gamif.levelProgress.progressFraction,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    val scoreText = when (val s = gamif.disciplineScore) {
                        is MetricValue.Available -> "Discipline score ${s.value}/100"
                        is MetricValue.Unavailable -> s.reason
                        MetricValue.PermissionRequired -> "Usage access required"
                    }
                    Text(
                        text = "$scoreText · ${gamif.achievements.count { it.unlocked }}/${gamif.achievements.size} achievements",
                        style = bt(12f, FontWeight.SemiBold, color = Bento.Ink.copy(alpha = 0.7f)),
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatTile(
                        label = "Best focus",
                        value = "${gamif.personalRecords.longestFocusMinutes}m",
                        sub = "${gamif.personalRecords.totalFocusMinutes}m total",
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    StatTile(
                        label = "Best streak",
                        value = "${maxOf(gamif.personalRecords.bestDailyStreak, gamif.personalRecords.bestFocusStreak)}d",
                        sub = "Personal best",
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    StatTile(
                        label = "Resists",
                        value = "${gamif.personalRecords.totalMindfulResists}",
                        sub = "Mindful",
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Active", style = bt(17f, FontWeight.ExtraBold, -0.2f))
                BentoPill(text = "Custom", onClick = { showCreateSheet = true }, small = true)
            }
        }

        if (state.activeChallenges.isEmpty()) {
            item {
                Text(
                    "No active challenges. Choose a template below or create a custom one.",
                    style = bt(13f, FontWeight.SemiBold, color = Bento.Muted),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                )
            }
        } else {
            itemsIndexed(state.activeChallenges) { index, challenge ->
                BentoTile(
                    color = tileColors[index % tileColors.size],
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(challenge.title, style = bt(16f, FontWeight.Bold))
                            Text(
                                challenge.description,
                                style = bt(12f, FontWeight.SemiBold, color = Bento.Ink.copy(alpha = 0.7f))
                            )
                        }
                        BentoTag(text = "${challenge.progressPercent}%")
                    }
                    BentoProgress(
                        fraction = challenge.progressPercent / 100f,
                        modifier = Modifier.padding(top = 14.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${Formatters.formatTimestamp(challenge.startTimeMillis)} – ${Formatters.formatTimestamp(challenge.endTimeMillis)}",
                            style = bt(11f, FontWeight.SemiBold, color = Bento.Ink.copy(alpha = 0.7f)),
                            modifier = Modifier.weight(1f)
                        )
                        BentoPill(
                            text = "Cancel",
                            onClick = { viewModel.cancelChallenge(challenge) },
                            outlined = true,
                            small = true
                        )
                    }
                }
            }
        }

        item { SectionTitle("Templates") }
        item {
            WhiteCard {
                state.templates.forEachIndexed { index, template ->
                    val alreadyActive = state.activeChallenges.any { it.templateKey == template.templateKey }
                    if (index > 0) HairlineRow()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(template.title, style = bt(14f, FontWeight.Bold))
                            Text(
                                template.description,
                                style = bt(12f, FontWeight.Medium, color = Bento.Muted)
                            )
                            Text(
                                "${Formatters.formatMinutes(template.durationMinutes)} · +${template.xpReward} XP",
                                style = bt(11f, FontWeight.SemiBold, color = Bento.Muted)
                            )
                        }
                        BentoPill(
                            text = if (alreadyActive) "Active" else "Start",
                            enabled = !alreadyActive,
                            onClick = { viewModel.startTemplate(template) },
                            small = true
                        )
                    }
                }
            }
        }

        if (state.completedChallenges.isNotEmpty() || state.pastChallenges.isNotEmpty()) {
            item { SectionTitle("Challenge history") }
            item {
                val history = (state.completedChallenges + state.pastChallenges)
                    .sortedByDescending { it.endTimeMillis }
                    .take(10)
                WhiteCard {
                    history.forEachIndexed { index, challenge ->
                        if (index > 0) HairlineRow()
                        ChallengeRow(challenge = challenge, onCancel = null)
                    }
                }
            }
        }

        state.gamification?.let { gamif ->
            item { SectionTitle("Achievements") }
            item {
                WhiteCard {
                    gamif.achievements.forEachIndexed { index, ach ->
                        if (index > 0) HairlineRow()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (ach.unlocked) Bento.Yellow else Bento.Gray),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EmojiEvents,
                                    contentDescription = null,
                                    tint = Bento.Ink,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ach.title, style = bt(14f, FontWeight.Bold))
                                Text(ach.description, style = bt(12f, FontWeight.Medium, color = Bento.Muted))
                            }
                            BentoTag(
                                text = if (ach.unlocked) "Earned" else "${ach.currentValue}/${ach.targetValue}",
                                dark = ach.unlocked
                            )
                        }
                    }
                }
            }

            if (gamif.recentXp.isNotEmpty()) {
                item { SectionTitle("XP history") }
                item {
                    val rows = gamif.recentXp.take(12)
                    WhiteCard {
                        rows.forEachIndexed { index, tx ->
                            if (index > 0) HairlineRow()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.description, style = bt(13f, FontWeight.SemiBold))
                                    Text(
                                        Formatters.formatTimestamp(tx.timestampMillis),
                                        style = bt(11f, FontWeight.Medium, color = Bento.Muted)
                                    )
                                }
                                BentoTag(text = "+${tx.amount} XP")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        ModalBottomSheet(onDismissRequest = { showCreateSheet = false }) {
            CreateCustomChallengeSheet(
                onCreate = { title, ruleType, durationMin, category, capMin ->
                    viewModel.startCustom(title, ruleType, durationMin, category, capMin)
                    showCreateSheet = false
                },
                onDismiss = { showCreateSheet = false }
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = bt(17f, FontWeight.ExtraBold, -0.2f),
        modifier = Modifier.padding(start = 6.dp, top = 8.dp)
    )
}

@Composable
private fun WhiteCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Color.White)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        content = content
    )
}

@Composable
private fun HairlineRow() {
    Box(Modifier.fillMaxWidth().height(1.5.dp).background(Bento.Gray))
}

@Composable
private fun StatTile(label: String, value: String, sub: String, modifier: Modifier = Modifier) {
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
private fun ChallengeRow(
    challenge: ChallengeEntity,
    onCancel: (() -> Unit)?
) {
    val tone = when (challenge.status) {
        "ACTIVE" -> StatusTone.PRIMARY
        "COMPLETED" -> StatusTone.SUCCESS
        "FAILED" -> StatusTone.DANGER
        else -> StatusTone.NEUTRAL
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(challenge.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    challenge.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            DexStatusChip(text = challenge.status.lowercase().replaceFirstChar { it.uppercase() }, tone = tone)
        }
        Spacer(modifier = Modifier.height(6.dp))
        DexProgressBar(progress = challenge.progressPercent / 100f, tone = tone)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${Formatters.formatTimestamp(challenge.startTimeMillis)} – ${Formatters.formatTimestamp(challenge.endTimeMillis)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (onCancel != null) {
                TextButton(onClick = onCancel) { Text("Cancel") }
            }
        }
        challenge.failureReason?.let { reason ->
            Text(
                text = reason,
                style = MaterialTheme.typography.bodyMedium,
                color = DexTheme.semantic.danger
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateCustomChallengeSheet(
    onCreate: (String, ChallengeRuleType, Int, AppCategory?, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var durationText by remember { mutableStateOf("60") }
    var capText by remember { mutableStateOf("120") }
    var ruleType by remember { mutableStateOf(ChallengeRuleType.PHONE_FREE) }
    var selectedCategory by remember { mutableStateOf(AppCategory.SOCIAL) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)
    ) {
        Text("Custom challenge", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title") },
            placeholder = { Text("Evening social reset") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                ChallengeRuleType.PHONE_FREE to "Phone-free",
                ChallengeRuleType.CATEGORY_DETOX to "Category detox",
                ChallengeRuleType.SCREEN_TIME_CAP to "Screen cap",
                ChallengeRuleType.WEEKLY_REDUCTION to "Weekly -15%"
            ).forEach { (type, label) ->
                FilterChip(
                    selected = ruleType == type,
                    onClick = {
                        ruleType = type
                        if (type == ChallengeRuleType.WEEKLY_REDUCTION) {
                            durationText = (7 * 24 * 60).toString()
                        }
                    },
                    label = { Text(label) }
                )
            }
        }
        if (ruleType != ChallengeRuleType.WEEKLY_REDUCTION) {
            OutlinedTextField(
                value = durationText,
                onValueChange = { durationText = it.filter(Char::isDigit).take(5) },
                label = { Text("Duration (minutes)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (ruleType == ChallengeRuleType.CATEGORY_DETOX) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.displayName) }
                    )
                }
            }
        }
        if (ruleType == ChallengeRuleType.SCREEN_TIME_CAP) {
            OutlinedTextField(
                value = capText,
                onValueChange = { capText = it.filter(Char::isDigit).take(4) },
                label = { Text("Max screen time (min)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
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
                enabled = title.isNotBlank() && (durationText.toIntOrNull() ?: 0) >= 10,
                onClick = {
                    val dur = if (ruleType == ChallengeRuleType.WEEKLY_REDUCTION) {
                        7 * 24 * 60
                    } else {
                        (durationText.toIntOrNull() ?: 60).coerceIn(10, 14 * 24 * 60)
                    }
                    onCreate(
                        title.trim(),
                        ruleType,
                        dur,
                        if (ruleType == ChallengeRuleType.CATEGORY_DETOX) selectedCategory else null,
                        (capText.toIntOrNull() ?: 120).coerceIn(10, 720)
                    )
                }
            ) {
                Text("Start")
            }
        }
    }
}

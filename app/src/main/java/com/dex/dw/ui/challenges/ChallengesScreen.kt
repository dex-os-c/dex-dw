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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.dex.dw.core.designsystem.DexGroupedSurface
import com.dex.dw.core.designsystem.DexHairlineDivider
import com.dex.dw.core.designsystem.DexProgressBar
import com.dex.dw.core.designsystem.DexSectionHeader
import com.dex.dw.core.designsystem.DexStatusChip
import com.dex.dw.core.designsystem.DexTheme
import com.dex.dw.core.designsystem.StatusTone
import com.dex.dw.core.util.Formatters
import com.dex.dw.data.local.entity.ChallengeEntity
import com.dex.dw.domain.challenges.ChallengeRuleType
import com.dex.dw.domain.model.AppCategory
import com.dex.dw.domain.model.MetricValue

@Composable
fun ChallengesScreen(viewModel: ChallengesViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var showCreateDialog by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.evaluateNow()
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
        // Progression Summary
        state.gamification?.let { gamif ->
            item {
                DexGroupedSurface {
                    Column(modifier = Modifier.padding(DexTheme.spacing.md)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Level ${gamif.levelProgress.level} · ${gamif.levelProgress.totalXp} XP",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                val scoreText = when (val s = gamif.disciplineScore) {
                                    is MetricValue.Available -> "Discipline score ${s.value}/100"
                                    is MetricValue.Unavailable -> s.reason
                                    MetricValue.PermissionRequired -> "Usage access required"
                                }
                                Text(
                                    scoreText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { viewModel.evaluateNow() },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Refresh,
                                    contentDescription = "Evaluate challenges",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(DexTheme.spacing.xs))
                        DexProgressBar(progress = gamif.levelProgress.progressFraction)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "${gamif.achievements.count { it.unlocked }}/${gamif.achievements.size} achievements unlocked",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            DexSectionHeader(
                title = "Active",
                actionLabel = "Custom",
                onActionClick = { showCreateDialog = true }
            )
        }

        if (state.activeChallenges.isEmpty()) {
            item {
                DexEmptyState(
                    icon = Icons.Outlined.Flag,
                    title = "No active challenges",
                    description = "Choose a template below or create a custom challenge."
                )
            }
        } else {
            item {
                DexGroupedSurface {
                    state.activeChallenges.forEachIndexed { index, challenge ->
                        ChallengeRow(
                            challenge = challenge,
                            onCancel = { viewModel.cancelChallenge(challenge) }
                        )
                        if (index < state.activeChallenges.lastIndex) DexHairlineDivider()
                    }
                }
            }
        }

        item { DexSectionHeader(title = "Templates") }
        item {
            DexGroupedSurface {
                state.templates.forEachIndexed { index, template ->
                    val alreadyActive = state.activeChallenges.any { it.templateKey == template.templateKey }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(template.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                template.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${Formatters.formatMinutes(template.durationMinutes)} · +${template.xpReward} XP",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            enabled = !alreadyActive,
                            onClick = { viewModel.startTemplate(template) }
                        ) {
                            Text(if (alreadyActive) "Active" else "Start")
                        }
                    }
                    if (index < state.templates.lastIndex) DexHairlineDivider()
                }
            }
        }

        if (state.completedChallenges.isNotEmpty() || state.pastChallenges.isNotEmpty()) {
            item { DexSectionHeader(title = "History") }
            item {
                val history = (state.completedChallenges + state.pastChallenges)
                    .sortedByDescending { it.endTimeMillis }
                    .take(10)
                DexGroupedSurface {
                    history.forEachIndexed { index, challenge ->
                        ChallengeRow(challenge = challenge, onCancel = null)
                        if (index < history.lastIndex) DexHairlineDivider()
                    }
                }
            }
        }

        state.gamification?.let { gamif ->
            item { DexSectionHeader(title = "Achievements") }
            item {
                DexGroupedSurface {
                    gamif.achievements.forEachIndexed { index, ach ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EmojiEvents,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (ach.unlocked) DexTheme.semantic.success else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(DexTheme.spacing.sm))
                                Column {
                                    Text(ach.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        ach.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            DexStatusChip(
                                text = if (ach.unlocked) "Earned" else "${ach.currentValue}/${ach.targetValue}",
                                tone = if (ach.unlocked) StatusTone.SUCCESS else StatusTone.NEUTRAL
                            )
                        }
                        if (index < gamif.achievements.lastIndex) DexHairlineDivider()
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateCustomChallengeDialog(
            onCreate = { title, ruleType, durationMin, category, capMin ->
                viewModel.startCustom(title, ruleType, durationMin, category, capMin)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false }
        )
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
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun CreateCustomChallengeDialog(
    onCreate: (String, ChallengeRuleType, Int, AppCategory?, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var durationText by remember { mutableStateOf("60") }
    var capText by remember { mutableStateOf("120") }
    var ruleType by remember { mutableStateOf(ChallengeRuleType.PHONE_FREE) }
    var selectedCategory by remember { mutableStateOf(AppCategory.SOCIAL) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom challenge") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)
            ) {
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
                        ChallengeRuleType.SCREEN_TIME_CAP to "Screen cap"
                    ).forEach { (type, label) ->
                        FilterChip(
                            selected = ruleType == type,
                            onClick = { ruleType = type },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = durationText,
                    onValueChange = { durationText = it.filter(Char::isDigit).take(4) },
                    label = { Text("Duration (minutes)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (ruleType == ChallengeRuleType.CATEGORY_DETOX) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppCategory.entries.take(6).forEach { cat ->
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
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank() && (durationText.toIntOrNull() ?: 0) >= 10,
                onClick = {
                    onCreate(
                        title.trim(),
                        ruleType,
                        (durationText.toIntOrNull() ?: 60).coerceIn(10, 14 * 24 * 60),
                        if (ruleType == ChallengeRuleType.CATEGORY_DETOX) selectedCategory else null,
                        (capText.toIntOrNull() ?: 120).coerceIn(10, 720)
                    )
                }
            ) {
                Text("Start")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

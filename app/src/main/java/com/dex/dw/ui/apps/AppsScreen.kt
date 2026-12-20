package com.dex.dw.ui.apps

import android.app.TimePickerDialog
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dex.dw.core.designsystem.DexEmptyState
import com.dex.dw.core.designsystem.DexEnterItem
import com.dex.dw.core.designsystem.DexGroupedSurface
import com.dex.dw.core.designsystem.DexHairlineDivider
import com.dex.dw.core.designsystem.DexPermissionBanner
import com.dex.dw.core.designsystem.DexPose
import com.dex.dw.core.designsystem.DexScreenHero
import com.dex.dw.core.designsystem.DexTheme
import com.dex.dw.core.designsystem.StatusTone
import com.dex.dw.core.util.Formatters
import com.dex.dw.data.local.entity.CategoryRuleEntity
import com.dex.dw.data.local.entity.ScheduleBlockEntity
import com.dex.dw.domain.model.AppCategory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(viewModel: AppsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedApp by remember { mutableStateOf<AppRowUi?>(null) }
    var showSchedulesDialog by remember { mutableStateOf(false) }
    var showCategoriesDialog by remember { mutableStateOf(false) }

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
        verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)
    ) {
        item {
            DexScreenHero(
                eyebrow = "Keep your bad habits in check",
                title = "Control Your Scroll, Not Algorithms",
                pose = DexPose.WALK2
            )
        }
        if (!state.accessibilityEnabled) {
            item {
                val sideloaded = viewModel.isSideloadedInstall()
                DexPermissionBanner(
                    icon = Icons.Outlined.Security,
                    title = "App Guard is off",
                    rationale = if (sideloaded) {
                        "For sideloaded APKs on Android 13-16: open App Info -> ⋮ Menu -> Allow restricted settings, then enable Dex DW App Guard."
                    } else {
                        "Enable Dex DW App Guard in Accessibility settings to enforce app blocks, schedules, and mindful pauses."
                    },
                    actionLabel = if (sideloaded) "App Info" else "Accessibility",
                    onActionClick = {
                        context.startActivity(
                            if (sideloaded) viewModel.openAppInfoSettings()
                            else viewModel.openAccessibilitySettings()
                        )
                    },
                    secondaryActionLabel = if (sideloaded) "Accessibility" else null,
                    onSecondaryActionClick = if (sideloaded) {
                        { context.startActivity(viewModel.openAccessibilitySettings()) }
                    } else null,
                    tone = StatusTone.INFO
                )
            }
        }

        item {
            DexEnterItem(index = 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Search apps") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true
                    )
                    IconButton(onClick = { showCategoriesDialog = true }) {
                        Icon(Icons.Outlined.Category, contentDescription = "Category rules")
                    }
                    IconButton(onClick = { showSchedulesDialog = true }) {
                        Icon(Icons.Outlined.Schedule, contentDescription = "Schedules")
                    }
                }
            }
        }

        item {
            DexEnterItem(index = 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)
                ) {
                    AppFilterMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.filterMode == mode,
                            onClick = { viewModel.setFilterMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                    FilterChip(
                        selected = state.includeSystemApps,
                        onClick = { viewModel.setIncludeSystemApps(!state.includeSystemApps) },
                        label = { Text("System") }
                    )
                }
            }
        }

        item {
            DexEnterItem(index = 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)
                ) {
                    FilterChip(
                        selected = state.selectedCategoryFilter == null,
                        onClick = { viewModel.setCategoryFilter(null) },
                        label = { Text("All categories") }
                    )
                    AppCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = state.selectedCategoryFilter == cat,
                            onClick = {
                                viewModel.setCategoryFilter(
                                    if (state.selectedCategoryFilter == cat) null else cat
                                )
                            },
                            label = { Text(cat.displayName) }
                        )
                    }
                }
            }
        }

        if (state.isLoading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        if (!state.isLoading && state.apps.isEmpty()) {
            item {
                DexEmptyState(
                    icon = Icons.Outlined.Apps,
                    title = "No matching apps",
                    description = "Try clearing your search query or switching filters."
                )
            }
        } else {
            item {
                DexGroupedSurface {
                    state.apps.forEachIndexed { index, row ->
                        AppListItem(
                            row = row,
                            hasUsagePermission = state.hasUsagePermission,
                            onClick = { selectedApp = row }
                        )
                        if (index < state.apps.lastIndex) {
                            DexHairlineDivider(modifier = Modifier.padding(start = 60.dp))
                        }
                    }
                }
            }
        }
    }

    selectedApp?.let { appRow ->
        ModalBottomSheet(onDismissRequest = { selectedApp = null }) {
            AppRuleConfigSheet(
                row = appRow,
                defaultDelaySec = state.defaultMindfulDelaySec,
                onSave = { customCat, blocked, dailyMin, weeklyMin, tempUntil, mindfulOn, delaySec, graceMin ->
                    viewModel.updateAppRule(
                        packageName = appRow.info.packageName,
                        customCategory = customCat,
                        isBlocked = blocked,
                        dailyLimitMinutes = dailyMin,
                        weeklyLimitMinutes = weeklyMin,
                        temporaryBlockUntilMillis = tempUntil,
                        mindfulPauseEnabled = mindfulOn,
                        mindfulDelaySeconds = delaySec,
                        graceMinutes = graceMin
                    )
                    selectedApp = null
                },
                onDismiss = { selectedApp = null }
            )
        }
    }

    if (showCategoriesDialog) {
        CategoryRulesDialog(
            rules = state.categoryRules,
            defaultDelaySec = state.defaultMindfulDelaySec,
            onSaveRule = viewModel::saveCategoryRule,
            onDismiss = { showCategoriesDialog = false }
        )
    }

    if (showSchedulesDialog) {
        SchedulesDialog(
            schedules = state.schedules,
            onSave = viewModel::saveSchedule,
            onToggle = viewModel::toggleSchedule,
            onDelete = viewModel::deleteSchedule,
            onDismiss = { showSchedulesDialog = false }
        )
    }
}

@Composable
private fun AppListItem(
    row: AppRowUi,
    hasUsagePermission: Boolean,
    onClick: () -> Unit
) {
    val now = System.currentTimeMillis()
    val rule = row.rule
    val isTempBlocked = (rule?.temporaryBlockUntilMillis ?: 0L) > now
    val isBlocked = rule?.isBlocked == true || isTempBlocked

    val ruleSummary = buildList {
        if (isBlocked) add(if (isTempBlocked) "Temp blocked" else "Blocked")
        rule?.dailyLimitMinutes?.let { add("${it}m/d") }
        rule?.weeklyLimitMinutes?.let { add("${it}m/w") }
        if (rule?.mindfulPauseEnabled == true) add("${rule.mindfulDelaySeconds}s pause")
    }.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (row.icon != null) {
            Image(
                bitmap = row.icon,
                contentDescription = row.info.appName,
                modifier = Modifier.size(34.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Apps,
                contentDescription = null,
                modifier = Modifier.size(34.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(DexTheme.spacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.info.appName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(row.info.effectiveCategory.displayName)
                    if (ruleSummary.isNotEmpty()) {
                        append(" · ")
                        append(ruleSummary)
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isBlocked) DexTheme.semantic.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (hasUsagePermission) {
            Spacer(modifier = Modifier.width(DexTheme.spacing.xs))
            Text(
                text = Formatters.formatDuration(row.todayUsageMillis),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppRuleConfigSheet(
    row: AppRowUi,
    defaultDelaySec: Int,
    onSave: (
        customCat: AppCategory?,
        blocked: Boolean,
        dailyMin: Int?,
        weeklyMin: Int?,
        tempUntil: Long?,
        mindfulOn: Boolean,
        delaySec: Int,
        graceMin: Int
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val existing = row.rule
    var selectedCategory by remember { mutableStateOf(row.info.effectiveCategory) }
    var isBlocked by remember { mutableStateOf(existing?.isBlocked ?: false) }
    var dailyText by remember { mutableStateOf(existing?.dailyLimitMinutes?.toString() ?: "") }
    var weeklyText by remember { mutableStateOf(existing?.weeklyLimitMinutes?.toString() ?: "") }
    var tempUntilMillis by remember { mutableStateOf(existing?.temporaryBlockUntilMillis) }
    var mindfulOn by remember { mutableStateOf(existing?.mindfulPauseEnabled ?: false) }
    var delaySec by remember { mutableIntStateOf(existing?.mindfulDelaySeconds ?: defaultDelaySec) }
    var customDelayText by remember { mutableStateOf((existing?.mindfulDelaySeconds ?: defaultDelaySec).toString()) }
    var graceMin by remember { mutableIntStateOf(existing?.graceMinutes ?: 5) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)
    ) {
        Text(text = row.info.appName, style = MaterialTheme.typography.headlineMedium)
        Text(
            text = "Today ${Formatters.formatDuration(row.todayUsageMillis)} · 7d ${Formatters.formatDuration(row.weekUsageMillis)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        DexHairlineDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Block app", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Prevents opening while enabled.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = isBlocked, onCheckedChange = { isBlocked = it })
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Temporary:", style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { tempUntilMillis = System.currentTimeMillis() + 15 * 60_000L }) {
                Text("15m")
            }
            OutlinedButton(onClick = { tempUntilMillis = System.currentTimeMillis() + 60 * 60_000L }) {
                Text("1h")
            }
            if ((tempUntilMillis ?: 0L) > System.currentTimeMillis()) {
                TextButton(onClick = { tempUntilMillis = null }) { Text("Clear") }
            }
        }
        tempUntilMillis?.takeIf { it > System.currentTimeMillis() }?.let { until ->
            Text(
                text = "Blocked until ${Formatters.formatTimestamp(until)}",
                style = MaterialTheme.typography.labelMedium,
                color = DexTheme.semantic.warning
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)
        ) {
            OutlinedTextField(
                value = dailyText,
                onValueChange = { dailyText = it.filter(Char::isDigit).take(4) },
                label = { Text("Daily limit (min)") },
                placeholder = { Text("None") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = weeklyText,
                onValueChange = { weeklyText = it.filter(Char::isDigit).take(5) },
                label = { Text("Weekly limit (min)") },
                placeholder = { Text("None") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Mindful opening pause", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Adds a short breathing delay and intention check.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = mindfulOn, onCheckedChange = { mindfulOn = it })
        }

        if (mindfulOn) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)) {
                listOf(3, 5, 10).forEach { sec ->
                    FilterChip(
                        selected = delaySec == sec,
                        onClick = {
                            delaySec = sec
                            customDelayText = sec.toString()
                        },
                        label = { Text("${sec}s") }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)
            ) {
                OutlinedTextField(
                    value = customDelayText,
                    onValueChange = {
                        val digits = it.filter(Char::isDigit).take(2)
                        customDelayText = digits
                        digits.toIntOrNull()?.let { d -> delaySec = d.coerceIn(1, 60) }
                    },
                    label = { Text("Delay (sec)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = graceMin.toString(),
                    onValueChange = {
                        it.filter(Char::isDigit).take(2).toIntOrNull()?.let { g ->
                            graceMin = g.coerceIn(1, 60)
                        }
                    },
                    label = { Text("Grace (min)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text("Category", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)) {
            AppCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.displayName) }
                )
            }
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
                onClick = {
                    val overrideCat = if (selectedCategory == row.info.systemCategory) null else selectedCategory
                    onSave(
                        overrideCat,
                        isBlocked,
                        dailyText.toIntOrNull(),
                        weeklyText.toIntOrNull(),
                        tempUntilMillis,
                        mindfulOn,
                        delaySec.coerceIn(1, 60),
                        graceMin.coerceIn(1, 60)
                    )
                }
            ) {
                Text("Save")
            }
        }
        Spacer(modifier = Modifier.height(DexTheme.spacing.md))
    }
}

@Composable
private fun CategoryRulesDialog(
    rules: List<CategoryRuleEntity>,
    defaultDelaySec: Int,
    onSaveRule: (CategoryRuleEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val byCat = rules.associateBy { it.categoryName }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Category rules") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                AppCategory.entries.forEachIndexed { index, cat ->
                    val existing = byCat[cat.name] ?: CategoryRuleEntity(
                        categoryName = cat.name,
                        mindfulDelaySeconds = defaultDelaySec
                    )
                    var limitText by remember(existing) {
                        mutableStateOf(existing.dailyLimitMinutes?.toString() ?: "")
                    }
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(cat.displayName, style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Block category", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = existing.isBlocked,
                                onCheckedChange = { onSaveRule(existing.copy(isBlocked = it)) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Mindful pause (${existing.mindfulDelaySeconds}s)", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = existing.mindfulPauseEnabled,
                                onCheckedChange = { onSaveRule(existing.copy(mindfulPauseEnabled = it)) }
                            )
                        }
                        OutlinedTextField(
                            value = limitText,
                            onValueChange = { raw ->
                                val filtered = raw.filter(Char::isDigit).take(4)
                                limitText = filtered
                                val min = filtered.toIntOrNull()?.takeIf { it > 0 }
                                onSaveRule(existing.copy(dailyLimitMinutes = min))
                            },
                            label = { Text("Daily limit (min)") },
                            placeholder = { Text("None") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (index < AppCategory.entries.lastIndex) DexHairlineDivider()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SchedulesDialog(
    schedules: List<ScheduleBlockEntity>,
    onSave: (ScheduleBlockEntity) -> Unit,
    onToggle: (ScheduleBlockEntity, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("Work block") }
    var startMinute by remember { mutableIntStateOf(9 * 60) }
    var endMinute by remember { mutableIntStateOf(17 * 60) }
    var daysMask by remember { mutableIntStateOf(31) } // Mon-Fri by default
    var selectedCategories by remember { mutableStateOf(setOf(AppCategory.SOCIAL, AppCategory.GAMES)) }
    var strict by remember { mutableStateOf(false) }

    val dayChips = listOf(
        1 to "M", 2 to "T", 4 to "W", 8 to "T", 16 to "F", 32 to "S", 64 to "S"
    )

    fun formatDaysMask(mask: Int): String {
        if (mask == 127) return "Every day"
        if (mask == 31) return "Weekdays"
        if (mask == 96) return "Weekends"
        val labels = listOf(1 to "Mon", 2 to "Tue", 4 to "Wed", 8 to "Thu", 16 to "Fri", 32 to "Sat", 64 to "Sun")
        return labels.filter { (bit, _) -> (mask and bit) != 0 }.joinToString(", ") { it.second }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Schedules")
                IconButton(onClick = { creating = !creating }) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add schedule")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)
            ) {
                if (creating) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, h, m -> startMinute = h * 60 + m },
                                    startMinute / 60,
                                    startMinute % 60,
                                    true
                                ).show()
                            }
                        ) {
                            Text("From ${Formatters.formatTimeOfDay(startMinute)}")
                        }
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, h, m -> endMinute = h * 60 + m },
                                    endMinute / 60,
                                    endMinute % 60,
                                    true
                                ).show()
                            }
                        ) {
                            Text("To ${Formatters.formatTimeOfDay(endMinute)}")
                        }
                    }
                    Text("Days", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        dayChips.forEach { (bit, label) ->
                            val selected = (daysMask and bit) != 0
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val toggled = if (selected) daysMask and bit.inv() else daysMask or bit
                                    if (toggled != 0) daysMask = toggled
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    Text("Categories", style = MaterialTheme.typography.labelLarge)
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
                        Text("Strict mode")
                    }
                    Button(
                        enabled = name.isNotBlank() && selectedCategories.isNotEmpty() && daysMask != 0,
                        onClick = {
                            onSave(
                                ScheduleBlockEntity(
                                    name = name.trim(),
                                    enabled = true,
                                    startMinuteOfDay = startMinute,
                                    endMinuteOfDay = endMinute,
                                    daysOfWeekMask = daysMask,
                                    targetCategoriesCsv = selectedCategories.joinToString(",") { it.name },
                                    strictMode = strict
                                )
                            )
                            creating = false
                        }
                    ) {
                        Text("Create schedule")
                    }
                    DexHairlineDivider()
                }

                if (schedules.isEmpty() && !creating) {
                    Text(
                        text = "No recurring schedules configured.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                schedules.forEachIndexed { index, schedule ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(schedule.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${Formatters.formatTimeOfDay(schedule.startMinuteOfDay)} – ${Formatters.formatTimeOfDay(schedule.endMinuteOfDay)} · ${formatDaysMask(schedule.daysOfWeekMask)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = schedule.enabled,
                            onCheckedChange = { onToggle(schedule, it) }
                        )
                        IconButton(onClick = { onDelete(schedule.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete schedule")
                        }
                    }
                    if (index < schedules.lastIndex) DexHairlineDivider()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

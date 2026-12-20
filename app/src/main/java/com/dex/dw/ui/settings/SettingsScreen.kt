package com.dex.dw.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dex.dw.BuildConfig
import com.dex.dw.core.designsystem.DexEnterItem
import com.dex.dw.core.designsystem.DexGroupedSurface
import com.dex.dw.core.designsystem.DexHairlineDivider
import com.dex.dw.core.designsystem.DexPermissionBanner
import com.dex.dw.core.designsystem.DexSectionHeader
import com.dex.dw.core.designsystem.DexStatusChip
import com.dex.dw.core.designsystem.DexPose
import com.dex.dw.core.designsystem.DexScreenHero
import com.dex.dw.core.designsystem.DexTheme
import com.dex.dw.core.designsystem.StatusTone
import com.dex.dw.core.designsystem.ThemeMode
import com.dex.dw.core.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showBackupPassDialog by remember { mutableStateOf(false) }
    var showWipeConfirm by remember { mutableStateOf(false) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }
    var showResetXpConfirm by remember { mutableStateOf(false) }
    var showDisableStrictConfirm by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.backupToUri(context, uri)
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectAndRestoreFromUri(context, uri)
        }
    }

    fun requestNotificationIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.permissions.notificationsGranted) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.md)
    ) {
        item {
            DexScreenHero(
                eyebrow = "Your detox buddy",
                title = "Mr. Dex",
                pose = DexPose.WAVE
            )
        }
        state.statusMessage?.let { msg ->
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
                        TextButton(onClick = viewModel::dismissMessage) { Text("Dismiss") }
                    }
                }
            }
        }

        if (state.permissions.isSideloaded && !state.permissions.accessibilityEnabled) {
            item {
                DexPermissionBanner(
                    icon = Icons.Outlined.Info,
                    title = "Android \"Restricted setting\" notice",
                    rationale = "Because Dex DW was installed outside a store, Android 13-16 blocks Accessibility until you allow it: open App Info, tap the ⋮ menu in the top-right, choose \"Allow restricted settings\", then return to Accessibility.",
                    actionLabel = "Open App Info",
                    onActionClick = { viewModel.openSafely(viewModel.appInfoIntent()) },
                    secondaryActionLabel = "Accessibility",
                    onSecondaryActionClick = { viewModel.openSafely(viewModel.accessibilityIntent()) },
                    tone = StatusTone.INFO
                )
            }
        }

        item { DexSectionHeader(title = "Permissions") }
        item {
            DexEnterItem(index = 0) {
                DexGroupedSurface {
                    PermissionRow(
                        title = "Usage access",
                        description = "Required for real screen-time stats via UsageStatsManager.",
                        granted = state.permissions.usageAccessGranted,
                        onOpen = { viewModel.openSafely(viewModel.usageAccessIntent()) }
                    )
                    DexHairlineDivider()
                    PermissionRow(
                        title = "App Guard (Accessibility)",
                        description = "Optional. Detects foreground app switches only; never reads screen text.",
                        granted = state.permissions.accessibilityEnabled,
                        onOpen = { viewModel.openSafely(viewModel.accessibilityIntent()) }
                    )
                    DexHairlineDivider()
                    PermissionRow(
                        title = "Notifications",
                        description = "Shows focus timer countdown, daily goal, and challenge alerts.",
                        granted = state.permissions.notificationsGranted,
                        onOpen = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.permissions.notificationsGranted) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.openSafely(viewModel.notificationsIntent())
                            }
                        }
                    )
                    DexHairlineDivider()
                    PermissionRow(
                        title = "Battery unrestricted",
                        description = "Optional. Reduces background termination on strict OEM ROMs.",
                        granted = state.permissions.batteryOptimizationIgnored,
                        onOpen = { viewModel.openSafely(viewModel.batteryOptIntent()) }
                    )
                }
            }
        }

        item { DexSectionHeader(title = "Appearance") }
        item {
            DexEnterItem(index = 1) {
                DexGroupedSurface {
                    Column(modifier = Modifier.padding(DexTheme.spacing.md)) {
                        Text("Theme", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(DexTheme.spacing.xs))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = state.preferences.themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    label = {
                                        Text(
                                            when (mode) {
                                                ThemeMode.SYSTEM -> "System"
                                                ThemeMode.LIGHT -> "Light"
                                                ThemeMode.DARK -> "Dark"
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        item { DexSectionHeader(title = "Goals & blocking") }
        item {
            DexEnterItem(index = 2) {
                DexGroupedSurface {
                    Column(modifier = Modifier.padding(DexTheme.spacing.md)) {
                        val goalMin = state.preferences.dailyScreenTimeGoalMinutes
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Daily goal", style = MaterialTheme.typography.titleMedium)
                            Text(
                                Formatters.formatMinutes(goalMin),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = goalMin.toFloat(),
                            onValueChange = { viewModel.setDailyGoalMinutes(it.toInt()) },
                            valueRange = 30f..480f,
                            steps = 14
                        )
                        Text(
                            "Range: 30m to 8h in 30m steps.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DexHairlineDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Strict mode", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Disables emergency passes across active blocks.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.preferences.strictModeEnabled,
                            onCheckedChange = { enable ->
                                if (!enable && state.preferences.strictModeEnabled) {
                                    showDisableStrictConfirm = true
                                } else {
                                    viewModel.setStrictMode(enable)
                                }
                            }
                        )
                    }
                    DexHairlineDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(DexTheme.spacing.md)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Emergency access pass", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${state.preferences.emergencyPassMinutes}m pass · ${state.preferences.emergencyCooldownMinutes}m cooldown",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.preferences.emergencyAccessEnabled,
                                onCheckedChange = {
                                    viewModel.setEmergencyAccess(
                                        enabled = it,
                                        passMinutes = state.preferences.emergencyPassMinutes,
                                        cooldownMinutes = state.preferences.emergencyCooldownMinutes
                                    )
                                }
                            )
                        }
                        if (state.preferences.emergencyAccessEnabled) {
                            Spacer(modifier = Modifier.height(DexTheme.spacing.xs))
                            Text("Pass length", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)) {
                                listOf(2, 5, 10, 15).forEach { min ->
                                    FilterChip(
                                        selected = state.preferences.emergencyPassMinutes == min,
                                        onClick = {
                                            viewModel.setEmergencyAccess(
                                                true,
                                                min,
                                                state.preferences.emergencyCooldownMinutes
                                            )
                                        },
                                        label = { Text("${min}m") }
                                    )
                                }
                            }
                            Text("Cooldown", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)) {
                                listOf(15, 30, 60, 120).forEach { cd ->
                                    FilterChip(
                                        selected = state.preferences.emergencyCooldownMinutes == cd,
                                        onClick = {
                                            viewModel.setEmergencyAccess(
                                                true,
                                                state.preferences.emergencyPassMinutes,
                                                cd
                                            )
                                        },
                                        label = { Text(Formatters.formatMinutes(cd)) }
                                    )
                                }
                            }
                        }
                    }
                    DexHairlineDivider()
                    Column(modifier = Modifier.padding(DexTheme.spacing.md)) {
                        Text("Default mindful pause", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(DexTheme.spacing.xs))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)) {
                            listOf(3, 5, 10, 15).forEach { sec ->
                                FilterChip(
                                    selected = state.preferences.defaultMindfulDelaySeconds == sec,
                                    onClick = { viewModel.setDefaultMindfulDelay(sec) },
                                    label = { Text("${sec}s") }
                                )
                            }
                        }
                    }
                }
            }
        }

        item { DexSectionHeader(title = "Notifications") }
        item {
            DexEnterItem(index = 3) {
                DexGroupedSurface {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Focus session alerts", style = MaterialTheme.typography.titleMedium)
                        Switch(
                            checked = state.preferences.focusNotificationsEnabled,
                            onCheckedChange = {
                                if (it) requestNotificationIfNeeded()
                                viewModel.setNotificationPrefs(it, state.preferences.goalAlertNotificationsEnabled)
                            }
                        )
                    }
                    DexHairlineDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Goal & challenge alerts", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Checked during background sync (once per day for daily goal).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.preferences.goalAlertNotificationsEnabled,
                            onCheckedChange = {
                                if (it) requestNotificationIfNeeded()
                                viewModel.setNotificationPrefs(state.preferences.focusNotificationsEnabled, it)
                            }
                        )
                    }
                }
            }
        }

        item { DexSectionHeader(title = "Data & privacy") }
        item {
            DexEnterItem(index = 4) {
                DexGroupedSurface {
                    Column(modifier = Modifier.padding(DexTheme.spacing.md)) {
                        Text("Offline by design", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            "No INTERNET permission, no ads, no analytics SDKs, and no accounts. All data remains locally on this device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(DexTheme.spacing.sm))
                        Row(horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)) {
                            Button(onClick = { showBackupPassDialog = true }) {
                                Text("Backup")
                            }
                            OutlinedButton(onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) }) {
                                Text("Restore")
                            }
                        }
                        Spacer(modifier = Modifier.height(DexTheme.spacing.xs))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)) {
                            TextButton(onClick = { showClearHistoryConfirm = true }) { Text("Clear history") }
                            TextButton(onClick = { showResetXpConfirm = true }) { Text("Reset XP") }
                            TextButton(onClick = { showWipeConfirm = true }) {
                                Text("Delete all data", color = DexTheme.semantic.danger)
                            }
                        }
                    }
                }
            }
        }

        item { DexSectionHeader(title = "About & limitations") }
        item {
            DexEnterItem(index = 5) {
                DexGroupedSurface {
                    Column(
                        modifier = Modifier.padding(DexTheme.spacing.md),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "Dex Digital Wellbeing v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "Standard Android apps cannot bypass Enhanced Confirmation Mode, force-stop, or uninstall. Pickups depend on whether the OS emits keyguard unlock events; otherwise they are reported as unavailable. Android retains UsageEvents for ~7-10 days; longer charts accumulate from local syncs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showBackupPassDialog) {
        PassphraseDialog(
            title = "Encrypt backup (optional)",
            description = "Enter a passphrase for AES-256-GCM encryption, or leave blank for plain JSON.",
            confirmLabel = "Save file",
            onConfirm = { pass ->
                viewModel.setPendingBackupPassphrase(pass)
                showBackupPassDialog = false
                backupLauncher.launch("dex-dw-backup.json")
            },
            onDismiss = { showBackupPassDialog = false }
        )
    }

    if (state.showRestorePassphraseDialog) {
        PassphraseDialog(
            title = "Encrypted backup",
            description = "Enter the passphrase used to encrypt this backup file.",
            confirmLabel = "Decrypt & restore",
            onConfirm = viewModel::confirmRestorePassphrase,
            onDismiss = viewModel::cancelRestorePassphrase
        )
    }

    if (showDisableStrictConfirm) {
        AlertDialog(
            onDismissRequest = { showDisableStrictConfirm = false },
            title = { Text("Turn off strict mode?") },
            text = { Text("Emergency access passes will become available again on non-strict rules and schedules.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setStrictMode(false)
                        showDisableStrictConfirm = false
                    }
                ) { Text("Turn off") }
            },
            dismissButton = {
                TextButton(onClick = { showDisableStrictConfirm = false }) { Text("Keep on") }
            }
        )
    }

    if (showClearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirm = false },
            title = { Text("Clear usage history?") },
            text = { Text("Removes locally cached daily screen-time and app usage records. Your rules, focus history, and XP are kept.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = DexTheme.semantic.danger),
                    onClick = {
                        viewModel.clearUsageHistory()
                        showClearHistoryConfirm = false
                    }
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showResetXpConfirm) {
        AlertDialog(
            onDismissRequest = { showResetXpConfirm = false },
            title = { Text("Reset XP & challenges?") },
            text = { Text("Permanently clears XP history, achievements, and challenge records.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = DexTheme.semantic.danger),
                    onClick = {
                        viewModel.resetGamification()
                        showResetXpConfirm = false
                    }
                ) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetXpConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Delete all local data?") },
            text = {
                Text("This permanently clears usage history, rules, schedules, focus sessions, challenges, XP, and settings on this device.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = DexTheme.semantic.danger),
                    onClick = {
                        viewModel.wipeAllData()
                        showWipeConfirm = false
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    granted: Boolean,
    onOpen: () -> Unit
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
                horizontalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                DexStatusChip(
                    text = if (granted) "On" else "Off",
                    tone = if (granted) StatusTone.SUCCESS else StatusTone.WARNING
                )
            }
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(DexTheme.spacing.xs))
        TextButton(onClick = onOpen) {
            Text(if (granted) "Manage" else "Open")
        }
    }
}

@Composable
private fun PassphraseDialog(
    title: String,
    description: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.sm)) {
                Text(description, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(passphrase) }) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

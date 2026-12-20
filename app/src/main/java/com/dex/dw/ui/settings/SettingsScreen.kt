package com.dex.dw.ui.settings

import android.net.Uri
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dex.dw.core.designsystem.DexGroupedSurface
import com.dex.dw.core.designsystem.DexHairlineDivider
import com.dex.dw.core.designsystem.DexPermissionBanner
import com.dex.dw.core.designsystem.DexSectionHeader
import com.dex.dw.core.designsystem.DexStatusChip
import com.dex.dw.core.designsystem.DexTheme
import com.dex.dw.core.designsystem.StatusTone
import com.dex.dw.core.designsystem.ThemeMode
import com.dex.dw.core.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var pendingBackupPassphrase by remember { mutableStateOf<String?>(null) }
    var showBackupPassDialog by remember { mutableStateOf(false) }
    var showRestorePassDialog by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var showWipeConfirm by remember { mutableStateOf(false) }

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
            viewModel.backupToUri(context, uri, pendingBackupPassphrase)
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            showRestorePassDialog = true
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = DexTheme.spacing.md, vertical = DexTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.md)
    ) {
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

        // Honest Android 13-16 sideload restricted-setting guide
        if (state.permissions.isSideloaded && !state.permissions.accessibilityEnabled) {
            item {
                DexPermissionBanner(
                    icon = androidx.compose.material.icons.Icons.Outlined.Info,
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

        // Permissions
        item { DexSectionHeader(title = "Permissions") }
        item {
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
                    description = "Shows active focus timer countdown and completion alerts.",
                    granted = state.permissions.notificationsGranted,
                    onOpen = { viewModel.openSafely(viewModel.notificationsIntent()) }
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

        // Appearance
        item { DexSectionHeader(title = "Appearance") }
        item {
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

        // Goals & Blocking
        item { DexSectionHeader(title = "Goals & blocking") }
        item {
            DexGroupedSurface {
                Column(modifier = Modifier.padding(DexTheme.spacing.md)) {
                    val goalMin = state.preferences.dailyScreenTimeGoalMinutes
                    Text(
                        "Daily goal: ${Formatters.formatMinutes(goalMin)}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Slider(
                        value = goalMin.toFloat(),
                        onValueChange = { viewModel.setDailyGoalMinutes(it.toInt()) },
                        valueRange = 30f..480f,
                        steps = 14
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
                        onCheckedChange = viewModel::setStrictMode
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

        // Notifications
        item { DexSectionHeader(title = "Notifications") }
        item {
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
                    Text("Goal & challenge alerts", style = MaterialTheme.typography.titleMedium)
                    Switch(
                        checked = state.preferences.goalAlertNotificationsEnabled,
                        onCheckedChange = {
                            viewModel.setNotificationPrefs(state.preferences.focusNotificationsEnabled, it)
                        }
                    )
                }
            }
        }

        // Backup & Data
        item { DexSectionHeader(title = "Data & privacy") }
        item {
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
                        TextButton(onClick = viewModel::clearUsageHistory) { Text("Clear history") }
                        TextButton(onClick = viewModel::resetGamification) { Text("Reset XP") }
                        TextButton(onClick = { showWipeConfirm = true }) {
                            Text("Delete all data", color = DexTheme.semantic.danger)
                        }
                    }
                }
            }
        }

        // Limitations
        item { DexSectionHeader(title = "Platform limitations") }
        item {
            DexGroupedSurface {
                Column(modifier = Modifier.padding(DexTheme.spacing.md)) {
                    Text(
                        "Standard Android apps cannot bypass Enhanced Confirmation Mode, force-stop, or uninstall. Pickups depend on whether the OS emits keyguard unlock events; otherwise they are reported as unavailable.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                pendingBackupPassphrase = pass.takeIf { it.isNotBlank() }
                showBackupPassDialog = false
                backupLauncher.launch("dex-dw-backup.json")
            },
            onDismiss = { showBackupPassDialog = false }
        )
    }

    if (showRestorePassDialog && pendingRestoreUri != null) {
        PassphraseDialog(
            title = "Restore backup",
            description = "Enter the passphrase if encrypted, or leave blank for unencrypted backups.",
            confirmLabel = "Restore",
            onConfirm = { pass ->
                val uri = pendingRestoreUri
                showRestorePassDialog = false
                pendingRestoreUri = null
                if (uri != null) {
                    viewModel.restoreFromUri(context, uri, pass.takeIf { it.isNotBlank() })
                }
            },
            onDismiss = {
                showRestorePassDialog = false
                pendingRestoreUri = null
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
                ) {
                    Text("Delete")
                }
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

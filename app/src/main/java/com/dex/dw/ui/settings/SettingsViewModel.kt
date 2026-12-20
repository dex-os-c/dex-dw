package com.dex.dw.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dex.dw.core.designsystem.ThemeMode
import com.dex.dw.data.local.DexPreferencesRepository
import com.dex.dw.data.local.DexUserPreferences
import com.dex.dw.data.repository.BackupRepository
import com.dex.dw.data.system.PermissionInspector
import com.dex.dw.data.system.PermissionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val preferences: DexUserPreferences = DexUserPreferences(),
    val permissions: PermissionStatus = PermissionStatus(false, false, false, false, false),
    val statusMessage: String? = null
)

class SettingsViewModel(
    private val preferencesRepository: DexPreferencesRepository,
    private val permissionInspector: PermissionInspector,
    private val backupRepository: BackupRepository
) : ViewModel() {

    private val permissions = MutableStateFlow(permissionInspector.inspect())
    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferencesFlow,
        permissions,
        statusMessage
    ) { prefs, perms, msg ->
        SettingsUiState(
            preferences = prefs,
            permissions = perms,
            statusMessage = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun refreshPermissions() {
        permissions.value = permissionInspector.inspect()
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDailyGoalMinutes(minutes: Int) {
        viewModelScope.launch { preferencesRepository.setDailyGoalMinutes(minutes) }
    }

    fun setStrictMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setStrictMode(enabled) }
    }

    fun setEmergencyAccess(enabled: Boolean, passMinutes: Int, cooldownMinutes: Int) {
        viewModelScope.launch {
            preferencesRepository.setEmergencyAccess(enabled, passMinutes, cooldownMinutes)
        }
    }

    fun setDefaultMindfulDelay(seconds: Int) {
        viewModelScope.launch {
            preferencesRepository.setDefaultMindfulDelaySeconds(seconds)
        }
    }

    fun setNotificationPrefs(focusEnabled: Boolean, goalEnabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotificationSettings(focusEnabled, goalEnabled)
        }
    }

    fun backupToUri(context: Context, uri: Uri, passphrase: String?) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val encoded = backupRepository.exportBackup(passphrase)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(encoded.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot write to selected file")
                }
            }
            statusMessage.value = if (result.isSuccess) {
                if (passphrase.isNullOrBlank()) "Backup saved (unencrypted JSON)."
                else "Encrypted backup saved (AES-256-GCM)."
            } else {
                "Backup failed: ${result.exceptionOrNull()?.message ?: "Unknown error"}"
            }
        }
    }

    fun restoreFromUri(context: Context, uri: Uri, passphrase: String?) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Cannot read selected file")
                    backupRepository.restoreBackup(raw, passphrase)
                }
            }
            statusMessage.value = if (result.isSuccess) {
                "Backup restored successfully."
            } else {
                "Restore failed: ${result.exceptionOrNull()?.message ?: "Invalid file or passphrase"}"
            }
        }
    }

    fun clearUsageHistory() {
        viewModelScope.launch {
            backupRepository.clearUsageHistory()
            statusMessage.value = "Local usage history cleared."
        }
    }

    fun resetGamification() {
        viewModelScope.launch {
            backupRepository.resetGamificationAndChallenges()
            statusMessage.value = "XP, achievements, and challenges reset."
        }
    }

    fun wipeAllData() {
        viewModelScope.launch {
            backupRepository.wipeAllLocalData()
            statusMessage.value = "All local Dex DW data deleted."
        }
    }

    fun dismissMessage() {
        statusMessage.value = null
    }

    fun usageAccessIntent() = permissionInspector.usageAccessIntent()
    fun accessibilityIntent() = permissionInspector.accessibilitySettingsIntent()
    fun appInfoIntent() = permissionInspector.appInfoSettingsIntent()
    fun notificationsIntent() = permissionInspector.notificationSettingsIntent()
    fun batteryOptIntent() = permissionInspector.batterySettingsIntent()
    fun openSafely(intent: android.content.Intent): Boolean = permissionInspector.openSafely(intent)
}

package com.dex.dw.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dex.dw.core.designsystem.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dexDataStore: DataStore<Preferences> by preferencesDataStore(name = "dex_dw_prefs")

data class DexUserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dailyScreenTimeGoalMinutes: Int = 180,
    val strictModeEnabled: Boolean = false,
    val emergencyAccessEnabled: Boolean = true,
    val emergencyPassMinutes: Int = 5,
    val emergencyCooldownMinutes: Int = 60,
    val defaultMindfulDelaySeconds: Int = 5,
    val focusNotificationsEnabled: Boolean = true,
    val goalAlertNotificationsEnabled: Boolean = true,
    val activeFocusEndWallMillis: Long = 0L,
    val activeFocusSessionId: Long = 0L,
    val activeFocusPhase: String = "IDLE", // IDLE, FOCUS, BREAK, PAUSED
    val activeFocusPausedRemainingMillis: Long = 0L,
    val lastEmergencyPassUsedMillis: Long = 0L,
    val lastEmergencyPassPackage: String = "",
    val lastGoalAlertDateKey: String = "",
    val mindfulGraceByPackage: Map<String, Long> = emptyMap(),
    val emergencyPassUntilByPackage: Map<String, Long> = emptyMap(),
    val lastMindfulXpByPackage: Map<String, Long> = emptyMap()
)

class DexPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        val STRICT_MODE = booleanPreferencesKey("strict_mode")
        val EMERGENCY_ENABLED = booleanPreferencesKey("emergency_enabled")
        val EMERGENCY_MINUTES = intPreferencesKey("emergency_minutes")
        val EMERGENCY_COOLDOWN_MINUTES = intPreferencesKey("emergency_cooldown_minutes")
        val DEFAULT_MINDFUL_DELAY_SEC = intPreferencesKey("default_mindful_delay_sec")
        val FOCUS_NOTIFICATIONS = booleanPreferencesKey("focus_notifications")
        val GOAL_NOTIFICATIONS = booleanPreferencesKey("goal_notifications")
        val ACTIVE_FOCUS_END_WALL = longPreferencesKey("active_focus_end_wall")
        val ACTIVE_FOCUS_SESSION_ID = longPreferencesKey("active_focus_session_id")
        val ACTIVE_FOCUS_PHASE = stringPreferencesKey("active_focus_phase")
        val ACTIVE_FOCUS_PAUSED_REMAINING = longPreferencesKey("active_focus_paused_remaining")
        val LAST_EMERGENCY_USED = longPreferencesKey("last_emergency_used")
        val LAST_EMERGENCY_PKG = stringPreferencesKey("last_emergency_pkg")
        val LAST_GOAL_ALERT_DATE = stringPreferencesKey("last_goal_alert_date")
        val MINDFUL_GRACE_MAP = stringPreferencesKey("mindful_grace_map")
        val EMERGENCY_UNTIL_MAP = stringPreferencesKey("emergency_until_map")
        val MINDFUL_XP_COOLDOWN_MAP = stringPreferencesKey("mindful_xp_cooldown_map")
    }

    val preferencesFlow: Flow<DexUserPreferences> = context.dexDataStore.data.map { prefs ->
        DexUserPreferences(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            dailyScreenTimeGoalMinutes = (prefs[Keys.DAILY_GOAL_MINUTES] ?: 180).coerceIn(15, 720),
            strictModeEnabled = prefs[Keys.STRICT_MODE] ?: false,
            emergencyAccessEnabled = prefs[Keys.EMERGENCY_ENABLED] ?: true,
            emergencyPassMinutes = (prefs[Keys.EMERGENCY_MINUTES] ?: 5).coerceIn(1, 30),
            emergencyCooldownMinutes = (prefs[Keys.EMERGENCY_COOLDOWN_MINUTES] ?: 60).coerceIn(5, 720),
            defaultMindfulDelaySeconds = (prefs[Keys.DEFAULT_MINDFUL_DELAY_SEC] ?: 5).coerceIn(1, 60),
            focusNotificationsEnabled = prefs[Keys.FOCUS_NOTIFICATIONS] ?: true,
            goalAlertNotificationsEnabled = prefs[Keys.GOAL_NOTIFICATIONS] ?: true,
            activeFocusEndWallMillis = prefs[Keys.ACTIVE_FOCUS_END_WALL] ?: 0L,
            activeFocusSessionId = prefs[Keys.ACTIVE_FOCUS_SESSION_ID] ?: 0L,
            activeFocusPhase = prefs[Keys.ACTIVE_FOCUS_PHASE] ?: "IDLE",
            activeFocusPausedRemainingMillis = prefs[Keys.ACTIVE_FOCUS_PAUSED_REMAINING] ?: 0L,
            lastEmergencyPassUsedMillis = prefs[Keys.LAST_EMERGENCY_USED] ?: 0L,
            lastEmergencyPassPackage = prefs[Keys.LAST_EMERGENCY_PKG] ?: "",
            lastGoalAlertDateKey = prefs[Keys.LAST_GOAL_ALERT_DATE] ?: "",
            mindfulGraceByPackage = decodeLongMap(prefs[Keys.MINDFUL_GRACE_MAP]),
            emergencyPassUntilByPackage = decodeLongMap(prefs[Keys.EMERGENCY_UNTIL_MAP]),
            lastMindfulXpByPackage = decodeLongMap(prefs[Keys.MINDFUL_XP_COOLDOWN_MAP])
        )
    }

    suspend fun snapshot(): DexUserPreferences = preferencesFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dexDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDailyGoalMinutes(minutes: Int) {
        context.dexDataStore.edit { it[Keys.DAILY_GOAL_MINUTES] = minutes.coerceIn(15, 720) }
    }

    suspend fun setStrictMode(enabled: Boolean) {
        context.dexDataStore.edit { it[Keys.STRICT_MODE] = enabled }
    }

    suspend fun setEmergencyAccess(enabled: Boolean, passMinutes: Int, cooldownMinutes: Int) {
        context.dexDataStore.edit {
            it[Keys.EMERGENCY_ENABLED] = enabled
            it[Keys.EMERGENCY_MINUTES] = passMinutes.coerceIn(1, 30)
            it[Keys.EMERGENCY_COOLDOWN_MINUTES] = cooldownMinutes.coerceIn(5, 720)
        }
    }

    suspend fun setDefaultMindfulDelaySeconds(seconds: Int) {
        context.dexDataStore.edit { it[Keys.DEFAULT_MINDFUL_DELAY_SEC] = seconds.coerceIn(1, 60) }
    }

    suspend fun setNotificationSettings(focusEnabled: Boolean, goalEnabled: Boolean) {
        context.dexDataStore.edit {
            it[Keys.FOCUS_NOTIFICATIONS] = focusEnabled
            it[Keys.GOAL_NOTIFICATIONS] = goalEnabled
        }
    }

    suspend fun setLastGoalAlertDateKey(dateKey: String) {
        context.dexDataStore.edit { it[Keys.LAST_GOAL_ALERT_DATE] = dateKey }
    }

    suspend fun saveActiveFocusState(
        sessionId: Long,
        phase: String,
        endWallMillis: Long,
        pausedRemainingMillis: Long
    ) {
        context.dexDataStore.edit {
            it[Keys.ACTIVE_FOCUS_SESSION_ID] = sessionId
            it[Keys.ACTIVE_FOCUS_PHASE] = phase
            it[Keys.ACTIVE_FOCUS_END_WALL] = endWallMillis
            it[Keys.ACTIVE_FOCUS_PAUSED_REMAINING] = pausedRemainingMillis
        }
    }

    suspend fun clearActiveFocusState() {
        saveActiveFocusState(0L, "IDLE", 0L, 0L)
    }

    suspend fun recordEmergencyPassUsed(packageName: String, nowMillis: Long, untilMillis: Long) {
        context.dexDataStore.edit { prefs ->
            prefs[Keys.LAST_EMERGENCY_PKG] = packageName
            prefs[Keys.LAST_EMERGENCY_USED] = nowMillis
            val updated = decodeLongMap(prefs[Keys.EMERGENCY_UNTIL_MAP])
                .filterValues { it > nowMillis }
                .toMutableMap()
            updated[packageName] = untilMillis
            prefs[Keys.EMERGENCY_UNTIL_MAP] = encodeLongMap(updated)
        }
    }

    suspend fun recordMindfulGrace(packageName: String, untilMillis: Long, nowMillis: Long) {
        context.dexDataStore.edit { prefs ->
            val updated = decodeLongMap(prefs[Keys.MINDFUL_GRACE_MAP])
                .filterValues { it > nowMillis }
                .toMutableMap()
            updated[packageName] = untilMillis
            prefs[Keys.MINDFUL_GRACE_MAP] = encodeLongMap(updated)
        }
    }

    suspend fun recordMindfulXpAward(packageName: String, nowMillis: Long, keepAfterMillis: Long) {
        context.dexDataStore.edit { prefs ->
            val updated = decodeLongMap(prefs[Keys.MINDFUL_XP_COOLDOWN_MAP])
                .filterValues { it >= keepAfterMillis }
                .toMutableMap()
            updated[packageName] = nowMillis
            prefs[Keys.MINDFUL_XP_COOLDOWN_MAP] = encodeLongMap(updated)
        }
    }

    suspend fun restorePreferences(prefs: DexUserPreferences) {
        context.dexDataStore.edit {
            it[Keys.THEME_MODE] = prefs.themeMode.name
            it[Keys.DAILY_GOAL_MINUTES] = prefs.dailyScreenTimeGoalMinutes.coerceIn(15, 720)
            it[Keys.STRICT_MODE] = prefs.strictModeEnabled
            it[Keys.EMERGENCY_ENABLED] = prefs.emergencyAccessEnabled
            it[Keys.EMERGENCY_MINUTES] = prefs.emergencyPassMinutes.coerceIn(1, 30)
            it[Keys.EMERGENCY_COOLDOWN_MINUTES] = prefs.emergencyCooldownMinutes.coerceIn(5, 720)
            it[Keys.DEFAULT_MINDFUL_DELAY_SEC] = prefs.defaultMindfulDelaySeconds.coerceIn(1, 60)
            it[Keys.FOCUS_NOTIFICATIONS] = prefs.focusNotificationsEnabled
            it[Keys.GOAL_NOTIFICATIONS] = prefs.goalAlertNotificationsEnabled
        }
    }

    suspend fun resetAll() {
        context.dexDataStore.edit { it.clear() }
    }

    companion object {
        internal fun encodeLongMap(map: Map<String, Long>): String =
            map.entries.joinToString(";") { "${it.key}=${it.value}" }

        internal fun decodeLongMap(raw: String?): Map<String, Long> {
            if (raw.isNullOrBlank()) return emptyMap()
            val result = mutableMapOf<String, Long>()
            raw.split(';').forEach { entry ->
                val idx = entry.indexOf('=')
                if (idx <= 0) return@forEach
                val key = entry.substring(0, idx)
                val value = entry.substring(idx + 1).toLongOrNull() ?: return@forEach
                result[key] = value
            }
            return result
        }
    }
}

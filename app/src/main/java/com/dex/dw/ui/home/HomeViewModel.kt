package com.dex.dw.ui.home

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dex.dw.data.local.DexPreferencesRepository
import com.dex.dw.data.local.entity.FocusSessionEntity
import com.dex.dw.data.repository.FocusRepository
import com.dex.dw.data.repository.GamificationOverview
import com.dex.dw.data.repository.GamificationRepository
import com.dex.dw.data.repository.RulesRepository
import com.dex.dw.data.repository.TodayUsageOverview
import com.dex.dw.data.repository.UsageRepository
import com.dex.dw.data.system.InstalledAppsProvider
import com.dex.dw.data.system.PermissionInspector
import com.dex.dw.data.system.PermissionStatus
import com.dex.dw.domain.model.AppCategory
import com.dex.dw.domain.model.MetricValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeTopAppUi(
    val packageName: String,
    val appName: String,
    val category: AppCategory,
    val foregroundMillis: Long,
    val launchCount: Int,
    val icon: ImageBitmap?
)

data class HomeUiState(
    val isSyncing: Boolean = false,
    val permissions: PermissionStatus = PermissionStatus(false, false, false, false, false),
    val todayUsage: TodayUsageOverview = TodayUsageOverview(
        hasUsagePermission = false,
        dateKey = "",
        totalForegroundMillis = 0L,
        dailyGoalMinutes = 180,
        pickupCount = MetricValue.PermissionRequired,
        topApps = emptyList(),
        allTodayApps = emptyList()
    ),
    val todayFocusMillis: Long = 0L,
    val activeFocusSession: FocusSessionEntity? = null,
    val gamification: GamificationOverview? = null,
    val activeBlockedRulesCount: Int = 0,
    val activeSchedulesCount: Int = 0,
    val strictModeEnabled: Boolean = false,
    val topApps: List<HomeTopAppUi> = emptyList()
)

class HomeViewModel(
    private val usageRepository: UsageRepository,
    private val focusRepository: FocusRepository,
    private val gamificationRepository: GamificationRepository,
    private val rulesRepository: RulesRepository,
    private val installedAppsProvider: InstalledAppsProvider,
    private val permissionInspector: PermissionInspector,
    private val preferencesRepository: DexPreferencesRepository
) : ViewModel() {

    private val isSyncing = MutableStateFlow(false)
    private val permissionStatus = MutableStateFlow(permissionInspector.inspect())
    private val resolvedTopApps = MutableStateFlow<List<HomeTopAppUi>>(emptyList())

    val uiState: StateFlow<HomeUiState> = combine(
        isSyncing,
        permissionStatus,
        usageRepository.observeTodayOverview(),
        focusRepository.observeTodayFocusMillis(),
        focusRepository.observeActiveSession(),
        gamificationRepository.observeOverview(),
        rulesRepository.observeAllAppRules(),
        rulesRepository.observeSchedules(),
        preferencesRepository.preferencesFlow,
        resolvedTopApps
    ) { values ->
        val syncing = values[0] as Boolean
        val perms = values[1] as PermissionStatus
        val today = values[2] as TodayUsageOverview
        val focusMs = values[3] as Long
        val activeFocus = values[4] as FocusSessionEntity?
        val gamif = values[5] as GamificationOverview
        @Suppress("UNCHECKED_CAST")
        val appRules = values[6] as List<com.dex.dw.data.local.entity.AppRuleEntity>
        @Suppress("UNCHECKED_CAST")
        val schedules = values[7] as List<com.dex.dw.data.local.entity.ScheduleBlockEntity>
        val prefs = values[8] as com.dex.dw.data.local.DexUserPreferences
        @Suppress("UNCHECKED_CAST")
        val topAppsUi = values[9] as List<HomeTopAppUi>

        val now = System.currentTimeMillis()
        val activeRules = appRules.count {
            it.isBlocked ||
                it.dailyLimitMinutes != null ||
                it.weeklyLimitMinutes != null ||
                it.mindfulPauseEnabled ||
                (it.temporaryBlockUntilMillis ?: 0L) > now
        }
        val activeSchedules = schedules.count { it.enabled }

        HomeUiState(
            isSyncing = syncing,
            permissions = perms,
            todayUsage = today,
            todayFocusMillis = focusMs,
            activeFocusSession = activeFocus,
            gamification = gamif,
            activeBlockedRulesCount = activeRules,
            activeSchedulesCount = activeSchedules,
            strictModeEnabled = prefs.strictModeEnabled,
            topApps = topAppsUi
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        viewModelScope.launch {
            usageRepository.observeTodayOverview().collect { overview ->
                val mapped = overview.topApps.map { entity ->
                    HomeTopAppUi(
                        packageName = entity.packageName,
                        appName = installedAppsProvider.getAppName(entity.packageName),
                        category = AppCategory.fromString(entity.categoryName),
                        foregroundMillis = entity.foregroundMillis,
                        launchCount = entity.launchCount,
                        icon = installedAppsProvider.getAppIcon(entity.packageName)
                    )
                }
                resolvedTopApps.value = mapped
            }
        }
        refresh()
    }

    fun refresh() {
        permissionStatus.value = permissionInspector.inspect()
        viewModelScope.launch {
            isSyncing.value = true
            try {
                usageRepository.syncRecentDays(daysBack = 7)
                gamificationRepository.refreshAchievements()
            } finally {
                isSyncing.value = false
            }
        }
    }

    fun openUsageAccessSettings() = permissionInspector.usageAccessIntent()
    fun openAccessibilitySettings() = permissionInspector.accessibilitySettingsIntent()
    fun openAppInfoSettings() = permissionInspector.appInfoSettingsIntent()
}

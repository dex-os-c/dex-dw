package com.dex.dw.ui.apps

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dex.dw.data.local.DexPreferencesRepository
import com.dex.dw.data.local.entity.AppRuleEntity
import com.dex.dw.data.local.entity.CategoryRuleEntity
import com.dex.dw.data.local.entity.DailyAppUsageEntity
import com.dex.dw.data.local.entity.ScheduleBlockEntity
import com.dex.dw.data.repository.RulesRepository
import com.dex.dw.data.repository.UsageRepository
import com.dex.dw.data.system.InstalledAppsProvider
import com.dex.dw.data.system.PermissionInspector
import com.dex.dw.domain.model.AppCategory
import com.dex.dw.domain.model.InstalledAppInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppFilterMode(val label: String) {
    ALL("All"),
    BLOCKED("Blocked"),
    LIMITED("Limits"),
    MINDFUL("Mindful")
}

data class AppRowUi(
    val info: InstalledAppInfo,
    val icon: ImageBitmap?,
    val todayUsageMillis: Long,
    val todayLaunches: Int,
    val weekUsageMillis: Long,
    val rule: AppRuleEntity?
)

data class AppsUiState(
    val isLoading: Boolean = true,
    val hasUsagePermission: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val searchQuery: String = "",
    val filterMode: AppFilterMode = AppFilterMode.ALL,
    val selectedCategoryFilter: AppCategory? = null,
    val includeSystemApps: Boolean = false,
    val apps: List<AppRowUi> = emptyList(),
    val categoryRules: List<CategoryRuleEntity> = emptyList(),
    val schedules: List<ScheduleBlockEntity> = emptyList(),
    val defaultMindfulDelaySec: Int = 5
)

class AppsViewModel(
    private val usageRepository: UsageRepository,
    private val rulesRepository: RulesRepository,
    private val installedAppsProvider: InstalledAppsProvider,
    private val permissionInspector: PermissionInspector,
    private val preferencesRepository: DexPreferencesRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val filterMode = MutableStateFlow(AppFilterMode.ALL)
    private val categoryFilter = MutableStateFlow<AppCategory?>(null)
    private val includeSystemApps = MutableStateFlow(false)
    private val installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val iconsMap = MutableStateFlow<Map<String, ImageBitmap?>>(emptyMap())
    private val isLoading = MutableStateFlow(true)

    val uiState: StateFlow<AppsUiState> = combine(
        isLoading,
        searchQuery,
        filterMode,
        categoryFilter,
        includeSystemApps,
        installedApps,
        iconsMap,
        usageRepository.observeTodayOverview(),
        usageRepository.observeAppUsageForDays(7),
        rulesRepository.observeAllAppRules(),
        rulesRepository.observeAllCategoryRules(),
        rulesRepository.observeSchedules(),
        preferencesRepository.preferencesFlow
    ) { values ->
        val loading = values[0] as Boolean
        val query = values[1] as String
        val mode = values[2] as AppFilterMode
        val catFilter = values[3] as AppCategory?
        val showSys = values[4] as Boolean
        @Suppress("UNCHECKED_CAST")
        val appsList = values[5] as List<InstalledAppInfo>
        @Suppress("UNCHECKED_CAST")
        val icons = values[6] as Map<String, ImageBitmap?>
        val todayOverview = values[7] as com.dex.dw.data.repository.TodayUsageOverview
        @Suppress("UNCHECKED_CAST")
        val weekUsageRows = values[8] as List<DailyAppUsageEntity>
        @Suppress("UNCHECKED_CAST")
        val appRules = values[9] as List<AppRuleEntity>
        @Suppress("UNCHECKED_CAST")
        val catRules = values[10] as List<CategoryRuleEntity>
        @Suppress("UNCHECKED_CAST")
        val schedules = values[11] as List<ScheduleBlockEntity>
        val prefs = values[12] as com.dex.dw.data.local.DexUserPreferences

        val todayByPkg = todayOverview.allTodayApps.associateBy { it.packageName }
        val weekByPkg = weekUsageRows.groupBy { it.packageName }
            .mapValues { (_, rows) -> rows.sumOf { it.foregroundMillis } }
        val rulesByPkg = appRules.associateBy { it.packageName }
        val now = System.currentTimeMillis()

        val rows = appsList.map { info ->
            val today = todayByPkg[info.packageName]
            AppRowUi(
                info = info,
                icon = icons[info.packageName],
                todayUsageMillis = today?.foregroundMillis ?: 0L,
                todayLaunches = today?.launchCount ?: 0,
                weekUsageMillis = weekByPkg[info.packageName] ?: 0L,
                rule = rulesByPkg[info.packageName]
            )
        }.filter { row ->
            val matchesQuery = query.isBlank() ||
                row.info.appName.contains(query, ignoreCase = true) ||
                row.info.packageName.contains(query, ignoreCase = true)
            val matchesCategory = catFilter == null || row.info.effectiveCategory == catFilter
            val matchesMode = when (mode) {
                AppFilterMode.ALL -> true
                AppFilterMode.BLOCKED -> row.rule?.isBlocked == true ||
                    ((row.rule?.temporaryBlockUntilMillis ?: 0L) > now)
                AppFilterMode.LIMITED -> row.rule?.dailyLimitMinutes != null || row.rule?.weeklyLimitMinutes != null
                AppFilterMode.MINDFUL -> row.rule?.mindfulPauseEnabled == true
            }
            matchesQuery && matchesCategory && matchesMode
        }.sortedWith(
            compareByDescending<AppRowUi> { it.todayUsageMillis }
                .thenBy { it.info.appName.lowercase() }
        )

        AppsUiState(
            isLoading = loading,
            hasUsagePermission = todayOverview.hasUsagePermission,
            accessibilityEnabled = permissionInspector.isAccessibilityServiceEnabled(),
            searchQuery = query,
            filterMode = mode,
            selectedCategoryFilter = catFilter,
            includeSystemApps = showSys,
            apps = rows,
            categoryRules = catRules,
            schedules = schedules,
            defaultMindfulDelaySec = prefs.defaultMindfulDelaySeconds
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppsUiState())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            if (installedApps.value.isEmpty()) {
                isLoading.value = true
            }
            try {
                usageRepository.syncTodayIfStale(minIntervalMs = 30_000L)
                val list = usageRepository.getInstalledAppsWithOverrides(includeSystemApps.value)
                installedApps.value = list

                val existingIcons = iconsMap.value
                val loadedIcons = existingIcons.toMutableMap()
                var changed = false
                for (app in list) {
                    if (!loadedIcons.containsKey(app.packageName)) {
                        loadedIcons[app.packageName] = installedAppsProvider.getAppIcon(app.packageName)
                        changed = true
                    }
                }
                if (changed || existingIcons.isEmpty()) {
                    iconsMap.value = loadedIcons
                }
            } finally {
                isLoading.value = false
            }
        }
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setFilterMode(mode: AppFilterMode) {
        filterMode.value = mode
    }

    fun setCategoryFilter(category: AppCategory?) {
        categoryFilter.value = category
    }

    fun setIncludeSystemApps(include: Boolean) {
        includeSystemApps.value = include
        refresh()
    }

    fun updateAppRule(
        packageName: String,
        customCategory: AppCategory?,
        isBlocked: Boolean,
        dailyLimitMinutes: Int?,
        weeklyLimitMinutes: Int?,
        temporaryBlockUntilMillis: Long?,
        mindfulPauseEnabled: Boolean,
        mindfulDelaySeconds: Int,
        graceMinutes: Int
    ) {
        viewModelScope.launch {
            rulesRepository.saveAppRule(
                AppRuleEntity(
                    packageName = packageName,
                    customCategory = customCategory?.name,
                    isBlocked = isBlocked,
                    dailyLimitMinutes = dailyLimitMinutes?.takeIf { it > 0 },
                    weeklyLimitMinutes = weeklyLimitMinutes?.takeIf { it > 0 },
                    temporaryBlockUntilMillis = temporaryBlockUntilMillis,
                    mindfulPauseEnabled = mindfulPauseEnabled,
                    mindfulDelaySeconds = mindfulDelaySeconds.coerceIn(1, 60),
                    graceMinutes = graceMinutes.coerceIn(1, 60)
                )
            )
            // Refresh installed list so effective category reflects override immediately
            installedApps.value = usageRepository.getInstalledAppsWithOverrides(includeSystemApps.value)
        }
    }

    fun saveCategoryRule(rule: CategoryRuleEntity) {
        viewModelScope.launch {
            rulesRepository.saveCategoryRule(rule)
        }
    }

    fun saveSchedule(schedule: ScheduleBlockEntity) {
        viewModelScope.launch {
            rulesRepository.saveSchedule(schedule)
        }
    }

    fun toggleSchedule(schedule: ScheduleBlockEntity, enabled: Boolean) {
        viewModelScope.launch {
            rulesRepository.saveSchedule(schedule.copy(enabled = enabled))
        }
    }

    fun deleteSchedule(id: Long) {
        viewModelScope.launch {
            rulesRepository.deleteSchedule(id)
        }
    }

    fun openAccessibilitySettings() = permissionInspector.accessibilitySettingsIntent()
    fun openAppInfoSettings() = permissionInspector.appInfoSettingsIntent()
    fun isSideloadedInstall(): Boolean = permissionInspector.inspect().isSideloaded
}

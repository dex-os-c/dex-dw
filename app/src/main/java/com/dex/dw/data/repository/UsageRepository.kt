package com.dex.dw.data.repository

import com.dex.dw.data.local.DexPreferencesRepository
import com.dex.dw.data.local.dao.GamificationDao
import com.dex.dw.data.local.dao.RulesDao
import com.dex.dw.data.local.dao.UsageDao
import com.dex.dw.data.local.entity.DailyAppUsageEntity
import com.dex.dw.data.local.entity.DailyDeviceStatsEntity
import com.dex.dw.data.local.entity.XpTransactionEntity
import com.dex.dw.data.system.InstalledAppsProvider
import com.dex.dw.data.system.PermissionInspector
import com.dex.dw.data.system.UsageStatsReader
import com.dex.dw.domain.gamification.XpPolicy
import com.dex.dw.domain.model.AppCategory
import com.dex.dw.domain.model.InstalledAppInfo
import com.dex.dw.domain.model.MetricValue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId

data class TodayUsageOverview(
    val hasUsagePermission: Boolean,
    val dateKey: String,
    val totalForegroundMillis: Long,
    val dailyGoalMinutes: Int,
    val pickupCount: MetricValue<Int>,
    val topApps: List<DailyAppUsageEntity>,
    val allTodayApps: List<DailyAppUsageEntity>
)

@OptIn(ExperimentalCoroutinesApi::class)
class UsageRepository(
    private val usageDao: UsageDao,
    private val rulesDao: RulesDao,
    private val gamificationDao: GamificationDao,
    private val preferencesRepository: DexPreferencesRepository,
    private val usageStatsReader: UsageStatsReader,
    private val installedAppsProvider: InstalledAppsProvider,
    private val permissionInspector: PermissionInspector
) {

    private val syncMutex = Mutex()
    private val currentDateState = MutableStateFlow(LocalDate.now())

    @Volatile
    private var lastTodaySyncMillis: Long = 0L

    fun refreshCurrentDate(zoneId: ZoneId = ZoneId.systemDefault()) {
        val nowDate = LocalDate.now(zoneId)
        if (currentDateState.value != nowDate) {
            currentDateState.value = nowDate
        }
    }

    /**
     * Throttled today-only sync for DexMonitorService so rapid window switches
     * do not repeatedly scan UsageEvents or thrash Room.
     */
    suspend fun syncTodayIfStale(
        minIntervalMs: Long = 45_000L,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (nowMillis - lastTodaySyncMillis < minIntervalMs) {
            return false
        }
        return syncRecentDays(daysBack = 1, zoneId = zoneId, nowMillis = nowMillis)
    }

    suspend fun syncRecentDays(
        daysBack: Int = 7,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = syncMutex.withLock {
        refreshCurrentDate(zoneId)
        if (!permissionInspector.hasUsageAccess()) return@withLock false

        val prefs = preferencesRepository.snapshot()
        val overrides = rulesDao.getAllAppRules()
            .mapNotNull { rule -> rule.customCategory?.let { rule.packageName to AppCategory.fromString(it) } }
            .toMap()

        val today = LocalDate.now(zoneId)
        for (offset in 0 until daysBack) {
            val targetDate = today.minusDays(offset.toLong())
            val dateKey = targetDate.toString()
            val existingStats = usageDao.getDayStats(dateKey)

            val isPastDay = targetDate.isBefore(today)
            val dayEndMillis = targetDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            if (isPastDay && existingStats != null && existingStats.goalEvaluated && existingStats.syncedAtMillis >= dayEndMillis) {
                continue
            }

            val result = usageStatsReader.readDayUsage(targetDate, zoneId, nowMillis)
            if (result is MetricValue.PermissionRequired) {
                return@withLock false
            }
            if (result is MetricValue.Available) {
                val day = result.value
                val appEntities = day.appSummaries.map { summary ->
                    val category = installedAppsProvider.getAppCategory(
                        packageName = summary.packageName,
                        overrideCategory = overrides[summary.packageName]
                    )
                    DailyAppUsageEntity(
                        dateKey = dateKey,
                        packageName = summary.packageName,
                        foregroundMillis = summary.totalForegroundMillis,
                        launchCount = summary.launchCount,
                        lastUsedMillis = summary.lastUsedMillis,
                        categoryName = category.name
                    )
                }

                // Today always reflects the user's current daily goal; past days retain the goal active then.
                val goalMinutes = if (isPastDay) {
                    existingStats?.dailyGoalMinutes ?: prefs.dailyScreenTimeGoalMinutes
                } else {
                    prefs.dailyScreenTimeGoalMinutes
                }
                val shouldEvaluateGoal = isPastDay && day.totalForegroundMillis > 0L
                val goalMet = shouldEvaluateGoal && day.totalForegroundMillis <= goalMinutes.toLong() * 60_000L

                val statsEntity = DailyDeviceStatsEntity(
                    dateKey = dateKey,
                    totalForegroundMillis = day.totalForegroundMillis,
                    pickupCount = (day.pickupCount as? MetricValue.Available)?.value,
                    pickupsAvailable = day.pickupCount is MetricValue.Available,
                    dailyGoalMinutes = goalMinutes,
                    goalEvaluated = shouldEvaluateGoal || (existingStats?.goalEvaluated == true),
                    goalMet = if (shouldEvaluateGoal) goalMet else (existingStats?.goalMet == true),
                    syncedAtMillis = nowMillis
                )
                usageDao.replaceDayUsage(statsEntity, appEntities)

                if (!isPastDay) {
                    lastTodaySyncMillis = nowMillis
                }

                if (shouldEvaluateGoal && goalMet) {
                    gamificationDao.insertXpIgnore(
                        XpTransactionEntity(
                            amount = XpPolicy.DAILY_GOAL_MET_XP,
                            sourceType = "DAILY_GOAL_MET",
                            referenceKey = "goal_$dateKey",
                            description = "Met daily screen-time goal on $dateKey",
                            timestampMillis = nowMillis,
                            dateKey = dateKey
                        )
                    )
                }
            }
        }
        true
    }

    fun observeTodayOverview(zoneId: ZoneId = ZoneId.systemDefault()): Flow<TodayUsageOverview> {
        refreshCurrentDate(zoneId)
        return currentDateState.flatMapLatest { today ->
            val todayKey = today.toString()
            combine(
                usageDao.observeDayStats(todayKey),
                usageDao.observeAppUsageForDay(todayKey),
                preferencesRepository.preferencesFlow
            ) { stats, apps, prefs ->
                val hasPerm = permissionInspector.hasUsageAccess()
                val pickupValue: MetricValue<Int> = when {
                    !hasPerm -> MetricValue.PermissionRequired
                    stats == null -> MetricValue.Available(0)
                    !stats.pickupsAvailable || stats.pickupCount == null ->
                        MetricValue.Unavailable("Unavailable on this OS")
                    else -> MetricValue.Available(stats.pickupCount)
                }
                TodayUsageOverview(
                    hasUsagePermission = hasPerm,
                    dateKey = todayKey,
                    totalForegroundMillis = stats?.totalForegroundMillis ?: 0L,
                    dailyGoalMinutes = prefs.dailyScreenTimeGoalMinutes,
                    pickupCount = pickupValue,
                    topApps = apps.take(5),
                    allTodayApps = apps
                )
            }
        }
    }

    fun observeStatsForDays(days: Int, zoneId: ZoneId = ZoneId.systemDefault()): Flow<List<DailyDeviceStatsEntity>> {
        refreshCurrentDate(zoneId)
        return currentDateState.flatMapLatest { end ->
            val start = end.minusDays((days - 1).coerceAtLeast(0).toLong())
            usageDao.observeStatsRange(start.toString(), end.toString())
        }
    }

    fun observeAppUsageForDays(days: Int, zoneId: ZoneId = ZoneId.systemDefault()): Flow<List<DailyAppUsageEntity>> {
        refreshCurrentDate(zoneId)
        return currentDateState.flatMapLatest { end ->
            val start = end.minusDays((days - 1).coerceAtLeast(0).toLong())
            usageDao.observeAppUsageRange(start.toString(), end.toString())
        }
    }

    suspend fun getInstalledAppsWithOverrides(includeSystemApps: Boolean = false): List<InstalledAppInfo> {
        val overrides = rulesDao.getAllAppRules()
            .mapNotNull { rule -> rule.customCategory?.let { rule.packageName to AppCategory.fromString(it) } }
            .toMap()
        return installedAppsProvider.getInstalledApps(overrides, includeSystemApps)
    }

    suspend fun getTodayUsageForPackage(packageName: String, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        val todayKey = LocalDate.now(zoneId).toString()
        return usageDao.getPackageUsageInRange(packageName, todayKey, todayKey)
    }

    suspend fun getWeekUsageForPackage(packageName: String, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        val today = LocalDate.now(zoneId)
        val weekStart = today.minusDays(6)
        return usageDao.getPackageUsageInRange(packageName, weekStart.toString(), today.toString())
    }
}

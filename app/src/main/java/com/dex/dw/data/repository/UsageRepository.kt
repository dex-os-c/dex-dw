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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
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

class UsageRepository(
    private val usageDao: UsageDao,
    private val rulesDao: RulesDao,
    private val gamificationDao: GamificationDao,
    private val preferencesRepository: DexPreferencesRepository,
    private val usageStatsReader: UsageStatsReader,
    private val installedAppsProvider: InstalledAppsProvider,
    private val permissionInspector: PermissionInspector
) {

    suspend fun syncRecentDays(
        daysBack: Int = 7,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!permissionInspector.hasUsageAccess()) return false

        val prefs = preferencesRepository.snapshot()
        val overrides = rulesDao.getAllAppRules()
            .mapNotNull { rule -> rule.customCategory?.let { rule.packageName to AppCategory.fromString(it) } }
            .toMap()

        val today = LocalDate.now(zoneId)
        for (offset in 0 until daysBack) {
            val targetDate = today.minusDays(offset.toLong())
            val dateKey = targetDate.toString()
            val existingStats = usageDao.getDayStats(dateKey)

            // For past days already evaluated and synced well after midnight, avoid redundant queries unless missing
            val isPastDay = targetDate.isBefore(today)
            val dayEndMillis = targetDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            if (isPastDay && existingStats != null && existingStats.goalEvaluated && existingStats.syncedAtMillis >= dayEndMillis) {
                continue
            }

            val result = usageStatsReader.readDayUsage(targetDate, zoneId, nowMillis)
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

                val goalMinutes = existingStats?.dailyGoalMinutes ?: prefs.dailyScreenTimeGoalMinutes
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
        return true
    }

    fun observeTodayOverview(zoneId: ZoneId = ZoneId.systemDefault()): Flow<TodayUsageOverview> {
        val todayKey = LocalDate.now(zoneId).toString()
        return combine(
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

    fun observeStatsForDays(days: Int, zoneId: ZoneId = ZoneId.systemDefault()): Flow<List<DailyDeviceStatsEntity>> {
        val end = LocalDate.now(zoneId)
        val start = end.minusDays((days - 1).coerceAtLeast(0).toLong())
        return usageDao.observeStatsRange(start.toString(), end.toString())
    }

    fun observeAppUsageForDays(days: Int, zoneId: ZoneId = ZoneId.systemDefault()): Flow<List<DailyAppUsageEntity>> {
        val end = LocalDate.now(zoneId)
        val start = end.minusDays((days - 1).coerceAtLeast(0).toLong())
        return usageDao.observeAppUsageRange(start.toString(), end.toString())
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

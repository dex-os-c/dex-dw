package com.dex.dw.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.dex.dw.data.local.entity.AchievementEntity
import com.dex.dw.data.local.entity.AppRuleEntity
import com.dex.dw.data.local.entity.CategoryRuleEntity
import com.dex.dw.data.local.entity.ChallengeEntity
import com.dex.dw.data.local.entity.DailyAppUsageEntity
import com.dex.dw.data.local.entity.DailyDeviceStatsEntity
import com.dex.dw.data.local.entity.FocusProfileEntity
import com.dex.dw.data.local.entity.FocusSessionEntity
import com.dex.dw.data.local.entity.InterventionLogEntity
import com.dex.dw.data.local.entity.ScheduleBlockEntity
import com.dex.dw.data.local.entity.XpTransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UsageDao {
    @Upsert
    suspend fun upsertDailyAppUsage(items: List<DailyAppUsageEntity>)

    @Upsert
    suspend fun upsertDailyDeviceStats(stats: DailyDeviceStatsEntity)

    @Query("DELETE FROM daily_app_usage WHERE dateKey = :dateKey")
    suspend fun deleteAppUsageForDay(dateKey: String)

    @Transaction
    suspend fun replaceDayUsage(stats: DailyDeviceStatsEntity, apps: List<DailyAppUsageEntity>) {
        upsertDailyDeviceStats(stats)
        deleteAppUsageForDay(stats.dateKey)
        if (apps.isNotEmpty()) {
            upsertDailyAppUsage(apps)
        }
    }

    @Query("SELECT * FROM daily_device_stats WHERE dateKey = :dateKey")
    fun observeDayStats(dateKey: String): Flow<DailyDeviceStatsEntity?>

    @Query("SELECT * FROM daily_device_stats WHERE dateKey = :dateKey")
    suspend fun getDayStats(dateKey: String): DailyDeviceStatsEntity?

    @Query("SELECT * FROM daily_device_stats WHERE dateKey BETWEEN :startDateKey AND :endDateKey ORDER BY dateKey ASC")
    fun observeStatsRange(startDateKey: String, endDateKey: String): Flow<List<DailyDeviceStatsEntity>>

    @Query("SELECT * FROM daily_device_stats WHERE dateKey BETWEEN :startDateKey AND :endDateKey ORDER BY dateKey ASC")
    suspend fun getStatsRange(startDateKey: String, endDateKey: String): List<DailyDeviceStatsEntity>

    @Query("SELECT * FROM daily_device_stats ORDER BY dateKey DESC")
    suspend fun getAllDeviceStats(): List<DailyDeviceStatsEntity>

    @Query("SELECT * FROM daily_app_usage WHERE dateKey = :dateKey ORDER BY foregroundMillis DESC")
    fun observeAppUsageForDay(dateKey: String): Flow<List<DailyAppUsageEntity>>

    @Query("SELECT * FROM daily_app_usage WHERE dateKey = :dateKey ORDER BY foregroundMillis DESC")
    suspend fun getAppUsageForDay(dateKey: String): List<DailyAppUsageEntity>

    @Query("SELECT * FROM daily_app_usage WHERE dateKey BETWEEN :startDateKey AND :endDateKey")
    fun observeAppUsageRange(startDateKey: String, endDateKey: String): Flow<List<DailyAppUsageEntity>>

    @Query("SELECT * FROM daily_app_usage WHERE dateKey BETWEEN :startDateKey AND :endDateKey")
    suspend fun getAppUsageRange(startDateKey: String, endDateKey: String): List<DailyAppUsageEntity>

    @Query("SELECT * FROM daily_app_usage ORDER BY dateKey DESC, foregroundMillis DESC")
    suspend fun getAllAppUsage(): List<DailyAppUsageEntity>

    @Query("SELECT COALESCE(SUM(foregroundMillis), 0) FROM daily_app_usage WHERE packageName = :packageName AND dateKey BETWEEN :startDateKey AND :endDateKey")
    suspend fun getPackageUsageInRange(packageName: String, startDateKey: String, endDateKey: String): Long

    @Query("UPDATE daily_app_usage SET categoryName = :categoryName WHERE packageName = :packageName")
    suspend fun updateCategoryForPackage(packageName: String, categoryName: String)

    @Query("DELETE FROM daily_app_usage")
    suspend fun clearAllAppUsage()

    @Query("DELETE FROM daily_device_stats")
    suspend fun clearAllDeviceStats()
}

@Dao
interface RulesDao {
    @Upsert
    suspend fun upsertAppRule(rule: AppRuleEntity)

    @Upsert
    suspend fun upsertAppRules(rules: List<AppRuleEntity>)

    @Query("SELECT * FROM app_rules")
    fun observeAllAppRules(): Flow<List<AppRuleEntity>>

    @Query("SELECT * FROM app_rules")
    suspend fun getAllAppRules(): List<AppRuleEntity>

    @Query("SELECT * FROM app_rules WHERE packageName = :packageName")
    suspend fun getAppRule(packageName: String): AppRuleEntity?

    @Upsert
    suspend fun upsertCategoryRule(rule: CategoryRuleEntity)

    @Upsert
    suspend fun upsertCategoryRules(rules: List<CategoryRuleEntity>)

    @Query("SELECT * FROM category_rules")
    fun observeAllCategoryRules(): Flow<List<CategoryRuleEntity>>

    @Query("SELECT * FROM category_rules")
    suspend fun getAllCategoryRules(): List<CategoryRuleEntity>

    @Upsert
    suspend fun upsertSchedule(schedule: ScheduleBlockEntity): Long

    @Upsert
    suspend fun upsertSchedules(schedules: List<ScheduleBlockEntity>)

    @Query("DELETE FROM schedule_blocks WHERE id = :id")
    suspend fun deleteSchedule(id: Long)

    @Query("SELECT * FROM schedule_blocks ORDER BY startMinuteOfDay ASC")
    fun observeSchedules(): Flow<List<ScheduleBlockEntity>>

    @Query("SELECT * FROM schedule_blocks")
    suspend fun getAllSchedules(): List<ScheduleBlockEntity>

    @Query("DELETE FROM app_rules")
    suspend fun clearAppRules()

    @Query("DELETE FROM category_rules")
    suspend fun clearCategoryRules()

    @Query("DELETE FROM schedule_blocks")
    suspend fun clearSchedules()
}

@Dao
interface InterventionDao {
    @Insert
    suspend fun insert(log: InterventionLogEntity): Long

    @Insert
    suspend fun insertAll(logs: List<InterventionLogEntity>)

    @Query("SELECT * FROM intervention_logs ORDER BY timestampMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<InterventionLogEntity>>

    @Query("SELECT * FROM intervention_logs WHERE dateKey = :dateKey ORDER BY timestampMillis DESC")
    suspend fun getForDay(dateKey: String): List<InterventionLogEntity>

    @Query("SELECT COUNT(*) FROM intervention_logs WHERE outcome = 'RETURNED_HOME'")
    fun observeTotalResists(): Flow<Int>

    @Query("SELECT COUNT(*) FROM intervention_logs WHERE outcome = 'RETURNED_HOME'")
    suspend fun getTotalResists(): Int

    @Query("SELECT * FROM intervention_logs ORDER BY timestampMillis DESC")
    suspend fun getAll(): List<InterventionLogEntity>

    @Query("DELETE FROM intervention_logs")
    suspend fun clearAll()
}

@Dao
interface FocusDao {
    @Upsert
    suspend fun upsertProfile(profile: FocusProfileEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProfilesIgnore(profiles: List<FocusProfileEntity>)

    @Query("DELETE FROM focus_profiles WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomProfile(id: String)

    @Query("SELECT * FROM focus_profiles ORDER BY isBuiltIn DESC, name ASC")
    fun observeProfiles(): Flow<List<FocusProfileEntity>>

    @Query("SELECT * FROM focus_profiles")
    suspend fun getAllProfiles(): List<FocusProfileEntity>

    @Query("SELECT * FROM focus_profiles WHERE id = :id")
    suspend fun getProfile(id: String): FocusProfileEntity?

    @Insert
    suspend fun insertSession(session: FocusSessionEntity): Long

    @Upsert
    suspend fun upsertSession(session: FocusSessionEntity)

    @Insert
    suspend fun insertSessions(sessions: List<FocusSessionEntity>)

    @Query("SELECT * FROM focus_sessions WHERE id = :id")
    suspend fun getSession(id: Long): FocusSessionEntity?

    @Query("SELECT * FROM focus_sessions WHERE status IN ('RUNNING', 'PAUSED', 'BREAK') ORDER BY startedAtMillis DESC LIMIT 1")
    fun observeActiveSession(): Flow<FocusSessionEntity?>

    @Query("SELECT * FROM focus_sessions WHERE status IN ('RUNNING', 'PAUSED', 'BREAK') ORDER BY startedAtMillis DESC LIMIT 1")
    suspend fun getActiveSession(): FocusSessionEntity?

    @Query("SELECT * FROM focus_sessions ORDER BY startedAtMillis DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int = 40): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions WHERE dateKey = :dateKey AND status = 'COMPLETED'")
    fun observeCompletedSessionsForDay(dateKey: String): Flow<List<FocusSessionEntity>>

    @Query("SELECT COALESCE(SUM(completedFocusMillis), 0) FROM focus_sessions WHERE dateKey = :dateKey AND status = 'COMPLETED'")
    fun observeFocusMillisForDay(dateKey: String): Flow<Long>

    @Query("SELECT COALESCE(SUM(completedFocusMillis), 0) FROM focus_sessions WHERE status = 'COMPLETED'")
    suspend fun getTotalCompletedFocusMillis(): Long

    @Query("SELECT COUNT(*) FROM focus_sessions WHERE status = 'COMPLETED'")
    suspend fun getTotalCompletedSessionCount(): Int

    @Query("SELECT * FROM focus_sessions ORDER BY startedAtMillis DESC")
    suspend fun getAllSessions(): List<FocusSessionEntity>

    @Query("DELETE FROM focus_sessions")
    suspend fun clearSessions()

    @Query("DELETE FROM focus_profiles WHERE isBuiltIn = 0")
    suspend fun clearCustomProfiles()
}

@Dao
interface ChallengeDao {
    @Insert
    suspend fun insert(challenge: ChallengeEntity): Long

    @Upsert
    suspend fun upsert(challenge: ChallengeEntity)

    @Insert
    suspend fun insertAll(challenges: List<ChallengeEntity>)

    @Query("SELECT * FROM challenges ORDER BY startTimeMillis DESC")
    fun observeAll(): Flow<List<ChallengeEntity>>

    @Query("SELECT * FROM challenges WHERE status = 'ACTIVE' ORDER BY endTimeMillis ASC")
    fun observeActive(): Flow<List<ChallengeEntity>>

    @Query("SELECT * FROM challenges WHERE status = 'ACTIVE'")
    suspend fun getActive(): List<ChallengeEntity>

    @Query("SELECT COUNT(*) FROM challenges WHERE status = 'COMPLETED'")
    suspend fun getCompletedCount(): Int

    @Query("SELECT * FROM challenges ORDER BY startTimeMillis DESC")
    suspend fun getAll(): List<ChallengeEntity>

    @Query("DELETE FROM challenges")
    suspend fun clearAll()
}

@Dao
interface GamificationDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertXpIgnore(tx: XpTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertXpAllIgnore(items: List<XpTransactionEntity>)

    @Query("SELECT COALESCE(SUM(amount), 0) FROM xp_transactions")
    fun observeTotalXp(): Flow<Int>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM xp_transactions")
    suspend fun getTotalXp(): Int

    @Query("SELECT * FROM xp_transactions ORDER BY timestampMillis DESC LIMIT :limit")
    fun observeXpHistory(limit: Int = 50): Flow<List<XpTransactionEntity>>

    @Query("SELECT * FROM xp_transactions ORDER BY timestampMillis DESC")
    suspend fun getAllXpTransactions(): List<XpTransactionEntity>

    @Upsert
    suspend fun upsertAchievements(items: List<AchievementEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAchievementsIgnore(items: List<AchievementEntity>)

    @Query("SELECT * FROM achievements ORDER BY unlocked DESC, targetValue ASC")
    fun observeAchievements(): Flow<List<AchievementEntity>>

    @Query("SELECT * FROM achievements")
    suspend fun getAllAchievements(): List<AchievementEntity>

    @Query("DELETE FROM xp_transactions")
    suspend fun clearXp()

    @Query("DELETE FROM achievements")
    suspend fun clearAchievements()
}

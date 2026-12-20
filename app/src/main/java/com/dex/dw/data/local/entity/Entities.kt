package com.dex.dw.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "daily_app_usage",
    primaryKeys = ["dateKey", "packageName"],
    indices = [
        Index(value = ["dateKey"]),
        Index(value = ["packageName"])
    ]
)
data class DailyAppUsageEntity(
    val dateKey: String,
    val packageName: String,
    val foregroundMillis: Long,
    val launchCount: Int,
    val lastUsedMillis: Long,
    val categoryName: String
)

@Entity(tableName = "daily_device_stats")
data class DailyDeviceStatsEntity(
    @PrimaryKey val dateKey: String,
    val totalForegroundMillis: Long,
    val pickupCount: Int?,
    val pickupsAvailable: Boolean,
    val dailyGoalMinutes: Int,
    val goalEvaluated: Boolean,
    val goalMet: Boolean,
    val syncedAtMillis: Long
)

@Entity(tableName = "app_rules")
data class AppRuleEntity(
    @PrimaryKey val packageName: String,
    val customCategory: String? = null,
    val isBlocked: Boolean = false,
    val dailyLimitMinutes: Int? = null,
    val weeklyLimitMinutes: Int? = null,
    val temporaryBlockUntilMillis: Long? = null,
    val mindfulPauseEnabled: Boolean = false,
    val mindfulDelaySeconds: Int = 5,
    val graceMinutes: Int = 5,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "category_rules")
data class CategoryRuleEntity(
    @PrimaryKey val categoryName: String,
    val isBlocked: Boolean = false,
    val dailyLimitMinutes: Int? = null,
    val mindfulPauseEnabled: Boolean = false,
    val mindfulDelaySeconds: Int = 5
)

@Entity(tableName = "schedule_blocks")
data class ScheduleBlockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val enabled: Boolean = true,
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int,
    val daysOfWeekMask: Int, // Bitmask: Mon=1, Tue=2, Wed=4, Thu=8, Fri=16, Sat=32, Sun=64
    val targetPackagesCsv: String = "",
    val targetCategoriesCsv: String = "",
    val strictMode: Boolean = false
)

@Entity(
    tableName = "intervention_logs",
    indices = [
        Index(value = ["timestampMillis"]),
        Index(value = ["packageName"]),
        Index(value = ["dateKey"])
    ]
)
data class InterventionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val timestampMillis: Long,
    val dateKey: String,
    val delaySeconds: Int,
    val intention: String,
    val outcome: String, // RETURNED_HOME, PROCEEDED, BLOCKED
    val usageAtInterventionMillis: Long
)

@Entity(tableName = "focus_profiles")
data class FocusProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val focusMinutes: Int,
    val breakMinutes: Int,
    val blockedPackagesCsv: String = "",
    val blockedCategoriesCsv: String = "",
    val strictMode: Boolean = false,
    val isBuiltIn: Boolean = false
)

@Entity(
    tableName = "focus_sessions",
    indices = [
        Index(value = ["startedAtMillis"]),
        Index(value = ["dateKey"]),
        Index(value = ["status"])
    ]
)
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: String,
    val profileName: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long? = null,
    val dateKey: String,
    val plannedFocusMillis: Long,
    val completedFocusMillis: Long,
    val status: String, // RUNNING, PAUSED, BREAK, COMPLETED, CANCELLED
    val xpAwarded: Int = 0
)

@Entity(
    tableName = "challenges",
    indices = [Index(value = ["status"]), Index(value = ["startTimeMillis"])]
)
data class ChallengeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val templateKey: String,
    val title: String,
    val description: String,
    val ruleType: String, // PHONE_FREE, CATEGORY_DETOX, APP_DETOX, SCREEN_TIME_CAP, WEEKLY_REDUCTION
    val targetPackagesCsv: String = "",
    val targetCategory: String? = null,
    val targetLimitMinutes: Int = 0,
    val baselineWeeklyMinutes: Long = 0L,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val status: String, // ACTIVE, COMPLETED, FAILED, CANCELLED
    val progressPercent: Int = 0,
    val failureReason: String? = null,
    val xpReward: Int = 50,
    val evaluatedAtMillis: Long = 0L
)

@Entity(
    tableName = "xp_transactions",
    indices = [
        Index(value = ["timestampMillis"]),
        Index(value = ["referenceKey"], unique = true)
    ]
)
data class XpTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Int,
    val sourceType: String, // FOCUS_COMPLETE, MINDFUL_RESIST, CHALLENGE_COMPLETE, DAILY_GOAL_MET
    val referenceKey: String,
    val description: String,
    val timestampMillis: Long,
    val dateKey: String
)

@Entity(tableName = "achievements")
data class AchievementEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val category: String,
    val unlocked: Boolean = false,
    val unlockedAtMillis: Long? = null,
    val currentValue: Int = 0,
    val targetValue: Int = 1
)

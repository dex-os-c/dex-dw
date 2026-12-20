package com.dex.dw.data.repository

import androidx.room.withTransaction
import com.dex.dw.core.designsystem.ThemeMode
import com.dex.dw.data.local.DexDatabase
import com.dex.dw.data.local.DexPreferencesRepository
import com.dex.dw.data.local.DexUserPreferences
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
import com.dex.dw.domain.backup.BackupAchievement
import com.dex.dw.domain.backup.BackupAppRule
import com.dex.dw.domain.backup.BackupCategoryRule
import com.dex.dw.domain.backup.BackupChallenge
import com.dex.dw.domain.backup.BackupCrypto
import com.dex.dw.domain.backup.BackupDailyAppUsage
import com.dex.dw.domain.backup.BackupDailyStats
import com.dex.dw.domain.backup.BackupFocusProfile
import com.dex.dw.domain.backup.BackupFocusSession
import com.dex.dw.domain.backup.BackupInterventionLog
import com.dex.dw.domain.backup.BackupSchedule
import com.dex.dw.domain.backup.BackupXpTx
import com.dex.dw.domain.backup.DexBackupPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BackupRepository(
    private val database: DexDatabase,
    private val preferencesRepository: DexPreferencesRepository,
    private val focusRepository: FocusRepository,
    private val gamificationRepository: GamificationRepository
) {

    suspend fun exportBackup(passphrase: String?): String = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.snapshot()
        val payload = DexBackupPayload(
            createdAtMillis = System.currentTimeMillis(),
            themeMode = prefs.themeMode.name,
            dailyGoalMinutes = prefs.dailyScreenTimeGoalMinutes,
            strictModeEnabled = prefs.strictModeEnabled,
            emergencyAccessEnabled = prefs.emergencyAccessEnabled,
            emergencyPassMinutes = prefs.emergencyPassMinutes,
            emergencyCooldownMinutes = prefs.emergencyCooldownMinutes,
            defaultMindfulDelaySeconds = prefs.defaultMindfulDelaySeconds,
            focusNotificationsEnabled = prefs.focusNotificationsEnabled,
            goalNotificationsEnabled = prefs.goalAlertNotificationsEnabled,
            dailyStats = database.usageDao().getAllDeviceStats().map {
                BackupDailyStats(
                    dateKey = it.dateKey,
                    totalForegroundMillis = it.totalForegroundMillis,
                    pickupCount = it.pickupCount,
                    pickupsAvailable = it.pickupsAvailable,
                    dailyGoalMinutes = it.dailyGoalMinutes,
                    goalEvaluated = it.goalEvaluated,
                    goalMet = it.goalMet,
                    syncedAtMillis = it.syncedAtMillis
                )
            },
            dailyAppUsage = database.usageDao().getAllAppUsage().map {
                BackupDailyAppUsage(
                    dateKey = it.dateKey,
                    packageName = it.packageName,
                    foregroundMillis = it.foregroundMillis,
                    launchCount = it.launchCount,
                    lastUsedMillis = it.lastUsedMillis,
                    categoryName = it.categoryName
                )
            },
            appRules = database.rulesDao().getAllAppRules().map {
                BackupAppRule(
                    packageName = it.packageName,
                    customCategory = it.customCategory,
                    isBlocked = it.isBlocked,
                    dailyLimitMinutes = it.dailyLimitMinutes,
                    weeklyLimitMinutes = it.weeklyLimitMinutes,
                    temporaryBlockUntilMillis = it.temporaryBlockUntilMillis,
                    mindfulPauseEnabled = it.mindfulPauseEnabled,
                    mindfulDelaySeconds = it.mindfulDelaySeconds,
                    graceMinutes = it.graceMinutes,
                    updatedAtMillis = it.updatedAtMillis
                )
            },
            categoryRules = database.rulesDao().getAllCategoryRules().map {
                BackupCategoryRule(
                    categoryName = it.categoryName,
                    isBlocked = it.isBlocked,
                    dailyLimitMinutes = it.dailyLimitMinutes,
                    mindfulPauseEnabled = it.mindfulPauseEnabled,
                    mindfulDelaySeconds = it.mindfulDelaySeconds
                )
            },
            schedules = database.rulesDao().getAllSchedules().map {
                BackupSchedule(
                    name = it.name,
                    enabled = it.enabled,
                    startMinuteOfDay = it.startMinuteOfDay,
                    endMinuteOfDay = it.endMinuteOfDay,
                    daysOfWeekMask = it.daysOfWeekMask,
                    targetPackagesCsv = it.targetPackagesCsv,
                    targetCategoriesCsv = it.targetCategoriesCsv,
                    strictMode = it.strictMode
                )
            },
            focusProfiles = database.focusDao().getAllProfiles().map {
                BackupFocusProfile(
                    id = it.id,
                    name = it.name,
                    focusMinutes = it.focusMinutes,
                    breakMinutes = it.breakMinutes,
                    blockedPackagesCsv = it.blockedPackagesCsv,
                    blockedCategoriesCsv = it.blockedCategoriesCsv,
                    strictMode = it.strictMode,
                    isBuiltIn = it.isBuiltIn
                )
            },
            focusSessions = database.focusDao().getAllSessions().map {
                BackupFocusSession(
                    profileId = it.profileId,
                    profileName = it.profileName,
                    startedAtMillis = it.startedAtMillis,
                    endedAtMillis = it.endedAtMillis,
                    dateKey = it.dateKey,
                    plannedFocusMillis = it.plannedFocusMillis,
                    completedFocusMillis = it.completedFocusMillis,
                    status = it.status,
                    xpAwarded = it.xpAwarded
                )
            },
            challenges = database.challengeDao().getAll().map {
                BackupChallenge(
                    templateKey = it.templateKey,
                    title = it.title,
                    description = it.description,
                    ruleType = it.ruleType,
                    targetPackagesCsv = it.targetPackagesCsv,
                    targetCategory = it.targetCategory,
                    targetLimitMinutes = it.targetLimitMinutes,
                    baselineWeeklyMinutes = it.baselineWeeklyMinutes,
                    startTimeMillis = it.startTimeMillis,
                    endTimeMillis = it.endTimeMillis,
                    status = it.status,
                    progressPercent = it.progressPercent,
                    failureReason = it.failureReason,
                    xpReward = it.xpReward,
                    evaluatedAtMillis = it.evaluatedAtMillis
                )
            },
            interventionLogs = database.interventionDao().getAll().map {
                BackupInterventionLog(
                    packageName = it.packageName,
                    appName = it.appName,
                    timestampMillis = it.timestampMillis,
                    dateKey = it.dateKey,
                    delaySeconds = it.delaySeconds,
                    intention = it.intention,
                    outcome = it.outcome,
                    usageAtInterventionMillis = it.usageAtInterventionMillis
                )
            },
            xpTransactions = database.gamificationDao().getAllXpTransactions().map {
                BackupXpTx(
                    amount = it.amount,
                    sourceType = it.sourceType,
                    referenceKey = it.referenceKey,
                    description = it.description,
                    timestampMillis = it.timestampMillis,
                    dateKey = it.dateKey
                )
            },
            achievements = database.gamificationDao().getAllAchievements().map {
                BackupAchievement(
                    id = it.id,
                    title = it.title,
                    description = it.description,
                    category = it.category,
                    unlocked = it.unlocked,
                    unlockedAtMillis = it.unlockedAtMillis,
                    currentValue = it.currentValue,
                    targetValue = it.targetValue
                )
            }
        )
        BackupCrypto.encode(payload, passphrase)
    }

    suspend fun restoreBackup(serialized: String, passphrase: String?) = withContext(Dispatchers.IO) {
        val payload = BackupCrypto.decode(serialized, passphrase)

        database.withTransaction {
            database.usageDao().clearAllAppUsage()
            database.usageDao().clearAllDeviceStats()
            database.rulesDao().clearAppRules()
            database.rulesDao().clearCategoryRules()
            database.rulesDao().clearSchedules()
            database.focusDao().clearSessions()
            database.focusDao().clearCustomProfiles()
            database.challengeDao().clearAll()
            database.interventionDao().clearAll()
            database.gamificationDao().clearXp()
            database.gamificationDao().clearAchievements()

            payload.dailyStats.forEach {
                database.usageDao().upsertDailyDeviceStats(
                    DailyDeviceStatsEntity(
                        dateKey = it.dateKey,
                        totalForegroundMillis = it.totalForegroundMillis,
                        pickupCount = it.pickupCount,
                        pickupsAvailable = it.pickupsAvailable,
                        dailyGoalMinutes = it.dailyGoalMinutes,
                        goalEvaluated = it.goalEvaluated,
                        goalMet = it.goalMet,
                        syncedAtMillis = it.syncedAtMillis
                    )
                )
            }
            if (payload.dailyAppUsage.isNotEmpty()) {
                database.usageDao().upsertDailyAppUsage(
                    payload.dailyAppUsage.map {
                        DailyAppUsageEntity(
                            dateKey = it.dateKey,
                            packageName = it.packageName,
                            foregroundMillis = it.foregroundMillis,
                            launchCount = it.launchCount,
                            lastUsedMillis = it.lastUsedMillis,
                            categoryName = it.categoryName
                        )
                    }
                )
            }
            if (payload.appRules.isNotEmpty()) {
                database.rulesDao().upsertAppRules(
                    payload.appRules.map {
                        AppRuleEntity(
                            packageName = it.packageName,
                            customCategory = it.customCategory,
                            isBlocked = it.isBlocked,
                            dailyLimitMinutes = it.dailyLimitMinutes,
                            weeklyLimitMinutes = it.weeklyLimitMinutes,
                            temporaryBlockUntilMillis = it.temporaryBlockUntilMillis,
                            mindfulPauseEnabled = it.mindfulPauseEnabled,
                            mindfulDelaySeconds = it.mindfulDelaySeconds,
                            graceMinutes = it.graceMinutes,
                            updatedAtMillis = it.updatedAtMillis
                        )
                    }
                )
            }
            if (payload.categoryRules.isNotEmpty()) {
                database.rulesDao().upsertCategoryRules(
                    payload.categoryRules.map {
                        CategoryRuleEntity(
                            categoryName = it.categoryName,
                            isBlocked = it.isBlocked,
                            dailyLimitMinutes = it.dailyLimitMinutes,
                            mindfulPauseEnabled = it.mindfulPauseEnabled,
                            mindfulDelaySeconds = it.mindfulDelaySeconds
                        )
                    }
                )
            }
            if (payload.schedules.isNotEmpty()) {
                database.rulesDao().upsertSchedules(
                    payload.schedules.map {
                        ScheduleBlockEntity(
                            name = it.name,
                            enabled = it.enabled,
                            startMinuteOfDay = it.startMinuteOfDay,
                            endMinuteOfDay = it.endMinuteOfDay,
                            daysOfWeekMask = it.daysOfWeekMask,
                            targetPackagesCsv = it.targetPackagesCsv,
                            targetCategoriesCsv = it.targetCategoriesCsv,
                            strictMode = it.strictMode
                        )
                    }
                )
            }
            payload.focusProfiles.forEach {
                database.focusDao().upsertProfile(
                    FocusProfileEntity(
                        id = it.id,
                        name = it.name,
                        focusMinutes = it.focusMinutes,
                        breakMinutes = it.breakMinutes,
                        blockedPackagesCsv = it.blockedPackagesCsv,
                        blockedCategoriesCsv = it.blockedCategoriesCsv,
                        strictMode = it.strictMode,
                        isBuiltIn = it.isBuiltIn
                    )
                )
            }
            if (payload.focusSessions.isNotEmpty()) {
                val restoreNow = System.currentTimeMillis()
                database.focusDao().insertSessions(
                    payload.focusSessions.map {
                        val isOrphanedActive = it.status == "RUNNING" || it.status == "PAUSED" || it.status == "BREAK"
                        FocusSessionEntity(
                            profileId = it.profileId,
                            profileName = it.profileName,
                            startedAtMillis = it.startedAtMillis,
                            endedAtMillis = if (isOrphanedActive) (it.endedAtMillis ?: restoreNow) else it.endedAtMillis,
                            dateKey = it.dateKey,
                            plannedFocusMillis = it.plannedFocusMillis,
                            completedFocusMillis = it.completedFocusMillis,
                            status = if (isOrphanedActive) "CANCELLED" else it.status,
                            xpAwarded = it.xpAwarded
                        )
                    }
                )
            }
            if (payload.challenges.isNotEmpty()) {
                database.challengeDao().insertAll(
                    payload.challenges.map {
                        ChallengeEntity(
                            templateKey = it.templateKey,
                            title = it.title,
                            description = it.description,
                            ruleType = it.ruleType,
                            targetPackagesCsv = it.targetPackagesCsv,
                            targetCategory = it.targetCategory,
                            targetLimitMinutes = it.targetLimitMinutes,
                            baselineWeeklyMinutes = it.baselineWeeklyMinutes,
                            startTimeMillis = it.startTimeMillis,
                            endTimeMillis = it.endTimeMillis,
                            status = it.status,
                            progressPercent = it.progressPercent,
                            failureReason = it.failureReason,
                            xpReward = it.xpReward,
                            evaluatedAtMillis = it.evaluatedAtMillis
                        )
                    }
                )
            }
            if (payload.interventionLogs.isNotEmpty()) {
                database.interventionDao().insertAll(
                    payload.interventionLogs.map {
                        InterventionLogEntity(
                            packageName = it.packageName,
                            appName = it.appName,
                            timestampMillis = it.timestampMillis,
                            dateKey = it.dateKey,
                            delaySeconds = it.delaySeconds,
                            intention = it.intention,
                            outcome = it.outcome,
                            usageAtInterventionMillis = it.usageAtInterventionMillis
                        )
                    }
                )
            }
            if (payload.xpTransactions.isNotEmpty()) {
                database.gamificationDao().insertXpAllIgnore(
                    payload.xpTransactions.map {
                        XpTransactionEntity(
                            amount = it.amount,
                            sourceType = it.sourceType,
                            referenceKey = it.referenceKey,
                            description = it.description,
                            timestampMillis = it.timestampMillis,
                            dateKey = it.dateKey
                        )
                    }
                )
            }
            if (payload.achievements.isNotEmpty()) {
                database.gamificationDao().upsertAchievements(
                    payload.achievements.map {
                        AchievementEntity(
                            id = it.id,
                            title = it.title,
                            description = it.description,
                            category = it.category,
                            unlocked = it.unlocked,
                            unlockedAtMillis = it.unlockedAtMillis,
                            currentValue = it.currentValue,
                            targetValue = it.targetValue
                        )
                    }
                )
            }
        }

        preferencesRepository.restorePreferences(
            DexUserPreferences(
                themeMode = runCatching { ThemeMode.valueOf(payload.themeMode) }.getOrDefault(ThemeMode.SYSTEM),
                dailyScreenTimeGoalMinutes = payload.dailyGoalMinutes,
                strictModeEnabled = payload.strictModeEnabled,
                emergencyAccessEnabled = payload.emergencyAccessEnabled,
                emergencyPassMinutes = payload.emergencyPassMinutes,
                emergencyCooldownMinutes = payload.emergencyCooldownMinutes,
                defaultMindfulDelaySeconds = payload.defaultMindfulDelaySeconds,
                focusNotificationsEnabled = payload.focusNotificationsEnabled,
                goalAlertNotificationsEnabled = payload.goalNotificationsEnabled
            )
        )
        focusRepository.ensureBuiltInProfiles()
        gamificationRepository.refreshAchievements()
    }

    suspend fun clearUsageHistory() = withContext(Dispatchers.IO) {
        database.withTransaction {
            database.usageDao().clearAllAppUsage()
            database.usageDao().clearAllDeviceStats()
        }
    }

    suspend fun resetGamificationAndChallenges() = withContext(Dispatchers.IO) {
        database.withTransaction {
            database.gamificationDao().clearXp()
            database.gamificationDao().clearAchievements()
            database.challengeDao().clearAll()
        }
        gamificationRepository.ensureAchievementsSeeded()
    }

    suspend fun wipeAllLocalData() = withContext(Dispatchers.IO) {
        database.withTransaction {
            database.clearAllTables()
        }
        preferencesRepository.resetAll()
        focusRepository.ensureBuiltInProfiles()
        gamificationRepository.ensureAchievementsSeeded()
    }
}

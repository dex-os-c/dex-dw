package com.dex.dw.data.repository

import com.dex.dw.core.util.Formatters
import com.dex.dw.data.local.DexPreferencesRepository
import com.dex.dw.data.local.DexUserPreferences
import com.dex.dw.data.local.dao.FocusDao
import com.dex.dw.data.local.dao.GamificationDao
import com.dex.dw.data.local.dao.InterventionDao
import com.dex.dw.data.local.dao.RulesDao
import com.dex.dw.data.local.dao.UsageDao
import com.dex.dw.data.local.entity.AppRuleEntity
import com.dex.dw.data.local.entity.CategoryRuleEntity
import com.dex.dw.data.local.entity.FocusProfileEntity
import com.dex.dw.data.local.entity.InterventionLogEntity
import com.dex.dw.data.local.entity.ScheduleBlockEntity
import com.dex.dw.data.local.entity.XpTransactionEntity
import com.dex.dw.data.system.InstalledAppsProvider
import com.dex.dw.domain.blocking.BlockingEvaluationInput
import com.dex.dw.domain.blocking.BlockingRuleEvaluator
import com.dex.dw.domain.blocking.ForegroundDecision
import com.dex.dw.domain.gamification.XpPolicy
import com.dex.dw.domain.model.AppCategory
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

class RulesRepository(
    private val rulesDao: RulesDao,
    private val usageDao: UsageDao,
    private val focusDao: FocusDao,
    private val interventionDao: InterventionDao,
    private val gamificationDao: GamificationDao,
    private val preferencesRepository: DexPreferencesRepository,
    private val installedAppsProvider: InstalledAppsProvider
) {

    fun observeAllAppRules(): Flow<List<AppRuleEntity>> = rulesDao.observeAllAppRules()
    fun observeAllCategoryRules(): Flow<List<CategoryRuleEntity>> = rulesDao.observeAllCategoryRules()
    fun observeSchedules(): Flow<List<ScheduleBlockEntity>> = rulesDao.observeSchedules()
    fun observeRecentInterventions(limit: Int = 50): Flow<List<InterventionLogEntity>> =
        interventionDao.observeRecent(limit)

    suspend fun saveAppRule(rule: AppRuleEntity) {
        rulesDao.upsertAppRule(rule.copy(updatedAtMillis = System.currentTimeMillis()))
        val effectiveCategory = installedAppsProvider.getAppCategory(
            packageName = rule.packageName,
            overrideCategory = rule.customCategory?.let { AppCategory.fromString(it) }
        )
        usageDao.updateCategoryForPackage(rule.packageName, effectiveCategory.name)
    }

    suspend fun saveCategoryRule(rule: CategoryRuleEntity) {
        rulesDao.upsertCategoryRule(rule)
    }

    suspend fun saveSchedule(schedule: ScheduleBlockEntity): Long {
        return rulesDao.upsertSchedule(schedule)
    }

    suspend fun deleteSchedule(id: Long) {
        rulesDao.deleteSchedule(id)
    }

    suspend fun setCustomCategory(packageName: String, category: AppCategory?) {
        val existing = rulesDao.getAppRule(packageName) ?: AppRuleEntity(packageName = packageName)
        rulesDao.upsertAppRule(
            existing.copy(
                customCategory = category?.name,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        val effective = installedAppsProvider.getAppCategory(packageName, category)
        usageDao.updateCategoryForPackage(packageName, effective.name)
    }

    suspend fun grantMindfulGrace(
        packageName: String,
        graceMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val until = nowMillis + graceMinutes.coerceIn(1, 60) * 60_000L
        preferencesRepository.recordMindfulGrace(packageName, until, nowMillis)
    }

    suspend fun grantEmergencyPass(
        packageName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val prefs = preferencesRepository.snapshot()
        if (!prefs.emergencyAccessEnabled || prefs.strictModeEnabled) return false
        val cooldownMillis = prefs.emergencyCooldownMinutes.toLong() * 60_000L
        if (prefs.lastEmergencyPassUsedMillis > 0L &&
            nowMillis - prefs.lastEmergencyPassUsedMillis < cooldownMillis
        ) {
            return false
        }
        val until = nowMillis + prefs.emergencyPassMinutes.toLong() * 60_000L
        preferencesRepository.recordEmergencyPassUsed(packageName, nowMillis, until)
        return true
    }

    suspend fun evaluateForegroundApp(
        packageName: String,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ForegroundDecision {
        val appRules = rulesDao.getAllAppRules()
        val appRule = appRules.firstOrNull { it.packageName == packageName }
        val customCat = appRule?.customCategory?.let { AppCategory.fromString(it) }
        val category = installedAppsProvider.getAppCategory(packageName, customCat)
        val catRule = rulesDao.getAllCategoryRules().firstOrNull { it.categoryName == category.name }
        val schedules = rulesDao.getAllSchedules()
        val prefs: DexUserPreferences = preferencesRepository.snapshot()

        val activeFocusSession = focusDao.getActiveSession()
        val activeFocusProfile: FocusProfileEntity? = if (activeFocusSession != null &&
            (activeFocusSession.status == "RUNNING" || activeFocusSession.status == "PAUSED")
        ) {
            focusDao.getProfile(activeFocusSession.profileId)
        } else {
            null
        }

        val today = LocalDate.now(zoneId)
        val todayKey = today.toString()
        val weekStartKey = today.minusDays(6).toString()

        val todayUsage = usageDao.getPackageUsageInRange(packageName, todayKey, todayKey)
        val weekUsage = usageDao.getPackageUsageInRange(packageName, weekStartKey, todayKey)

        return BlockingRuleEvaluator.evaluate(
            BlockingEvaluationInput(
                packageName = packageName,
                appCategory = category,
                nowMillis = nowMillis,
                todayUsageMillis = todayUsage,
                weekUsageMillis = weekUsage,
                appRule = appRule,
                categoryRule = catRule,
                schedules = schedules,
                activeFocusProfile = activeFocusProfile,
                strictModeEnabled = prefs.strictModeEnabled,
                emergencyAccessEnabled = prefs.emergencyAccessEnabled,
                activeEmergencyUntilMillis = prefs.emergencyPassUntilByPackage[packageName] ?: 0L,
                activeMindfulGraceUntilMillis = prefs.mindfulGraceByPackage[packageName] ?: 0L,
                defaultMindfulDelaySeconds = prefs.defaultMindfulDelaySeconds,
                zoneId = zoneId
            )
        )
    }

    suspend fun recordInterventionOutcome(
        packageName: String,
        appName: String,
        delaySeconds: Int,
        intention: String,
        outcome: String,
        usageAtInterventionMillis: Long,
        graceMinutes: Int,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        val dateKey = Formatters.todayDateKey(zoneId)
        interventionDao.insert(
            InterventionLogEntity(
                packageName = packageName,
                appName = appName,
                timestampMillis = nowMillis,
                dateKey = dateKey,
                delaySeconds = delaySeconds,
                intention = intention,
                outcome = outcome,
                usageAtInterventionMillis = usageAtInterventionMillis
            )
        )

        if (outcome == "PROCEEDED") {
            grantMindfulGrace(packageName, graceMinutes, nowMillis)
        } else if (outcome == "RETURNED_HOME") {
            val prefs = preferencesRepository.snapshot()
            val lastAward = prefs.lastMindfulXpByPackage[packageName] ?: 0L
            if (nowMillis - lastAward >= XpPolicy.MINDFUL_RESIST_COOLDOWN_MS) {
                val todayXp = gamificationDao.getAllXpTransactions()
                    .filter { it.dateKey == dateKey && it.sourceType == "MINDFUL_RESIST" }
                    .sumOf { it.amount }
                if (todayXp < XpPolicy.MAX_MINDFUL_XP_PER_DAY) {
                    preferencesRepository.recordMindfulXpAward(
                        packageName = packageName,
                        nowMillis = nowMillis,
                        keepAfterMillis = nowMillis - XpPolicy.MINDFUL_RESIST_COOLDOWN_MS
                    )
                    gamificationDao.insertXpIgnore(
                        XpTransactionEntity(
                            amount = XpPolicy.MINDFUL_RESIST_XP,
                            sourceType = "MINDFUL_RESIST",
                            referenceKey = "resist_${packageName}_${nowMillis / XpPolicy.MINDFUL_RESIST_COOLDOWN_MS}",
                            description = "Returned home instead of opening $appName",
                            timestampMillis = nowMillis,
                            dateKey = dateKey
                        )
                    )
                }
            }
        }
    }
}

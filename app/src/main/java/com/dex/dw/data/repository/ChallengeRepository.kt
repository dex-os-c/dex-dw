package com.dex.dw.data.repository

import com.dex.dw.data.local.DexPreferencesRepository
import com.dex.dw.data.local.dao.ChallengeDao
import com.dex.dw.data.local.dao.GamificationDao
import com.dex.dw.data.local.dao.RulesDao
import com.dex.dw.data.local.dao.UsageDao
import com.dex.dw.data.local.entity.ChallengeEntity
import com.dex.dw.data.local.entity.XpTransactionEntity
import com.dex.dw.data.system.EssentialPackages
import com.dex.dw.data.system.InstalledAppsProvider
import com.dex.dw.data.system.UsageStatsReader
import com.dex.dw.domain.challenges.ChallengeEvaluator
import com.dex.dw.domain.challenges.ChallengeRuleType
import com.dex.dw.domain.challenges.ChallengeStatus
import com.dex.dw.domain.challenges.ChallengeTemplate
import com.dex.dw.domain.model.AppCategory
import com.dex.dw.domain.model.MetricValue
import com.dex.dw.domain.model.UsageSessionSegment
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ChallengeRepository(
    private val challengeDao: ChallengeDao,
    private val usageDao: UsageDao,
    private val rulesDao: RulesDao,
    private val gamificationDao: GamificationDao,
    private val preferencesRepository: DexPreferencesRepository,
    private val usageStatsReader: UsageStatsReader,
    private val installedAppsProvider: InstalledAppsProvider,
    private val essentialPackages: EssentialPackages
) {

    fun observeAllChallenges(): Flow<List<ChallengeEntity>> = challengeDao.observeAll()
    fun observeActiveChallenges(): Flow<List<ChallengeEntity>> = challengeDao.observeActive()

    suspend fun startFromTemplate(
        template: ChallengeTemplate,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ChallengeEntity {
        val (baselineMinutes, usedGoalFallback) = if (template.ruleType == ChallengeRuleType.WEEKLY_REDUCTION) {
            computeWeeklyBaselineMinutes(zoneId)
        } else {
            0L to false
        }

        val description = if (template.ruleType == ChallengeRuleType.WEEKLY_REDUCTION && usedGoalFallback) {
            "Finish 7 days at least 15% below your goal baseline (${baselineMinutes}m/wk; fewer than 3 tracked days available)."
        } else {
            template.description
        }

        val endMillis = nowMillis + template.durationMinutes.toLong() * 60_000L
        val entity = ChallengeEntity(
            templateKey = template.templateKey,
            title = template.title,
            description = description,
            ruleType = template.ruleType.name,
            targetCategory = template.targetCategory?.name,
            targetLimitMinutes = template.targetLimitMinutes,
            baselineWeeklyMinutes = baselineMinutes,
            startTimeMillis = nowMillis,
            endTimeMillis = endMillis,
            status = ChallengeStatus.ACTIVE.name,
            xpReward = template.xpReward,
            evaluatedAtMillis = nowMillis
        )
        val id = challengeDao.insert(entity)
        return entity.copy(id = id)
    }

    suspend fun startCustomChallenge(
        title: String,
        ruleType: ChallengeRuleType,
        durationMinutes: Int,
        targetCategory: AppCategory? = null,
        targetPackages: Set<String> = emptySet(),
        dailyCapMinutes: Int = 120,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ChallengeEntity {
        val safeDuration = durationMinutes.coerceIn(10, 14 * 24 * 60)
        val xp = ((safeDuration / 30).coerceIn(1, 10)) * 25
        val (baseline, usedFallback) = if (ruleType == ChallengeRuleType.WEEKLY_REDUCTION) {
            computeWeeklyBaselineMinutes(zoneId)
        } else {
            0L to false
        }
        val entity = ChallengeEntity(
            templateKey = "custom",
            title = title.trim(),
            description = buildDescription(ruleType, safeDuration, targetCategory, dailyCapMinutes, baseline, usedFallback),
            ruleType = ruleType.name,
            targetPackagesCsv = targetPackages.joinToString(","),
            targetCategory = targetCategory?.name,
            targetLimitMinutes = dailyCapMinutes,
            baselineWeeklyMinutes = baseline,
            startTimeMillis = nowMillis,
            endTimeMillis = nowMillis + safeDuration.toLong() * 60_000L,
            status = ChallengeStatus.ACTIVE.name,
            xpReward = xp,
            evaluatedAtMillis = nowMillis
        )
        val id = challengeDao.insert(entity)
        return entity.copy(id = id)
    }

    suspend fun cancelChallenge(challenge: ChallengeEntity, nowMillis: Long = System.currentTimeMillis()) {
        if (challenge.status == ChallengeStatus.ACTIVE.name) {
            challengeDao.upsert(
                challenge.copy(
                    status = ChallengeStatus.CANCELLED.name,
                    evaluatedAtMillis = nowMillis
                )
            )
        }
    }

    suspend fun evaluateActiveChallenges(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        val active = challengeDao.getActive()
        if (active.isEmpty()) return

        val overrides = rulesDao.getAllAppRules()
            .mapNotNull { rule -> rule.customCategory?.let { rule.packageName to AppCategory.fromString(it) } }
            .toMap()

        val minStart = active.minOf { it.startTimeMillis }
        val startDate = Instant.ofEpochMilli(minStart).atZone(zoneId).toLocalDate()
        val today = LocalDate.now(zoneId)

        val allSessions = mutableListOf<UsageSessionSegment>()
        var cursor = startDate
        while (!cursor.isAfter(today)) {
            val dayResult = usageStatsReader.readDayUsage(cursor, zoneId, nowMillis)
            if (dayResult is MetricValue.Available) {
                allSessions += dayResult.value.sessions
            }
            cursor = cursor.plusDays(1)
        }

        val packagesInSessions = allSessions.map { it.packageName }.toSet()
        val categoryMap = mutableMapOf<String, AppCategory>()
        for (pkg in packagesInSessions) {
            categoryMap[pkg] = installedAppsProvider.getAppCategory(pkg, overrides[pkg])
        }

        val exempt = essentialPackages.exemptPackageSet()

        val dateKey = today.toString()
        for (challenge in active) {
            val windowSessions = allSessions.filter {
                it.endTimeMillis > challenge.startTimeMillis && it.startTimeMillis < minOf(nowMillis, challenge.endTimeMillis)
            }
            val windowForeground = windowSessions
                .filter { it.packageName !in exempt }
                .sumOf { seg ->
                    val s = maxOf(seg.startTimeMillis, challenge.startTimeMillis)
                    val e = minOf(seg.endTimeMillis, minOf(nowMillis, challenge.endTimeMillis))
                    (e - s).coerceAtLeast(0L)
                }

            val updated = ChallengeEvaluator.evaluate(
                challenge = challenge,
                sessionsInWindow = windowSessions,
                packageCategories = categoryMap,
                exemptPackages = exempt,
                totalWindowForegroundMillis = windowForeground,
                nowMillis = nowMillis
            )
            challengeDao.upsert(updated)

            if (updated.status == ChallengeStatus.COMPLETED.name && updated.xpReward > 0) {
                gamificationDao.insertXpIgnore(
                    XpTransactionEntity(
                        amount = updated.xpReward,
                        sourceType = "CHALLENGE_COMPLETE",
                        referenceKey = "challenge_${updated.id}",
                        description = "Completed challenge: ${updated.title}",
                        timestampMillis = nowMillis,
                        dateKey = dateKey
                    )
                )
            }
        }
    }

    private suspend fun computeWeeklyBaselineMinutes(zoneId: ZoneId): Pair<Long, Boolean> {
        val end = LocalDate.now(zoneId).minusDays(1)
        val start = end.minusDays(6)
        val stats = usageDao.getStatsRange(start.toString(), end.toString())
        val trackedMinutes = stats.sumOf { it.totalForegroundMillis } / 60_000L
        return if (trackedMinutes > 0L && stats.size >= 3) {
            ((trackedMinutes * 7L) / stats.size.toLong()) to false
        } else {
            val goal = preferencesRepository.snapshot().dailyScreenTimeGoalMinutes.toLong()
            (goal * 7L) to true
        }
    }

    private fun buildDescription(
        ruleType: ChallengeRuleType,
        durationMinutes: Int,
        targetCategory: AppCategory?,
        dailyCapMinutes: Int,
        baselineWeeklyMinutes: Long = 0L,
        usedGoalFallback: Boolean = false
    ): String = when (ruleType) {
        ChallengeRuleType.PHONE_FREE -> "Avoid non-essential apps for ${durationMinutes}m."
        ChallengeRuleType.CATEGORY_DETOX -> "Avoid ${targetCategory?.displayName ?: "selected"} apps for ${durationMinutes}m."
        ChallengeRuleType.APP_DETOX -> "Avoid selected distracting apps for ${durationMinutes}m."
        ChallengeRuleType.SCREEN_TIME_CAP -> "Keep screen time under ${dailyCapMinutes}m during this window."
        ChallengeRuleType.WEEKLY_REDUCTION -> if (usedGoalFallback) {
            "Reduce weekly screen time by 15% from goal baseline (${baselineWeeklyMinutes}m/wk)."
        } else {
            "Reduce weekly screen time by 15% from tracked baseline (${baselineWeeklyMinutes}m/wk)."
        }
    }
}

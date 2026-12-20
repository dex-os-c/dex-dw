package com.dex.dw.data.repository

import com.dex.dw.data.local.dao.ChallengeDao
import com.dex.dw.data.local.dao.FocusDao
import com.dex.dw.data.local.dao.GamificationDao
import com.dex.dw.data.local.dao.InterventionDao
import com.dex.dw.data.local.dao.UsageDao
import com.dex.dw.data.local.entity.AchievementEntity
import com.dex.dw.data.local.entity.XpTransactionEntity
import com.dex.dw.domain.gamification.AchievementCatalog
import com.dex.dw.domain.gamification.AchievementStatsInput
import com.dex.dw.domain.gamification.DisciplineScoreCalculator
import com.dex.dw.domain.gamification.LevelCalculator
import com.dex.dw.domain.gamification.LevelProgress
import com.dex.dw.domain.gamification.StreakCalculator
import com.dex.dw.domain.gamification.StreakSummary
import com.dex.dw.domain.model.MetricValue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import java.time.LocalDate
import java.time.ZoneId

data class PersonalRecords(
    val longestFocusMinutes: Int,
    val bestDailyStreak: Int,
    val bestFocusStreak: Int,
    val totalFocusMinutes: Int,
    val totalMindfulResists: Int
)

data class GamificationOverview(
    val levelProgress: LevelProgress,
    val streaks: StreakSummary,
    val disciplineScore: MetricValue<Int>,
    val achievements: List<AchievementEntity>,
    val recentXp: List<XpTransactionEntity>,
    val personalRecords: PersonalRecords
)

@OptIn(ExperimentalCoroutinesApi::class)
class GamificationRepository(
    private val gamificationDao: GamificationDao,
    private val usageDao: UsageDao,
    private val focusDao: FocusDao,
    private val interventionDao: InterventionDao,
    private val challengeDao: ChallengeDao
) {

    private val currentDateState = MutableStateFlow(LocalDate.now())

    fun refreshCurrentDate(zoneId: ZoneId = ZoneId.systemDefault()) {
        val nowDate = LocalDate.now(zoneId)
        if (currentDateState.value != nowDate) {
            currentDateState.value = nowDate
        }
    }

    suspend fun ensureAchievementsSeeded() {
        gamificationDao.insertAchievementsIgnore(AchievementCatalog.defaultDefinitions())
    }

    suspend fun refreshAchievements(nowMillis: Long = System.currentTimeMillis(), zoneId: ZoneId = ZoneId.systemDefault()) {
        ensureAchievementsSeeded()
        val existing = gamificationDao.getAllAchievements()
        val completedSessions = focusDao.getTotalCompletedSessionCount()
        val totalFocusMin = (focusDao.getTotalCompletedFocusMillis() / 60_000L).toInt()
        val resists = interventionDao.getTotalResists()
        val completedChallenges = challengeDao.getCompletedCount()
        val totalXp = gamificationDao.getTotalXp()

        val today = LocalDate.now(zoneId)
        val allStats = usageDao.getAllDeviceStats()
        val (_, bestGoalStreak) = StreakCalculator.calculateGoalStreaks(allStats, today)
        val focusDateKeys = focusDao.getAllSessions()
            .filter { it.status == "COMPLETED" }
            .map { it.dateKey }
            .toSet()
        val (_, bestFocusStreak) = StreakCalculator.calculateFocusStreaks(focusDateKeys, today)

        val updated = AchievementCatalog.evaluate(
            existing = existing,
            stats = AchievementStatsInput(
                completedFocusSessions = completedSessions,
                totalFocusMinutes = totalFocusMin,
                mindfulResists = resists,
                bestGoalStreak = bestGoalStreak,
                bestFocusStreak = bestFocusStreak,
                completedChallenges = completedChallenges,
                totalXp = totalXp
            ),
            nowMillis = nowMillis
        )
        gamificationDao.upsertAchievements(updated)
    }

    fun observeOverview(zoneId: ZoneId = ZoneId.systemDefault()): Flow<GamificationOverview> {
        refreshCurrentDate(zoneId)
        return currentDateState.flatMapLatest { today ->
            val start14 = today.minusDays(13).toString()
            val endToday = today.toString()

            combine(
                gamificationDao.observeTotalXp(),
                gamificationDao.observeXpHistory(50),
                gamificationDao.observeAchievements(),
                usageDao.observeStatsRange(start14, endToday),
                focusDao.observeRecentSessions(200),
                interventionDao.observeRecent(200)
            ) { flows ->
                val totalXp = flows[0] as Int
                @Suppress("UNCHECKED_CAST")
                val xpHistory = flows[1] as List<XpTransactionEntity>
                @Suppress("UNCHECKED_CAST")
                val achievements = flows[2] as List<AchievementEntity>
                @Suppress("UNCHECKED_CAST")
                val stats14 = flows[3] as List<com.dex.dw.data.local.entity.DailyDeviceStatsEntity>
                @Suppress("UNCHECKED_CAST")
                val focusSessions = flows[4] as List<com.dex.dw.data.local.entity.FocusSessionEntity>
                @Suppress("UNCHECKED_CAST")
                val interventions = flows[5] as List<com.dex.dw.data.local.entity.InterventionLogEntity>

                val (curGoalStreak, bestGoalStreak) = StreakCalculator.calculateGoalStreaks(stats14, today)
                val completedFocus = focusSessions.filter { it.status == "COMPLETED" }
                val terminatedFocus = focusSessions.filter { it.status == "COMPLETED" || it.status == "CANCELLED" }
                val focusDateKeys = completedFocus.map { it.dateKey }.toSet()
                val (curFocusStreak, bestFocusStreak) = StreakCalculator.calculateFocusStreaks(focusDateKeys, today)

                val evaluatedDays = stats14.filter { it.goalEvaluated }
                val metDays = evaluatedDays.count { it.goalMet }
                val resists = interventions.count { it.outcome == "RETURNED_HOME" }

                val score = DisciplineScoreCalculator.calculate(
                    evaluatedDaysCount = evaluatedDays.size,
                    goalMetDaysCount = metDays,
                    completedFocusSessions = completedFocus.size,
                    totalTerminatedFocusSessions = terminatedFocus.size,
                    mindfulResists = resists,
                    totalInterventions = interventions.size
                )

                val longestFocus = ((completedFocus.maxOfOrNull { it.completedFocusMillis } ?: 0L) / 60_000L).toInt()
                val totalFocusMin = (completedFocus.sumOf { it.completedFocusMillis } / 60_000L).toInt()

                GamificationOverview(
                    levelProgress = LevelCalculator.calculate(totalXp),
                    streaks = StreakSummary(
                        currentDailyGoalStreak = curGoalStreak,
                        bestDailyGoalStreak = bestGoalStreak,
                        currentFocusStreak = curFocusStreak,
                        bestFocusStreak = bestFocusStreak
                    ),
                    disciplineScore = score,
                    achievements = achievements,
                    recentXp = xpHistory,
                    personalRecords = PersonalRecords(
                        longestFocusMinutes = longestFocus,
                        bestDailyStreak = bestGoalStreak,
                        bestFocusStreak = bestFocusStreak,
                        totalFocusMinutes = totalFocusMin,
                        totalMindfulResists = resists
                    )
                )
            }
        }
    }
}

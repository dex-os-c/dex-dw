package com.dex.dw.domain.gamification

import com.dex.dw.data.local.entity.AchievementEntity
import com.dex.dw.data.local.entity.DailyDeviceStatsEntity
import com.dex.dw.domain.model.MetricValue
import java.time.LocalDate
import kotlin.math.roundToInt

data class LevelProgress(
    val level: Int,
    val totalXp: Int,
    val xpIntoCurrentLevel: Int,
    val xpRequiredForNextLevel: Int
) {
    val progressFraction: Float
        get() = if (xpRequiredForNextLevel <= 0) 0f
        else (xpIntoCurrentLevel.toFloat() / xpRequiredForNextLevel.toFloat()).coerceIn(0f, 1f)
}

object LevelCalculator {
    /**
     * Level 1 starts at 0 XP.
     * Advancing from level L to L+1 requires 100 * L XP (100, 200, 300...).
     */
    fun calculate(totalXp: Int): LevelProgress {
        val safeXp = totalXp.coerceAtLeast(0)
        var level = 1
        var remaining = safeXp
        while (true) {
            val needed = level * 100
            if (remaining < needed) {
                return LevelProgress(
                    level = level,
                    totalXp = safeXp,
                    xpIntoCurrentLevel = remaining,
                    xpRequiredForNextLevel = needed
                )
            }
            remaining -= needed
            level++
        }
    }
}

object XpPolicy {
    const val MIN_FOCUS_SECONDS_FOR_XP = 300L
    const val MAX_FOCUS_XP_PER_SESSION = 120
    const val MINDFUL_RESIST_XP = 10
    const val MINDFUL_RESIST_COOLDOWN_MS = 15 * 60 * 1000L
    const val MAX_MINDFUL_XP_PER_DAY = 80
    const val DAILY_GOAL_MET_XP = 40

    fun focusSessionXp(completedMillis: Long): Int {
        val seconds = completedMillis / 1000L
        if (seconds < MIN_FOCUS_SECONDS_FOR_XP) return 0
        val tenMinBlocks = (seconds / 600L).toInt()
        val raw = maxOf(5, tenMinBlocks * 10)
        return raw.coerceAtMost(MAX_FOCUS_XP_PER_SESSION)
    }
}

data class StreakSummary(
    val currentDailyGoalStreak: Int,
    val bestDailyGoalStreak: Int,
    val currentFocusStreak: Int,
    val bestFocusStreak: Int
)

object StreakCalculator {

    fun calculateGoalStreaks(
        evaluatedStats: List<DailyDeviceStatsEntity>,
        today: LocalDate
    ): Pair<Int, Int> {
        val metDates = evaluatedStats
            .filter { it.goalEvaluated && it.goalMet }
            .mapNotNull { runCatching { LocalDate.parse(it.dateKey) }.getOrNull() }
            .toSet()

        if (metDates.isEmpty()) return 0 to 0

        val sorted = metDates.sorted()
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (date in sorted) {
            run = if (prev != null && prev.plusDays(1) == date) run + 1 else 1
            if (run > best) best = run
            prev = date
        }

        // Current streak may anchor at today (if evaluated) or yesterday (since today isn't over yet)
        var current = 0
        var cursor = if (today in metDates) today else today.minusDays(1)
        while (cursor in metDates) {
            current++
            cursor = cursor.minusDays(1)
        }
        return current to best
    }

    fun calculateFocusStreaks(
        completedFocusDateKeys: Set<String>,
        today: LocalDate
    ): Pair<Int, Int> {
        val focusDates = completedFocusDateKeys
            .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            .toSet()
        if (focusDates.isEmpty()) return 0 to 0

        val sorted = focusDates.sorted()
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (date in sorted) {
            run = if (prev != null && prev.plusDays(1) == date) run + 1 else 1
            if (run > best) best = run
            prev = date
        }

        var current = 0
        var cursor = if (today in focusDates) today else today.minusDays(1)
        while (cursor in focusDates) {
            current++
            cursor = cursor.minusDays(1)
        }
        return current to best
    }
}

object DisciplineScoreCalculator {
    fun calculate(
        evaluatedDaysCount: Int,
        goalMetDaysCount: Int,
        completedFocusSessions: Int,
        totalTerminatedFocusSessions: Int,
        mindfulResists: Int,
        totalInterventions: Int
    ): MetricValue<Int> {
        val hasEnoughSignal = evaluatedDaysCount >= 1 ||
            totalTerminatedFocusSessions >= 1 ||
            totalInterventions >= 3
        if (!hasEnoughSignal) {
            return MetricValue.Unavailable("Complete a focus session or 1 tracked day")
        }

        var weightedSum = 0.0
        var totalWeight = 0.0

        if (evaluatedDaysCount > 0) {
            val goalRatio = (goalMetDaysCount.toDouble() / evaluatedDaysCount).coerceIn(0.0, 1.0)
            weightedSum += goalRatio * 40.0
            totalWeight += 40.0
        }
        if (totalTerminatedFocusSessions > 0) {
            val focusRatio = (completedFocusSessions.toDouble() / totalTerminatedFocusSessions).coerceIn(0.0, 1.0)
            weightedSum += focusRatio * 35.0
            totalWeight += 35.0
        }
        if (totalInterventions > 0) {
            val resistRatio = (mindfulResists.toDouble() / totalInterventions).coerceIn(0.0, 1.0)
            weightedSum += resistRatio * 25.0
            totalWeight += 25.0
        }

        if (totalWeight <= 0.0) {
            return MetricValue.Unavailable("Insufficient verified activity")
        }

        val normalized = ((weightedSum / totalWeight) * 100.0).roundToInt().coerceIn(0, 100)
        return MetricValue.Available(normalized)
    }
}

data class AchievementStatsInput(
    val completedFocusSessions: Int,
    val totalFocusMinutes: Int,
    val mindfulResists: Int,
    val bestGoalStreak: Int,
    val bestFocusStreak: Int,
    val completedChallenges: Int,
    val totalXp: Int
)

object AchievementCatalog {

    fun defaultDefinitions(): List<AchievementEntity> = listOf(
        AchievementEntity(
            id = "first_focus",
            title = "First Focus Block",
            description = "Complete your first focus session without cancelling.",
            category = "Focus",
            targetValue = 1
        ),
        AchievementEntity(
            id = "focus_10",
            title = "Deep Rhythm",
            description = "Complete 10 focus sessions.",
            category = "Focus",
            targetValue = 10
        ),
        AchievementEntity(
            id = "focus_hours_10",
            title = "Ten Hours Reclaimed",
            description = "Accumulate 600 minutes of completed focus time.",
            category = "Focus",
            targetValue = 600
        ),
        AchievementEntity(
            id = "mindful_first",
            title = "Intentional Pause",
            description = "Return home from a mindful opening pause.",
            category = "Mindfulness",
            targetValue = 1
        ),
        AchievementEntity(
            id = "mindful_25",
            title = "Impulse Control",
            description = "Choose to return home 25 times during mindful pauses.",
            category = "Mindfulness",
            targetValue = 25
        ),
        AchievementEntity(
            id = "streak_3",
            title = "Three-Day Discipline",
            description = "Stay within your daily screen-time goal for 3 consecutive days.",
            category = "Consistency",
            targetValue = 3
        ),
        AchievementEntity(
            id = "streak_7",
            title = "Full Week Alignment",
            description = "Stay within your daily screen-time goal for 7 consecutive days.",
            category = "Consistency",
            targetValue = 7
        ),
        AchievementEntity(
            id = "challenge_1",
            title = "Detox Finisher",
            description = "Complete your first digital wellbeing challenge.",
            category = "Challenges",
            targetValue = 1
        ),
        AchievementEntity(
            id = "challenge_5",
            title = "Challenge Veteran",
            description = "Complete 5 digital wellbeing challenges.",
            category = "Challenges",
            targetValue = 5
        ),
        AchievementEntity(
            id = "xp_1000",
            title = "1,000 Verified XP",
            description = "Earn 1,000 XP through real focus, goals, and challenges.",
            category = "Progression",
            targetValue = 1000
        )
    )

    fun evaluate(
        existing: List<AchievementEntity>,
        stats: AchievementStatsInput,
        nowMillis: Long
    ): List<AchievementEntity> {
        val byId = existing.associateBy { it.id }
        return defaultDefinitions().map { def ->
            val currentVal = when (def.id) {
                "first_focus", "focus_10" -> stats.completedFocusSessions
                "focus_hours_10" -> stats.totalFocusMinutes
                "mindful_first", "mindful_25" -> stats.mindfulResists
                "streak_3", "streak_7" -> maxOf(stats.bestGoalStreak, stats.bestFocusStreak)
                "challenge_1", "challenge_5" -> stats.completedChallenges
                "xp_1000" -> stats.totalXp
                else -> 0
            }
            val prev = byId[def.id]
            val isNowUnlocked = (prev?.unlocked == true) || currentVal >= def.targetValue
            def.copy(
                unlocked = isNowUnlocked,
                unlockedAtMillis = if (isNowUnlocked) (prev?.unlockedAtMillis ?: nowMillis) else null,
                currentValue = currentVal.coerceAtMost(def.targetValue)
            )
        }
    }
}

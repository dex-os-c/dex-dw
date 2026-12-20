package com.dex.dw.domain

import com.dex.dw.data.local.entity.DailyDeviceStatsEntity
import com.dex.dw.domain.gamification.AchievementCatalog
import com.dex.dw.domain.gamification.AchievementStatsInput
import com.dex.dw.domain.gamification.DisciplineScoreCalculator
import com.dex.dw.domain.gamification.LevelCalculator
import com.dex.dw.domain.gamification.StreakCalculator
import com.dex.dw.domain.gamification.XpPolicy
import com.dex.dw.domain.model.MetricValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GamificationEngineTest {

    @Test
    fun `level progression scales correctly`() {
        val l1 = LevelCalculator.calculate(0)
        assertEquals(1, l1.level)
        assertEquals(100, l1.xpRequiredForNextLevel)

        val l2 = LevelCalculator.calculate(100)
        assertEquals(2, l2.level)
        assertEquals(0, l2.xpIntoCurrentLevel)
        assertEquals(200, l2.xpRequiredForNextLevel)

        val l3 = LevelCalculator.calculate(350)
        assertEquals(3, l3.level)
        assertEquals(50, l3.xpIntoCurrentLevel)
        assertEquals(300, l3.xpRequiredForNextLevel)
    }

    @Test
    fun `xp policy denies short focus sessions and caps extreme lengths`() {
        assertEquals(0, XpPolicy.focusSessionXp(120_000L))
        assertEquals(20, XpPolicy.focusSessionXp(25 * 60_000L))
        assertEquals(XpPolicy.MAX_FOCUS_XP_PER_SESSION, XpPolicy.focusSessionXp(300 * 60_000L))
    }

    @Test
    fun `streak calculator anchors at yesterday when today not yet evaluated`() {
        val today = LocalDate.of(2026, 12, 20)
        val stats = listOf(1, 2, 3).map { d ->
            DailyDeviceStatsEntity(
                dateKey = today.minusDays(d.toLong()).toString(),
                totalForegroundMillis = 60 * 60_000L,
                pickupCount = 10,
                pickupsAvailable = true,
                dailyGoalMinutes = 120,
                goalEvaluated = true,
                goalMet = true,
                syncedAtMillis = 0L
            )
        }
        val (current, best) = StreakCalculator.calculateGoalStreaks(stats, today)
        assertEquals(3, current)
        assertEquals(3, best)
    }

    @Test
    fun `discipline score is unavailable without verified activity`() {
        val score = DisciplineScoreCalculator.calculate(0, 0, 0, 0, 0, 0)
        assertTrue(score is MetricValue.Unavailable)

        val valid = DisciplineScoreCalculator.calculate(2, 2, 3, 4, 2, 4)
        assertTrue(valid is MetricValue.Available)
        assertEquals(79, (valid as MetricValue.Available).value)
    }

    @Test
    fun `achievements unlock only when threshold reached`() {
        val defs = AchievementCatalog.defaultDefinitions()
        val evaluated = AchievementCatalog.evaluate(
            existing = defs,
            stats = AchievementStatsInput(
                completedFocusSessions = 1,
                totalFocusMinutes = 25,
                mindfulResists = 0,
                bestGoalStreak = 0,
                bestFocusStreak = 1,
                completedChallenges = 0,
                totalXp = 20
            ),
            nowMillis = 1234L
        )
        assertTrue(evaluated.first { it.id == "first_focus" }.unlocked)
        assertFalse(evaluated.first { it.id == "focus_10" }.unlocked)
        assertFalse(evaluated.first { it.id == "mindful_first" }.unlocked)
    }
}

package com.dex.dw.domain

import com.dex.dw.data.local.entity.AppRuleEntity
import com.dex.dw.data.local.entity.CategoryRuleEntity
import com.dex.dw.data.local.entity.FocusProfileEntity
import com.dex.dw.data.local.entity.ScheduleBlockEntity
import com.dex.dw.domain.blocking.BlockReason
import com.dex.dw.domain.blocking.BlockingEvaluationInput
import com.dex.dw.domain.blocking.BlockingRuleEvaluator
import com.dex.dw.domain.blocking.ForegroundDecision
import com.dex.dw.domain.blocking.ScheduleMatcher
import com.dex.dw.domain.model.AppCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class BlockingRuleEvaluatorTest {

    private val zone = ZoneOffset.UTC
    private val now = LocalDateTime.of(2026, 12, 21, 10, 0).toInstant(zone).toEpochMilli()

    private fun baseInput(
        todayUsageMillis: Long = 0L,
        weekUsageMillis: Long = 0L,
        appRule: AppRuleEntity? = null,
        categoryRule: CategoryRuleEntity? = null,
        schedules: List<ScheduleBlockEntity> = emptyList(),
        focus: FocusProfileEntity? = null,
        strictMode: Boolean = false,
        emergencyUntil: Long = 0L,
        graceUntil: Long = 0L
    ) = BlockingEvaluationInput(
        packageName = "com.example.social",
        appCategory = AppCategory.SOCIAL,
        nowMillis = now,
        todayUsageMillis = todayUsageMillis,
        weekUsageMillis = weekUsageMillis,
        appRule = appRule,
        categoryRule = categoryRule,
        schedules = schedules,
        activeFocusProfile = focus,
        strictModeEnabled = strictMode,
        emergencyAccessEnabled = true,
        activeEmergencyUntilMillis = emergencyUntil,
        activeMindfulGraceUntilMillis = graceUntil,
        defaultMindfulDelaySeconds = 5,
        zoneId = zone
    )

    @Test
    fun `blocks during active focus session even with emergency pass when strict`() {
        val focus = FocusProfileEntity(
            id = "deep",
            name = "Deep Work",
            focusMinutes = 50,
            breakMinutes = 10,
            blockedCategoriesCsv = AppCategory.SOCIAL.name,
            strictMode = true
        )
        val decision = BlockingRuleEvaluator.evaluate(
            baseInput(focus = focus, emergencyUntil = now + 60_000L)
        )
        assertTrue(decision is ForegroundDecision.Block)
        assertEquals(BlockReason.FOCUS_SESSION, (decision as ForegroundDecision.Block).reason)
        assertTrue(decision.strictMode)
        assertFalse(decision.emergencyAllowed)
    }

    @Test
    fun `overnight schedule matches late night and early morning`() {
        val schedule = ScheduleBlockEntity(
            name = "Bedtime",
            enabled = true,
            startMinuteOfDay = 22 * 60,
            endMinuteOfDay = 7 * 60,
            daysOfWeekMask = 127,
            targetCategoriesCsv = AppCategory.SOCIAL.name
        )
        assertTrue(ScheduleMatcher.isActiveAt(schedule, LocalDateTime.of(2026, 12, 21, 23, 30)))
        assertTrue(ScheduleMatcher.isActiveAt(schedule, LocalDateTime.of(2026, 12, 22, 6, 15)))
        assertFalse(ScheduleMatcher.isActiveAt(schedule, LocalDateTime.of(2026, 12, 22, 12, 0)))
    }

    @Test
    fun `blocks when daily limit reached and triggers mindful pause before limit`() {
        val rule = AppRuleEntity(
            packageName = "com.example.social",
            dailyLimitMinutes = 30,
            mindfulPauseEnabled = true,
            mindfulDelaySeconds = 10,
            graceMinutes = 5
        )
        val beforeLimit = BlockingRuleEvaluator.evaluate(
            baseInput(todayUsageMillis = 10 * 60_000L, appRule = rule)
        )
        assertTrue(beforeLimit is ForegroundDecision.MindfulIntervention)
        assertEquals(10, (beforeLimit as ForegroundDecision.MindfulIntervention).delaySeconds)

        val insideGrace = BlockingRuleEvaluator.evaluate(
            baseInput(todayUsageMillis = 10 * 60_000L, appRule = rule, graceUntil = now + 60_000L)
        )
        assertEquals(ForegroundDecision.Allow, insideGrace)

        val atLimit = BlockingRuleEvaluator.evaluate(
            baseInput(todayUsageMillis = 30 * 60_000L, appRule = rule)
        )
        assertTrue(atLimit is ForegroundDecision.Block)
        assertEquals(BlockReason.DAILY_LIMIT_REACHED, (atLimit as ForegroundDecision.Block).reason)
    }

    @Test
    fun `blocks when weekly limit reached`() {
        val rule = AppRuleEntity(
            packageName = "com.example.social",
            weeklyLimitMinutes = 120
        )
        val decision = BlockingRuleEvaluator.evaluate(
            baseInput(weekUsageMillis = 125 * 60_000L, appRule = rule)
        )
        assertTrue(decision is ForegroundDecision.Block)
        assertEquals(BlockReason.WEEKLY_LIMIT_REACHED, (decision as ForegroundDecision.Block).reason)
    }

    @Test
    fun `temporary block detail includes formatted expiry timestamp`() {
        val rule = AppRuleEntity(
            packageName = "com.example.social",
            temporaryBlockUntilMillis = now + 30 * 60_000L
        )
        val decision = BlockingRuleEvaluator.evaluate(baseInput(appRule = rule))
        assertTrue(decision is ForegroundDecision.Block)
        val block = decision as ForegroundDecision.Block
        assertEquals(BlockReason.TEMPORARY_BLOCK, block.reason)
        assertTrue(block.detail.contains("10:30"))
    }
}

package com.dex.dw.domain

import com.dex.dw.data.local.entity.ChallengeEntity
import com.dex.dw.domain.challenges.ChallengeEvaluator
import com.dex.dw.domain.challenges.ChallengeRuleType
import com.dex.dw.domain.challenges.ChallengeStatus
import com.dex.dw.domain.model.AppCategory
import com.dex.dw.domain.model.UsageSessionSegment
import org.junit.Assert.assertEquals
import org.junit.Test

class ChallengeEvaluatorTest {

    @Test
    fun `phone free challenge completes cleanly when no sessions violate window`() {
        val challenge = ChallengeEntity(
            templateKey = "phone_free_30",
            title = "30m Phone Free",
            description = "",
            ruleType = ChallengeRuleType.PHONE_FREE.name,
            startTimeMillis = 1_000_000L,
            endTimeMillis = 1_000_000L + 30 * 60_000L,
            status = ChallengeStatus.ACTIVE.name
        )
        val result = ChallengeEvaluator.evaluate(
            challenge = challenge,
            sessionsInWindow = emptyList(),
            packageCategories = emptyMap(),
            exemptPackages = setOf("com.android.launcher3"),
            totalWindowForegroundMillis = 0L,
            nowMillis = challenge.endTimeMillis + 1_000L
        )
        assertEquals(ChallengeStatus.COMPLETED.name, result.status)
        assertEquals(100, result.progressPercent)
    }

    @Test
    fun `category detox challenge fails when target category used beyond tolerance`() {
        val start = 1_000_000L
        val challenge = ChallengeEntity(
            templateKey = "social_detox_60",
            title = "Social Detox",
            description = "",
            ruleType = ChallengeRuleType.CATEGORY_DETOX.name,
            targetCategory = AppCategory.SOCIAL.name,
            startTimeMillis = start,
            endTimeMillis = start + 60 * 60_000L,
            status = ChallengeStatus.ACTIVE.name
        )
        val sessions = listOf(
            UsageSessionSegment("com.example.social", start + 60_000L, start + 120_000L, "2026-12-20")
        )
        val result = ChallengeEvaluator.evaluate(
            challenge = challenge,
            sessionsInWindow = sessions,
            packageCategories = mapOf("com.example.social" to AppCategory.SOCIAL),
            exemptPackages = emptySet(),
            totalWindowForegroundMillis = 60_000L,
            nowMillis = start + 180_000L
        )
        assertEquals(ChallengeStatus.FAILED.name, result.status)
    }

    @Test
    fun `weekly reduction fails when exceeding 85 percent baseline`() {
        val start = 1_000_000L
        val challenge = ChallengeEntity(
            templateKey = "weekly_reduction",
            title = "Weekly Reduction",
            description = "",
            ruleType = ChallengeRuleType.WEEKLY_REDUCTION.name,
            baselineWeeklyMinutes = 1000L,
            startTimeMillis = start,
            endTimeMillis = start + 7 * 24 * 60 * 60_000L,
            status = ChallengeStatus.ACTIVE.name
        )
        val result = ChallengeEvaluator.evaluate(
            challenge = challenge,
            sessionsInWindow = emptyList(),
            packageCategories = emptyMap(),
            exemptPackages = emptySet(),
            totalWindowForegroundMillis = 900 * 60_000L,
            nowMillis = start + 4 * 24 * 60 * 60_000L
        )
        assertEquals(ChallengeStatus.FAILED.name, result.status)
    }
}

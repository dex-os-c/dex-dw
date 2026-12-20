package com.dex.dw.domain.challenges

import com.dex.dw.data.local.entity.ChallengeEntity
import com.dex.dw.domain.model.AppCategory
import com.dex.dw.domain.model.UsageSessionSegment

enum class ChallengeRuleType {
    PHONE_FREE,
    CATEGORY_DETOX,
    APP_DETOX,
    SCREEN_TIME_CAP,
    WEEKLY_REDUCTION
}

enum class ChallengeStatus {
    ACTIVE,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class ChallengeTemplate(
    val templateKey: String,
    val title: String,
    val description: String,
    val ruleType: ChallengeRuleType,
    val durationMinutes: Int,
    val targetCategory: AppCategory? = null,
    val targetLimitMinutes: Int = 0,
    val xpReward: Int
)

object ChallengeTemplates {
    val builtIn: List<ChallengeTemplate> = listOf(
        ChallengeTemplate(
            templateKey = "phone_free_30",
            title = "30-Minute Phone-Free",
            description = "Keep non-essential apps closed for 30 consecutive minutes.",
            ruleType = ChallengeRuleType.PHONE_FREE,
            durationMinutes = 30,
            xpReward = 40
        ),
        ChallengeTemplate(
            templateKey = "social_detox_60",
            title = "1-Hour Social Detox",
            description = "Zero Social category app launches for 60 minutes.",
            ruleType = ChallengeRuleType.CATEGORY_DETOX,
            durationMinutes = 60,
            targetCategory = AppCategory.SOCIAL,
            xpReward = 60
        ),
        ChallengeTemplate(
            templateKey = "morning_no_phone",
            title = "Morning No-Phone (2h)",
            description = "Stay off non-essential apps for a 2-hour morning block.",
            ruleType = ChallengeRuleType.PHONE_FREE,
            durationMinutes = 120,
            xpReward = 90
        ),
        ChallengeTemplate(
            templateKey = "bedtime_detox",
            title = "Bedtime Wind-Down (8h)",
            description = "Avoid screen usage overnight for 8 hours.",
            ruleType = ChallengeRuleType.PHONE_FREE,
            durationMinutes = 480,
            xpReward = 120
        ),
        ChallengeTemplate(
            templateKey = "weekly_reduction",
            title = "Weekly 15% Reduction",
            description = "Finish the next 7 days at least 15% below your baseline.",
            ruleType = ChallengeRuleType.WEEKLY_REDUCTION,
            durationMinutes = 7 * 24 * 60,
            xpReward = 180
        )
    )
}

object ChallengeEvaluator {

    private const val VIOLATION_TOLERANCE_MS = 15_000L

    fun evaluate(
        challenge: ChallengeEntity,
        sessionsInWindow: List<UsageSessionSegment>,
        packageCategories: Map<String, AppCategory>,
        exemptPackages: Set<String>,
        totalWindowForegroundMillis: Long,
        nowMillis: Long
    ): ChallengeEntity {
        if (challenge.status != ChallengeStatus.ACTIVE.name) return challenge

        val start = challenge.startTimeMillis
        val end = challenge.endTimeMillis
        val duration = (end - start).coerceAtLeast(1L)
        val elapsed = (minOf(nowMillis, end) - start).coerceAtLeast(0L)
        val timeProgress = ((elapsed.toDouble() / duration.toDouble()) * 100.0).toInt().coerceIn(0, 100)

        val ruleType = runCatching { ChallengeRuleType.valueOf(challenge.ruleType) }
            .getOrDefault(ChallengeRuleType.PHONE_FREE)

        val relevantSessions = sessionsInWindow.filter { seg ->
            seg.endTimeMillis > start &&
                seg.startTimeMillis < minOf(nowMillis, end) &&
                seg.packageName !in exemptPackages
        }

        when (ruleType) {
            ChallengeRuleType.PHONE_FREE -> {
                val violation = relevantSessions.firstOrNull { seg ->
                    val overlap = minOf(seg.endTimeMillis, nowMillis) - maxOf(seg.startTimeMillis, start)
                    overlap >= VIOLATION_TOLERANCE_MS
                }
                if (violation != null) {
                    return challenge.copy(
                        status = ChallengeStatus.FAILED.name,
                        progressPercent = timeProgress,
                        failureReason = "Used ${violation.packageName} during phone-free window.",
                        evaluatedAtMillis = nowMillis
                    )
                }
                return if (nowMillis >= end) {
                    challenge.copy(
                        status = ChallengeStatus.COMPLETED.name,
                        progressPercent = 100,
                        evaluatedAtMillis = nowMillis
                    )
                } else {
                    challenge.copy(progressPercent = timeProgress, evaluatedAtMillis = nowMillis)
                }
            }

            ChallengeRuleType.CATEGORY_DETOX -> {
                val targetCat = AppCategory.fromString(challenge.targetCategory)
                val violation = relevantSessions.firstOrNull { seg ->
                    val cat = packageCategories[seg.packageName] ?: AppCategory.OTHER
                    val overlap = minOf(seg.endTimeMillis, nowMillis) - maxOf(seg.startTimeMillis, start)
                    cat == targetCat && overlap >= VIOLATION_TOLERANCE_MS
                }
                if (violation != null) {
                    return challenge.copy(
                        status = ChallengeStatus.FAILED.name,
                        progressPercent = timeProgress,
                        failureReason = "Opened ${targetCat.displayName} app (${violation.packageName}).",
                        evaluatedAtMillis = nowMillis
                    )
                }
                return if (nowMillis >= end) {
                    challenge.copy(
                        status = ChallengeStatus.COMPLETED.name,
                        progressPercent = 100,
                        evaluatedAtMillis = nowMillis
                    )
                } else {
                    challenge.copy(progressPercent = timeProgress, evaluatedAtMillis = nowMillis)
                }
            }

            ChallengeRuleType.APP_DETOX -> {
                val targets = challenge.targetPackagesCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                val violation = relevantSessions.firstOrNull { seg ->
                    val overlap = minOf(seg.endTimeMillis, nowMillis) - maxOf(seg.startTimeMillis, start)
                    seg.packageName in targets && overlap >= VIOLATION_TOLERANCE_MS
                }
                if (violation != null) {
                    return challenge.copy(
                        status = ChallengeStatus.FAILED.name,
                        progressPercent = timeProgress,
                        failureReason = "Opened restricted app (${violation.packageName}).",
                        evaluatedAtMillis = nowMillis
                    )
                }
                return if (nowMillis >= end) {
                    challenge.copy(
                        status = ChallengeStatus.COMPLETED.name,
                        progressPercent = 100,
                        evaluatedAtMillis = nowMillis
                    )
                } else {
                    challenge.copy(progressPercent = timeProgress, evaluatedAtMillis = nowMillis)
                }
            }

            ChallengeRuleType.SCREEN_TIME_CAP -> {
                val capMillis = challenge.targetLimitMinutes.toLong() * 60_000L
                if (capMillis > 0L && totalWindowForegroundMillis > capMillis) {
                    return challenge.copy(
                        status = ChallengeStatus.FAILED.name,
                        progressPercent = timeProgress,
                        failureReason = "Exceeded ${challenge.targetLimitMinutes}m screen-time cap.",
                        evaluatedAtMillis = nowMillis
                    )
                }
                return if (nowMillis >= end) {
                    challenge.copy(
                        status = ChallengeStatus.COMPLETED.name,
                        progressPercent = 100,
                        evaluatedAtMillis = nowMillis
                    )
                } else {
                    challenge.copy(progressPercent = timeProgress, evaluatedAtMillis = nowMillis)
                }
            }

            ChallengeRuleType.WEEKLY_REDUCTION -> {
                val targetAllowedMillis = (challenge.baselineWeeklyMinutes * 0.85).toLong() * 60_000L
                if (targetAllowedMillis > 0L && totalWindowForegroundMillis > targetAllowedMillis) {
                    return challenge.copy(
                        status = ChallengeStatus.FAILED.name,
                        progressPercent = timeProgress,
                        failureReason = "Exceeded 85% of baseline weekly usage.",
                        evaluatedAtMillis = nowMillis
                    )
                }
                return if (nowMillis >= end) {
                    challenge.copy(
                        status = ChallengeStatus.COMPLETED.name,
                        progressPercent = 100,
                        evaluatedAtMillis = nowMillis
                    )
                } else {
                    challenge.copy(progressPercent = timeProgress, evaluatedAtMillis = nowMillis)
                }
            }
        }
    }
}

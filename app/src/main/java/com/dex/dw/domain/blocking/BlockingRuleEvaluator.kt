package com.dex.dw.domain.blocking

import com.dex.dw.core.util.Formatters
import com.dex.dw.data.local.entity.AppRuleEntity
import com.dex.dw.data.local.entity.CategoryRuleEntity
import com.dex.dw.data.local.entity.FocusProfileEntity
import com.dex.dw.data.local.entity.ScheduleBlockEntity
import com.dex.dw.domain.model.AppCategory
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

enum class BlockReason {
    FOCUS_SESSION,
    SCHEDULE,
    MANUAL_APP_BLOCK,
    MANUAL_CATEGORY_BLOCK,
    TEMPORARY_BLOCK,
    DAILY_LIMIT_REACHED,
    WEEKLY_LIMIT_REACHED
}

sealed interface ForegroundDecision {
    data object Allow : ForegroundDecision

    data class Block(
        val reason: BlockReason,
        val title: String,
        val detail: String,
        val strictMode: Boolean,
        val emergencyAllowed: Boolean
    ) : ForegroundDecision

    data class MindfulIntervention(
        val delaySeconds: Int,
        val graceMinutes: Int
    ) : ForegroundDecision
}

data class BlockingEvaluationInput(
    val packageName: String,
    val appCategory: AppCategory,
    val nowMillis: Long,
    val todayUsageMillis: Long,
    val weekUsageMillis: Long,
    val appRule: AppRuleEntity?,
    val categoryRule: CategoryRuleEntity?,
    val schedules: List<ScheduleBlockEntity>,
    val activeFocusProfile: FocusProfileEntity?,
    val strictModeEnabled: Boolean,
    val emergencyAccessEnabled: Boolean,
    val activeEmergencyUntilMillis: Long,
    val activeMindfulGraceUntilMillis: Long,
    val defaultMindfulDelaySeconds: Int,
    val zoneId: ZoneId = ZoneId.systemDefault()
)

object ScheduleMatcher {
    fun dayBit(dayOfWeek: DayOfWeek): Int = when (dayOfWeek) {
        DayOfWeek.MONDAY -> 1
        DayOfWeek.TUESDAY -> 2
        DayOfWeek.WEDNESDAY -> 4
        DayOfWeek.THURSDAY -> 8
        DayOfWeek.FRIDAY -> 16
        DayOfWeek.SATURDAY -> 32
        DayOfWeek.SUNDAY -> 64
    }

    fun isActiveAt(schedule: ScheduleBlockEntity, dateTime: LocalDateTime): Boolean {
        if (!schedule.enabled) return false
        val minute = dateTime.hour * 60 + dateTime.minute
        val start = schedule.startMinuteOfDay
        val end = schedule.endMinuteOfDay
        val mask = schedule.daysOfWeekMask

        if (start == end) {
            return (mask and dayBit(dateTime.dayOfWeek)) != 0
        }

        return if (start < end) {
            // Same-day schedule e.g. 09:00 -> 17:00
            (mask and dayBit(dateTime.dayOfWeek)) != 0 && minute in start until end
        } else {
            // Overnight schedule e.g. 22:00 -> 07:00
            val todayActive = (mask and dayBit(dateTime.dayOfWeek)) != 0 && minute >= start
            val yesterday = dateTime.dayOfWeek.minus(1)
            val overnightFromYesterday = (mask and dayBit(yesterday)) != 0 && minute < end
            todayActive || overnightFromYesterday
        }
    }

    fun csvContains(csv: String, value: String): Boolean {
        if (csv.isBlank()) return false
        return csv.split(',').any { it.trim().equals(value, ignoreCase = false) }
    }
}

object BlockingRuleEvaluator {

    fun evaluate(input: BlockingEvaluationInput): ForegroundDecision {
        val hasEmergencyPass = input.activeEmergencyUntilMillis > input.nowMillis && !input.strictModeEnabled
        val localDateTime = Instant.ofEpochMilli(input.nowMillis).atZone(input.zoneId).toLocalDateTime()

        // 1. Active Focus session block
        val focus = input.activeFocusProfile
        if (focus != null) {
            val matchesFocus = ScheduleMatcher.csvContains(focus.blockedPackagesCsv, input.packageName) ||
                ScheduleMatcher.csvContains(focus.blockedCategoriesCsv, input.appCategory.name)
            if (matchesFocus) {
                val effectiveStrict = input.strictModeEnabled || focus.strictMode
                if (!hasEmergencyPass || effectiveStrict) {
                    return ForegroundDecision.Block(
                        reason = BlockReason.FOCUS_SESSION,
                        title = "Focus Session Active",
                        detail = "Blocked during ${focus.name}.",
                        strictMode = effectiveStrict,
                        emergencyAllowed = input.emergencyAccessEnabled && !effectiveStrict
                    )
                }
            }
        }

        // 2. Active scheduled blocks
        for (schedule in input.schedules) {
            if (!ScheduleMatcher.isActiveAt(schedule, localDateTime)) continue
            val matchesSchedule = ScheduleMatcher.csvContains(schedule.targetPackagesCsv, input.packageName) ||
                ScheduleMatcher.csvContains(schedule.targetCategoriesCsv, input.appCategory.name)
            if (matchesSchedule) {
                val effectiveStrict = input.strictModeEnabled || schedule.strictMode
                if (!hasEmergencyPass || effectiveStrict) {
                    return ForegroundDecision.Block(
                        reason = BlockReason.SCHEDULE,
                        title = schedule.name,
                        detail = "Blocked by your active schedule.",
                        strictMode = effectiveStrict,
                        emergencyAllowed = input.emergencyAccessEnabled && !effectiveStrict
                    )
                }
            }
        }

        if (!hasEmergencyPass) {
            val appRule = input.appRule
            val catRule = input.categoryRule

            // 3. Temporary block
            val tempUntil = appRule?.temporaryBlockUntilMillis ?: 0L
            if (tempUntil > input.nowMillis) {
                return ForegroundDecision.Block(
                    reason = BlockReason.TEMPORARY_BLOCK,
                    title = "Temporarily blocked",
                    detail = "Locked until ${Formatters.formatTimestamp(tempUntil, input.zoneId)}.",
                    strictMode = input.strictModeEnabled,
                    emergencyAllowed = input.emergencyAccessEnabled && !input.strictModeEnabled
                )
            }

            // 4. Manual permanent app block
            if (appRule?.isBlocked == true) {
                return ForegroundDecision.Block(
                    reason = BlockReason.MANUAL_APP_BLOCK,
                    title = "Application Blocked",
                    detail = "This app is currently blocked by your rules.",
                    strictMode = input.strictModeEnabled,
                    emergencyAllowed = input.emergencyAccessEnabled && !input.strictModeEnabled
                )
            }

            // 5. Category block
            if (catRule?.isBlocked == true) {
                return ForegroundDecision.Block(
                    reason = BlockReason.MANUAL_CATEGORY_BLOCK,
                    title = "${input.appCategory.displayName} Blocked",
                    detail = "Apps in ${input.appCategory.displayName} are blocked.",
                    strictMode = input.strictModeEnabled,
                    emergencyAllowed = input.emergencyAccessEnabled && !input.strictModeEnabled
                )
            }

            // 6. Daily limit (app override or category limit)
            val dailyLimitMin = appRule?.dailyLimitMinutes ?: catRule?.dailyLimitMinutes
            if (dailyLimitMin != null && dailyLimitMin > 0) {
                val limitMillis = dailyLimitMin.toLong() * 60_000L
                if (input.todayUsageMillis >= limitMillis) {
                    return ForegroundDecision.Block(
                        reason = BlockReason.DAILY_LIMIT_REACHED,
                        title = "Daily Limit Reached",
                        detail = "Daily limit of ${dailyLimitMin}m has been reached.",
                        strictMode = input.strictModeEnabled,
                        emergencyAllowed = input.emergencyAccessEnabled && !input.strictModeEnabled
                    )
                }
            }

            // 7. Weekly limit
            val weeklyLimitMin = appRule?.weeklyLimitMinutes
            if (weeklyLimitMin != null && weeklyLimitMin > 0) {
                val limitMillis = weeklyLimitMin.toLong() * 60_000L
                if (input.weekUsageMillis >= limitMillis) {
                    return ForegroundDecision.Block(
                        reason = BlockReason.WEEKLY_LIMIT_REACHED,
                        title = "Weekly Limit Reached",
                        detail = "Weekly limit of ${weeklyLimitMin}m has been reached.",
                        strictMode = input.strictModeEnabled,
                        emergencyAllowed = input.emergencyAccessEnabled && !input.strictModeEnabled
                    )
                }
            }
        }

        // 8. Mindful opening pause (only if not currently inside a mindful grace window)
        if (input.activeMindfulGraceUntilMillis > input.nowMillis || hasEmergencyPass) {
            return ForegroundDecision.Allow
        }

        val appMindful = input.appRule?.mindfulPauseEnabled == true
        val catMindful = input.categoryRule?.mindfulPauseEnabled == true
        if (appMindful || catMindful) {
            val delaySec = when {
                appMindful -> input.appRule?.mindfulDelaySeconds ?: input.defaultMindfulDelaySeconds
                else -> input.categoryRule?.mindfulDelaySeconds ?: input.defaultMindfulDelaySeconds
            }.coerceIn(1, 60)
            val graceMin = (input.appRule?.graceMinutes ?: 5).coerceIn(1, 60)
            return ForegroundDecision.MindfulIntervention(
                delaySeconds = delaySec,
                graceMinutes = graceMin
            )
        }

        return ForegroundDecision.Allow
    }
}

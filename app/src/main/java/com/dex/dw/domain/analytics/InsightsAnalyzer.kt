package com.dex.dw.domain.analytics

import com.dex.dw.core.util.Formatters
import com.dex.dw.data.local.entity.ChallengeEntity
import com.dex.dw.data.local.entity.DailyAppUsageEntity
import com.dex.dw.data.local.entity.DailyDeviceStatsEntity
import com.dex.dw.data.local.entity.FocusSessionEntity
import com.dex.dw.data.local.entity.InterventionLogEntity
import com.dex.dw.domain.model.AppCategory
import com.dex.dw.domain.model.MetricValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class CategoryBreakdownItem(
    val category: AppCategory,
    val totalMillis: Long,
    val shareFraction: Float
)

data class WellBeingRecommendation(
    val title: String,
    val rationale: String
)

data class AnalyticsSnapshot(
    val dailyTrend: List<DailyDeviceStatsEntity>,
    val categoryBreakdown: List<CategoryBreakdownItem>,
    val weekOverWeekChangePercent: MetricValue<Int>,
    val focusMinutesInRange: Long,
    val resistRatePercent: MetricValue<Int>,
    val recommendations: List<WellBeingRecommendation>
)

object InsightsAnalyzer {

    fun analyze(
        recentDays: List<DailyDeviceStatsEntity>,
        previousPeriodDays: List<DailyDeviceStatsEntity>,
        appUsageInRange: List<DailyAppUsageEntity>,
        focusSessionsInRange: List<FocusSessionEntity>,
        interventionsInRange: List<InterventionLogEntity>,
        appLabels: Map<String, String>
    ): AnalyticsSnapshot {
        val totalUsage = appUsageInRange.sumOf { it.foregroundMillis }
        val categoryBreakdown = if (totalUsage <= 0L) {
            emptyList()
        } else {
            appUsageInRange
                .groupBy { AppCategory.fromString(it.categoryName) }
                .map { (cat, rows) ->
                    val sum = rows.sumOf { it.foregroundMillis }
                    CategoryBreakdownItem(
                        category = cat,
                        totalMillis = sum,
                        shareFraction = (sum.toDouble() / totalUsage.toDouble()).toFloat().coerceIn(0f, 1f)
                    )
                }
                .sortedByDescending { it.totalMillis }
        }

        val currentSum = recentDays.sumOf { it.totalForegroundMillis }
        val prevSum = previousPeriodDays.sumOf { it.totalForegroundMillis }
        val wowChange: MetricValue<Int> = when {
            recentDays.isEmpty() || previousPeriodDays.isEmpty() || prevSum <= 0L ->
                MetricValue.Unavailable("Needs at least two weeks of tracked data")
            else -> {
                val delta = (((currentSum - prevSum).toDouble() / prevSum.toDouble()) * 100.0).toInt()
                MetricValue.Available(delta)
            }
        }

        val focusMinutes = focusSessionsInRange
            .filter { it.status == "COMPLETED" }
            .sumOf { it.completedFocusMillis } / 60_000L

        val resistRate: MetricValue<Int> = if (interventionsInRange.isEmpty()) {
            MetricValue.Unavailable("No mindful pause events recorded yet")
        } else {
            val resists = interventionsInRange.count { it.outcome == "RETURNED_HOME" }
            val pct = ((resists.toDouble() / interventionsInRange.size.toDouble()) * 100.0).toInt()
            MetricValue.Available(pct)
        }

        val recs = buildRecommendations(
            recentDays = recentDays,
            categoryBreakdown = categoryBreakdown,
            appUsageInRange = appUsageInRange,
            appLabels = appLabels,
            resistRate = resistRate,
            wowChange = wowChange
        )

        return AnalyticsSnapshot(
            dailyTrend = recentDays.sortedBy { it.dateKey },
            categoryBreakdown = categoryBreakdown,
            weekOverWeekChangePercent = wowChange,
            focusMinutesInRange = focusMinutes,
            resistRatePercent = resistRate,
            recommendations = recs
        )
    }

    private fun buildRecommendations(
        recentDays: List<DailyDeviceStatsEntity>,
        categoryBreakdown: List<CategoryBreakdownItem>,
        appUsageInRange: List<DailyAppUsageEntity>,
        appLabels: Map<String, String>,
        resistRate: MetricValue<Int>,
        wowChange: MetricValue<Int>
    ): List<WellBeingRecommendation> {
        val list = mutableListOf<WellBeingRecommendation>()

        val topApp = appUsageInRange
            .groupBy { it.packageName }
            .mapValues { (_, rows) -> rows.sumOf { it.foregroundMillis } to rows.sumOf { it.launchCount } }
            .maxByOrNull { it.value.first }

        if (topApp != null && topApp.value.first >= 30 * 60_000L) {
            val name = appLabels[topApp.key] ?: topApp.key
            val dur = Formatters.formatDuration(topApp.value.first)
            list += WellBeingRecommendation(
                title = "Top time sink: $name",
                rationale = "$name accounted for $dur (${topApp.value.second} launches) in this window. Adding a 5s mindful pause or daily limit can curb habitual opens."
            )
        }

        val topCategory = categoryBreakdown.firstOrNull()
        if (topCategory != null && topCategory.shareFraction >= 0.35f) {
            val pct = (topCategory.shareFraction * 100).toInt()
            list += WellBeingRecommendation(
                title = "${topCategory.category.displayName} represents $pct% of usage",
                rationale = "Consider scheduling a recurring ${topCategory.category.displayName} block during work or evening hours."
            )
        }

        if (wowChange is MetricValue.Available && wowChange.value > 15) {
            list += WellBeingRecommendation(
                title = "Screen time rose ${wowChange.value}% vs prior period",
                rationale = "Starting a 1-hour detox challenge or lowering your daily goal can help reverse the upward trend."
            )
        }

        if (resistRate is MetricValue.Available && resistRate.value >= 50) {
            list += WellBeingRecommendation(
                title = "Mindful pauses are working (${resistRate.value}% resisted)",
                rationale = "Over half of your intercepted app opens ended with returning home."
            )
        }

        if (recentDays.isNotEmpty() && list.isEmpty()) {
            list += WellBeingRecommendation(
                title = "Steady baseline recorded",
                rationale = "Continue tracking daily usage and running focus sessions to unlock deeper pattern insights."
            )
        }
        return list
    }
}

@Serializable
data class AnalyticsExportReport(
    val exportedAtMillis: Long,
    val dailyStats: List<ExportDailyStat>,
    val topAppUsage: List<ExportAppUsage>,
    val focusSessions: List<ExportFocusSession>,
    val challenges: List<ExportChallenge>
)

@Serializable
data class ExportDailyStat(
    val dateKey: String,
    val totalForegroundMinutes: Long,
    val pickupCount: Int?,
    val dailyGoalMinutes: Int,
    val goalMet: Boolean
)

@Serializable
data class ExportAppUsage(
    val dateKey: String,
    val packageName: String,
    val category: String,
    val foregroundMinutes: Long,
    val launchCount: Int
)

@Serializable
data class ExportFocusSession(
    val dateKey: String,
    val profileName: String,
    val completedMinutes: Long,
    val status: String,
    val xpAwarded: Int
)

@Serializable
data class ExportChallenge(
    val title: String,
    val ruleType: String,
    val status: String,
    val progressPercent: Int,
    val startTimeMillis: Long,
    val endTimeMillis: Long
)

object DataExporter {
    private val json = Json { prettyPrint = true }

    fun toJson(
        exportedAtMillis: Long,
        dailyStats: List<DailyDeviceStatsEntity>,
        appUsage: List<DailyAppUsageEntity>,
        focusSessions: List<FocusSessionEntity>,
        challenges: List<ChallengeEntity>
    ): String {
        val report = AnalyticsExportReport(
            exportedAtMillis = exportedAtMillis,
            dailyStats = dailyStats.map {
                ExportDailyStat(
                    dateKey = it.dateKey,
                    totalForegroundMinutes = it.totalForegroundMillis / 60_000L,
                    pickupCount = if (it.pickupsAvailable) it.pickupCount else null,
                    dailyGoalMinutes = it.dailyGoalMinutes,
                    goalMet = it.goalMet
                )
            },
            topAppUsage = appUsage.map {
                ExportAppUsage(
                    dateKey = it.dateKey,
                    packageName = it.packageName,
                    category = it.categoryName,
                    foregroundMinutes = it.foregroundMillis / 60_000L,
                    launchCount = it.launchCount
                )
            },
            focusSessions = focusSessions.map {
                ExportFocusSession(
                    dateKey = it.dateKey,
                    profileName = it.profileName,
                    completedMinutes = it.completedFocusMillis / 60_000L,
                    status = it.status,
                    xpAwarded = it.xpAwarded
                )
            },
            challenges = challenges.map {
                ExportChallenge(
                    title = it.title,
                    ruleType = it.ruleType,
                    status = it.status,
                    progressPercent = it.progressPercent,
                    startTimeMillis = it.startTimeMillis,
                    endTimeMillis = it.endTimeMillis
                )
            }
        )
        return json.encodeToString(report)
    }

    fun toCsv(
        dailyStats: List<DailyDeviceStatsEntity>,
        appUsage: List<DailyAppUsageEntity>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("# DAILY_SUMMARY")
        sb.appendLine("date,total_minutes,pickups,daily_goal_minutes,goal_met")
        for (day in dailyStats.sortedBy { it.dateKey }) {
            val pickups = if (day.pickupsAvailable && day.pickupCount != null) day.pickupCount.toString() else "UNAVAILABLE"
            sb.appendLine("${escapeCsv(day.dateKey)},${day.totalForegroundMillis / 60_000L},$pickups,${day.dailyGoalMinutes},${day.goalMet}")
        }
        sb.appendLine()
        sb.appendLine("# APP_USAGE")
        sb.appendLine("date,package_name,category,foreground_minutes,launch_count")
        for (app in appUsage.sortedWith(compareBy<DailyAppUsageEntity> { it.dateKey }.thenByDescending { it.foregroundMillis })) {
            sb.appendLine("${escapeCsv(app.dateKey)},${escapeCsv(app.packageName)},${escapeCsv(app.categoryName)},${app.foregroundMillis / 60_000L},${app.launchCount}")
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }
}

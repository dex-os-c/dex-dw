package com.dex.dw.domain.model

sealed interface MetricValue<out T> {
    data class Available<T>(val value: T) : MetricValue<T>
    data class Unavailable(val reason: String) : MetricValue<Nothing>
    data object PermissionRequired : MetricValue<Nothing>
}

enum class AppCategory(val displayName: String) {
    SOCIAL("Social"),
    ENTERTAINMENT("Entertainment"),
    GAMES("Games"),
    PRODUCTIVITY("Productivity"),
    COMMUNICATION("Communication"),
    NEWS_READING("News & Reading"),
    PHOTO_VIDEO("Photo & Video"),
    SHOPPING("Shopping"),
    UTILITIES("Utilities"),
    OTHER("Other");

    companion object {
        fun fromString(raw: String?): AppCategory {
            if (raw.isNullOrBlank()) return OTHER
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OTHER
        }
    }
}

data class RawUsageEvent(
    val packageName: String,
    val className: String?,
    val eventType: Int,
    val timestampMillis: Long
)

data class UsageSessionSegment(
    val packageName: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val dateKey: String
) {
    val durationMillis: Long
        get() = (endTimeMillis - startTimeMillis).coerceAtLeast(0L)
}

data class AppUsageSummary(
    val packageName: String,
    val dateKey: String,
    val totalForegroundMillis: Long,
    val launchCount: Int,
    val lastUsedMillis: Long
)

data class ReconstructedDayUsage(
    val dateKey: String,
    val totalForegroundMillis: Long,
    val pickupCount: MetricValue<Int>,
    val appSummaries: List<AppUsageSummary>,
    val sessions: List<UsageSessionSegment>
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val systemCategory: AppCategory,
    val effectiveCategory: AppCategory,
    val isSystemApp: Boolean,
    val hasLauncherEntry: Boolean
)

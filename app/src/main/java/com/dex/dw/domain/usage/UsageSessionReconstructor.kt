package com.dex.dw.domain.usage

import com.dex.dw.domain.model.AppUsageSummary
import com.dex.dw.domain.model.MetricValue
import com.dex.dw.domain.model.RawUsageEvent
import com.dex.dw.domain.model.ReconstructedDayUsage
import com.dex.dw.domain.model.UsageSessionSegment
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure Kotlin reconstructor of foreground app sessions, launch counts, and device pickups
 * from Android UsageEvents stream.
 *
 * Tracks active activities per package so internal activity transitions (where Activity B
 * resumes before Activity A pauses) do not prematurely close or double-count sessions.
 */
object UsageSessionReconstructor {

    // Mirrors android.app.usage.UsageEvents.Event constants so this class stays pure JVM testable.
    const val EVENT_ACTIVITY_RESUMED = 1 // MOVE_TO_FOREGROUND
    const val EVENT_ACTIVITY_PAUSED = 2  // MOVE_TO_BACKGROUND
    const val EVENT_SCREEN_INTERACTIVE = 15
    const val EVENT_SCREEN_NON_INTERACTIVE = 16
    const val EVENT_KEYGUARD_SHOWN = 17
    const val EVENT_KEYGUARD_HIDDEN = 18
    const val EVENT_ACTIVITY_STOPPED = 23
    const val EVENT_DEVICE_SHUTDOWN = 26

    private const val MIN_SESSION_DURATION_MS = 1_000L
    private const val LAUNCH_DEBOUNCE_MS = 2_000L
    private const val DEFAULT_ACTIVITY_KEY = "__default__"

    fun reconstructDay(
        events: List<RawUsageEvent>,
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis(),
        ignoredPackages: Set<String> = emptySet()
    ): ReconstructedDayUsage {
        val dayStart = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dayEnd = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val effectiveEnd = minOf(dayEnd, nowMillis)
        val dateKey = date.toString()

        if (effectiveEnd <= dayStart) {
            return ReconstructedDayUsage(
                dateKey = dateKey,
                totalForegroundMillis = 0L,
                pickupCount = MetricValue.Available(0),
                appSummaries = emptyList(),
                sessions = emptyList()
            )
        }

        val sorted = events.sortedBy { it.timestampMillis }
        val openStarts = mutableMapOf<String, Long>()
        val activeActivities = mutableMapOf<String, MutableSet<String>>()
        val lastCloseTime = mutableMapOf<String, Long>()
        val launchCounts = mutableMapOf<String, Int>()
        val lastUsedByPkg = mutableMapOf<String, Long>()
        val sessions = mutableListOf<UsageSessionSegment>()

        var keyguardHiddenCount = 0
        var keyguardEventsSeen = 0
        var screenInteractiveCount = 0

        fun closeSession(pkg: String, closeTime: Long) {
            activeActivities.remove(pkg)
            val start = openStarts.remove(pkg) ?: return
            val clippedStart = maxOf(start, dayStart)
            val clippedEnd = minOf(closeTime, effectiveEnd)
            if (clippedEnd - clippedStart >= MIN_SESSION_DURATION_MS) {
                sessions += UsageSessionSegment(
                    packageName = pkg,
                    startTimeMillis = clippedStart,
                    endTimeMillis = clippedEnd,
                    dateKey = dateKey
                )
                lastUsedByPkg[pkg] = maxOf(lastUsedByPkg[pkg] ?: 0L, clippedEnd)
            }
            lastCloseTime[pkg] = closeTime
        }

        fun closeActivity(pkg: String, className: String?, closeTime: Long) {
            val active = activeActivities[pkg] ?: return
            if (className == null) {
                closeSession(pkg, closeTime)
                return
            }
            active.remove(className)
            // Also clear default placeholder if we started without a className.
            active.remove(DEFAULT_ACTIVITY_KEY)
            if (active.isEmpty()) {
                closeSession(pkg, closeTime)
            }
        }

        fun closeAllOpen(closeTime: Long) {
            val openKeys = openStarts.keys.toList()
            for (pkg in openKeys) {
                closeSession(pkg, closeTime)
            }
        }

        for (event in sorted) {
            val ts = event.timestampMillis
            if (ts > effectiveEnd) break

            when (event.eventType) {
                EVENT_KEYGUARD_HIDDEN -> {
                    keyguardEventsSeen++
                    if (ts in dayStart..effectiveEnd) {
                        keyguardHiddenCount++
                    }
                }
                EVENT_KEYGUARD_SHOWN -> {
                    keyguardEventsSeen++
                }
                EVENT_SCREEN_INTERACTIVE -> {
                    if (ts in dayStart..effectiveEnd) {
                        screenInteractiveCount++
                    }
                }
                EVENT_SCREEN_NON_INTERACTIVE, EVENT_DEVICE_SHUTDOWN -> {
                    closeAllOpen(ts)
                }
                EVENT_ACTIVITY_RESUMED -> {
                    val pkg = event.packageName
                    if (pkg in ignoredPackages) {
                        val others = openStarts.keys.filter { it != pkg }
                        others.forEach { closeSession(it, ts) }
                        continue
                    }

                    // Moving into a different package closes any previously open package.
                    val others = openStarts.keys.filter { it != pkg }
                    others.forEach { closeSession(it, ts) }

                    val actKey = event.className ?: DEFAULT_ACTIVITY_KEY
                    val pkgActs = activeActivities.getOrPut(pkg) { mutableSetOf() }
                    pkgActs.add(actKey)

                    if (!openStarts.containsKey(pkg)) {
                        openStarts[pkg] = ts
                        if (ts in dayStart..effectiveEnd) {
                            val previousClose = lastCloseTime[pkg] ?: 0L
                            if (ts - previousClose >= LAUNCH_DEBOUNCE_MS) {
                                launchCounts[pkg] = (launchCounts[pkg] ?: 0) + 1
                            }
                            lastUsedByPkg[pkg] = maxOf(lastUsedByPkg[pkg] ?: 0L, ts)
                        }
                    }
                }
                EVENT_ACTIVITY_PAUSED, EVENT_ACTIVITY_STOPPED -> {
                    val pkg = event.packageName
                    if (pkg !in ignoredPackages) {
                        closeActivity(pkg, event.className, ts)
                    }
                }
            }
        }

        // If an app is still in foreground at effectiveEnd, close at effectiveEnd
        // unless it looks orphaned across > 6h.
        val maxTrailingSessionMs = 6 * 60 * 60 * 1000L
        for ((pkg, start) in openStarts.toMap()) {
            if (effectiveEnd - start <= maxTrailingSessionMs) {
                closeSession(pkg, effectiveEnd)
            }
        }

        val totalsByPkg = mutableMapOf<String, Long>()
        for (segment in sessions) {
            totalsByPkg[segment.packageName] =
                (totalsByPkg[segment.packageName] ?: 0L) + segment.durationMillis
        }

        val allPackages = (totalsByPkg.keys + launchCounts.keys).toSet()
        val summaries = allPackages.mapNotNull { pkg ->
            val fg = totalsByPkg[pkg] ?: 0L
            val launches = launchCounts[pkg] ?: 0
            if (fg == 0L && launches == 0) {
                null
            } else {
                AppUsageSummary(
                    packageName = pkg,
                    dateKey = dateKey,
                    totalForegroundMillis = fg,
                    launchCount = launches,
                    lastUsedMillis = lastUsedByPkg[pkg] ?: dayStart
                )
            }
        }.sortedByDescending { it.totalForegroundMillis }

        val totalForeground = summaries.sumOf { it.totalForegroundMillis }

        val pickupMetric: MetricValue<Int> = when {
            keyguardEventsSeen > 0 -> MetricValue.Available(keyguardHiddenCount)
            screenInteractiveCount >= 2 && totalForeground > 0L ->
                MetricValue.Unavailable("Unlock events not exposed by device OS")
            else -> MetricValue.Available(0)
        }

        return ReconstructedDayUsage(
            dateKey = dateKey,
            totalForegroundMillis = totalForeground,
            pickupCount = pickupMetric,
            appSummaries = summaries,
            sessions = sessions
        )
    }

    fun dateKeyFor(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate().toString()
    }
}

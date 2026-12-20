package com.dex.dw.data.system

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.dex.dw.domain.model.MetricValue
import com.dex.dw.domain.model.RawUsageEvent
import com.dex.dw.domain.model.ReconstructedDayUsage
import com.dex.dw.domain.usage.UsageSessionReconstructor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

class UsageStatsReader(
    private val context: Context,
    private val permissionInspector: PermissionInspector,
    private val essentialPackages: EssentialPackages
) {

    suspend fun readDayUsage(
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): MetricValue<ReconstructedDayUsage> = withContext(Dispatchers.IO) {
        if (!permissionInspector.hasUsageAccess()) {
            return@withContext MetricValue.PermissionRequired
        }

        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return@withContext MetricValue.Unavailable("UsageStatsManager unavailable on this device")

        val dayStart = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dayEnd = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val effectiveEnd = minOf(dayEnd, nowMillis)
        if (effectiveEnd <= dayStart) {
            return@withContext MetricValue.Available(
                UsageSessionReconstructor.reconstructDay(
                    events = emptyList(),
                    date = date,
                    zoneId = zoneId,
                    nowMillis = nowMillis
                )
            )
        }

        // Look back 6 hours so sessions that began before midnight are closed/clipped cleanly at 00:00.
        val queryStart = dayStart - (6 * 60 * 60 * 1000L)
        val events = mutableListOf<RawUsageEvent>()

        val usageEvents = try {
            usageStatsManager.queryEvents(queryStart, effectiveEnd)
        } catch (_: SecurityException) {
            return@withContext MetricValue.PermissionRequired
        } catch (t: Throwable) {
            return@withContext MetricValue.Unavailable("Unable to read UsageEvents: ${t.message ?: "OS error"}")
        }

        if (usageEvents == null) {
            return@withContext MetricValue.Unavailable("UsageEvents stream returned null")
        }

        try {
            val event = UsageEvents.Event()
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)
                val pkg = event.packageName ?: continue
                events += RawUsageEvent(
                    packageName = pkg,
                    className = event.className,
                    eventType = event.eventType,
                    timestampMillis = event.timeStamp
                )
            }
        } catch (_: SecurityException) {
            return@withContext MetricValue.PermissionRequired
        }

        val ignored = buildSet {
            essentialPackages.getDefaultLauncherPackage()?.let(::add)
        }

        val reconstructed = UsageSessionReconstructor.reconstructDay(
            events = events,
            date = date,
            zoneId = zoneId,
            nowMillis = nowMillis,
            ignoredPackages = ignored
        )
        MetricValue.Available(reconstructed)
    }
}

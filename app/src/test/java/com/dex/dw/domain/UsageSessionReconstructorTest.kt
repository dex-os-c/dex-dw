package com.dex.dw.domain

import com.dex.dw.domain.model.MetricValue
import com.dex.dw.domain.model.RawUsageEvent
import com.dex.dw.domain.usage.UsageSessionReconstructor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class UsageSessionReconstructorTest {

    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 12, 20)
    private val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun `pairs resumed and paused events accurately`() {
        val events = listOf(
            RawUsageEvent("com.example.social", null, UsageSessionReconstructor.EVENT_ACTIVITY_RESUMED, dayStart + 60_000L),
            RawUsageEvent("com.example.social", null, UsageSessionReconstructor.EVENT_ACTIVITY_PAUSED, dayStart + 180_000L),
            RawUsageEvent("com.example.social", null, UsageSessionReconstructor.EVENT_ACTIVITY_RESUMED, dayStart + 300_000L),
            RawUsageEvent("com.example.social", null, UsageSessionReconstructor.EVENT_ACTIVITY_PAUSED, dayStart + 360_000L)
        )

        val result = UsageSessionReconstructor.reconstructDay(
            events = events,
            date = day,
            zoneId = zone,
            nowMillis = dayStart + 600_000L
        )

        assertEquals(180_000L, result.totalForegroundMillis)
        assertEquals(1, result.appSummaries.size)
        assertEquals(2, result.appSummaries.first().launchCount)
        assertEquals(2, result.sessions.size)
    }

    @Test
    fun `clips session crossing midnight and ignores launcher`() {
        val events = listOf(
            RawUsageEvent("com.example.reader", null, UsageSessionReconstructor.EVENT_ACTIVITY_RESUMED, dayStart - 120_000L),
            RawUsageEvent("com.android.launcher3", null, UsageSessionReconstructor.EVENT_ACTIVITY_RESUMED, dayStart + 120_000L)
        )

        val result = UsageSessionReconstructor.reconstructDay(
            events = events,
            date = day,
            zoneId = zone,
            nowMillis = dayStart + 600_000L,
            ignoredPackages = setOf("com.android.launcher3")
        )

        assertEquals(120_000L, result.totalForegroundMillis)
        assertEquals(1, result.appSummaries.size)
        assertEquals("com.example.reader", result.appSummaries.first().packageName)
    }

    @Test
    fun `marks pickups unavailable when screen wakes without keyguard events`() {
        val events = listOf(
            RawUsageEvent("android", null, UsageSessionReconstructor.EVENT_SCREEN_INTERACTIVE, dayStart + 10_000L),
            RawUsageEvent("com.example.app", null, UsageSessionReconstructor.EVENT_ACTIVITY_RESUMED, dayStart + 12_000L),
            RawUsageEvent("com.example.app", null, UsageSessionReconstructor.EVENT_ACTIVITY_PAUSED, dayStart + 62_000L),
            RawUsageEvent("android", null, UsageSessionReconstructor.EVENT_SCREEN_NON_INTERACTIVE, dayStart + 63_000L),
            RawUsageEvent("android", null, UsageSessionReconstructor.EVENT_SCREEN_INTERACTIVE, dayStart + 100_000L)
        )

        val result = UsageSessionReconstructor.reconstructDay(
            events = events,
            date = day,
            zoneId = zone,
            nowMillis = dayStart + 200_000L
        )

        assertTrue(result.pickupCount is MetricValue.Unavailable)
    }

    @Test
    fun `counts keyguard hidden events as pickups when emitted`() {
        val events = listOf(
            RawUsageEvent("android", null, UsageSessionReconstructor.EVENT_KEYGUARD_HIDDEN, dayStart + 10_000L),
            RawUsageEvent("android", null, UsageSessionReconstructor.EVENT_KEYGUARD_SHOWN, dayStart + 20_000L),
            RawUsageEvent("android", null, UsageSessionReconstructor.EVENT_KEYGUARD_HIDDEN, dayStart + 30_000L)
        )

        val result = UsageSessionReconstructor.reconstructDay(
            events = events,
            date = day,
            zoneId = zone,
            nowMillis = dayStart + 100_000L
        )

        assertEquals(MetricValue.Available(2), result.pickupCount)
    }

    @Test
    fun `overlapping internal activity transition does not split or close session early`() {
        val events = listOf(
            RawUsageEvent("com.example.mail", "MainActivity", UsageSessionReconstructor.EVENT_ACTIVITY_RESUMED, dayStart + 10_000L),
            RawUsageEvent("com.example.mail", "ComposeActivity", UsageSessionReconstructor.EVENT_ACTIVITY_RESUMED, dayStart + 30_000L),
            RawUsageEvent("com.example.mail", "MainActivity", UsageSessionReconstructor.EVENT_ACTIVITY_PAUSED, dayStart + 31_000L),
            RawUsageEvent("com.example.mail", "ComposeActivity", UsageSessionReconstructor.EVENT_ACTIVITY_PAUSED, dayStart + 70_000L)
        )

        val result = UsageSessionReconstructor.reconstructDay(
            events = events,
            date = day,
            zoneId = zone,
            nowMillis = dayStart + 120_000L
        )

        assertEquals(60_000L, result.totalForegroundMillis)
        assertEquals(1, result.sessions.size)
        assertEquals(1, result.appSummaries.first().launchCount)
    }
}

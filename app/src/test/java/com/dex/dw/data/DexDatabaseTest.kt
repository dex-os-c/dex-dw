package com.dex.dw.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dex.dw.data.local.DexDatabase
import com.dex.dw.data.local.entity.AppRuleEntity
import com.dex.dw.data.local.entity.DailyAppUsageEntity
import com.dex.dw.data.local.entity.DailyDeviceStatsEntity
import com.dex.dw.data.local.entity.XpTransactionEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DexDatabaseTest {

    private lateinit var db: DexDatabase

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            DexDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `replaceDayUsage persists stats and app breakdown atomically`() = runTest {
        val stats = DailyDeviceStatsEntity(
            dateKey = "2026-12-20",
            totalForegroundMillis = 5400_000L,
            pickupCount = 24,
            pickupsAvailable = true,
            dailyGoalMinutes = 180,
            goalEvaluated = true,
            goalMet = true,
            syncedAtMillis = 9999L
        )
        val apps = listOf(
            DailyAppUsageEntity("2026-12-20", "com.example.a", 3600_000L, 10, 5000L, "SOCIAL"),
            DailyAppUsageEntity("2026-12-20", "com.example.b", 1800_000L, 5, 4000L, "PRODUCTIVITY")
        )
        db.usageDao().replaceDayUsage(stats, apps)

        val storedStats = db.usageDao().getDayStats("2026-12-20")
        assertNotNull(storedStats)
        assertEquals(5400_000L, storedStats!!.totalForegroundMillis)

        val storedApps = db.usageDao().getAppUsageForDay("2026-12-20")
        assertEquals(2, storedApps.size)
        assertEquals("com.example.a", storedApps.first().packageName)
    }

    @Test
    fun `xp transaction referenceKey prevents duplicate awards`() = runTest {
        val tx = XpTransactionEntity(
            amount = 40,
            sourceType = "DAILY_GOAL_MET",
            referenceKey = "goal_2026-12-20",
            description = "Goal met",
            timestampMillis = 1000L,
            dateKey = "2026-12-20"
        )
        db.gamificationDao().insertXpIgnore(tx)
        db.gamificationDao().insertXpIgnore(tx)

        assertEquals(40, db.gamificationDao().getTotalXp())
    }

    @Test
    fun `app rule persistence supports blocking and mindful pause`() = runTest {
        db.rulesDao().upsertAppRule(
            AppRuleEntity(
                packageName = "com.example.social",
                isBlocked = false,
                dailyLimitMinutes = 45,
                mindfulPauseEnabled = true,
                mindfulDelaySeconds = 10,
                graceMinutes = 5
            )
        )
        val loaded = db.rulesDao().getAppRule("com.example.social")
        assertNotNull(loaded)
        assertEquals(45, loaded!!.dailyLimitMinutes)
        assertEquals(10, loaded.mindfulDelaySeconds)
    }

    @Test
    fun `updateCategoryForPackage updates existing historical rows`() = runTest {
        val stats = DailyDeviceStatsEntity(
            dateKey = "2026-12-19",
            totalForegroundMillis = 1200_000L,
            pickupCount = 5,
            pickupsAvailable = true,
            dailyGoalMinutes = 180,
            goalEvaluated = true,
            goalMet = true,
            syncedAtMillis = 1000L
        )
        val apps = listOf(
            DailyAppUsageEntity("2026-12-19", "com.example.video", 1200_000L, 4, 2000L, "OTHER")
        )
        db.usageDao().replaceDayUsage(stats, apps)
        db.usageDao().updateCategoryForPackage("com.example.video", "ENTERTAINMENT")

        val updated = db.usageDao().getAppUsageForDay("2026-12-19")
        assertEquals("ENTERTAINMENT", updated.first().categoryName)
    }
}

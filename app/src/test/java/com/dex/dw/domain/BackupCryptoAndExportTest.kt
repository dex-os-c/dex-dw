package com.dex.dw.domain

import com.dex.dw.data.local.entity.DailyAppUsageEntity
import com.dex.dw.data.local.entity.DailyDeviceStatsEntity
import com.dex.dw.domain.analytics.DataExporter
import com.dex.dw.domain.backup.BackupCrypto
import com.dex.dw.domain.backup.DexBackupPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoAndExportTest {

    private fun samplePayload() = DexBackupPayload(
        createdAtMillis = 123456L,
        themeMode = "DARK",
        dailyGoalMinutes = 150,
        strictModeEnabled = true,
        emergencyAccessEnabled = false,
        emergencyPassMinutes = 5,
        emergencyCooldownMinutes = 60,
        defaultMindfulDelaySeconds = 10,
        focusNotificationsEnabled = true,
        goalNotificationsEnabled = true,
        dailyStats = emptyList(),
        dailyAppUsage = emptyList(),
        appRules = emptyList(),
        categoryRules = emptyList(),
        schedules = emptyList(),
        focusProfiles = emptyList(),
        focusSessions = emptyList(),
        challenges = emptyList(),
        interventionLogs = emptyList(),
        xpTransactions = emptyList(),
        achievements = emptyList()
    )

    @Test
    fun `unencrypted backup roundtrips cleanly`() {
        val encoded = BackupCrypto.encode(samplePayload(), passphrase = null)
        assertFalse(BackupCrypto.inspectRequiresPassphrase(encoded))
        val decoded = BackupCrypto.decode(encoded, passphrase = null)
        assertEquals(150, decoded.dailyGoalMinutes)
        assertEquals("DARK", decoded.themeMode)
    }

    @Test
    fun `encrypted AES-GCM backup roundtrips with correct passphrase`() {
        val encoded = BackupCrypto.encode(samplePayload(), passphrase = "correct-horse-battery")
        assertTrue(BackupCrypto.inspectRequiresPassphrase(encoded))
        val decoded = BackupCrypto.decode(encoded, passphrase = "correct-horse-battery")
        assertEquals(150, decoded.dailyGoalMinutes)
        assertTrue(decoded.strictModeEnabled)
    }

    @Test(expected = Exception::class)
    fun `encrypted backup rejects wrong passphrase`() {
        val encoded = BackupCrypto.encode(samplePayload(), passphrase = "right-password")
        BackupCrypto.decode(encoded, passphrase = "wrong-password")
    }

    @Test
    fun `csv and json exporters include real records and unavailable pickup markers`() {
        val daily = listOf(
            DailyDeviceStatsEntity("2026-12-20", 7200_000L, null, false, 180, true, true, 1000L)
        )
        val apps = listOf(
            DailyAppUsageEntity("2026-12-20", "com.example.app", 3600_000L, 12, 2000L, "SOCIAL")
        )
        val csv = DataExporter.toCsv(daily, apps)
        assertTrue(csv.contains("UNAVAILABLE"))
        assertTrue(csv.contains("com.example.app,SOCIAL,60,12"))

        val json = DataExporter.toJson(1000L, daily, apps, emptyList(), emptyList())
        assertTrue(json.contains("\"packageName\": \"com.example.app\""))
    }
}

package com.dex.dw.domain.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class EncryptedBackupEnvelope(
    val format: String = "DEX_DW_BACKUP_V1",
    val encrypted: Boolean,
    val saltBase64: String? = null,
    val ivBase64: String? = null,
    val payload: String
)

@Serializable
data class DexBackupPayload(
    val version: Int = 1,
    val createdAtMillis: Long,
    val themeMode: String,
    val dailyGoalMinutes: Int,
    val strictModeEnabled: Boolean,
    val emergencyAccessEnabled: Boolean,
    val emergencyPassMinutes: Int,
    val emergencyCooldownMinutes: Int,
    val defaultMindfulDelaySeconds: Int,
    val focusNotificationsEnabled: Boolean,
    val goalNotificationsEnabled: Boolean,
    val dailyStats: List<BackupDailyStats>,
    val dailyAppUsage: List<BackupDailyAppUsage>,
    val appRules: List<BackupAppRule>,
    val categoryRules: List<BackupCategoryRule>,
    val schedules: List<BackupSchedule>,
    val focusProfiles: List<BackupFocusProfile>,
    val focusSessions: List<BackupFocusSession>,
    val challenges: List<BackupChallenge>,
    val interventionLogs: List<BackupInterventionLog>,
    val xpTransactions: List<BackupXpTx>,
    val achievements: List<BackupAchievement>
)

@Serializable
data class BackupDailyStats(
    val dateKey: String,
    val totalForegroundMillis: Long,
    val pickupCount: Int?,
    val pickupsAvailable: Boolean,
    val dailyGoalMinutes: Int,
    val goalEvaluated: Boolean,
    val goalMet: Boolean,
    val syncedAtMillis: Long
)

@Serializable
data class BackupDailyAppUsage(
    val dateKey: String,
    val packageName: String,
    val foregroundMillis: Long,
    val launchCount: Int,
    val lastUsedMillis: Long,
    val categoryName: String
)

@Serializable
data class BackupAppRule(
    val packageName: String,
    val customCategory: String?,
    val isBlocked: Boolean,
    val dailyLimitMinutes: Int?,
    val weeklyLimitMinutes: Int?,
    val temporaryBlockUntilMillis: Long?,
    val mindfulPauseEnabled: Boolean,
    val mindfulDelaySeconds: Int,
    val graceMinutes: Int,
    val updatedAtMillis: Long
)

@Serializable
data class BackupCategoryRule(
    val categoryName: String,
    val isBlocked: Boolean,
    val dailyLimitMinutes: Int?,
    val mindfulPauseEnabled: Boolean,
    val mindfulDelaySeconds: Int
)

@Serializable
data class BackupSchedule(
    val name: String,
    val enabled: Boolean,
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int,
    val daysOfWeekMask: Int,
    val targetPackagesCsv: String,
    val targetCategoriesCsv: String,
    val strictMode: Boolean
)

@Serializable
data class BackupFocusProfile(
    val id: String,
    val name: String,
    val focusMinutes: Int,
    val breakMinutes: Int,
    val blockedPackagesCsv: String,
    val blockedCategoriesCsv: String,
    val strictMode: Boolean,
    val isBuiltIn: Boolean
)

@Serializable
data class BackupFocusSession(
    val profileId: String,
    val profileName: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long?,
    val dateKey: String,
    val plannedFocusMillis: Long,
    val completedFocusMillis: Long,
    val status: String,
    val xpAwarded: Int
)

@Serializable
data class BackupChallenge(
    val templateKey: String,
    val title: String,
    val description: String,
    val ruleType: String,
    val targetPackagesCsv: String,
    val targetCategory: String?,
    val targetLimitMinutes: Int,
    val baselineWeeklyMinutes: Long,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val status: String,
    val progressPercent: Int,
    val failureReason: String?,
    val xpReward: Int,
    val evaluatedAtMillis: Long
)

@Serializable
data class BackupInterventionLog(
    val packageName: String,
    val appName: String,
    val timestampMillis: Long,
    val dateKey: String,
    val delaySeconds: Int,
    val intention: String,
    val outcome: String,
    val usageAtInterventionMillis: Long
)

@Serializable
data class BackupXpTx(
    val amount: Int,
    val sourceType: String,
    val referenceKey: String,
    val description: String,
    val timestampMillis: Long,
    val dateKey: String
)

@Serializable
data class BackupAchievement(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val unlocked: Boolean,
    val unlockedAtMillis: Long?,
    val currentValue: Int,
    val targetValue: Int
)

object BackupCrypto {
    private const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val GCM_TAG_BITS = 128

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun encode(payload: DexBackupPayload, passphrase: String?): String {
        val rawJson = json.encodeToString(payload)
        if (passphrase.isNullOrBlank()) {
            return json.encodeToString(
                EncryptedBackupEnvelope(
                    encrypted = false,
                    payload = rawJson
                )
            )
        }

        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val key = deriveKey(passphrase, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(rawJson.toByteArray(StandardCharsets.UTF_8))

        val encoder = Base64.getEncoder()
        return json.encodeToString(
            EncryptedBackupEnvelope(
                encrypted = true,
                saltBase64 = encoder.encodeToString(salt),
                ivBase64 = encoder.encodeToString(iv),
                payload = encoder.encodeToString(ciphertext)
            )
        )
    }

    fun inspectRequiresPassphrase(serialized: String): Boolean {
        val envelope = json.decodeFromString<EncryptedBackupEnvelope>(serialized)
        require(envelope.format == "DEX_DW_BACKUP_V1") { "Unsupported backup format" }
        return envelope.encrypted
    }

    fun decode(serialized: String, passphrase: String?): DexBackupPayload {
        val envelope = json.decodeFromString<EncryptedBackupEnvelope>(serialized)
        require(envelope.format == "DEX_DW_BACKUP_V1") { "Unsupported backup format" }

        val rawJson = if (!envelope.encrypted) {
            envelope.payload
        } else {
            require(!passphrase.isNullOrBlank()) { "Passphrase required to decrypt backup" }
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(envelope.saltBase64 ?: error("Missing salt"))
            val iv = decoder.decode(envelope.ivBase64 ?: error("Missing IV"))
            val ciphertext = decoder.decode(envelope.payload)

            val key = deriveKey(passphrase, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(ciphertext)
            String(plain, StandardCharsets.UTF_8)
        }

        return json.decodeFromString<DexBackupPayload>(rawJson)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val secret = factory.generateSecret(spec)
        return SecretKeySpec(secret.encoded, "AES")
    }
}

package com.dex.dw.data.repository

import com.dex.dw.core.util.Formatters
import com.dex.dw.data.local.DexPreferencesRepository
import com.dex.dw.data.local.dao.FocusDao
import com.dex.dw.data.local.dao.GamificationDao
import com.dex.dw.data.local.entity.FocusProfileEntity
import com.dex.dw.data.local.entity.FocusSessionEntity
import com.dex.dw.data.local.entity.XpTransactionEntity
import com.dex.dw.domain.gamification.XpPolicy
import com.dex.dw.domain.model.AppCategory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class FocusRepository(
    private val focusDao: FocusDao,
    private val gamificationDao: GamificationDao,
    private val preferencesRepository: DexPreferencesRepository
) {

    private val currentDateState = MutableStateFlow(LocalDate.now())

    fun refreshCurrentDate(zoneId: ZoneId = ZoneId.systemDefault()) {
        val nowDate = LocalDate.now(zoneId)
        if (currentDateState.value != nowDate) {
            currentDateState.value = nowDate
        }
    }

    suspend fun ensureBuiltInProfiles() {
        val defaults = listOf(
            FocusProfileEntity(
                id = "pomodoro",
                name = "Pomodoro",
                focusMinutes = 25,
                breakMinutes = 5,
                blockedCategoriesCsv = "${AppCategory.SOCIAL.name},${AppCategory.GAMES.name},${AppCategory.ENTERTAINMENT.name}",
                strictMode = false,
                isBuiltIn = true
            ),
            FocusProfileEntity(
                id = "deep_work",
                name = "Deep Work",
                focusMinutes = 50,
                breakMinutes = 10,
                blockedCategoriesCsv = "${AppCategory.SOCIAL.name},${AppCategory.GAMES.name},${AppCategory.ENTERTAINMENT.name},${AppCategory.NEWS_READING.name}",
                strictMode = true,
                isBuiltIn = true
            ),
            FocusProfileEntity(
                id = "study",
                name = "Study Mode",
                focusMinutes = 45,
                breakMinutes = 10,
                blockedCategoriesCsv = "${AppCategory.SOCIAL.name},${AppCategory.GAMES.name}",
                strictMode = false,
                isBuiltIn = true
            ),
            FocusProfileEntity(
                id = "coding",
                name = "Coding Mode",
                focusMinutes = 60,
                breakMinutes = 15,
                blockedCategoriesCsv = "${AppCategory.SOCIAL.name},${AppCategory.GAMES.name},${AppCategory.ENTERTAINMENT.name}",
                strictMode = false,
                isBuiltIn = true
            ),
            FocusProfileEntity(
                id = "reading",
                name = "Reading Mode",
                focusMinutes = 30,
                breakMinutes = 5,
                blockedCategoriesCsv = "${AppCategory.SOCIAL.name},${AppCategory.GAMES.name}",
                strictMode = false,
                isBuiltIn = true
            )
        )
        focusDao.insertProfilesIgnore(defaults)
    }

    fun observeProfiles(): Flow<List<FocusProfileEntity>> = focusDao.observeProfiles()
    fun observeActiveSession(): Flow<FocusSessionEntity?> = focusDao.observeActiveSession()
    fun observeRecentSessions(limit: Int = 40): Flow<List<FocusSessionEntity>> =
        focusDao.observeRecentSessions(limit)

    fun observeTodayFocusMillis(zoneId: ZoneId = ZoneId.systemDefault()): Flow<Long> {
        refreshCurrentDate(zoneId)
        return currentDateState.flatMapLatest { today ->
            focusDao.observeFocusMillisForDay(today.toString())
        }
    }

    suspend fun getActiveSession(): FocusSessionEntity? = focusDao.getActiveSession()

    suspend fun createCustomProfile(
        name: String,
        focusMinutes: Int,
        breakMinutes: Int,
        blockedCategories: Set<AppCategory>,
        blockedPackages: Set<String>,
        strictMode: Boolean
    ): FocusProfileEntity {
        val profile = FocusProfileEntity(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            focusMinutes = focusMinutes.coerceIn(5, 180),
            breakMinutes = breakMinutes.coerceIn(1, 60),
            blockedPackagesCsv = blockedPackages.joinToString(","),
            blockedCategoriesCsv = blockedCategories.joinToString(",") { it.name },
            strictMode = strictMode,
            isBuiltIn = false
        )
        focusDao.upsertProfile(profile)
        return profile
    }

    suspend fun deleteCustomProfile(id: String) {
        focusDao.deleteCustomProfile(id)
    }

    suspend fun startSession(
        profile: FocusProfileEntity,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): FocusSessionEntity {
        // Cancel any lingering non-terminal session cleanly first
        focusDao.getActiveSession()?.let { existing ->
            focusDao.upsertSession(
                existing.copy(
                    status = "CANCELLED",
                    endedAtMillis = nowMillis
                )
            )
        }

        val plannedMillis = profile.focusMinutes.toLong() * 60_000L
        val session = FocusSessionEntity(
            profileId = profile.id,
            profileName = profile.name,
            startedAtMillis = nowMillis,
            dateKey = Formatters.todayDateKey(zoneId),
            plannedFocusMillis = plannedMillis,
            completedFocusMillis = 0L,
            status = "RUNNING"
        )
        val id = focusDao.insertSession(session)
        val saved = session.copy(id = id)
        preferencesRepository.saveActiveFocusState(
            sessionId = id,
            phase = "FOCUS",
            endWallMillis = nowMillis + plannedMillis,
            pausedRemainingMillis = 0L
        )
        return saved
    }

    suspend fun pauseActiveSession(nowMillis: Long = System.currentTimeMillis()) {
        val session = focusDao.getActiveSession() ?: return
        val prefs = preferencesRepository.snapshot()
        if (session.status != "RUNNING") return

        val remaining = (prefs.activeFocusEndWallMillis - nowMillis).coerceAtLeast(0L)
        val elapsedSoFar = (session.plannedFocusMillis - remaining).coerceAtLeast(0L)
        focusDao.upsertSession(
            session.copy(
                status = "PAUSED",
                completedFocusMillis = elapsedSoFar
            )
        )
        preferencesRepository.saveActiveFocusState(
            sessionId = session.id,
            phase = "PAUSED",
            endWallMillis = 0L,
            pausedRemainingMillis = remaining
        )
    }

    suspend fun resumeActiveSession(nowMillis: Long = System.currentTimeMillis()): Long {
        val session = focusDao.getActiveSession() ?: return 0L
        val prefs = preferencesRepository.snapshot()
        if (session.status != "PAUSED") return prefs.activeFocusEndWallMillis

        val remaining = prefs.activeFocusPausedRemainingMillis.coerceAtLeast(1_000L)
        val newEnd = nowMillis + remaining
        focusDao.upsertSession(session.copy(status = "RUNNING"))
        preferencesRepository.saveActiveFocusState(
            sessionId = session.id,
            phase = "FOCUS",
            endWallMillis = newEnd,
            pausedRemainingMillis = 0L
        )
        return newEnd
    }

    suspend fun completeFocusPhase(
        startBreak: Boolean = true,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        val session = focusDao.getActiveSession() ?: return
        val completedMillis = session.plannedFocusMillis
        val xp = XpPolicy.focusSessionXp(completedMillis)
        val profile = focusDao.getProfile(session.profileId)
        val breakMillis = (profile?.breakMinutes ?: 5).toLong() * 60_000L

        if (xp > 0) {
            gamificationDao.insertXpIgnore(
                XpTransactionEntity(
                    amount = xp,
                    sourceType = "FOCUS_COMPLETE",
                    referenceKey = "focus_${session.id}",
                    description = "Completed ${session.profileName} (${completedMillis / 60_000L}m)",
                    timestampMillis = nowMillis,
                    dateKey = Formatters.todayDateKey(zoneId)
                )
            )
        }

        if (startBreak && breakMillis > 0L) {
            focusDao.upsertSession(
                session.copy(
                    status = "BREAK",
                    completedFocusMillis = completedMillis,
                    xpAwarded = xp
                )
            )
            preferencesRepository.saveActiveFocusState(
                sessionId = session.id,
                phase = "BREAK",
                endWallMillis = nowMillis + breakMillis,
                pausedRemainingMillis = 0L
            )
        } else {
            focusDao.upsertSession(
                session.copy(
                    status = "COMPLETED",
                    endedAtMillis = nowMillis,
                    completedFocusMillis = completedMillis,
                    xpAwarded = xp
                )
            )
            preferencesRepository.clearActiveFocusState()
        }
    }

    suspend fun finishBreakPhase(nowMillis: Long = System.currentTimeMillis()) {
        val session = focusDao.getActiveSession() ?: return
        if (session.status == "BREAK") {
            focusDao.upsertSession(
                session.copy(
                    status = "COMPLETED",
                    endedAtMillis = nowMillis
                )
            )
        }
        preferencesRepository.clearActiveFocusState()
    }

    suspend fun cancelActiveSession(nowMillis: Long = System.currentTimeMillis()) {
        val session = focusDao.getActiveSession() ?: return
        val prefs = preferencesRepository.snapshot()
        val elapsed = when (session.status) {
            "BREAK" -> session.plannedFocusMillis
            "PAUSED" -> session.completedFocusMillis
            "RUNNING" -> {
                val remaining = (prefs.activeFocusEndWallMillis - nowMillis).coerceAtLeast(0L)
                (session.plannedFocusMillis - remaining).coerceIn(0L, session.plannedFocusMillis)
            }
            else -> session.completedFocusMillis
        }

        val finalStatus = if (session.status == "BREAK") "COMPLETED" else "CANCELLED"
        focusDao.upsertSession(
            session.copy(
                status = finalStatus,
                endedAtMillis = nowMillis,
                completedFocusMillis = elapsed
            )
        )
        preferencesRepository.clearActiveFocusState()
    }

    /**
     * Reconciles active timer after process death or device reboot using persisted wall-clock end timestamp.
     * Returns the remaining milliseconds if timer is still running, or 0 if finished/idle.
     */
    suspend fun reconcileAfterRestart(nowMillis: Long = System.currentTimeMillis()): Long {
        return advanceExpiredPhase(allowAutoBreak = false, nowMillis = nowMillis).remainingMillis
    }

    data class PhaseAdvanceResult(
        val remainingMillis: Long,
        val transitionedEvent: String? = null // FOCUS_TO_BREAK, FOCUS_COMPLETED, BREAK_COMPLETED
    )

    suspend fun advanceExpiredPhase(
        allowAutoBreak: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): PhaseAdvanceResult {
        val prefs = preferencesRepository.snapshot()
        val session = focusDao.getActiveSession()
        if (session == null) {
            if (prefs.activeFocusPhase != "IDLE") {
                preferencesRepository.clearActiveFocusState()
            }
            return PhaseAdvanceResult(0L)
        }

        return when (session.status) {
            "PAUSED" -> PhaseAdvanceResult(prefs.activeFocusPausedRemainingMillis.coerceAtLeast(0L))
            "RUNNING" -> {
                val remaining = prefs.activeFocusEndWallMillis - nowMillis
                if (remaining <= 0L) {
                    val profile = focusDao.getProfile(session.profileId)
                    val shouldStartBreak = allowAutoBreak && (profile?.breakMinutes ?: 0) > 0
                    completeFocusPhase(
                        startBreak = shouldStartBreak,
                        nowMillis = prefs.activeFocusEndWallMillis.takeIf { it > 0L } ?: nowMillis
                    )
                    if (shouldStartBreak) {
                        val breakRemaining = (profile?.breakMinutes ?: 5).toLong() * 60_000L
                        PhaseAdvanceResult(breakRemaining, "FOCUS_TO_BREAK")
                    } else {
                        PhaseAdvanceResult(0L, "FOCUS_COMPLETED")
                    }
                } else {
                    PhaseAdvanceResult(remaining)
                }
            }
            "BREAK" -> {
                val remaining = prefs.activeFocusEndWallMillis - nowMillis
                if (remaining <= 0L) {
                    finishBreakPhase(nowMillis = prefs.activeFocusEndWallMillis.takeIf { it > 0L } ?: nowMillis)
                    PhaseAdvanceResult(0L, "BREAK_COMPLETED")
                } else {
                    PhaseAdvanceResult(remaining)
                }
            }
            else -> PhaseAdvanceResult(0L)
        }
    }
}

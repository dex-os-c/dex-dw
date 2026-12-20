package com.dex.dw.ui.focus

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dex.dw.data.local.DexPreferencesRepository
import com.dex.dw.data.local.entity.FocusProfileEntity
import com.dex.dw.data.local.entity.FocusSessionEntity
import com.dex.dw.data.repository.FocusRepository
import com.dex.dw.data.repository.GamificationRepository
import com.dex.dw.domain.model.AppCategory
import com.dex.dw.service.FocusTimerService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class FocusUiState(
    val profiles: List<FocusProfileEntity> = emptyList(),
    val activeSession: FocusSessionEntity? = null,
    val activePhase: String = "IDLE",
    val remainingMillis: Long = 0L,
    val todayFocusMillis: Long = 0L,
    val recentSessions: List<FocusSessionEntity> = emptyList(),
    val completedCount: Int = 0,
    val totalFocusMinutes: Int = 0,
    val completionRatePercent: Int? = null
)

class FocusViewModel(
    private val focusRepository: FocusRepository,
    private val gamificationRepository: GamificationRepository,
    private val preferencesRepository: DexPreferencesRepository
) : ViewModel() {

    private val tickerNow = MutableStateFlow(System.currentTimeMillis())

    val uiState: StateFlow<FocusUiState> = combine(
        focusRepository.observeProfiles(),
        focusRepository.observeActiveSession(),
        focusRepository.observeTodayFocusMillis(),
        focusRepository.observeRecentSessions(50),
        preferencesRepository.preferencesFlow,
        tickerNow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val profiles = values[0] as List<FocusProfileEntity>
        val activeSession = values[1] as FocusSessionEntity?
        val todayMillis = values[2] as Long
        @Suppress("UNCHECKED_CAST")
        val history = values[3] as List<FocusSessionEntity>
        val prefs = values[4] as com.dex.dw.data.local.DexUserPreferences
        val now = values[5] as Long

        val remaining = when (activeSession?.status) {
            "RUNNING", "BREAK" -> (prefs.activeFocusEndWallMillis - now).coerceAtLeast(0L)
            "PAUSED" -> prefs.activeFocusPausedRemainingMillis.coerceAtLeast(0L)
            else -> 0L
        }

        val completed = history.filter { it.status == "COMPLETED" }
        val terminated = history.filter { it.status == "COMPLETED" || it.status == "CANCELLED" }
        val totalMinutes = (completed.sumOf { it.completedFocusMillis } / 60_000L).toInt()
        val rate = if (terminated.isEmpty()) null
        else ((completed.size.toDouble() / terminated.size.toDouble()) * 100.0).toInt()

        FocusUiState(
            profiles = profiles,
            activeSession = activeSession,
            activePhase = prefs.activeFocusPhase,
            remainingMillis = remaining,
            todayFocusMillis = todayMillis,
            recentSessions = history,
            completedCount = completed.size,
            totalFocusMinutes = totalMinutes,
            completionRatePercent = rate
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FocusUiState())

    init {
        viewModelScope.launch {
            focusRepository.ensureBuiltInProfiles()
            focusRepository.reconcileAfterRestart()
        }
        // Only tick every 1 second while a focus or break phase is actively running.
        viewModelScope.launch {
            focusRepository.observeActiveSession()
                .map { it?.status == "RUNNING" || it?.status == "BREAK" }
                .distinctUntilChanged()
                .collectLatest { shouldTick ->
                    while (shouldTick && isActive) {
                        tickerNow.value = System.currentTimeMillis()
                        delay(1_000L)
                    }
                }
        }
    }

    fun startFocus(context: Context, profile: FocusProfileEntity) {
        viewModelScope.launch {
            focusRepository.startSession(profile)
            tickerNow.value = System.currentTimeMillis()
            FocusTimerService.start(context, FocusTimerService.ACTION_START)
        }
    }

    fun pauseFocus(context: Context) {
        FocusTimerService.start(context, FocusTimerService.ACTION_PAUSE)
    }

    fun resumeFocus(context: Context) {
        tickerNow.value = System.currentTimeMillis()
        FocusTimerService.start(context, FocusTimerService.ACTION_RESUME)
    }

    fun stopFocus(context: Context) {
        FocusTimerService.start(context, FocusTimerService.ACTION_STOP)
    }

    fun skipBreak(context: Context) {
        FocusTimerService.start(context, FocusTimerService.ACTION_SKIP_BREAK)
    }

    fun createProfile(
        name: String,
        focusMinutes: Int,
        breakMinutes: Int,
        blockedCategories: Set<AppCategory>,
        strictMode: Boolean
    ) {
        viewModelScope.launch {
            focusRepository.createCustomProfile(
                name = name,
                focusMinutes = focusMinutes,
                breakMinutes = breakMinutes,
                blockedCategories = blockedCategories,
                blockedPackages = emptySet(),
                strictMode = strictMode
            )
        }
    }

    fun deleteCustomProfile(id: String) {
        viewModelScope.launch {
            focusRepository.deleteCustomProfile(id)
        }
    }
}

package com.dex.dw.ui.challenges

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dex.dw.data.local.entity.ChallengeEntity
import com.dex.dw.data.repository.ChallengeRepository
import com.dex.dw.data.repository.GamificationOverview
import com.dex.dw.data.repository.GamificationRepository
import com.dex.dw.data.system.PermissionInspector
import com.dex.dw.domain.challenges.ChallengeRuleType
import com.dex.dw.domain.challenges.ChallengeStatus
import com.dex.dw.domain.challenges.ChallengeTemplate
import com.dex.dw.domain.challenges.ChallengeTemplates
import com.dex.dw.domain.model.AppCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChallengesUiState(
    val hasUsagePermission: Boolean = false,
    val activeChallenges: List<ChallengeEntity> = emptyList(),
    val completedChallenges: List<ChallengeEntity> = emptyList(),
    val pastChallenges: List<ChallengeEntity> = emptyList(),
    val templates: List<ChallengeTemplate> = ChallengeTemplates.builtIn,
    val gamification: GamificationOverview? = null,
    val isEvaluating: Boolean = false
)

class ChallengesViewModel(
    private val challengeRepository: ChallengeRepository,
    private val gamificationRepository: GamificationRepository,
    private val permissionInspector: PermissionInspector
) : ViewModel() {

    private val isEvaluating = MutableStateFlow(false)

    val uiState: StateFlow<ChallengesUiState> = combine(
        challengeRepository.observeAllChallenges(),
        gamificationRepository.observeOverview(),
        isEvaluating
    ) { all, gamif, evaluating ->
        val active = all.filter { it.status == ChallengeStatus.ACTIVE.name }
        val completed = all.filter { it.status == ChallengeStatus.COMPLETED.name }
        val other = all.filter {
            it.status == ChallengeStatus.FAILED.name || it.status == ChallengeStatus.CANCELLED.name
        }
        ChallengesUiState(
            hasUsagePermission = permissionInspector.hasUsageAccess(),
            activeChallenges = active,
            completedChallenges = completed,
            pastChallenges = other,
            gamification = gamif,
            isEvaluating = evaluating
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChallengesUiState())

    init {
        evaluateNow()
    }

    fun evaluateNow() {
        viewModelScope.launch {
            isEvaluating.value = true
            try {
                challengeRepository.evaluateActiveChallenges()
                gamificationRepository.refreshAchievements()
            } finally {
                isEvaluating.value = false
            }
        }
    }

    fun startTemplate(template: ChallengeTemplate) {
        viewModelScope.launch {
            challengeRepository.startFromTemplate(template)
            evaluateNow()
        }
    }

    fun startCustom(
        title: String,
        ruleType: ChallengeRuleType,
        durationMinutes: Int,
        targetCategory: AppCategory?,
        dailyCapMinutes: Int
    ) {
        viewModelScope.launch {
            challengeRepository.startCustomChallenge(
                title = title,
                ruleType = ruleType,
                durationMinutes = durationMinutes,
                targetCategory = targetCategory,
                dailyCapMinutes = dailyCapMinutes
            )
            evaluateNow()
        }
    }

    fun cancelChallenge(challenge: ChallengeEntity) {
        viewModelScope.launch {
            challengeRepository.cancelChallenge(challenge)
        }
    }
}

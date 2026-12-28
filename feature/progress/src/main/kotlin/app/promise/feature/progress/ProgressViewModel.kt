package app.promise.feature.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.promise.core.data.repository.ProgressOverview
import app.promise.core.data.repository.ProgressRepository
import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.quest.ChestOpenResult
import app.promise.core.domain.quest.QuestRerollResult
import app.promise.core.domain.quest.QuestTier
import app.promise.core.domain.time.DayClock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private data class LocalProgressInteractionState(
    val activeModal: ProgressModal = ProgressModal.None,
    val toast: ProgressToast? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProgressViewModel @Inject constructor(
    private val progressRepository: ProgressRepository,
    private val dayClock: DayClock,
) : ViewModel() {

    private val logicalDateFlow = MutableStateFlow(dayClock.logicalDateAt())
    private val localState = MutableStateFlow(LocalProgressInteractionState())
    private var toastSeq = 0L

    private val overviewFlow: StateFlow<ProgressOverview?> = logicalDateFlow
        .flatMapLatest { date -> progressRepository.observeProgressOverview(date) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val uiState: StateFlow<ProgressUiState> = combine(
        logicalDateFlow,
        overviewFlow,
        localState,
    ) { today, overview, local ->
        val nowMs = dayClock.nowInstant().toEpochMilli()
        if (overview == null) {
            ProgressUiState(
                isLoading = true,
                logicalDate = today,
                nowEpochMs = nowMs,
                activeModal = local.activeModal,
                toast = local.toast,
            )
        } else {
            val syncedModal = when (val modal = local.activeModal) {
                is ProgressModal.AchievementDetail -> {
                    val fresh = overview.achievements.firstOrNull { it.category == modal.progress.category }
                    if (fresh != null) ProgressModal.AchievementDetail(fresh) else ProgressModal.None
                }

                is ProgressModal.ConfirmReroll -> {
                    val freshQuest = overview.weeklyQuestCycle?.questFor(modal.quest.tier)
                    if (freshQuest != null && !freshQuest.isCompleted && overview.weeklyQuestCycle?.rerollUsed == false) {
                        ProgressModal.ConfirmReroll(freshQuest)
                    } else {
                        ProgressModal.None
                    }
                }

                else -> modal
            }

            ProgressUiState(
                isLoading = false,
                logicalDate = today,
                nowEpochMs = nowMs,
                overview = overview,
                activeModal = syncedModal,
                toast = local.toast,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProgressUiState(
            isLoading = true,
            logicalDate = logicalDateFlow.value,
            nowEpochMs = dayClock.nowInstant().toEpochMilli(),
        ),
    )

    init {
        viewModelScope.launch {
            progressRepository.ensureWeeklyQuestsReady(logicalDateFlow.value)
        }
    }

    fun onIntent(intent: ProgressIntent) {
        when (intent) {
            ProgressIntent.HandleBack,
            ProgressIntent.DismissModal,
            -> localState.update { it.copy(activeModal = ProgressModal.None) }

            ProgressIntent.DismissToast -> localState.update { it.copy(toast = null) }
            ProgressIntent.RefreshDate -> refreshDate()

            ProgressIntent.OpenRankLadder -> localState.update {
                it.copy(activeModal = ProgressModal.RankLadderOverview)
            }

            ProgressIntent.OpenFreezeInfo -> localState.update {
                it.copy(activeModal = ProgressModal.FreezeWalletsInfo)
            }

            is ProgressIntent.OpenRerollQuest -> openRerollQuest(intent.tier)
            is ProgressIntent.ConfirmRerollQuest -> confirmRerollQuest(intent.tier)
            ProgressIntent.OpenWeeklyChest -> openWeeklyChest()
            is ProgressIntent.OpenAchievementDetail -> openAchievementDetail(intent.category)
        }
    }

    private fun refreshDate() {
        val latest = dayClock.logicalDateAt()
        if (logicalDateFlow.value != latest) {
            logicalDateFlow.value = latest
            viewModelScope.launch {
                progressRepository.ensureWeeklyQuestsReady(latest)
            }
        }
    }

    private fun openRerollQuest(tier: QuestTier) {
        val cycle = overviewFlow.value?.weeklyQuestCycle ?: return
        val quest = cycle.questFor(tier)
        when {
            cycle.rerollUsed -> emitToast("Weekly reroll already used", ProgressToastTone.WARNING)
            quest.isCompleted -> emitToast("Quest already completed", ProgressToastTone.INFO)
            else -> localState.update { it.copy(activeModal = ProgressModal.ConfirmReroll(quest)) }
        }
    }

    private fun confirmRerollQuest(tier: QuestTier) {
        viewModelScope.launch {
            when (val res = progressRepository.rerollWeeklyQuest(tier)) {
                is QuestRerollResult.Rerolled -> {
                    localState.update { it.copy(activeModal = ProgressModal.None) }
                    val newQuest = res.updatedCycle.questFor(tier)
                    if (newQuest.isCompleted) {
                        emitToast("Quest swapped & completed (+${newQuest.rewardXp} XP)", ProgressToastTone.XP_GAIN)
                    } else {
                        emitToast("Swapped to: ${newQuest.template.title}", ProgressToastTone.INFO)
                    }
                }

                QuestRerollResult.RerollAlreadyUsed -> {
                    localState.update { it.copy(activeModal = ProgressModal.None) }
                    emitToast("Weekly reroll already used", ProgressToastTone.WARNING)
                }

                QuestRerollResult.QuestAlreadyCompleted -> {
                    localState.update { it.copy(activeModal = ProgressModal.None) }
                    emitToast("Quest already completed", ProgressToastTone.INFO)
                }
            }
        }
    }

    private fun openWeeklyChest() {
        viewModelScope.launch {
            when (progressRepository.openWeeklyRewardChest().result) {
                is ChestOpenResult.Opened -> {
                    // Global CelebrationEventBus presents the full-screen Chest reveal overlay (+ any Rank-Up)
                    Unit
                }

                ChestOpenResult.ChestLocked -> {
                    emitToast("Complete all 3 weekly quests to unlock", ProgressToastTone.WARNING)
                }

                ChestOpenResult.AlreadyOpened -> {
                    emitToast("Weekly chest already claimed", ProgressToastTone.INFO)
                }
            }
        }
    }

    private fun openAchievementDetail(category: AchievementCategory) {
        val progress = overviewFlow.value?.achievements?.firstOrNull { it.category == category } ?: return
        localState.update { it.copy(activeModal = ProgressModal.AchievementDetail(progress)) }
    }

    private fun emitToast(message: String, tone: ProgressToastTone) {
        val id = ++toastSeq
        localState.update { it.copy(toast = ProgressToast(id = id, message = message, tone = tone)) }
    }
}

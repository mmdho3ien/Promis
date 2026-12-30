package app.promise.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.promise.core.data.repository.AddTodayTaskResult
import app.promise.core.data.repository.GamificationFeedback
import app.promise.core.data.repository.RoutineRepository
import app.promise.core.data.repository.RoutineWithTodayLog
import app.promise.core.data.repository.TodayRepository
import app.promise.core.data.repository.TodaySnapshot
import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.model.XpBooster
import app.promise.core.domain.signal.ConvertTaskKindResult
import app.promise.core.domain.signal.SignalCapEngine
import app.promise.core.domain.streak.StreakEngine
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
import java.time.LocalDate
import javax.inject.Inject

private data class LocalTodayInteractionState(
    val activeModal: TodayModal = TodayModal.None,
    val toast: TodayToast? = null,
    val yesterdayUnfinishedTasks: List<TodayTask> = emptyList(),
    val rolloverBannerDismissed: Boolean = false,
    val selectedRoutineBucketOverride: RoutineBucket? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val todayRepository: TodayRepository,
    private val routineRepository: RoutineRepository,
    private val dayClock: DayClock,
) : ViewModel() {

    private val currentLogicalDate = MutableStateFlow(dayClock.logicalDateAt())
    private val interactionState = MutableStateFlow(LocalTodayInteractionState())
    private var toastSequence = 0L

    private val liveTodaySnapshot: StateFlow<TodaySnapshot?> = currentLogicalDate
        .flatMapLatest { date -> todayRepository.observeTodaySnapshot(date) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val liveRoutines: StateFlow<List<RoutineWithTodayLog>> = currentLogicalDate
        .flatMapLatest { date -> routineRepository.observeRoutinesForDate(date) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val uiState: StateFlow<TodayUiState> = combine(
        currentLogicalDate,
        liveTodaySnapshot,
        liveRoutines,
        interactionState,
    ) { logicalDate, snapshot, routines, local ->
        val defaultBucket = currentTimeBucket()
        val activeBucket = local.selectedRoutineBucketOverride ?: defaultBucket
        val groupedRoutines = routines.groupBy { it.routine.bucket }

        if (snapshot == null) {
            TodayUiState(
                isLoading = true,
                logicalDate = logicalDate,
                activeRoutineBucket = activeBucket,
                routinesByBucket = groupedRoutines,
                yesterdayUnfinishedTasks = local.yesterdayUnfinishedTasks,
                rolloverBannerDismissed = local.rolloverBannerDismissed,
                activeModal = local.activeModal,
                toast = local.toast,
            )
        } else {
            val signals = snapshot.tasks.filter { it.kind == TaskKind.SIGNAL }
            val noises = snapshot.tasks.filter { it.kind == TaskKind.NOISE }
            TodayUiState(
                isLoading = false,
                logicalDate = snapshot.logicalDate,
                totalXp = snapshot.totalXp,
                displayedMainStreak = snapshot.displayedMainStreak,
                mainFreezes = snapshot.streakState.mainFreezeWallet,
                activeBoosterLabel = formatBoosterLabel(snapshot.activeBooster),
                loggedStudyMinutes = snapshot.loggedStudyMinutes,
                flameHero = buildFlameHero(snapshot),
                activeRoutineBucket = activeBucket,
                routinesByBucket = groupedRoutines,
                signalTasks = signals,
                noiseTasks = noises,
                occupiedSignalSlots = snapshot.occupiedSignalSlots,
                maxSignalSlots = SignalCapEngine.MAX_DAILY_SIGNAL_SLOTS,
                yesterdayUnfinishedTasks = local.yesterdayUnfinishedTasks,
                rolloverBannerDismissed = local.rolloverBannerDismissed,
                activeModal = local.activeModal,
                toast = local.toast,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TodayUiState(
            isLoading = true,
            logicalDate = dayClock.logicalDateAt(),
            activeRoutineBucket = currentTimeBucket(),
        ),
    )

    init {
        refreshRollover()
    }

    fun onIntent(intent: TodayIntent) {
        when (intent) {
            TodayIntent.RefreshRollover -> refreshRollover()
            is TodayIntent.ToggleTask -> toggleTask(intent.taskId)
            is TodayIntent.OpenAddTask -> openAddTask(intent.initialKind)
            TodayIntent.OpenQuickAddTask -> openQuickAddTask()
            TodayIntent.OpenFlameRules -> {
                interactionState.update { it.copy(activeModal = TodayModal.FlameRules) }
            }
            is TodayIntent.UpdateDraftTitle -> updateDraftTitle(intent.value)
            is TodayIntent.SelectDraftKind -> selectDraftKind(intent.kind)
            TodayIntent.SubmitNewTask -> submitNewTask()
            is TodayIntent.AddPendingAsNoise -> addPendingAsNoise(intent.title)
            is TodayIntent.DeleteSignalAndReplace -> deleteSignalAndReplace(intent.existingSignalId, intent.pendingTitle)
            is TodayIntent.OpenTaskActions -> {
                interactionState.update { it.copy(activeModal = TodayModal.TaskActions(intent.task)) }
            }
            is TodayIntent.UpdateEditTaskTitle -> updateEditTaskTitle(intent.value)
            TodayIntent.SaveEditTaskTitle -> saveEditTaskTitle()
            is TodayIntent.DeleteTask -> deleteTask(intent.taskId)
            is TodayIntent.ConvertTaskKind -> convertTaskKind(intent.taskId, intent.targetKind)
            is TodayIntent.TapRoutine -> tapRoutine(intent.routineId)
            is TodayIntent.SelectRoutineBucket -> {
                interactionState.update { it.copy(selectedRoutineBucketOverride = intent.bucket) }
            }
            TodayIntent.OpenRolloverReview -> {
                val ids = interactionState.value.yesterdayUnfinishedTasks.map { it.id }.toSet()
                interactionState.update {
                    it.copy(activeModal = TodayModal.RolloverReview(selectedIds = ids))
                }
            }
            is TodayIntent.ToggleRolloverTaskSelection -> toggleRolloverSelection(intent.taskId)
            is TodayIntent.ConfirmRolloverMove -> confirmRolloverMove(intent.downgradeOverflowToNoise)
            TodayIntent.DismissRolloverBanner -> {
                interactionState.update { it.copy(rolloverBannerDismissed = true, activeModal = TodayModal.None) }
            }
            TodayIntent.DismissModal -> {
                interactionState.update { it.copy(activeModal = TodayModal.None) }
            }
            TodayIntent.DismissToast -> {
                interactionState.update { it.copy(toast = null) }
            }
        }
    }

    private fun refreshRollover() {
        viewModelScope.launch {
            val latestLogicalDate = dayClock.logicalDateAt()
            val dateChanged = currentLogicalDate.value != latestLogicalDate
            if (dateChanged) {
                currentLogicalDate.value = latestLogicalDate
            }
            val rollover = todayRepository.runLazyRolloverIfNeeded()
            val yesterdayUnfinished = when {
                rollover.shouldShowYesterdayBanner -> rollover.yesterdayUnfinishedTasks
                dateChanged || !interactionState.value.rolloverBannerDismissed ->
                    todayRepository.getUnfinishedTasksForDate(latestLogicalDate.minusDays(1))
                else -> emptyList()
            }
            if (yesterdayUnfinished.isNotEmpty()) {
                interactionState.update {
                    it.copy(
                        yesterdayUnfinishedTasks = yesterdayUnfinished,
                        rolloverBannerDismissed = false,
                    )
                }
            } else if (dateChanged) {
                interactionState.update {
                    it.copy(
                        yesterdayUnfinishedTasks = emptyList(),
                        rolloverBannerDismissed = false,
                    )
                }
            }
            val lastOutcome = rollover.processedDays.lastOrNull()?.mainOutcome
            when {
                rollover.totalMainFreezesEarned > 0 -> emitToast(
                    message = "Earned +${rollover.totalMainFreezesEarned} Main Freeze (${rollover.updatedStreakState.mainFreezeWallet}/3)",
                    tone = TodayToastTone.SUPER_STREAK,
                )

                rollover.totalMainFreezesConsumed > 0 -> emitToast(
                    message = "Main Freeze saved your streak (${rollover.updatedStreakState.mainFreezeWallet}/3 left)",
                    tone = TodayToastTone.INFO,
                )

                rollover.totalRoutineFreezesConsumed > 0 -> emitToast(
                    message = "Routine Freeze protected your streaks (${rollover.updatedStreakState.routineFreezeWallet}/3 left)",
                    tone = TodayToastTone.INFO,
                )

                lastOutcome == app.promise.core.domain.rollover.MainDayOutcome.BROKEN -> emitToast(
                    message = "Fresh start · 1 Signal + 30m study reignites your flame",
                    tone = TodayToastTone.INFO,
                )
            }
        }
    }

    private fun toggleTask(taskId: String) {
        viewModelScope.launch {
            val previousTier = liveTodaySnapshot.value?.streakEvaluation?.tier
            val feedback = todayRepository.toggleTaskCompletion(taskId)
            // Dismiss TaskActions sheet if toggled from within it
            if (interactionState.value.activeModal is TodayModal.TaskActions) {
                interactionState.update { it.copy(activeModal = TodayModal.None) }
            }
            emitFeedbackToast(feedback, previousTier)
        }
    }

    private fun openQuickAddTask() {
        val occupied = liveTodaySnapshot.value?.occupiedSignalSlots ?: 0
        val smartKind = if (occupied >= SignalCapEngine.MAX_DAILY_SIGNAL_SLOTS) TaskKind.NOISE else TaskKind.SIGNAL
        interactionState.update { it.copy(activeModal = TodayModal.AddTask(selectedKind = smartKind)) }
    }

    private fun openAddTask(initialKind: TaskKind) {
        val occupied = liveTodaySnapshot.value?.occupiedSignalSlots ?: 0
        if (initialKind == TaskKind.SIGNAL && occupied >= SignalCapEngine.MAX_DAILY_SIGNAL_SLOTS) {
            interactionState.update { it.copy(activeModal = TodayModal.SignalSlotsFull(pendingTitle = "")) }
        } else {
            interactionState.update { it.copy(activeModal = TodayModal.AddTask(selectedKind = initialKind)) }
        }
    }

    private fun updateEditTaskTitle(value: String) {
        interactionState.update { state ->
            val modal = state.activeModal
            if (modal is TodayModal.TaskActions) {
                state.copy(activeModal = modal.copy(draftTitle = value, validationError = null))
            } else {
                state
            }
        }
    }

    private fun saveEditTaskTitle() {
        val modal = interactionState.value.activeModal as? TodayModal.TaskActions ?: return
        val trimmed = modal.draftTitle.trim()
        if (trimmed.isEmpty()) {
            interactionState.update {
                it.copy(activeModal = modal.copy(validationError = "Enter a task title first"))
            }
            return
        }
        viewModelScope.launch {
            todayRepository.updateTaskTitle(modal.task.id, trimmed)
            interactionState.update { it.copy(activeModal = TodayModal.None) }
            emitToast(message = "Task updated", tone = TodayToastTone.INFO)
        }
    }

    private fun updateDraftTitle(value: String) {
        interactionState.update { state ->
            val modal = state.activeModal
            if (modal is TodayModal.AddTask) {
                state.copy(activeModal = modal.copy(draftTitle = value, validationError = null))
            } else {
                state
            }
        }
    }

    private fun selectDraftKind(kind: TaskKind) {
        interactionState.update { state ->
            val modal = state.activeModal
            if (modal is TodayModal.AddTask) {
                state.copy(activeModal = modal.copy(selectedKind = kind, validationError = null))
            } else {
                state
            }
        }
    }

    private fun submitNewTask() {
        val modal = interactionState.value.activeModal as? TodayModal.AddTask ?: return
        val title = modal.draftTitle.trim()
        if (title.isEmpty()) {
            interactionState.update {
                it.copy(activeModal = modal.copy(validationError = "Enter a task title first"))
            }
            return
        }

        viewModelScope.launch {
            val date = currentLogicalDate.value
            when (todayRepository.addTask(logicalDate = date, title = title, kind = modal.selectedKind)) {
                is AddTodayTaskResult.Added -> {
                    interactionState.update { it.copy(activeModal = TodayModal.None) }
                }

                is AddTodayTaskResult.SignalSlotsFull -> {
                    interactionState.update {
                        it.copy(activeModal = TodayModal.SignalSlotsFull(pendingTitle = title))
                    }
                }
            }
        }
    }

    private fun addPendingAsNoise(title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            interactionState.update {
                it.copy(activeModal = TodayModal.AddTask(selectedKind = TaskKind.NOISE))
            }
            return
        }
        viewModelScope.launch {
            todayRepository.addTask(
                logicalDate = currentLogicalDate.value,
                title = trimmed,
                kind = TaskKind.NOISE,
            )
            interactionState.update { it.copy(activeModal = TodayModal.None) }
            emitToast(message = "Added as Noise (+15 XP)", tone = TodayToastTone.INFO)
        }
    }

    private fun deleteSignalAndReplace(existingSignalId: String, pendingTitle: String) {
        viewModelScope.launch {
            val modal = interactionState.value.activeModal as? TodayModal.SignalSlotsFull
            val pendingConvertId = modal?.pendingConvertTaskId
            val deleted = todayRepository.deleteTask(existingSignalId)
            val trimmed = pendingTitle.trim()

            when {
                pendingConvertId != null -> {
                    todayRepository.convertTaskKind(pendingConvertId, TaskKind.SIGNAL)
                    interactionState.update { it.copy(activeModal = TodayModal.None) }
                    if (deleted != null && deleted.feedback.xpDelta < 0) {
                        emitToast(
                            message = "Promoted to Signal · ${deleted.feedback.xpDelta} XP revoked",
                            tone = TodayToastTone.REVOKED,
                        )
                    } else {
                        emitToast(message = "Promoted to Signal", tone = TodayToastTone.INFO)
                    }
                }

                trimmed.isNotEmpty() -> {
                    todayRepository.addTask(
                        logicalDate = currentLogicalDate.value,
                        title = trimmed,
                        kind = TaskKind.SIGNAL,
                    )
                    interactionState.update { it.copy(activeModal = TodayModal.None) }
                    if (deleted != null && deleted.feedback.xpDelta < 0) {
                        emitToast(
                            message = "Replaced Signal · ${deleted.feedback.xpDelta} XP revoked",
                            tone = TodayToastTone.REVOKED,
                        )
                    } else {
                        emitToast(message = "Signal slot replaced", tone = TodayToastTone.INFO)
                    }
                }

                else -> {
                    interactionState.update {
                        it.copy(activeModal = TodayModal.AddTask(selectedKind = TaskKind.SIGNAL))
                    }
                    if (deleted != null && deleted.feedback.xpDelta < 0) {
                        emitToast(
                            message = "${deleted.feedback.xpDelta} XP revoked · Slot freed",
                            tone = TodayToastTone.REVOKED,
                        )
                    }
                }
            }
        }
    }

    private fun deleteTask(taskId: String) {
        viewModelScope.launch {
            val deleted = todayRepository.deleteTask(taskId)
            interactionState.update { it.copy(activeModal = TodayModal.None) }
            if (deleted != null) {
                when {
                    deleted.feedback.xpDelta < 0 -> emitToast(
                        message = "${deleted.feedback.xpDelta} XP revoked",
                        tone = TodayToastTone.REVOKED,
                    )

                    deleted.feedback.xpDelta > 0 -> emitToast(
                        message = "+${deleted.feedback.xpDelta} XP Super Streak!",
                        tone = TodayToastTone.SUPER_STREAK,
                    )

                    deleted.freedSignalSlot -> emitToast(
                        message = "Signal slot freed",
                        tone = TodayToastTone.INFO,
                    )
                }
            }
        }
    }

    private fun convertTaskKind(taskId: String, targetKind: TaskKind) {
        viewModelScope.launch {
            when (todayRepository.convertTaskKind(taskId, targetKind)) {
                is ConvertTaskKindResult.Converted -> {
                    interactionState.update { it.copy(activeModal = TodayModal.None) }
                    val msg = if (targetKind == TaskKind.SIGNAL) "Promoted to Signal" else "Moved to Noise"
                    emitToast(message = msg, tone = TodayToastTone.INFO)
                }

                is ConvertTaskKindResult.BlockedBySignalCap -> {
                    interactionState.update {
                        it.copy(activeModal = TodayModal.SignalSlotsFull(pendingConvertTaskId = taskId))
                    }
                }

                ConvertTaskKindResult.TaskNotFound -> {
                    interactionState.update { it.copy(activeModal = TodayModal.None) }
                }
            }
        }
    }

    private fun tapRoutine(routineId: String) {
        viewModelScope.launch {
            val feedback = routineRepository.tapRoutine(routineId, currentLogicalDate.value)
            if (feedback.xpDelta > 0) {
                emitFeedbackToast(feedback, previousTier = null)
            }
        }
    }

    private fun toggleRolloverSelection(taskId: String) {
        interactionState.update { state ->
            val modal = state.activeModal as? TodayModal.RolloverReview ?: return@update state
            val next = if (taskId in modal.selectedIds) modal.selectedIds - taskId else modal.selectedIds + taskId
            state.copy(activeModal = modal.copy(selectedIds = next, blockedSignalTasks = emptyList()))
        }
    }

    private fun confirmRolloverMove(downgradeOverflowToNoise: Boolean) {
        val modal = interactionState.value.activeModal as? TodayModal.RolloverReview ?: return
        val idsToMove = modal.selectedIds.toList()
        if (idsToMove.isEmpty()) {
            interactionState.update { it.copy(activeModal = TodayModal.None, rolloverBannerDismissed = true) }
            return
        }

        viewModelScope.launch {
            val plan = todayRepository.moveYesterdayTasksToToday(
                taskIds = idsToMove,
                downgradeOverflowSignalsToNoise = downgradeOverflowToNoise,
            )
            val movedIds = plan.movedTasks.map { it.id }.toSet()
            val remainingYesterday = interactionState.value.yesterdayUnfinishedTasks.filterNot { it.id in movedIds }

            if (plan.blockedSignalTasks.isNotEmpty() && !downgradeOverflowToNoise) {
                interactionState.update {
                    it.copy(
                        yesterdayUnfinishedTasks = remainingYesterday,
                        activeModal = TodayModal.RolloverReview(
                            selectedIds = plan.blockedSignalTasks.map { t -> t.id }.toSet(),
                            blockedSignalTasks = plan.blockedSignalTasks,
                        ),
                    )
                }
            } else {
                interactionState.update {
                    it.copy(
                        yesterdayUnfinishedTasks = remainingYesterday,
                        rolloverBannerDismissed = remainingYesterday.isEmpty(),
                        activeModal = TodayModal.None,
                    )
                }
                if (plan.movedTasks.isNotEmpty()) {
                    val count = plan.movedTasks.size
                    emitToast(
                        message = "Moved $count ${if (count == 1) "task" else "tasks"} to Today",
                        tone = TodayToastTone.INFO,
                    )
                }
            }
        }
    }

    private fun emitFeedbackToast(feedback: GamificationFeedback, previousTier: DailyStreakTier?) {
        val currentTier = liveTodaySnapshot.value?.streakEvaluation?.tier
        val rankUp = feedback.rankUp
        when {
            rankUp != null -> emitToast(
                message = "Rank Up · ${rankUp.newRank.displayName} (+${feedback.xpDelta} XP)",
                tone = TodayToastTone.RANK_UP,
            )

            previousTier != DailyStreakTier.SUPER_STREAK && currentTier == DailyStreakTier.SUPER_STREAK -> emitToast(
                message = "Super Streak! +50% Daily XP (+${feedback.xpDelta} XP)",
                tone = TodayToastTone.SUPER_STREAK,
            )

            feedback.xpDelta > 0 -> emitToast(
                message = "+${feedback.xpDelta} XP",
                tone = TodayToastTone.XP_GAIN,
            )

            feedback.xpDelta < 0 -> emitToast(
                message = "${feedback.xpDelta} XP revoked",
                tone = TodayToastTone.REVOKED,
            )
        }
    }

    private fun emitToast(message: String, tone: TodayToastTone) {
        val id = ++toastSequence
        interactionState.update { it.copy(toast = TodayToast(id = id, message = message, tone = tone)) }
    }

    private fun currentTimeBucket(): RoutineBucket {
        val hour = dayClock.nowInstant().atZone(dayClock.zoneId()).hour
        return when (hour) {
            in 4..11 -> RoutineBucket.MORNING
            in 12..18 -> RoutineBucket.DAY
            else -> RoutineBucket.NIGHT
        }
    }

    private fun formatBoosterLabel(booster: XpBooster?): String? {
        if (booster == null) return null
        val remainingMs = (booster.expiresAtEpochMs - dayClock.nowInstant().toEpochMilli()).coerceAtLeast(0L)
        if (remainingMs == 0L) return null
        val hours = (remainingMs / 3_600_000L).coerceAtLeast(1L)
        return "2x XP · ${hours}h left"
    }

    private fun buildFlameHero(snapshot: TodaySnapshot): FlameHeroModel {
        val eval = snapshot.streakEvaluation
        val mins = snapshot.loggedStudyMinutes
        val signalCount = snapshot.tasks.count { it.kind == TaskKind.SIGNAL }
        val completedSignals = snapshot.tasks.count { it.kind == TaskKind.SIGNAL && it.isCompleted }

        return when (eval.tier) {
            DailyStreakTier.NONE -> {
                val taskRatio = if (eval.meetsTaskConditionForStreak) 1f else 0f
                val studyRatio = (mins.toFloat() / StreakEngine.STREAK_MIN_STUDY_MINUTES.toFloat()).coerceIn(0f, 1f)
                val progress = (taskRatio * 0.5f + studyRatio * 0.5f).coerceIn(0.06f, 0.96f)
                val subtitle = when {
                    eval.meetsTaskConditionForStreak && !eval.meetsStudyConditionForStreak ->
                        "${eval.remainingStudyMinutesForStreak}m study left to ignite your streak"

                    !eval.meetsTaskConditionForStreak && eval.meetsStudyConditionForStreak ->
                        "Complete 1 Signal or 50% of today's tasks"

                    else ->
                        "1 Signal or 50% tasks + 30m study lights your streak"
                }
                FlameHeroModel(
                    tier = DailyStreakTier.NONE,
                    headline = "Ignite Today",
                    subtitle = subtitle,
                    trailingStat = "$mins / 30m",
                    progress = progress,
                    meetsStreakTaskCondition = eval.meetsTaskConditionForStreak,
                    meetsStreakStudyCondition = eval.meetsStudyConditionForStreak,
                    completedSignals = completedSignals,
                    totalSignals = signalCount,
                )
            }

            DailyStreakTier.STREAK -> {
                val targetSignals = maxOf(signalCount, StreakEngine.SUPER_STREAK_MIN_SIGNALS)
                val signalRatio = (completedSignals.toFloat() / targetSignals.toFloat()).coerceIn(0f, 1f)
                val studyRatio = (mins.toFloat() / StreakEngine.SUPER_STREAK_MIN_STUDY_MINUTES.toFloat()).coerceIn(0f, 1f)
                val progress = (signalRatio * 0.5f + studyRatio * 0.5f).coerceIn(0.15f, 0.96f)

                val subtitle = when {
                    eval.remainingSignalCompletionsForSuper > 0 && eval.remainingStudyMinutesForSuper > 0 ->
                        "${eval.remainingSignalCompletionsForSuper} Signal + ${eval.remainingStudyMinutesForSuper}m left for Super Streak"

                    eval.remainingSignalCompletionsForSuper > 0 ->
                        "${eval.remainingSignalCompletionsForSuper} Signal left for Super Streak (+50% XP)"

                    else ->
                        "${eval.remainingStudyMinutesForSuper}m study left for Super Streak (+50% XP)"
                }
                FlameHeroModel(
                    tier = DailyStreakTier.STREAK,
                    headline = "${snapshot.displayedMainStreak}-Day Streak",
                    subtitle = subtitle,
                    trailingStat = "$mins / 90m",
                    progress = progress,
                    meetsStreakTaskCondition = eval.meetsTaskConditionForStreak,
                    meetsStreakStudyCondition = eval.meetsStudyConditionForStreak,
                    completedSignals = completedSignals,
                    totalSignals = signalCount,
                )
            }

            DailyStreakTier.SUPER_STREAK -> FlameHeroModel(
                tier = DailyStreakTier.SUPER_STREAK,
                headline = "Super Streak · ${snapshot.displayedMainStreak}d",
                subtitle = "All Signals cleared · ${mins}m studied today",
                trailingStat = "+50% XP",
                progress = 1f,
                meetsStreakTaskCondition = true,
                meetsStreakStudyCondition = true,
                completedSignals = completedSignals,
                totalSignals = signalCount,
            )
        }
    }
}

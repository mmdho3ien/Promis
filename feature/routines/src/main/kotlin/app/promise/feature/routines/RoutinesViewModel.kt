package app.promise.feature.routines

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.promise.core.data.repository.GamificationFeedback
import app.promise.core.data.repository.RoutineFreezeSummary
import app.promise.core.data.repository.RoutineRepository
import app.promise.core.data.repository.RoutineWithTodayLog
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineMode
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

private data class LocalRoutinesState(
    val activeModal: RoutinesModal = RoutinesModal.None,
    val toast: RoutinesToast? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RoutinesViewModel @Inject constructor(
    private val routineRepository: RoutineRepository,
    private val dayClock: DayClock,
) : ViewModel() {

    private val logicalDateFlow = MutableStateFlow(dayClock.logicalDateAt())
    private val localState = MutableStateFlow(LocalRoutinesState())
    private var toastSeq = 0L

    private val liveRoutines: StateFlow<List<RoutineWithTodayLog>?> = logicalDateFlow
        .flatMapLatest { date -> routineRepository.observeRoutinesForDate(date) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val liveFreezeSummary: StateFlow<RoutineFreezeSummary> = routineRepository
        .observeRoutineFreezeSummary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RoutineFreezeSummary())

    val uiState: StateFlow<RoutinesUiState> = combine(
        logicalDateFlow,
        liveRoutines,
        liveFreezeSummary,
        localState,
    ) { date, routines, freezeSummary, local ->
        if (routines == null) {
            RoutinesUiState(
                isLoading = true,
                logicalDate = date,
                freezeSummary = freezeSummary,
                activeModal = local.activeModal,
                toast = local.toast,
            )
        } else {
            val completedCount = routines.count { it.isCompletedToday }
            val totalCount = routines.size
            // Keep open Actions modal live-synced if user taps +1/-1 inside it
            val syncedModal = when (val m = local.activeModal) {
                is RoutinesModal.Actions -> {
                    val fresh = routines.firstOrNull { it.routine.id == m.item.routine.id }
                    if (fresh != null) RoutinesModal.Actions(fresh) else RoutinesModal.None
                }

                else -> m
            }
            RoutinesUiState(
                isLoading = false,
                logicalDate = date,
                routinesByBucket = routines.groupBy { it.routine.bucket },
                freezeSummary = freezeSummary,
                completedTodayCount = completedCount,
                totalActiveCount = totalCount,
                isPerfectToday = totalCount > 0 && completedCount == totalCount,
                activeModal = syncedModal,
                toast = local.toast,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RoutinesUiState(isLoading = true, logicalDate = dayClock.logicalDateAt()),
    )

    fun onIntent(intent: RoutinesIntent) {
        when (intent) {
            is RoutinesIntent.OpenCreate -> {
                localState.update {
                    it.copy(
                        activeModal = RoutinesModal.Editor(
                            editingRoutineId = null,
                            title = "",
                            bucket = intent.defaultBucket,
                            mode = RoutineMode.CHECK,
                            targetCount = 3,
                        ),
                    )
                }
            }

            is RoutinesIntent.OpenEdit -> {
                val r = intent.item.routine
                localState.update {
                    it.copy(
                        activeModal = RoutinesModal.Editor(
                            editingRoutineId = r.id,
                            title = r.title,
                            bucket = r.bucket,
                            mode = r.mode,
                            targetCount = if (r.mode == RoutineMode.COUNTER) r.targetCount.coerceAtLeast(2) else 3,
                        ),
                    )
                }
            }

            is RoutinesIntent.OpenActions -> {
                localState.update { it.copy(activeModal = RoutinesModal.Actions(intent.item)) }
            }

            is RoutinesIntent.UpdateDraftTitle -> {
                updateEditor { it.copy(title = intent.value, validationError = null) }
            }

            is RoutinesIntent.SelectDraftBucket -> {
                updateEditor { it.copy(bucket = intent.bucket) }
            }

            is RoutinesIntent.SelectDraftMode -> {
                updateEditor { it.copy(mode = intent.mode) }
            }

            is RoutinesIntent.SelectDraftTargetCount -> {
                updateEditor { it.copy(targetCount = intent.count.coerceIn(2, 50)) }
            }

            RoutinesIntent.SubmitEditor -> submitEditor()
            is RoutinesIntent.TapRoutine -> tapRoutine(intent.routineId)
            is RoutinesIntent.DecrementCounter -> decrementCounter(intent.routineId)
            is RoutinesIntent.DeleteRoutine -> deleteRoutine(intent.routineId)
            RoutinesIntent.DismissModal -> localState.update { it.copy(activeModal = RoutinesModal.None) }
            RoutinesIntent.DismissToast -> localState.update { it.copy(toast = null) }
            RoutinesIntent.RefreshDate -> {
                val latest = dayClock.logicalDateAt()
                if (logicalDateFlow.value != latest) {
                    logicalDateFlow.value = latest
                }
            }
        }
    }

    private fun updateEditor(transform: (RoutinesModal.Editor) -> RoutinesModal.Editor) {
        localState.update { state ->
            val editor = state.activeModal as? RoutinesModal.Editor ?: return@update state
            state.copy(activeModal = transform(editor))
        }
    }

    private fun submitEditor() {
        val editor = localState.value.activeModal as? RoutinesModal.Editor ?: return
        val trimmed = editor.title.trim()
        if (trimmed.isEmpty()) {
            updateEditor { it.copy(validationError = "Enter a routine name first") }
            return
        }

        val targetCount = if (editor.mode == RoutineMode.CHECK) 1 else editor.targetCount.coerceAtLeast(2)
        viewModelScope.launch {
            val editingId = editor.editingRoutineId
            if (editingId == null) {
                routineRepository.createRoutine(
                    title = trimmed,
                    bucket = editor.bucket,
                    mode = editor.mode,
                    targetCount = targetCount,
                )
                localState.update { it.copy(activeModal = RoutinesModal.None) }
                emitToast("Routine added", RoutinesToastTone.INFO)
            } else {
                routineRepository.updateRoutine(
                    routineId = editingId,
                    title = trimmed,
                    bucket = editor.bucket,
                    targetCount = targetCount,
                )
                localState.update { it.copy(activeModal = RoutinesModal.None) }
                emitToast("Routine updated", RoutinesToastTone.INFO)
            }
        }
    }

    private fun tapRoutine(routineId: String) {
        viewModelScope.launch {
            val feedback = routineRepository.tapRoutine(routineId, logicalDateFlow.value)
            emitFeedbackIfAny(feedback)
        }
    }

    private fun decrementCounter(routineId: String) {
        viewModelScope.launch {
            routineRepository.decrementCounter(routineId, logicalDateFlow.value)
        }
    }

    private fun deleteRoutine(routineId: String) {
        viewModelScope.launch {
            routineRepository.deleteRoutine(routineId)
            localState.update { it.copy(activeModal = RoutinesModal.None) }
            emitToast("Routine deleted", RoutinesToastTone.INFO)
        }
    }

    private fun emitFeedbackIfAny(feedback: GamificationFeedback) {
        val rankUp = feedback.rankUp
        when {
            rankUp != null -> emitToast(
                "Rank Up · ${rankUp.newRank.displayName} (+${feedback.xpDelta} XP)",
                RoutinesToastTone.RANK_UP,
            )

            feedback.xpDelta > 0 -> emitToast(
                "Consistency Milestone! +${feedback.xpDelta} XP",
                RoutinesToastTone.MILESTONE_XP,
            )
        }
    }

    private fun emitToast(message: String, tone: RoutinesToastTone) {
        val id = ++toastSeq
        localState.update { it.copy(toast = RoutinesToast(id = id, message = message, tone = tone)) }
    }
}

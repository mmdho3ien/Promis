package app.promise.feature.routines

import app.promise.core.data.repository.RoutineFreezeSummary
import app.promise.core.data.repository.RoutineWithTodayLog
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineMode
import java.time.LocalDate

enum class RoutinesToastTone {
    MILESTONE_XP,
    RANK_UP,
    INFO,
}

data class RoutinesToast(
    val id: Long,
    val message: String,
    val tone: RoutinesToastTone,
)

sealed interface RoutinesModal {
    data object None : RoutinesModal

    data class Editor(
        val editingRoutineId: String? = null,
        val title: String = "",
        val bucket: RoutineBucket = RoutineBucket.MORNING,
        val mode: RoutineMode = RoutineMode.CHECK,
        val targetCount: Int = 3,
        val validationError: String? = null,
    ) : RoutinesModal {
        val isEditing: Boolean get() = editingRoutineId != null
    }

    data class Actions(
        val item: RoutineWithTodayLog,
    ) : RoutinesModal
}

data class RoutinesUiState(
    val isLoading: Boolean = true,
    val logicalDate: LocalDate = LocalDate.of(2026, 1, 1),
    val routinesByBucket: Map<RoutineBucket, List<RoutineWithTodayLog>> = emptyMap(),
    val freezeSummary: RoutineFreezeSummary = RoutineFreezeSummary(),
    val completedTodayCount: Int = 0,
    val totalActiveCount: Int = 0,
    val isPerfectToday: Boolean = false,
    val activeModal: RoutinesModal = RoutinesModal.None,
    val toast: RoutinesToast? = null,
) {
    val isEmpty: Boolean get() = !isLoading && totalActiveCount == 0
}

sealed interface RoutinesIntent {
    data class OpenCreate(val defaultBucket: RoutineBucket = RoutineBucket.MORNING) : RoutinesIntent
    data class OpenEdit(val item: RoutineWithTodayLog) : RoutinesIntent
    data class OpenActions(val item: RoutineWithTodayLog) : RoutinesIntent
    data class UpdateDraftTitle(val value: String) : RoutinesIntent
    data class SelectDraftBucket(val bucket: RoutineBucket) : RoutinesIntent
    data class SelectDraftMode(val mode: RoutineMode) : RoutinesIntent
    data class SelectDraftTargetCount(val count: Int) : RoutinesIntent
    data object SubmitEditor : RoutinesIntent
    data class TapRoutine(val routineId: String) : RoutinesIntent
    data class DecrementCounter(val routineId: String) : RoutinesIntent
    data class DeleteRoutine(val routineId: String) : RoutinesIntent
    data object DismissModal : RoutinesIntent
    data object DismissToast : RoutinesIntent
    data object RefreshDate : RoutinesIntent
}

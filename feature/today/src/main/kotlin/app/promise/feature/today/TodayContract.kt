package app.promise.feature.today

import app.promise.core.data.repository.RoutineWithTodayLog
import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.signal.SignalCapEngine
import java.time.LocalDate

data class FlameHeroModel(
    val tier: DailyStreakTier = DailyStreakTier.NONE,
    val headline: String = "Ignite Today",
    val subtitle: String = "1 Signal or 50% tasks + 30m study lights your streak",
    val trailingStat: String = "0 / 30m",
    val progress: Float = 0f,
    val meetsStreakTaskCondition: Boolean = false,
    val meetsStreakStudyCondition: Boolean = false,
    val completedSignals: Int = 0,
    val totalSignals: Int = 0,
) {
    val isSuperStreak: Boolean get() = tier == DailyStreakTier.SUPER_STREAK
    val isStreakLit: Boolean get() = tier != DailyStreakTier.NONE
}

enum class TodayToastTone {
    XP_GAIN,
    SUPER_STREAK,
    RANK_UP,
    REVOKED,
    INFO,
}

data class TodayToast(
    val id: Long,
    val message: String,
    val tone: TodayToastTone,
)

sealed interface TodayModal {
    data object None : TodayModal

    data object FlameRules : TodayModal

    data class AddTask(
        val selectedKind: TaskKind,
        val draftTitle: String = "",
        val validationError: String? = null,
    ) : TodayModal

    /**
     * Triggered per locked PRD v1.3 §3.1 whenever user attempts to add or promote a 4th Signal
     * on a logical day where 3/3 Signal slots are already occupied (incomplete OR completed).
     */
    data class SignalSlotsFull(
        val pendingTitle: String = "",
        val pendingConvertTaskId: String? = null,
    ) : TodayModal

    data class TaskActions(
        val task: TodayTask,
        val draftTitle: String = task.title,
        val validationError: String? = null,
    ) : TodayModal

    data class RolloverReview(
        val selectedIds: Set<String>,
        val blockedSignalTasks: List<TodayTask> = emptyList(),
    ) : TodayModal
}

data class TodayUiState(
    val isLoading: Boolean = true,
    val logicalDate: LocalDate = LocalDate.of(2026, 1, 1),
    val totalXp: Int = 0,
    val displayedMainStreak: Int = 0,
    val mainFreezes: Int = 0,
    val activeBoosterLabel: String? = null,
    val loggedStudyMinutes: Int = 0,
    val flameHero: FlameHeroModel = FlameHeroModel(),
    val activeRoutineBucket: RoutineBucket = RoutineBucket.MORNING,
    val routinesByBucket: Map<RoutineBucket, List<RoutineWithTodayLog>> = emptyMap(),
    val signalTasks: List<TodayTask> = emptyList(),
    val noiseTasks: List<TodayTask> = emptyList(),
    val occupiedSignalSlots: Int = 0,
    val maxSignalSlots: Int = SignalCapEngine.MAX_DAILY_SIGNAL_SLOTS,
    val yesterdayUnfinishedTasks: List<TodayTask> = emptyList(),
    val rolloverBannerDismissed: Boolean = false,
    val activeModal: TodayModal = TodayModal.None,
    val toast: TodayToast? = null,
) {
    val showYesterdayBanner: Boolean
        get() = yesterdayUnfinishedTasks.isNotEmpty() && !rolloverBannerDismissed

    val allTodayRoutines: List<RoutineWithTodayLog>
        get() = RoutineBucket.entries.flatMap { routinesByBucket[it].orEmpty() }
}

sealed interface TodayIntent {
    data object RefreshRollover : TodayIntent
    data class ToggleTask(val taskId: String) : TodayIntent
    data class OpenAddTask(val initialKind: TaskKind) : TodayIntent
    data object OpenQuickAddTask : TodayIntent
    data object OpenFlameRules : TodayIntent
    data class UpdateDraftTitle(val value: String) : TodayIntent
    data class SelectDraftKind(val kind: TaskKind) : TodayIntent
    data object SubmitNewTask : TodayIntent
    data class AddPendingAsNoise(val title: String) : TodayIntent
    data class DeleteSignalAndReplace(val existingSignalId: String, val pendingTitle: String) : TodayIntent
    data class OpenTaskActions(val task: TodayTask) : TodayIntent
    data class UpdateEditTaskTitle(val value: String) : TodayIntent
    data object SaveEditTaskTitle : TodayIntent
    data class DeleteTask(val taskId: String) : TodayIntent
    data class ConvertTaskKind(val taskId: String, val targetKind: TaskKind) : TodayIntent
    data class TapRoutine(val routineId: String) : TodayIntent
    data class SelectRoutineBucket(val bucket: RoutineBucket) : TodayIntent
    data object OpenRolloverReview : TodayIntent
    data class ToggleRolloverTaskSelection(val taskId: String) : TodayIntent
    data class ConfirmRolloverMove(val downgradeOverflowToNoise: Boolean) : TodayIntent
    data object DismissRolloverBanner : TodayIntent
    data object DismissModal : TodayIntent
    data object DismissToast : TodayIntent
}

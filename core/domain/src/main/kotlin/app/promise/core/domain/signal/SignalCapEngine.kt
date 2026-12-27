package app.promise.core.domain.signal

import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TaskOrigin
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.model.XpBooster
import app.promise.core.domain.xp.XpEconomy
import app.promise.core.domain.xp.XpEvent
import app.promise.core.domain.xp.XpLedger
import app.promise.core.domain.xp.XpReference
import app.promise.core.domain.xp.XpSource
import java.time.LocalDate
import java.util.UUID

sealed interface SignalCapDecision {
    data object Allowed : SignalCapDecision

    data class SlotsFull(
        val occupiedSlots: Int,
        val maxSlots: Int = SignalCapEngine.MAX_DAILY_SIGNAL_SLOTS,
    ) : SignalCapDecision
}

data class DeleteTaskPlan(
    val removedTask: TodayTask,
    val freedSignalSlot: Boolean,
    val remainingTasksForDay: List<TodayTask>,
    val ledgerEventsToAppend: List<XpEvent>,
)

sealed interface ConvertTaskKindResult {
    data class Converted(
        val updatedTask: TodayTask,
        val updatedTasksForDay: List<TodayTask>,
        val ledgerEventsToAppend: List<XpEvent>,
    ) : ConvertTaskKindResult

    data class BlockedBySignalCap(
        val occupiedSlots: Int,
        val maxSlots: Int = SignalCapEngine.MAX_DAILY_SIGNAL_SLOTS,
    ) : ConvertTaskKindResult

    data object TaskNotFound : ConvertTaskKindResult
}

/**
 * Enforces the locked v1.3 hard daily cap of 3 TOTAL Signal slots per logical day (PRD v1.3 §3.1):
 * - Both incomplete AND completed Signal tasks occupy a slot.
 * - Checking off a Signal task does NOT free a slot.
 * - Deleting a Signal task frees its slot AND immediately revokes earned XP if it was completed.
 */
object SignalCapEngine {
    const val MAX_DAILY_SIGNAL_SLOTS: Int = 3

    /**
     * Resolves the canonical XP ledger reference ID for a [TodayTask] so synced items
     * (Projects, Homework, Exam stages) share ledger identity across screens.
     */
    fun xpReferenceFor(task: TodayTask): String = when (task.origin) {
        TaskOrigin.MANUAL -> XpReference.manualTodayTask(task.id)
        TaskOrigin.PROJECT -> XpReference.projectTask(requireNotNull(task.sourceId) {
            "PROJECT TodayTask ${task.id} must have a non-null sourceId."
        })
        TaskOrigin.HOMEWORK -> XpReference.homework(requireNotNull(task.sourceId) {
            "HOMEWORK TodayTask ${task.id} must have a non-null sourceId."
        })
        TaskOrigin.EXAM_STAGE -> requireNotNull(task.sourceId) {
            "EXAM_STAGE TodayTask ${task.id} must carry canonical exam stage sourceId."
        }
    }

    /**
     * Counts ALL Signal tasks scheduled for [logicalDate], regardless of completion state.
     */
    fun occupiedSignalSlots(tasksForDay: List<TodayTask>, logicalDate: LocalDate): Int =
        tasksForDay.count { it.logicalDate == logicalDate && it.kind == TaskKind.SIGNAL }

    fun remainingSignalSlots(tasksForDay: List<TodayTask>, logicalDate: LocalDate): Int =
        (MAX_DAILY_SIGNAL_SLOTS - occupiedSignalSlots(tasksForDay, logicalDate)).coerceAtLeast(0)

    /**
     * Checks whether adding a new task of [newKind] on [logicalDate] is permitted.
     * Noise tasks are always allowed (unlimited). Signal tasks require occupied < 3.
     */
    fun canAddTask(
        tasksForDay: List<TodayTask>,
        logicalDate: LocalDate,
        newKind: TaskKind,
    ): SignalCapDecision {
        if (newKind == TaskKind.NOISE) return SignalCapDecision.Allowed
        val occupied = occupiedSignalSlots(tasksForDay, logicalDate)
        return if (occupied < MAX_DAILY_SIGNAL_SLOTS) {
            SignalCapDecision.Allowed
        } else {
            SignalCapDecision.SlotsFull(occupiedSlots = occupied, maxSlots = MAX_DAILY_SIGNAL_SLOTS)
        }
    }

    /**
     * Plans deleting [taskId] from Today:
     * - Frees a daily Signal slot if the task was a Signal task.
     * - If the task was completed, appends exact XP revocation events (plus Super Streak reconciliation).
     */
    fun planDeleteTask(
        tasksForDay: List<TodayTask>,
        taskId: String,
        existingLedger: List<XpEvent>,
        timestampEpochMs: Long,
        isSuperStreakAfterDelete: (remainingTasks: List<TodayTask>) -> Boolean,
        idGenerator: () -> String = { UUID.randomUUID().toString() },
    ): DeleteTaskPlan? {
        val target = tasksForDay.firstOrNull { it.id == taskId } ?: return null
        val remaining = tasksForDay.filterNot { it.id == taskId }
        val superAfter = isSuperStreakAfterDelete(remaining)

        val ledgerEvents = if (target.isCompleted) {
            XpLedger.planRevoke(
                existingEvents = existingLedger,
                referenceId = xpReferenceFor(target),
                timestampEpochMs = timestampEpochMs,
                isSuperStreakActiveAfterRevoke = superAfter,
                idGenerator = idGenerator,
            )
        } else {
            // Even deleting an INCOMPLETE Signal task can change Super Streak qualification!
            // Example: user had 2 completed Signals + 1 incomplete Signal + 90m study (not 100% signals).
            // Deleting the 3rd incomplete Signal leaves 2/2 Signals completed -> Super Streak triggers!
            listOfNotNull(
                XpLedger.planSuperStreakReconciliation(
                    existingEvents = existingLedger,
                    logicalDate = target.logicalDate,
                    timestampEpochMs = timestampEpochMs,
                    isSuperStreakActiveForDay = superAfter,
                    idGenerator = idGenerator,
                ),
            )
        }

        return DeleteTaskPlan(
            removedTask = target,
            freedSignalSlot = target.kind == TaskKind.SIGNAL,
            remainingTasksForDay = remaining,
            ledgerEventsToAppend = ledgerEvents,
        )
    }

    /**
     * Plans converting a task between [TaskKind.SIGNAL] and [TaskKind.NOISE].
     * Enforces the 3-slot Signal cap when upgrading Noise -> Signal and adjusts XP if already completed.
     */
    fun planConvertKind(
        tasksForDay: List<TodayTask>,
        taskId: String,
        targetKind: TaskKind,
        existingLedger: List<XpEvent>,
        timestampEpochMs: Long,
        activeBooster: XpBooster? = null,
        isSuperStreakAfterConvert: (updatedTasks: List<TodayTask>) -> Boolean,
        idGenerator: () -> String = { UUID.randomUUID().toString() },
    ): ConvertTaskKindResult {
        val current = tasksForDay.firstOrNull { it.id == taskId }
            ?: return ConvertTaskKindResult.TaskNotFound

        if (current.kind == targetKind) {
            return ConvertTaskKindResult.Converted(
                updatedTask = current,
                updatedTasksForDay = tasksForDay,
                ledgerEventsToAppend = emptyList(),
            )
        }

        if (targetKind == TaskKind.SIGNAL) {
            val occupied = occupiedSignalSlots(tasksForDay, current.logicalDate)
            if (occupied >= MAX_DAILY_SIGNAL_SLOTS) {
                return ConvertTaskKindResult.BlockedBySignalCap(
                    occupiedSlots = occupied,
                    maxSlots = MAX_DAILY_SIGNAL_SLOTS,
                )
            }
        }

        val updatedTask = current.copy(kind = targetKind)
        val updatedTasks = tasksForDay.map { if (it.id == taskId) updatedTask else it }
        val superAfter = isSuperStreakAfterConvert(updatedTasks)

        val eventsToAppend = mutableListOf<XpEvent>()
        if (current.isCompleted && (current.origin == TaskOrigin.MANUAL || current.origin == TaskOrigin.PROJECT)) {
            val refId = xpReferenceFor(current)
            val revokeEvents = XpLedger.planRevoke(
                existingEvents = existingLedger,
                referenceId = refId,
                timestampEpochMs = timestampEpochMs,
                isSuperStreakActiveAfterRevoke = false, // final reconciliation runs after re-earn
                idGenerator = idGenerator,
            )
            // Keep only the direct revoke event; perform single clean Super Streak reconciliation at the end
            val directRevoke = revokeEvents.filter { it.source != XpSource.SUPER_STREAK_DAILY_BONUS }
            eventsToAppend += directRevoke

            val afterRevokeLedger = existingLedger + directRevoke
            val newSource = if (targetKind == TaskKind.SIGNAL) XpSource.SIGNAL_TASK else XpSource.NOISE_TASK
            val earnEvents = XpLedger.planEarn(
                existingEvents = afterRevokeLedger,
                logicalDate = current.logicalDate,
                timestampEpochMs = timestampEpochMs,
                source = newSource,
                referenceId = refId,
                baseXp = XpEconomy.taskBaseXp(targetKind),
                activeBooster = activeBooster,
                isSuperStreakActiveForDay = superAfter,
                idGenerator = idGenerator,
            )
            eventsToAppend += earnEvents
        } else {
            val reconcile = XpLedger.planSuperStreakReconciliation(
                existingEvents = existingLedger,
                logicalDate = current.logicalDate,
                timestampEpochMs = timestampEpochMs,
                isSuperStreakActiveForDay = superAfter,
                idGenerator = idGenerator,
            )
            if (reconcile != null) eventsToAppend += reconcile
        }

        return ConvertTaskKindResult.Converted(
            updatedTask = updatedTask,
            updatedTasksForDay = updatedTasks,
            ledgerEventsToAppend = eventsToAppend,
        )
    }
}

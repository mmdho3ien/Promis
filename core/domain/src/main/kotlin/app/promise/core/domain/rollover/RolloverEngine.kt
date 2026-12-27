package app.promise.core.domain.rollover

import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.model.Routine
import app.promise.core.domain.model.RoutineDayLog
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.routine.RoutineEngine
import app.promise.core.domain.routine.RoutineMilestoneAward
import app.promise.core.domain.signal.SignalCapDecision
import app.promise.core.domain.signal.SignalCapEngine
import app.promise.core.domain.streak.DailyActivitySnapshot
import app.promise.core.domain.streak.StreakEngine
import java.time.LocalDate

data class DayClosureInput(
    val activity: DailyActivitySnapshot,
    val routineLogsById: Map<String, RoutineDayLog> = emptyMap(),
    val unfinishedTodayTasks: List<TodayTask> = emptyList(),
)

enum class MainDayOutcome {
    SUPER_STREAK,
    STREAK,
    FROZEN,
    BROKEN,
    INACTIVE,
}

data class DayRolloverSummary(
    val logicalDate: LocalDate,
    val mainOutcome: MainDayOutcome,
    val mainFreezesEarned: Int,
    val mainFreezesConsumed: Int,
    val routineFreezesEarned: Int,
    val routineFreezesConsumed: Int,
    val wasPerfectRoutineDay: Boolean,
    val routineMilestonesAwarded: List<RoutineMilestoneAward>,
)

data class RolloverResult(
    val updatedStreakState: StreakState,
    val updatedRoutines: List<Routine>,
    val processedDays: List<DayRolloverSummary>,
    val routineMilestonesAwarded: List<RoutineMilestoneAward>,
    val yesterdayUnfinishedTasks: List<TodayTask>,
    val clockRollbackDetected: Boolean = false,
) {
    val totalMainFreezesConsumed: Int get() = processedDays.sumOf { it.mainFreezesConsumed }
    val totalMainFreezesEarned: Int get() = processedDays.sumOf { it.mainFreezesEarned }
    val totalRoutineFreezesConsumed: Int get() = processedDays.sumOf { it.routineFreezesConsumed }
    val totalRoutineFreezesEarned: Int get() = processedDays.sumOf { it.routineFreezesEarned }
    val shouldShowYesterdayBanner: Boolean get() = yesterdayUnfinishedTasks.isNotEmpty()
}

data class RolloverTasksPlan(
    val movedTasks: List<TodayTask>,
    val blockedSignalTasks: List<TodayTask>,
    val resultingTodayTasks: List<TodayTask>,
)

/**
 * Deterministic client-side Lazy Rollover Engine triggered at 04:00 AM boundary (PRD v1.3 §4.2 & §5).
 *
 * Guarantees:
 * - Day-0 brand-new accounts (`lastActiveLogicalDate == null`) never lose streaks or consume freezes.
 * - Backwards device clock jumps (`currentLogicalDate < lastActiveLogicalDate`) never corrupt state.
 * - Multi-day offline absences are settled chronologically day by day.
 * - Freezes are NEVER wasted when a streak is already 0.
 * - When multiple routines are missed on a day with limited Routine Freezes, highest-streak routines
 *   are saved first (deterministic tie-break by routine ID).
 * - 7 consecutive freeze-free Streak days = +1 Main Freeze (cap 3).
 * - 7 consecutive freeze-free Super Streak days = +2 Main Freezes (cap 3, replacing the +1 tier).
 * - 7 consecutive 100% Routine days = +1 Routine Freeze (cap 3).
 */
object RolloverEngine {

    fun settleUpTo(
        previousState: StreakState,
        routines: List<Routine>,
        currentLogicalDate: LocalDate,
        historyByDate: Map<LocalDate, DayClosureInput> = emptyMap(),
    ): RolloverResult {
        val lastActive = previousState.lastActiveLogicalDate

        // 1. Day-0 brand-new account protection (PRD v1.3 §4.2, §5)
        if (lastActive == null) {
            return RolloverResult(
                updatedStreakState = previousState.copy(lastActiveLogicalDate = currentLogicalDate),
                updatedRoutines = routines,
                processedDays = emptyList(),
                routineMilestonesAwarded = emptyList(),
                yesterdayUnfinishedTasks = emptyList(),
                clockRollbackDetected = false,
            )
        }

        // 2. Clock rollback guard (device clock moved backwards)
        if (currentLogicalDate.isBefore(lastActive)) {
            return RolloverResult(
                updatedStreakState = previousState,
                updatedRoutines = routines,
                processedDays = emptyList(),
                routineMilestonesAwarded = emptyList(),
                yesterdayUnfinishedTasks = emptyList(),
                clockRollbackDetected = true,
            )
        }

        // 3. Same logical day -> nothing to settle
        if (currentLogicalDate == lastActive) {
            return RolloverResult(
                updatedStreakState = previousState,
                updatedRoutines = routines,
                processedDays = emptyList(),
                routineMilestonesAwarded = emptyList(),
                yesterdayUnfinishedTasks = emptyList(),
                clockRollbackDetected = false,
            )
        }

        // 4. Chronologically settle every closed logical day in [lastActive, currentLogicalDate)
        var currentMainStreak = previousState.currentMainStreak
        var longestMainStreak = previousState.longestMainStreak
        var freezeFreeStreakDays = previousState.consecutiveFreezeFreeStreakDays
        var freezeFreeSuperDays = previousState.consecutiveFreezeFreeSuperStreakDays
        var mainFreezeWallet = previousState.mainFreezeWallet
        var routineFreezeWallet = previousState.routineFreezeWallet
        var consecutivePerfectRoutineDays = previousState.consecutivePerfectRoutineDays
        var totalSuperStreakDays = previousState.totalSuperStreakDays
        var totalPerfectRoutineDays = previousState.totalPerfectRoutineDays

        val workingRoutines = routines.associateBy { it.id }.toMutableMap()
        val summaries = mutableListOf<DayRolloverSummary>()
        val allMilestones = mutableListOf<RoutineMilestoneAward>()

        var day: LocalDate = lastActive
        while (day.isBefore(currentLogicalDate)) {
            val dayInput = historyByDate[day] ?: DayClosureInput(activity = DailyActivitySnapshot.empty(day))
            val evaluation = StreakEngine.evaluate(dayInput.activity)

            var mainEarnedToday = 0
            var mainConsumedToday = 0
            val mainOutcome: MainDayOutcome

            when (evaluation.tier) {
                DailyStreakTier.SUPER_STREAK -> {
                    currentMainStreak += 1
                    if (currentMainStreak > longestMainStreak) longestMainStreak = currentMainStreak
                    freezeFreeStreakDays += 1
                    freezeFreeSuperDays += 1
                    totalSuperStreakDays += 1
                    mainOutcome = MainDayOutcome.SUPER_STREAK

                    if (freezeFreeSuperDays >= StreakState.DAYS_PER_FREEZE_EARN) {
                        val before = mainFreezeWallet
                        mainFreezeWallet = (mainFreezeWallet + 2).coerceAtMost(StreakState.MAX_MAIN_FREEZES)
                        mainEarnedToday = mainFreezeWallet - before
                        freezeFreeSuperDays = 0
                        // Do not double-award the +1 normal freeze on the same 7-day milestone
                        if (freezeFreeStreakDays >= StreakState.DAYS_PER_FREEZE_EARN) {
                            freezeFreeStreakDays -= StreakState.DAYS_PER_FREEZE_EARN
                        }
                    } else if (freezeFreeStreakDays >= StreakState.DAYS_PER_FREEZE_EARN) {
                        val before = mainFreezeWallet
                        mainFreezeWallet = (mainFreezeWallet + 1).coerceAtMost(StreakState.MAX_MAIN_FREEZES)
                        mainEarnedToday = mainFreezeWallet - before
                        freezeFreeStreakDays = 0
                    }
                }

                DailyStreakTier.STREAK -> {
                    currentMainStreak += 1
                    if (currentMainStreak > longestMainStreak) longestMainStreak = currentMainStreak
                    freezeFreeStreakDays += 1
                    freezeFreeSuperDays = 0
                    mainOutcome = MainDayOutcome.STREAK

                    if (freezeFreeStreakDays >= StreakState.DAYS_PER_FREEZE_EARN) {
                        val before = mainFreezeWallet
                        mainFreezeWallet = (mainFreezeWallet + 1).coerceAtMost(StreakState.MAX_MAIN_FREEZES)
                        mainEarnedToday = mainFreezeWallet - before
                        freezeFreeStreakDays = 0
                    }
                }

                DailyStreakTier.NONE -> {
                    freezeFreeStreakDays = 0
                    freezeFreeSuperDays = 0
                    if (currentMainStreak > 0 && mainFreezeWallet > 0) {
                        mainFreezeWallet -= 1
                        mainConsumedToday = 1
                        mainOutcome = MainDayOutcome.FROZEN
                    } else if (currentMainStreak > 0) {
                        currentMainStreak = 0
                        mainOutcome = MainDayOutcome.BROKEN
                    } else {
                        mainOutcome = MainDayOutcome.INACTIVE
                    }
                }
            }

            // Settle active routines that already existed on `day`
            val activeForDay = workingRoutines.values
                .filter { it.isActive && !it.createdLogicalDate.isAfter(day) }
                .sortedWith(compareByDescending<Routine> { it.currentStreak }.thenBy { it.id })

            var routineEarnedToday = 0
            var routineConsumedToday = 0
            val dayMilestones = mutableListOf<RoutineMilestoneAward>()
            var allRoutinesCompleted = activeForDay.isNotEmpty()

            for (routine in activeForDay) {
                val log = dayInput.routineLogsById[routine.id]
                val completed = log?.isCompleted == true
                if (completed) {
                    val nextStreak = routine.currentStreak + 1
                    val nextLongest = maxOf(routine.longestStreak, nextStreak)
                    val newlyAwarded = RoutineEngine.newlyReachedMilestones(
                        routine = routine,
                        effectiveStreak = nextStreak,
                        logicalDate = day,
                    )
                    dayMilestones += newlyAwarded
                    allMilestones += newlyAwarded
                    workingRoutines[routine.id] = routine.copy(
                        currentStreak = nextStreak,
                        longestStreak = nextLongest,
                        awardedMilestones = routine.awardedMilestones + newlyAwarded.map { it.milestoneDays },
                    )
                } else {
                    allRoutinesCompleted = false
                    if (routine.currentStreak > 0 && routineFreezeWallet > 0) {
                        routineFreezeWallet -= 1
                        routineConsumedToday += 1
                        // Mini-streak preserved without incrementing
                    } else if (routine.currentStreak > 0) {
                        workingRoutines[routine.id] = routine.copy(currentStreak = 0)
                    }
                }
            }

            if (activeForDay.isNotEmpty()) {
                if (allRoutinesCompleted) {
                    consecutivePerfectRoutineDays += 1
                    totalPerfectRoutineDays += 1
                    if (consecutivePerfectRoutineDays >= StreakState.DAYS_PER_FREEZE_EARN) {
                        val before = routineFreezeWallet
                        routineFreezeWallet = (routineFreezeWallet + 1).coerceAtMost(StreakState.MAX_ROUTINE_FREEZES)
                        routineEarnedToday = routineFreezeWallet - before
                        consecutivePerfectRoutineDays = 0
                    }
                } else {
                    consecutivePerfectRoutineDays = 0
                }
            }

            summaries += DayRolloverSummary(
                logicalDate = day,
                mainOutcome = mainOutcome,
                mainFreezesEarned = mainEarnedToday,
                mainFreezesConsumed = mainConsumedToday,
                routineFreezesEarned = routineEarnedToday,
                routineFreezesConsumed = routineConsumedToday,
                wasPerfectRoutineDay = allRoutinesCompleted,
                routineMilestonesAwarded = dayMilestones,
            )

            day = day.plusDays(1)
        }

        val yesterday = currentLogicalDate.minusDays(1)
        val yesterdayUnfinished = historyByDate[yesterday]
            ?.unfinishedTodayTasks
            ?.filter { !it.isCompleted }
            .orEmpty()

        // Preserve original list order for routines
        val orderedUpdatedRoutines = routines.map { workingRoutines.getValue(it.id) }

        val updatedState = StreakState(
            currentMainStreak = currentMainStreak,
            longestMainStreak = longestMainStreak,
            consecutiveFreezeFreeStreakDays = freezeFreeStreakDays,
            consecutiveFreezeFreeSuperStreakDays = freezeFreeSuperDays,
            mainFreezeWallet = mainFreezeWallet,
            routineFreezeWallet = routineFreezeWallet,
            consecutivePerfectRoutineDays = consecutivePerfectRoutineDays,
            totalSuperStreakDays = totalSuperStreakDays,
            totalPerfectRoutineDays = totalPerfectRoutineDays,
            lastActiveLogicalDate = currentLogicalDate,
        )

        return RolloverResult(
            updatedStreakState = updatedState,
            updatedRoutines = orderedUpdatedRoutines,
            processedDays = summaries,
            routineMilestonesAwarded = allMilestones,
            yesterdayUnfinishedTasks = yesterdayUnfinished,
            clockRollbackDetected = false,
        )
    }

    /**
     * Moves user-selected unfinished tasks from yesterday into [targetLogicalDate] while strictly
     * enforcing the 3-slot daily Signal cap. Any Signal task that exceeds the cap is returned in
     * [RolloverTasksPlan.blockedSignalTasks] so the UI can offer Delete/Replace or Move as Noise.
     */
    fun planMoveTasksToToday(
        selectedTasks: List<TodayTask>,
        existingTodayTasks: List<TodayTask>,
        targetLogicalDate: LocalDate,
        downgradeOverflowSignalsToNoise: Boolean = false,
    ): RolloverTasksPlan {
        val currentList = existingTodayTasks.toMutableList()
        val moved = mutableListOf<TodayTask>()
        val blocked = mutableListOf<TodayTask>()

        for (task in selectedTasks) {
            if (task.isCompleted) continue
            val decision = SignalCapEngine.canAddTask(currentList, targetLogicalDate, task.kind)
            when (decision) {
                is SignalCapDecision.Allowed -> {
                    val rolled = task.copy(
                        logicalDate = targetLogicalDate,
                        isCompleted = false,
                        completedAtEpochMs = null,
                    )
                    currentList += rolled
                    moved += rolled
                }

                is SignalCapDecision.SlotsFull -> {
                    if (downgradeOverflowSignalsToNoise) {
                        val downgraded = task.copy(
                            logicalDate = targetLogicalDate,
                            kind = TaskKind.NOISE,
                            isCompleted = false,
                            completedAtEpochMs = null,
                        )
                        currentList += downgraded
                        moved += downgraded
                    } else {
                        blocked += task
                    }
                }
            }
        }

        return RolloverTasksPlan(
            movedTasks = moved,
            blockedSignalTasks = blocked,
            resultingTodayTasks = currentList,
        )
    }
}

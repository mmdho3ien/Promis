package app.promise.core.domain.routine

import app.promise.core.domain.model.Routine
import app.promise.core.domain.model.RoutineDayLog
import app.promise.core.domain.model.RoutineMode
import app.promise.core.domain.xp.XpEconomy
import java.time.LocalDate

data class RoutineMilestoneAward(
    val routineId: String,
    val logicalDate: LocalDate,
    val milestoneDays: Int,
    val xpAmount: Int,
)

/**
 * Pure business rules for Daily Routines (PRD v1.3 §3.4):
 * - Check or Counter modes; 0 direct daily XP.
 * - Independent mini-streaks per routine.
 * - Consistency milestone payouts (14d: +100, 30d: +250, 60d: +500, 100d: +1000 XP) strictly once per milestone.
 */
object RoutineEngine {

    /**
     * Toggles a CHECK routine or increments a COUNTER routine (clamped at targetCount).
     */
    fun tapRoutine(routine: Routine, currentLog: RoutineDayLog?, logicalDate: LocalDate): RoutineDayLog {
        val current = currentLog?.currentCount ?: 0
        val next = when (routine.mode) {
            RoutineMode.CHECK -> if (current >= 1) 0 else 1
            RoutineMode.COUNTER -> (current + 1).coerceAtMost(routine.targetCount)
        }
        return RoutineDayLog(
            routineId = routine.id,
            logicalDate = logicalDate,
            currentCount = next,
            targetCount = routine.targetCount,
        )
    }

    fun decrementCounter(routine: Routine, currentLog: RoutineDayLog?, logicalDate: LocalDate): RoutineDayLog {
        val current = currentLog?.currentCount ?: 0
        return RoutineDayLog(
            routineId = routine.id,
            logicalDate = logicalDate,
            currentCount = (current - 1).coerceAtLeast(0),
            targetCount = routine.targetCount,
        )
    }

    /**
     * Live mini-streak integer displayed for a routine during the active day before rollover settles.
     */
    fun displayedStreak(routine: Routine, todayLog: RoutineDayLog?): Int =
        if (todayLog?.isCompleted == true) routine.currentStreak + 1 else routine.currentStreak

    /**
     * Returns any consistency milestones (14, 30, 60, 100 days) newly reached at [effectiveStreak]
     * that have not yet been awarded for [routine].
     */
    fun newlyReachedMilestones(
        routine: Routine,
        effectiveStreak: Int,
        logicalDate: LocalDate,
    ): List<RoutineMilestoneAward> =
        XpEconomy.ROUTINE_MILESTONE_DAYS
            .filter { milestone -> milestone <= effectiveStreak && milestone !in routine.awardedMilestones }
            .map { milestone ->
                RoutineMilestoneAward(
                    routineId = routine.id,
                    logicalDate = logicalDate,
                    milestoneDays = milestone,
                    xpAmount = requireNotNull(XpEconomy.routineMilestoneXp(milestone)),
                )
            }

    /**
     * True iff there is at least one active routine and every active routine on [logicalDate] is completed.
     */
    fun isPerfectRoutineDay(
        routines: List<Routine>,
        logsByRoutineId: Map<String, RoutineDayLog>,
        logicalDate: LocalDate,
    ): Boolean {
        val activeForDay = routines.filter { it.isActive && !it.createdLogicalDate.isAfter(logicalDate) }
        if (activeForDay.isEmpty()) return false
        return activeForDay.all { routine -> logsByRoutineId[routine.id]?.isCompleted == true }
    }
}

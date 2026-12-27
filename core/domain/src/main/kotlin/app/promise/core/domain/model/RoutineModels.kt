package app.promise.core.domain.model

import java.time.LocalDate

enum class RoutineBucket {
    MORNING,
    DAY,
    NIGHT,
}

enum class RoutineMode {
    CHECK,
    COUNTER,
}

/**
 * Everyday daily routine with independent mini-streak and milestone tracking (PRD v1.3 §3.4).
 * Daily check-offs award 0 direct XP; consistency milestones (14d, 30d, 60d, 100d) award XP once per milestone.
 */
data class Routine(
    val id: String,
    val title: String,
    val bucket: RoutineBucket,
    val mode: RoutineMode,
    val targetCount: Int = 1,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val awardedMilestones: Set<Int> = emptySet(),
    val createdLogicalDate: LocalDate,
    val isActive: Boolean = true,
) {
    init {
        require(targetCount >= 1) { "Routine targetCount must be >= 1." }
        if (mode == RoutineMode.CHECK) {
            require(targetCount == 1) { "CHECK routines must have targetCount == 1." }
        }
        require(currentStreak >= 0) { "Routine streak cannot be negative." }
    }
}

/**
 * Per-day completion log for a single [Routine].
 */
data class RoutineDayLog(
    val routineId: String,
    val logicalDate: LocalDate,
    val currentCount: Int,
    val targetCount: Int,
) {
    val isCompleted: Boolean
        get() = currentCount >= targetCount && targetCount >= 1
}

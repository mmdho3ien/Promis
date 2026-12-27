package app.promise.core.domain.streak

import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TodayTask
import java.time.LocalDate

/**
 * Snapshot of a user's activity on a single logical date (04:00 AM .. 03:59:59 AM next day).
 */
data class DailyActivitySnapshot(
    val logicalDate: LocalDate,
    val totalTodayTasks: Int,
    val completedTodayTasks: Int,
    val totalSignalTasks: Int,
    val completedSignalTasks: Int,
    val loggedStudyMinutes: Int,
) {
    init {
        require(totalTodayTasks >= 0) { "totalTodayTasks cannot be negative." }
        require(completedTodayTasks in 0..totalTodayTasks) {
            "completedTodayTasks ($completedTodayTasks) must be in 0..$totalTodayTasks."
        }
        require(totalSignalTasks in 0..totalTodayTasks) {
            "totalSignalTasks ($totalSignalTasks) must be in 0..$totalTodayTasks."
        }
        require(completedSignalTasks in 0..totalSignalTasks) {
            "completedSignalTasks ($completedSignalTasks) must be in 0..$totalSignalTasks."
        }
        require(completedSignalTasks <= completedTodayTasks) {
            "completedSignalTasks ($completedSignalTasks) cannot exceed completedTodayTasks ($completedTodayTasks)."
        }
        require(loggedStudyMinutes >= 0) { "loggedStudyMinutes cannot be negative." }
    }

    companion object {
        fun empty(logicalDate: LocalDate): DailyActivitySnapshot = DailyActivitySnapshot(
            logicalDate = logicalDate,
            totalTodayTasks = 0,
            completedTodayTasks = 0,
            totalSignalTasks = 0,
            completedSignalTasks = 0,
            loggedStudyMinutes = 0,
        )

        fun from(
            logicalDate: LocalDate,
            tasksForDay: List<TodayTask>,
            loggedStudyMinutes: Int,
        ): DailyActivitySnapshot {
            val dayTasks = tasksForDay.filter { it.logicalDate == logicalDate }
            val signals = dayTasks.filter { it.kind == TaskKind.SIGNAL }
            return DailyActivitySnapshot(
                logicalDate = logicalDate,
                totalTodayTasks = dayTasks.size,
                completedTodayTasks = dayTasks.count { it.isCompleted },
                totalSignalTasks = signals.size,
                completedSignalTasks = signals.count { it.isCompleted },
                loggedStudyMinutes = loggedStudyMinutes.coerceAtLeast(0),
            )
        }
    }
}

data class DailyStreakEvaluation(
    val tier: DailyStreakTier,
    val meetsFiftyPercentTasks: Boolean,
    val meetsAtLeastOneSignal: Boolean,
    val meetsTaskConditionForStreak: Boolean,
    val meetsStudyConditionForStreak: Boolean,
    val remainingStudyMinutesForStreak: Int,
    val meetsSignalConditionForSuper: Boolean,
    val meetsStudyConditionForSuper: Boolean,
    val remainingStudyMinutesForSuper: Int,
    val remainingSignalCompletionsForSuper: Int,
    val needsAdditionalSignalsScheduledForSuper: Int,
) {
    val isStreakQualified: Boolean get() = tier != DailyStreakTier.NONE
    val isSuperStreakQualified: Boolean get() = tier == DailyStreakTier.SUPER_STREAK
}

/**
 * Dual-Tier Streak evaluator (Locked PRD v1.3 §4.2 Precedence):
 * - Normal Streak:
 *     ((totalTodayTasks > 0 AND completedTodayTasks / totalTodayTasks >= 0.50)
 *       OR (completedSignalTasks >= 1))
 *     AND (loggedStudyMinutes >= 30)
 * - Super Streak:
 *     (totalSignalTasks >= 2 AND completedSignalTasks == totalSignalTasks)
 *     AND (loggedStudyMinutes >= 90)
 */
object StreakEngine {
    const val STREAK_MIN_STUDY_MINUTES: Int = 30
    const val SUPER_STREAK_MIN_STUDY_MINUTES: Int = 90
    const val SUPER_STREAK_MIN_SIGNALS: Int = 2

    fun evaluate(snapshot: DailyActivitySnapshot): DailyStreakEvaluation {
        // Exact integer arithmetic: completed / total >= 0.50  <=>  completed * 2 >= total
        val meetsFiftyPercentTasks =
            snapshot.totalTodayTasks > 0 && (snapshot.completedTodayTasks * 2 >= snapshot.totalTodayTasks)
        val meetsAtLeastOneSignal = snapshot.completedSignalTasks >= 1
        val meetsTaskConditionForStreak = meetsFiftyPercentTasks || meetsAtLeastOneSignal
        val meetsStudyConditionForStreak = snapshot.loggedStudyMinutes >= STREAK_MIN_STUDY_MINUTES

        val meetsSignalConditionForSuper =
            snapshot.totalSignalTasks >= SUPER_STREAK_MIN_SIGNALS &&
                snapshot.completedSignalTasks == snapshot.totalSignalTasks
        val meetsStudyConditionForSuper = snapshot.loggedStudyMinutes >= SUPER_STREAK_MIN_STUDY_MINUTES

        val tier = when {
            meetsSignalConditionForSuper && meetsStudyConditionForSuper -> DailyStreakTier.SUPER_STREAK
            meetsTaskConditionForStreak && meetsStudyConditionForStreak -> DailyStreakTier.STREAK
            else -> DailyStreakTier.NONE
        }

        val neededSignalsAdded = (SUPER_STREAK_MIN_SIGNALS - snapshot.totalSignalTasks).coerceAtLeast(0)
        val requiredTotalSignals = maxOf(snapshot.totalSignalTasks, SUPER_STREAK_MIN_SIGNALS)
        val remainingSignalCompletions =
            (requiredTotalSignals - snapshot.completedSignalTasks).coerceAtLeast(0)

        return DailyStreakEvaluation(
            tier = tier,
            meetsFiftyPercentTasks = meetsFiftyPercentTasks,
            meetsAtLeastOneSignal = meetsAtLeastOneSignal,
            meetsTaskConditionForStreak = meetsTaskConditionForStreak,
            meetsStudyConditionForStreak = meetsStudyConditionForStreak,
            remainingStudyMinutesForStreak = (STREAK_MIN_STUDY_MINUTES - snapshot.loggedStudyMinutes).coerceAtLeast(0),
            meetsSignalConditionForSuper = meetsSignalConditionForSuper,
            meetsStudyConditionForSuper = meetsStudyConditionForSuper,
            remainingStudyMinutesForSuper = (SUPER_STREAK_MIN_STUDY_MINUTES - snapshot.loggedStudyMinutes).coerceAtLeast(0),
            remainingSignalCompletionsForSuper = remainingSignalCompletions,
            needsAdditionalSignalsScheduledForSuper = neededSignalsAdded,
        )
    }

    /**
     * Live streak number displayed on Today before 04:00 AM rollover settles the current day.
     */
    fun displayedMainStreak(persistedStreak: Int, todayTier: DailyStreakTier): Int =
        if (todayTier != DailyStreakTier.NONE) persistedStreak + 1 else persistedStreak
}

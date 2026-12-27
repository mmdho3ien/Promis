package app.promise.core.domain.xp

import app.promise.core.domain.model.TaskKind

/**
 * Locked XP payout table and economic rules (PRD v1.3 §4.1, §4.4, §4.5).
 * No XP constants or formulas may live outside `:core:domain`.
 */
object XpEconomy {
    const val STUDY_XP_PER_MINUTE: Int = 3
    const val STUDY_MIN_LOG_MINUTES: Int = 5

    const val SIGNAL_TASK_XP: Int = 80
    const val NOISE_TASK_XP: Int = 15
    const val EXAM_STAGE_XP: Int = 40
    const val HOMEWORK_XP: Int = 40
    const val PROJECT_CLEAR_BONUS_XP: Int = 150

    const val EXAM_SCORE_HIGH_MIN: Int = 18
    const val EXAM_SCORE_HIGH_MAX: Int = 20
    const val EXAM_SCORE_MID_MIN: Int = 14
    const val EXAM_SCORE_MID_MAX: Int = 17
    const val EXAM_SCORE_LOW_MIN: Int = 1
    const val EXAM_SCORE_LOW_MAX: Int = 13

    const val EXAM_SCORE_HIGH_XP: Int = 120
    const val EXAM_SCORE_MID_XP: Int = 75
    const val EXAM_SCORE_LOW_XP: Int = 30

    const val WEEKLY_QUEST_BRONZE_XP: Int = 100
    const val WEEKLY_QUEST_SILVER_XP: Int = 200
    const val WEEKLY_QUEST_GOLD_XP: Int = 350
    const val WEEKLY_CHEST_XP_BONUS: Int = 500

    /**
     * Routine consistency milestone payouts (days -> XP), awarded strictly once per routine milestone.
     */
    val ROUTINE_MILESTONE_XP: Map<Int, Int> = linkedMapOf(
        14 to 100,
        30 to 250,
        60 to 500,
        100 to 1_000,
    )

    val ROUTINE_MILESTONE_DAYS: List<Int> = ROUTINE_MILESTONE_XP.keys.toList()

    /**
     * Returns base XP for a Study Focus Timer session, or null if below the 5-minute anti-spam floor.
     */
    fun studySessionBaseXp(durationMinutes: Int): Int? {
        if (durationMinutes < STUDY_MIN_LOG_MINUTES) return null
        return durationMinutes * STUDY_XP_PER_MINUTE
    }

    fun taskBaseXp(kind: TaskKind): Int = when (kind) {
        TaskKind.SIGNAL -> SIGNAL_TASK_XP
        TaskKind.NOISE -> NOISE_TASK_XP
    }

    /**
     * Calculates closure XP for an exam score in 1..20 (never punitive).
     */
    fun examScoreClosureXp(score: Int): Int {
        require(score in EXAM_SCORE_LOW_MIN..EXAM_SCORE_HIGH_MAX) {
            "Exam score must be in $EXAM_SCORE_LOW_MIN..$EXAM_SCORE_HIGH_MAX, got $score."
        }
        return when (score) {
            in EXAM_SCORE_HIGH_MIN..EXAM_SCORE_HIGH_MAX -> EXAM_SCORE_HIGH_XP
            in EXAM_SCORE_MID_MIN..EXAM_SCORE_MID_MAX -> EXAM_SCORE_MID_XP
            else -> EXAM_SCORE_LOW_XP
        }
    }

    fun routineMilestoneXp(streakDays: Int): Int? = ROUTINE_MILESTONE_XP[streakDays]

    /**
     * +50% Super Streak daily bonus using integer half-up rounding on total eligible daily base XP.
     */
    fun superStreakBonusForBaseXp(dailyEligibleBaseXp: Int): Int {
        if (dailyEligibleBaseXp <= 0) return 0
        return (dailyEligibleBaseXp + 1) / 2
    }
}

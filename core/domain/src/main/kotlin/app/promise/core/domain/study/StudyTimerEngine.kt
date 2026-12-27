package app.promise.core.domain.study

import app.promise.core.domain.xp.XpEconomy

sealed interface StudySessionEvaluation {
    data class BelowMinimum(
        val durationMinutes: Int,
        val minimumRequiredMinutes: Int = XpEconomy.STUDY_MIN_LOG_MINUTES,
    ) : StudySessionEvaluation

    data class Loggable(
        val durationMinutes: Int,
        val baseXp: Int,
    ) : StudySessionEvaluation
}

/**
 * Pure domain rules for the Study Focus Timer (PRD v1.3 §3.2):
 * - Minimum 5 minutes required to log for XP (prevents micro-session spam).
 * - +3 XP / min base payout.
 * - Zero exit/lock penalty: elapsed wall-clock seconds convert cleanly to whole completed minutes.
 */
object StudyTimerEngine {

    fun elapsedMinutesFromSeconds(elapsedSeconds: Long): Int =
        (elapsedSeconds.coerceAtLeast(0L) / 60L).toInt()

    fun evaluateSessionMinutes(durationMinutes: Int): StudySessionEvaluation {
        val safeMinutes = durationMinutes.coerceAtLeast(0)
        val xp = XpEconomy.studySessionBaseXp(safeMinutes)
        return if (xp == null) {
            StudySessionEvaluation.BelowMinimum(
                durationMinutes = safeMinutes,
                minimumRequiredMinutes = XpEconomy.STUDY_MIN_LOG_MINUTES,
            )
        } else {
            StudySessionEvaluation.Loggable(
                durationMinutes = safeMinutes,
                baseXp = xp,
            )
        }
    }

    fun evaluateSessionSeconds(elapsedSeconds: Long): StudySessionEvaluation =
        evaluateSessionMinutes(elapsedMinutesFromSeconds(elapsedSeconds))
}

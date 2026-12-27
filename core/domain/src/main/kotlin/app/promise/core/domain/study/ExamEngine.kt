package app.promise.core.domain.study

import app.promise.core.domain.model.Chapter
import app.promise.core.domain.model.Exam
import app.promise.core.domain.model.ExamChapterProgress
import app.promise.core.domain.xp.XpEconomy
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

sealed interface ExamReadinessPulse {
    data class Archived(val score: Int) : ExamReadinessPulse

    data class AwaitingScore(val daysPastExam: Long) : ExamReadinessPulse

    data class Ahead(
        val remainingStages: Int,
        val totalStages: Int,
        val daysLeft: Long,
        val stagesPerDay: Double,
    ) : ExamReadinessPulse

    data class DailyPace(
        val stagesToday: Int,
        val remainingStages: Int,
        val totalStages: Int,
        val daysLeft: Long,
        val stagesPerDay: Double,
    ) : ExamReadinessPulse

    data class CramRisk(
        val stagesToday: Int,
        val remainingStages: Int,
        val totalStages: Int,
        val daysLeft: Long,
        val stagesPerDay: Double,
    ) : ExamReadinessPulse
}

data class ExamClosureResult(
    val archivedExam: Exam,
    val closureXp: Int,
    val countsTowardAceStudent: Boolean,
)

/**
 * Pure Academic Hub domain engine for Books/Chapters, 3-Stage Exam Mastery, Readiness Pulse,
 * and Score Closure (PRD v1.3 §3.2).
 */
object ExamEngine {
    const val AHEAD_MAX_STAGES_PER_DAY: Double = 1.0
    const val DAILY_PACE_MAX_STAGES_PER_DAY: Double = 3.0

    /**
     * Auto-generates flat `Chapter 1`..`Chapter N` entries from the Drum Wheel Picker count.
     */
    fun generateDefaultChapters(
        bookId: String,
        chapterCount: Int,
        idFactory: (index: Int) -> String = { idx -> "${bookId}_ch_$idx" },
    ): List<Chapter> {
        require(chapterCount >= 1) { "chapterCount must be >= 1, got $chapterCount." }
        return (1..chapterCount).map { idx ->
            Chapter(
                id = idFactory(idx),
                bookId = bookId,
                index = idx,
                title = "Chapter $idx",
            )
        }
    }

    /**
     * Calculates Readiness Pulse `(Remaining Stages) / (Days Left)` and Awaiting Score transitions.
     */
    fun calculateReadiness(
        exam: Exam,
        chapters: List<ExamChapterProgress>,
        currentLogicalDate: LocalDate,
    ): ExamReadinessPulse {
        if (exam.isArchived || exam.score != null) {
            return ExamReadinessPulse.Archived(score = exam.score ?: 0)
        }

        if (currentLogicalDate.isAfter(exam.examDate)) {
            val daysPast = ChronoUnit.DAYS.between(exam.examDate, currentLogicalDate)
            return ExamReadinessPulse.AwaitingScore(daysPastExam = daysPast)
        }

        val totalStages = chapters.size * ExamChapterProgress.TOTAL_STAGES_PER_CHAPTER
        val completedStages = chapters.sumOf { it.completedStagesCount }
        val remainingStages = (totalStages - completedStages).coerceAtLeast(0)
        val daysLeft = ChronoUnit.DAYS.between(currentLogicalDate, exam.examDate)

        if (remainingStages == 0) {
            return ExamReadinessPulse.Ahead(
                remainingStages = 0,
                totalStages = totalStages,
                daysLeft = daysLeft,
                stagesPerDay = 0.0,
            )
        }

        // Exam is today with remaining stages left -> Cram Risk
        if (daysLeft <= 0L) {
            return ExamReadinessPulse.CramRisk(
                stagesToday = remainingStages,
                remainingStages = remainingStages,
                totalStages = totalStages,
                daysLeft = 0L,
                stagesPerDay = remainingStages.toDouble(),
            )
        }

        val stagesPerDay = remainingStages.toDouble() / daysLeft.toDouble()
        val stagesToday = ceil(stagesPerDay).toInt().coerceAtLeast(1)

        return when {
            stagesPerDay <= AHEAD_MAX_STAGES_PER_DAY -> ExamReadinessPulse.Ahead(
                remainingStages = remainingStages,
                totalStages = totalStages,
                daysLeft = daysLeft,
                stagesPerDay = stagesPerDay,
            )

            stagesPerDay <= DAILY_PACE_MAX_STAGES_PER_DAY -> ExamReadinessPulse.DailyPace(
                stagesToday = stagesToday,
                remainingStages = remainingStages,
                totalStages = totalStages,
                daysLeft = daysLeft,
                stagesPerDay = stagesPerDay,
            )

            else -> ExamReadinessPulse.CramRisk(
                stagesToday = stagesToday,
                remainingStages = remainingStages,
                totalStages = totalStages,
                daysLeft = daysLeft,
                stagesPerDay = stagesPerDay,
            )
        }
    }

    /**
     * Logs a 1–20 post-exam score, archives the exam, and computes tiered closure XP:
     * 18–20: +120 XP (counts toward Ace Student), 14–17: +75 XP, 1–13: +30 XP.
     */
    fun logScoreAndArchive(exam: Exam, score: Int): ExamClosureResult {
        require(!exam.isArchived && exam.score == null) {
            "Exam ${exam.id} is already graded/archived."
        }
        val xp = XpEconomy.examScoreClosureXp(score)
        return ExamClosureResult(
            archivedExam = exam.copy(score = score, isArchived = true),
            closureXp = xp,
            countsTowardAceStudent = score >= XpEconomy.EXAM_SCORE_HIGH_MIN,
        )
    }
}

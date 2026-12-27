package app.promise.core.domain.model

import java.time.LocalDate

/**
 * 3-stage mastery progression per exam chapter (PRD v1.3 §3.2).
 */
enum class ExamStage {
    READ,
    PRACTICE,
    REVIEW,
}

/**
 * Output tag captured in the 5-second post-session log (PRD v1.3 §3.2).
 */
enum class StudyOutputTag {
    READING,
    PRACTICE,
    REVIEW,
    HOMEWORK,
}

/**
 * Mandatory study target link for the Focus Timer.
 */
enum class StudyTargetType {
    BOOK,
    HOMEWORK,
    EXAM_CHAPTER,
}

enum class TimerMode {
    POMODORO,
    STOPWATCH,
}

/**
 * Book -> Chapter flat hierarchy (PRD v1.3 §3.2).
 */
data class Book(
    val id: String,
    val title: String,
    val colorHex: Long,
    val chapterCount: Int,
) {
    init {
        require(chapterCount >= 1) { "A book must contain at least 1 chapter." }
    }
}

data class Chapter(
    val id: String,
    val bookId: String,
    val index: Int,
    val title: String,
) {
    init {
        require(index >= 1) { "Chapter index is 1-based." }
    }
}

data class Homework(
    val id: String,
    val bookId: String?,
    val subjectName: String,
    val title: String,
    val dueDate: LocalDate?,
    val isCompleted: Boolean = false,
)

data class Exam(
    val id: String,
    val bookId: String,
    val title: String,
    val examDate: LocalDate,
    val score: Int? = null,
    val isArchived: Boolean = false,
) {
    init {
        if (score != null) {
            require(score in 1..20) { "Exam score must be within 1..20, got $score." }
        }
    }
}

/**
 * Per-chapter 3-stage progress inside an [Exam].
 */
data class ExamChapterProgress(
    val examId: String,
    val chapterId: String,
    val readDone: Boolean = false,
    val practiceDone: Boolean = false,
    val reviewDone: Boolean = false,
) {
    val completedStagesCount: Int
        get() = (if (readDone) 1 else 0) + (if (practiceDone) 1 else 0) + (if (reviewDone) 1 else 0)

    val remainingStagesCount: Int
        get() = TOTAL_STAGES_PER_CHAPTER - completedStagesCount

    fun isStageDone(stage: ExamStage): Boolean = when (stage) {
        ExamStage.READ -> readDone
        ExamStage.PRACTICE -> practiceDone
        ExamStage.REVIEW -> reviewDone
    }

    fun withStage(stage: ExamStage, completed: Boolean): ExamChapterProgress = when (stage) {
        ExamStage.READ -> copy(readDone = completed)
        ExamStage.PRACTICE -> copy(practiceDone = completed)
        ExamStage.REVIEW -> copy(reviewDone = completed)
    }

    companion object {
        const val TOTAL_STAGES_PER_CHAPTER = 3
    }
}

/**
 * Completed Study Focus Timer log entry.
 */
data class StudySession(
    val id: String,
    val logicalDate: LocalDate,
    val targetType: StudyTargetType,
    val targetId: String,
    val durationMinutes: Int,
    val outputTag: StudyOutputTag,
    val note: String? = null,
    val completedAtEpochMs: Long,
)

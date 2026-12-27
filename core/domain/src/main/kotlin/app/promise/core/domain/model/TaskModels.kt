package app.promise.core.domain.model

import java.time.LocalDate

/**
 * Signal vs. Noise task classification (PRD v1.3 §3.1).
 */
enum class TaskKind {
    SIGNAL,
    NOISE,
}

/**
 * Source origin of an item shown in Today's unified to-do list.
 */
enum class TaskOrigin {
    MANUAL,
    PROJECT,
    HOMEWORK,
    EXAM_STAGE,
}

/**
 * A task scheduled in Today for a specific logical date.
 */
data class TodayTask(
    val id: String,
    val logicalDate: LocalDate,
    val title: String,
    val kind: TaskKind,
    val origin: TaskOrigin = TaskOrigin.MANUAL,
    val sourceId: String? = null,
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long? = null,
)

/**
 * Flat Work & Projects entity (PRD v1.3 §3.3).
 * [clearBonusAwarded] enforces the strict one-time +150 XP Project Clear Bonus per project lifetime.
 */
data class Project(
    val id: String,
    val name: String,
    val colorHex: Long,
    val deadlineDate: LocalDate? = null,
    val clearBonusAwarded: Boolean = false,
    val createdAtEpochMs: Long = 0L,
)

/**
 * Flat task belonging to a [Project].
 */
data class ProjectTask(
    val id: String,
    val projectId: String,
    val title: String,
    val kind: TaskKind,
    val isCompleted: Boolean = false,
    val pushedToTodayDate: LocalDate? = null,
)

package app.promise.core.domain.project

import app.promise.core.domain.model.Project
import app.promise.core.domain.model.ProjectTask
import app.promise.core.domain.xp.XpEconomy

sealed interface ProjectClearEvaluation {
    data class AwardClearBonus(
        val updatedProject: Project,
        val bonusXp: Int = XpEconomy.PROJECT_CLEAR_BONUS_XP,
    ) : ProjectClearEvaluation

    data class AlreadyAwarded(val project: Project) : ProjectClearEvaluation

    data class Incomplete(
        val completedCount: Int,
        val totalCount: Int,
    ) : ProjectClearEvaluation
}

/**
 * Pure Work & Projects rules (PRD v1.3 §3.3):
 * - Completing the final remaining task awards +150 XP strictly ONCE per project lifetime.
 * - Adding new tasks to a previously cleared project never re-triggers the bonus.
 */
object ProjectEngine {

    fun evaluateClearBonus(
        project: Project,
        tasks: List<ProjectTask>,
    ): ProjectClearEvaluation {
        val projectTasks = tasks.filter { it.projectId == project.id }
        val completedCount = projectTasks.count { it.isCompleted }
        val totalCount = projectTasks.size

        if (totalCount == 0 || completedCount < totalCount) {
            return ProjectClearEvaluation.Incomplete(
                completedCount = completedCount,
                totalCount = totalCount,
            )
        }

        if (project.clearBonusAwarded) {
            return ProjectClearEvaluation.AlreadyAwarded(project = project)
        }

        return ProjectClearEvaluation.AwardClearBonus(
            updatedProject = project.copy(clearBonusAwarded = true),
            bonusXp = XpEconomy.PROJECT_CLEAR_BONUS_XP,
        )
    }

    fun completionFraction(project: Project, tasks: List<ProjectTask>): Float {
        val projectTasks = tasks.filter { it.projectId == project.id }
        if (projectTasks.isEmpty()) return 0f
        return projectTasks.count { it.isCompleted }.toFloat() / projectTasks.size.toFloat()
    }
}

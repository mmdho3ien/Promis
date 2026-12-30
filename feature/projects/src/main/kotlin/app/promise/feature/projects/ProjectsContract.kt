package app.promise.feature.projects

import app.promise.core.data.repository.ProjectWithTasks
import app.promise.core.domain.model.ProjectTask
import app.promise.core.domain.model.TaskKind
import java.time.LocalDate

val PROJECT_COLOR_PALETTE: List<Long> = listOf(
    0xFFFC7D5A, // Streak Orange (Style Board 03 default)
    0xFF5FA0FE, // XP Blue
    0xFF75E3BE, // Mint Soft
    0xFF9178E6, // Violet
    0xFFF3B440, // Sun
    0xFFFF6A6B, // Rose
    0xFFFFBAE6, // Bubblegum
)

enum class ProjectsToastTone {
    XP_GAIN,
    PROJECT_CLEAR,
    RANK_UP,
    REVOKED,
    WARNING,
    INFO,
}

data class ProjectsToast(
    val id: Long,
    val message: String,
    val tone: ProjectsToastTone,
)

sealed interface ProjectsSubView {
    data object Hub : ProjectsSubView
    data class Detail(val projectId: String) : ProjectsSubView
}

sealed interface ProjectsModal {
    data object None : ProjectsModal

    data class CreateProject(
        val name: String = "",
        val colorHex: Long = PROJECT_COLOR_PALETTE.first(),
        val deadlineOffsetDays: Int? = null,
        val customDeadlineDate: LocalDate? = null,
        val showDatePicker: Boolean = false,
        val validationError: String? = null,
    ) : ProjectsModal

    data class EditProject(
        val projectId: String,
        val name: String,
        val colorHex: Long,
        val deadlineDate: LocalDate?,
        val showDatePicker: Boolean = false,
        val hasCompletedTodayTasks: Boolean = false,
        val validationError: String? = null,
    ) : ProjectsModal

    data class AddTask(
        val projectId: String,
        val title: String = "",
        val kind: TaskKind = TaskKind.SIGNAL,
        val validationError: String? = null,
    ) : ProjectsModal

    data class TaskActions(
        val task: ProjectTask,
        val draftTitle: String = task.title,
        val validationError: String? = null,
    ) : ProjectsModal

    data class SignalSlotsFull(
        val task: ProjectTask,
    ) : ProjectsModal
}

data class ProjectsUiState(
    val isLoading: Boolean = true,
    val logicalDate: LocalDate,
    val projects: List<ProjectWithTasks> = emptyList(),
    val subView: ProjectsSubView = ProjectsSubView.Hub,
    val activeModal: ProjectsModal = ProjectsModal.None,
    val clearedBannerProjectId: String? = null,
    val toast: ProjectsToast? = null,
) {
    val activeProjects: List<ProjectWithTasks>
        get() = projects.filter { item ->
            !item.project.clearBonusAwarded || item.totalCount == 0 || item.completedCount < item.totalCount
        }

    val clearedProjects: List<ProjectWithTasks>
        get() = projects.filter { item ->
            item.project.clearBonusAwarded && item.totalCount > 0 && item.completedCount == item.totalCount
        }

    val selectedProject: ProjectWithTasks?
        get() {
            val detail = subView as? ProjectsSubView.Detail ?: return null
            return projects.firstOrNull { it.project.id == detail.projectId }
        }

    val hasActiveOverlay: Boolean
        get() = activeModal != ProjectsModal.None || subView != ProjectsSubView.Hub
}

sealed interface ProjectsIntent {
    // Navigation & Chrome
    data object HandleBack : ProjectsIntent
    data object DismissModal : ProjectsIntent
    data object DismissToast : ProjectsIntent
    data object DismissClearedBanner : ProjectsIntent
    data object ReturnToHub : ProjectsIntent
    data class OpenProjectDetail(val projectId: String) : ProjectsIntent

    // Create / Edit / Delete Project
    data object OpenCreateProject : ProjectsIntent
    data class UpdateCreateProjectName(val value: String) : ProjectsIntent
    data class SelectCreateProjectColor(val colorHex: Long) : ProjectsIntent
    data class SelectCreateProjectDeadlineOffset(val days: Int?) : ProjectsIntent
    data class SelectCreateProjectCustomDate(val date: LocalDate?) : ProjectsIntent
    data class ToggleCreateProjectDatePicker(val show: Boolean) : ProjectsIntent
    data object SubmitCreateProject : ProjectsIntent

    data class OpenEditProject(val projectId: String) : ProjectsIntent
    data class UpdateEditProjectName(val value: String) : ProjectsIntent
    data class SelectEditProjectColor(val colorHex: Long) : ProjectsIntent
    data class SelectEditProjectDeadline(val date: LocalDate?) : ProjectsIntent
    data class ToggleEditProjectDatePicker(val show: Boolean) : ProjectsIntent
    data object SubmitEditProject : ProjectsIntent
    data class DeleteProject(val projectId: String) : ProjectsIntent

    // Tasks & Today Sync
    data class OpenAddTask(val projectId: String, val initialKind: TaskKind = TaskKind.SIGNAL) : ProjectsIntent
    data class UpdateAddTaskTitle(val value: String) : ProjectsIntent
    data class SelectAddTaskKind(val kind: TaskKind) : ProjectsIntent
    data object SubmitAddTask : ProjectsIntent

    data class ToggleTaskCompletion(val taskId: String) : ProjectsIntent
    data class OpenTaskActions(val task: ProjectTask) : ProjectsIntent
    data class UpdateEditTaskTitle(val value: String) : ProjectsIntent
    data object SaveEditTaskTitle : ProjectsIntent
    data class ToggleTaskKind(val taskId: String) : ProjectsIntent
    data class PushTaskToToday(val taskId: String) : ProjectsIntent
    data class ConfirmPushTaskAsNoise(val taskId: String) : ProjectsIntent
    data class DeleteTask(val taskId: String) : ProjectsIntent
}

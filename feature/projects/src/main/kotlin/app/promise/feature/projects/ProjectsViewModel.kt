package app.promise.feature.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.promise.core.data.repository.AddTodayTaskResult
import app.promise.core.data.repository.GamificationFeedback
import app.promise.core.data.repository.ProjectRepository
import app.promise.core.data.repository.ProjectWithTasks
import app.promise.core.data.repository.ToggleProjectTaskKindResult
import app.promise.core.domain.model.ProjectTask
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.time.DayClock
import app.promise.core.domain.xp.XpEconomy
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private data class LocalProjectsInteractionState(
    val subView: ProjectsSubView = ProjectsSubView.Hub,
    val activeModal: ProjectsModal = ProjectsModal.None,
    val clearedBannerProjectId: String? = null,
    val toast: ProjectsToast? = null,
)

@HiltViewModel
class ProjectsViewModel @Inject constructor(
    private val projectRepository: ProjectRepository,
    private val dayClock: DayClock,
) : ViewModel() {

    private val localState = MutableStateFlow(LocalProjectsInteractionState())
    private var toastSeq = 0L

    private val projectsFlow: StateFlow<List<ProjectWithTasks>?> = projectRepository
        .observeProjectsWithTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val uiState: StateFlow<ProjectsUiState> = combine(
        projectsFlow,
        localState,
    ) { projects, local ->
        val today = dayClock.logicalDateAt()
        if (projects == null) {
            ProjectsUiState(
                isLoading = true,
                logicalDate = today,
                subView = local.subView,
                activeModal = local.activeModal,
                clearedBannerProjectId = local.clearedBannerProjectId,
                toast = local.toast,
            )
        } else {
            val allTasksById = projects.flatMap { it.tasks }.associateBy { it.id }
            val projectIds = projects.map { it.project.id }.toSet()

            val syncedSubView = when (val sv = local.subView) {
                ProjectsSubView.Hub -> ProjectsSubView.Hub
                is ProjectsSubView.Detail -> if (sv.projectId in projectIds) sv else ProjectsSubView.Hub
            }

            val syncedModal = when (val modal = local.activeModal) {
                is ProjectsModal.TaskActions -> {
                    val fresh = allTasksById[modal.task.id]
                    if (fresh != null) modal.copy(task = fresh) else ProjectsModal.None
                }

                is ProjectsModal.SignalSlotsFull -> {
                    val fresh = allTasksById[modal.task.id]
                    if (fresh != null) ProjectsModal.SignalSlotsFull(fresh) else ProjectsModal.None
                }

                is ProjectsModal.EditProject -> {
                    if (modal.projectId in projectIds) modal else ProjectsModal.None
                }

                is ProjectsModal.AddTask -> {
                    if (modal.projectId in projectIds) modal else ProjectsModal.None
                }

                else -> modal
            }

            val syncedBannerId = local.clearedBannerProjectId?.takeIf { it in projectIds }

            ProjectsUiState(
                isLoading = false,
                logicalDate = today,
                projects = projects,
                subView = syncedSubView,
                activeModal = syncedModal,
                clearedBannerProjectId = syncedBannerId,
                toast = local.toast,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProjectsUiState(
            isLoading = true,
            logicalDate = dayClock.logicalDateAt(),
        ),
    )

    fun onIntent(intent: ProjectsIntent) {
        when (intent) {
            ProjectsIntent.HandleBack -> handleBack()
            ProjectsIntent.DismissModal -> localState.update { it.copy(activeModal = ProjectsModal.None) }
            ProjectsIntent.DismissToast -> localState.update { it.copy(toast = null) }
            ProjectsIntent.DismissClearedBanner -> localState.update { it.copy(clearedBannerProjectId = null) }
            ProjectsIntent.ReturnToHub -> localState.update {
                it.copy(subView = ProjectsSubView.Hub, activeModal = ProjectsModal.None)
            }

            is ProjectsIntent.OpenProjectDetail -> localState.update {
                it.copy(subView = ProjectsSubView.Detail(intent.projectId), activeModal = ProjectsModal.None)
            }

            // Create Project
            ProjectsIntent.OpenCreateProject -> localState.update {
                it.copy(activeModal = ProjectsModal.CreateProject())
            }
            is ProjectsIntent.UpdateCreateProjectName -> updateModal<ProjectsModal.CreateProject> {
                it.copy(name = intent.value, validationError = null)
            }
            is ProjectsIntent.SelectCreateProjectColor -> updateModal<ProjectsModal.CreateProject> {
                it.copy(colorHex = intent.colorHex)
            }
            is ProjectsIntent.SelectCreateProjectDeadlineOffset -> updateModal<ProjectsModal.CreateProject> {
                it.copy(deadlineOffsetDays = intent.days, customDeadlineDate = null, showDatePicker = false)
            }
            is ProjectsIntent.SelectCreateProjectCustomDate -> updateModal<ProjectsModal.CreateProject> {
                it.copy(customDeadlineDate = intent.date, deadlineOffsetDays = null, showDatePicker = false)
            }
            is ProjectsIntent.ToggleCreateProjectDatePicker -> updateModal<ProjectsModal.CreateProject> {
                it.copy(showDatePicker = intent.show)
            }
            ProjectsIntent.SubmitCreateProject -> submitCreateProject()

            // Edit / Delete Project
            is ProjectsIntent.OpenEditProject -> openEditProject(intent.projectId)
            is ProjectsIntent.UpdateEditProjectName -> updateModal<ProjectsModal.EditProject> {
                it.copy(name = intent.value, validationError = null)
            }
            is ProjectsIntent.SelectEditProjectColor -> updateModal<ProjectsModal.EditProject> {
                it.copy(colorHex = intent.colorHex)
            }
            is ProjectsIntent.SelectEditProjectDeadline -> updateModal<ProjectsModal.EditProject> {
                it.copy(deadlineDate = intent.date, showDatePicker = false)
            }
            is ProjectsIntent.ToggleEditProjectDatePicker -> updateModal<ProjectsModal.EditProject> {
                it.copy(showDatePicker = intent.show)
            }
            ProjectsIntent.SubmitEditProject -> submitEditProject()
            is ProjectsIntent.DeleteProject -> deleteProject(intent.projectId)

            // Tasks & Today Sync
            is ProjectsIntent.OpenAddTask -> localState.update {
                it.copy(activeModal = ProjectsModal.AddTask(projectId = intent.projectId, kind = intent.initialKind))
            }
            is ProjectsIntent.UpdateAddTaskTitle -> updateModal<ProjectsModal.AddTask> {
                it.copy(title = intent.value, validationError = null)
            }
            is ProjectsIntent.SelectAddTaskKind -> updateModal<ProjectsModal.AddTask> {
                it.copy(kind = intent.kind)
            }
            ProjectsIntent.SubmitAddTask -> submitAddTask()

            is ProjectsIntent.ToggleTaskCompletion -> toggleTaskCompletion(intent.taskId)
            is ProjectsIntent.OpenTaskActions -> localState.update {
                it.copy(activeModal = ProjectsModal.TaskActions(task = intent.task, draftTitle = intent.task.title))
            }
            is ProjectsIntent.UpdateEditTaskTitle -> updateModal<ProjectsModal.TaskActions> {
                it.copy(draftTitle = intent.value, validationError = null)
            }
            ProjectsIntent.SaveEditTaskTitle -> saveEditTaskTitle()
            is ProjectsIntent.ToggleTaskKind -> toggleTaskKind(intent.taskId)
            is ProjectsIntent.PushTaskToToday -> pushTaskToToday(intent.taskId)
            is ProjectsIntent.ConfirmPushTaskAsNoise -> confirmPushTaskAsNoise(intent.taskId)
            is ProjectsIntent.DeleteTask -> deleteTask(intent.taskId)
        }
    }

    private fun handleBack() {
        val current = localState.value
        val modal = current.activeModal
        when {
            modal is ProjectsModal.CreateProject && modal.showDatePicker -> {
                updateModal<ProjectsModal.CreateProject> { it.copy(showDatePicker = false) }
            }

            modal is ProjectsModal.EditProject && modal.showDatePicker -> {
                updateModal<ProjectsModal.EditProject> { it.copy(showDatePicker = false) }
            }

            modal != ProjectsModal.None -> {
                localState.update { it.copy(activeModal = ProjectsModal.None) }
            }

            current.subView != ProjectsSubView.Hub -> {
                localState.update { it.copy(subView = ProjectsSubView.Hub) }
            }
        }
    }

    private fun submitCreateProject() {
        val modal = localState.value.activeModal as? ProjectsModal.CreateProject ?: return
        val trimmed = modal.name.trim()
        if (trimmed.isEmpty()) {
            updateModal<ProjectsModal.CreateProject> { it.copy(validationError = "Enter a project name") }
            return
        }
        val deadline = modal.customDeadlineDate
            ?: modal.deadlineOffsetDays?.let { dayClock.logicalDateAt().plusDays(it.toLong()) }
        viewModelScope.launch {
            val created = projectRepository.createProject(
                name = trimmed,
                colorHex = modal.colorHex,
                deadlineDate = deadline,
            )
            localState.update {
                it.copy(
                    subView = ProjectsSubView.Detail(created.id),
                    activeModal = ProjectsModal.None,
                )
            }
            emitToast("Project created", ProjectsToastTone.INFO)
        }
    }

    private fun openEditProject(projectId: String) {
        val item = projectsFlow.value?.firstOrNull { it.project.id == projectId } ?: return
        val today = dayClock.logicalDateAt()
        val hasCompletedToday = item.tasks.any { it.isCompleted && it.pushedToTodayDate == today }
        localState.update {
            it.copy(
                activeModal = ProjectsModal.EditProject(
                    projectId = item.project.id,
                    name = item.project.name,
                    colorHex = item.project.colorHex,
                    deadlineDate = item.project.deadlineDate,
                    hasCompletedTodayTasks = hasCompletedToday,
                ),
            )
        }
    }

    private fun submitEditProject() {
        val modal = localState.value.activeModal as? ProjectsModal.EditProject ?: return
        val trimmed = modal.name.trim()
        if (trimmed.isEmpty()) {
            updateModal<ProjectsModal.EditProject> { it.copy(validationError = "Enter a project name") }
            return
        }
        viewModelScope.launch {
            projectRepository.updateProject(
                projectId = modal.projectId,
                name = trimmed,
                colorHex = modal.colorHex,
                deadlineDate = modal.deadlineDate,
            )
            localState.update { it.copy(activeModal = ProjectsModal.None) }
            emitToast("Project updated", ProjectsToastTone.INFO)
        }
    }

    private fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val feedback = projectRepository.deleteProject(projectId)
            localState.update {
                it.copy(
                    subView = ProjectsSubView.Hub,
                    activeModal = ProjectsModal.None,
                    clearedBannerProjectId = if (it.clearedBannerProjectId == projectId) null else it.clearedBannerProjectId,
                )
            }
            if (feedback.xpDelta < 0) {
                emitFeedbackToast(feedback)
            } else {
                emitToast("Project deleted", ProjectsToastTone.INFO)
            }
        }
    }

    private fun submitAddTask() {
        val modal = localState.value.activeModal as? ProjectsModal.AddTask ?: return
        val trimmed = modal.title.trim()
        if (trimmed.isEmpty()) {
            updateModal<ProjectsModal.AddTask> { it.copy(validationError = "Enter a task title") }
            return
        }
        viewModelScope.launch {
            projectRepository.addProjectTask(
                projectId = modal.projectId,
                title = trimmed,
                kind = modal.kind,
            )
            localState.update { it.copy(activeModal = ProjectsModal.None) }
        }
    }

    private fun toggleTaskCompletion(taskId: String) {
        val parentProjectId = findTask(taskId)?.projectId
        viewModelScope.launch {
            val feedback = projectRepository.toggleProjectTaskCompletion(taskId)
            if (feedback.projectClearBonusAwarded && parentProjectId != null) {
                localState.update { it.copy(clearedBannerProjectId = parentProjectId) }
            }
            emitFeedbackToast(feedback)
        }
    }

    private fun pushTaskToToday(taskId: String) {
        val task = findTask(taskId) ?: return
        viewModelScope.launch {
            when (projectRepository.pushProjectTaskToToday(taskId)) {
                is AddTodayTaskResult.Added -> {
                    localState.update { it.copy(activeModal = ProjectsModal.None) }
                    emitToast("Added to Today", ProjectsToastTone.INFO)
                }

                is AddTodayTaskResult.SignalSlotsFull -> {
                    localState.update { it.copy(activeModal = ProjectsModal.SignalSlotsFull(task)) }
                }
            }
        }
    }

    private fun confirmPushTaskAsNoise(taskId: String) {
        viewModelScope.launch {
            when (projectRepository.pushProjectTaskToToday(taskId, kindOverride = TaskKind.NOISE)) {
                is AddTodayTaskResult.Added -> {
                    localState.update { it.copy(activeModal = ProjectsModal.None) }
                    emitToast("Added to Today as Noise (+${XpEconomy.NOISE_TASK_XP} XP)", ProjectsToastTone.INFO)
                }

                is AddTodayTaskResult.SignalSlotsFull -> {
                    localState.update { it.copy(activeModal = ProjectsModal.None) }
                    emitToast("Could not add task to Today", ProjectsToastTone.WARNING)
                }
            }
        }
    }

    private fun saveEditTaskTitle() {
        val modal = localState.value.activeModal as? ProjectsModal.TaskActions ?: return
        val trimmed = modal.draftTitle.trim()
        if (trimmed.isEmpty()) {
            updateModal<ProjectsModal.TaskActions> { it.copy(validationError = "Enter a task title") }
            return
        }
        if (trimmed == modal.task.title) {
            localState.update { it.copy(activeModal = ProjectsModal.None) }
            return
        }
        viewModelScope.launch {
            when (projectRepository.updateProjectTask(modal.task.id, trimmed, modal.task.kind)) {
                is ToggleProjectTaskKindResult.Updated -> {
                    localState.update { it.copy(activeModal = ProjectsModal.None) }
                    emitToast("Task updated", ProjectsToastTone.INFO)
                }

                is ToggleProjectTaskKindResult.BlockedByTodaySignalCap -> {
                    localState.update { it.copy(activeModal = ProjectsModal.None) }
                }

                ToggleProjectTaskKindResult.NotFound -> {
                    localState.update { it.copy(activeModal = ProjectsModal.None) }
                }
            }
        }
    }

    private fun toggleTaskKind(taskId: String) {
        viewModelScope.launch {
            when (val res = projectRepository.toggleProjectTaskKind(taskId)) {
                is ToggleProjectTaskKindResult.Updated -> {
                    localState.update { it.copy(activeModal = ProjectsModal.None) }
                    if (res.feedback.xpDelta != 0) {
                        emitFeedbackToast(res.feedback)
                    } else {
                        val label = if (res.task.kind == TaskKind.SIGNAL) {
                            "Signal (${XpEconomy.SIGNAL_TASK_XP} XP)"
                        } else {
                            "Noise (${XpEconomy.NOISE_TASK_XP} XP)"
                        }
                        emitToast("Switched to $label", ProjectsToastTone.INFO)
                    }
                }

                is ToggleProjectTaskKindResult.BlockedByTodaySignalCap -> {
                    localState.update { it.copy(activeModal = ProjectsModal.None) }
                    emitToast(
                        "Today Signal slots full (${res.occupiedSlots}/${res.maxSlots})",
                        ProjectsToastTone.WARNING,
                    )
                }

                ToggleProjectTaskKindResult.NotFound -> {
                    localState.update { it.copy(activeModal = ProjectsModal.None) }
                }
            }
        }
    }

    private fun deleteTask(taskId: String) {
        viewModelScope.launch {
            val feedback = projectRepository.deleteProjectTask(taskId)
            localState.update { it.copy(activeModal = ProjectsModal.None) }
            if (feedback.xpDelta < 0) {
                emitFeedbackToast(feedback)
            } else {
                emitToast("Task deleted", ProjectsToastTone.INFO)
            }
        }
    }

    private fun findTask(taskId: String): ProjectTask? =
        projectsFlow.value
            ?.asSequence()
            ?.flatMap { it.tasks.asSequence() }
            ?.firstOrNull { it.id == taskId }

    private inline fun <reified M : ProjectsModal> updateModal(transform: (M) -> M) {
        localState.update { state ->
            val current = state.activeModal
            if (current is M) state.copy(activeModal = transform(current)) else state
        }
    }

    private fun emitFeedbackToast(feedback: GamificationFeedback) {
        val rankUp = feedback.rankUp
        when {
            feedback.projectClearBonusAwarded && rankUp != null -> emitToast(
                "Project Cleared · Rank Up: ${rankUp.newRank.displayName} (+${feedback.xpDelta} XP)",
                ProjectsToastTone.PROJECT_CLEAR,
            )

            feedback.projectClearBonusAwarded -> emitToast(
                "Project Cleared · +${feedback.xpDelta} XP",
                ProjectsToastTone.PROJECT_CLEAR,
            )

            rankUp != null -> emitToast(
                "Rank Up · ${rankUp.newRank.displayName} (+${feedback.xpDelta} XP)",
                ProjectsToastTone.RANK_UP,
            )

            feedback.xpDelta > 0 -> emitToast("+${feedback.xpDelta} XP", ProjectsToastTone.XP_GAIN)
            feedback.xpDelta < 0 -> emitToast("${feedback.xpDelta} XP revoked", ProjectsToastTone.REVOKED)
        }
    }

    private fun emitToast(message: String, tone: ProjectsToastTone) {
        val id = ++toastSeq
        localState.update { it.copy(toast = ProjectsToast(id = id, message = message, tone = tone)) }
    }
}

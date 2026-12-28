package app.promise.feature.projects

import app.promise.core.data.repository.AddTodayTaskResult
import app.promise.core.data.repository.GamificationFeedback
import app.promise.core.data.repository.ProjectRepository
import app.promise.core.data.repository.ProjectWithTasks
import app.promise.core.data.repository.ToggleProjectTaskKindResult
import app.promise.core.domain.model.Project
import app.promise.core.domain.model.ProjectTask
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TaskOrigin
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.project.ProjectClearEvaluation
import app.promise.core.domain.project.ProjectEngine
import app.promise.core.domain.time.DayClock
import app.promise.core.domain.xp.XpEconomy
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class ProjectsViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val today = LocalDate.of(2026, 12, 27)
    private lateinit var fakeRepo: FakeProjectRepository
    private lateinit var clock: DayClock

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        clock = object : DayClock {
            override fun nowInstant(): Instant = Instant.parse("2026-12-27T10:00:00Z")
            override fun zoneId(): ZoneId = ZoneId.of("UTC")
        }
        fakeRepo = FakeProjectRepository(today)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.createStartedVm(): ProjectsViewModel {
        val vm = ProjectsViewModel(fakeRepo, clock)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return vm
    }

    @Test
    fun `initial load renders clean Day-1 empty Projects Hub`() = runTest {
        val vm = createStartedVm()
        val state = vm.uiState.value

        assertThat(state.isLoading).isFalse()
        assertThat(state.projects).isEmpty()
        assertThat(state.activeProjects).isEmpty()
        assertThat(state.clearedProjects).isEmpty()
        assertThat(state.subView).isEqualTo(ProjectsSubView.Hub)
        assertThat(state.activeModal).isEqualTo(ProjectsModal.None)
    }

    @Test
    fun `creating project navigates to detail view and supports editing and deleting`() = runTest {
        val vm = createStartedVm()

        // Blank validation
        vm.onIntent(ProjectsIntent.OpenCreateProject)
        vm.onIntent(ProjectsIntent.SubmitCreateProject)
        advanceUntilIdle()
        val errorModal = vm.uiState.value.activeModal as ProjectsModal.CreateProject
        assertThat(errorModal.validationError).isNotNull()

        // Valid creation with 14d deadline
        vm.onIntent(ProjectsIntent.UpdateCreateProjectName("Promise Android v1"))
        vm.onIntent(ProjectsIntent.SelectCreateProjectColor(0xFF5FA0FE))
        vm.onIntent(ProjectsIntent.SelectCreateProjectDeadlineOffset(14))
        vm.onIntent(ProjectsIntent.SubmitCreateProject)
        advanceUntilIdle()

        val created = vm.uiState.value.projects.single().project
        assertThat(created.name).isEqualTo("Promise Android v1")
        assertThat(created.colorHex).isEqualTo(0xFF5FA0FE)
        assertThat(created.deadlineDate).isEqualTo(today.plusDays(14))
        assertThat(vm.uiState.value.subView).isEqualTo(ProjectsSubView.Detail(created.id))

        // Edit project
        vm.onIntent(ProjectsIntent.OpenEditProject(created.id))
        vm.onIntent(ProjectsIntent.UpdateEditProjectName("Promise v1.1"))
        vm.onIntent(ProjectsIntent.SelectEditProjectColor(0xFF75E3BE))
        vm.onIntent(ProjectsIntent.SubmitEditProject)
        advanceUntilIdle()

        val edited = vm.uiState.value.selectedProject!!.project
        assertThat(edited.name).isEqualTo("Promise v1.1")
        assertThat(edited.colorHex).isEqualTo(0xFF75E3BE)
        assertThat(vm.uiState.value.activeModal).isEqualTo(ProjectsModal.None)

        // Delete project returns to Hub
        vm.onIntent(ProjectsIntent.DeleteProject(created.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.projects).isEmpty()
        assertThat(vm.uiState.value.subView).isEqualTo(ProjectsSubView.Hub)
    }

    @Test
    fun `adding Signal and Noise tasks splits sections and toggles completion with exact XP`() = runTest {
        val project = fakeRepo.createProject("Launch", 0xFFFC7D5A)
        val vm = createStartedVm()
        vm.onIntent(ProjectsIntent.OpenProjectDetail(project.id))

        vm.onIntent(ProjectsIntent.OpenAddTask(project.id, TaskKind.SIGNAL))
        vm.onIntent(ProjectsIntent.UpdateAddTaskTitle("Finalize Firestore rules"))
        vm.onIntent(ProjectsIntent.SubmitAddTask)
        advanceUntilIdle()

        vm.onIntent(ProjectsIntent.OpenAddTask(project.id, TaskKind.NOISE))
        vm.onIntent(ProjectsIntent.UpdateAddTaskTitle("Clean gradle comments"))
        vm.onIntent(ProjectsIntent.SubmitAddTask)
        advanceUntilIdle()

        val detail = vm.uiState.value.selectedProject!!
        val signal = detail.tasks.single { it.kind == TaskKind.SIGNAL }
        val noise = detail.tasks.single { it.kind == TaskKind.NOISE }

        // Complete Signal -> +80 XP
        vm.onIntent(ProjectsIntent.ToggleTaskCompletion(signal.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.selectedProject!!.tasks.first { it.id == signal.id }.isCompleted).isTrue()
        assertThat(vm.uiState.value.toast?.message).isEqualTo("+80 XP")

        // Uncheck Signal -> -80 XP revoked
        vm.onIntent(ProjectsIntent.ToggleTaskCompletion(signal.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.toast?.tone).isEqualTo(ProjectsToastTone.REVOKED)
        assertThat(vm.uiState.value.toast?.message).contains("-80 XP")

        // Complete Noise -> +15 XP
        vm.onIntent(ProjectsIntent.ToggleTaskCompletion(noise.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.toast?.message).isEqualTo("+15 XP")
    }

    @Test
    fun `completing final task triggers one-time +150 XP Project Clear Bonus celebration and banner`() = runTest {
        val project = fakeRepo.createProject("Portfolio", 0xFF9178E6)
        val t1 = fakeRepo.addProjectTask(project.id, "Design case study", TaskKind.SIGNAL)
        val t2 = fakeRepo.addProjectTask(project.id, "Deploy site", TaskKind.NOISE)
        val vm = createStartedVm()
        vm.onIntent(ProjectsIntent.OpenProjectDetail(project.id))

        vm.onIntent(ProjectsIntent.ToggleTaskCompletion(t1.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.clearedBannerProjectId).isNull()

        vm.onIntent(ProjectsIntent.ToggleTaskCompletion(t2.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.clearedBannerProjectId).isEqualTo(project.id)
        assertThat(vm.uiState.value.toast?.tone).isEqualTo(ProjectsToastTone.PROJECT_CLEAR)
        assertThat(vm.uiState.value.toast?.message).contains("Project Cleared")
        assertThat(vm.uiState.value.toast?.message).contains("+165 XP")
        assertThat(vm.uiState.value.clearedProjects.map { it.project.id }).containsExactly(project.id)

        // Dismiss banner and re-open project after adding a new task -> bonus never re-triggers
        vm.onIntent(ProjectsIntent.DismissClearedBanner)
        val t3 = fakeRepo.addProjectTask(project.id, "Add blog post", TaskKind.NOISE)
        advanceUntilIdle()
        vm.onIntent(ProjectsIntent.ToggleTaskCompletion(t3.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.clearedBannerProjectId).isNull()
        assertThat(vm.uiState.value.toast?.tone).isEqualTo(ProjectsToastTone.XP_GAIN)
        assertThat(vm.uiState.value.toast?.message).isEqualTo("+15 XP")
    }

    @Test
    fun `pushing Signal task when Today 3_3 slots full opens SignalSlotsFull modal and supports Push as Noise`() = runTest {
        val project = fakeRepo.createProject("App v1", 0xFFFC7D5A)
        val signal = fakeRepo.addProjectTask(project.id, "Write release notes", TaskKind.SIGNAL)
        fakeRepo.simulateSignalSlotsFull = true
        val vm = createStartedVm()
        vm.onIntent(ProjectsIntent.OpenProjectDetail(project.id))

        vm.onIntent(ProjectsIntent.OpenTaskActions(signal))
        vm.onIntent(ProjectsIntent.PushTaskToToday(signal.id))
        advanceUntilIdle()

        val capModal = vm.uiState.value.activeModal as ProjectsModal.SignalSlotsFull
        assertThat(capModal.task.id).isEqualTo(signal.id)

        vm.onIntent(ProjectsIntent.ConfirmPushTaskAsNoise(signal.id))
        advanceUntilIdle()

        val updated = vm.uiState.value.selectedProject!!.tasks.single()
        assertThat(updated.kind).isEqualTo(TaskKind.NOISE)
        assertThat(updated.pushedToTodayDate).isEqualTo(today)
        assertThat(vm.uiState.value.activeModal).isEqualTo(ProjectsModal.None)
        assertThat(vm.uiState.value.toast?.message).contains("Noise")
    }

    @Test
    fun `toggling task kind shows Today Signal cap warning and deleting completed task revokes XP`() = runTest {
        val project = fakeRepo.createProject("Infra", 0xFF5FA0FE)
        val noise = fakeRepo.addProjectTask(project.id, "Check backups", TaskKind.NOISE)
        fakeRepo.simulateSignalSlotsFull = true
        val vm = createStartedVm()
        vm.onIntent(ProjectsIntent.OpenProjectDetail(project.id))

        // Linked push as Noise -> trying to convert back to Signal hits cap warning
        vm.onIntent(ProjectsIntent.ConfirmPushTaskAsNoise(noise.id))
        advanceUntilIdle()
        vm.onIntent(ProjectsIntent.ToggleTaskKind(noise.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.toast?.tone).isEqualTo(ProjectsToastTone.WARNING)
        assertThat(vm.uiState.value.toast?.message).contains("3/3")

        // Complete task (+15 XP) then delete -> revokes -15 XP
        vm.onIntent(ProjectsIntent.ToggleTaskCompletion(noise.id))
        advanceUntilIdle()
        vm.onIntent(ProjectsIntent.DeleteTask(noise.id))
        advanceUntilIdle()

        assertThat(vm.uiState.value.selectedProject!!.tasks).isEmpty()
        assertThat(vm.uiState.value.toast?.tone).isEqualTo(ProjectsToastTone.REVOKED)
        assertThat(vm.uiState.value.toast?.message).contains("-15 XP")
    }

    @Test
    fun `modal-first back navigation dismisses modal before returning from detail to hub`() = runTest {
        val project = fakeRepo.createProject("Docs", 0xFF75E3BE)
        val vm = createStartedVm()

        vm.onIntent(ProjectsIntent.OpenProjectDetail(project.id))
        vm.onIntent(ProjectsIntent.OpenAddTask(project.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.hasActiveOverlay).isTrue()

        // First back dismisses modal, stays on Detail
        vm.onIntent(ProjectsIntent.HandleBack)
        advanceUntilIdle()
        assertThat(vm.uiState.value.activeModal).isEqualTo(ProjectsModal.None)
        assertThat(vm.uiState.value.subView).isEqualTo(ProjectsSubView.Detail(project.id))

        // Second back returns to Hub
        vm.onIntent(ProjectsIntent.HandleBack)
        advanceUntilIdle()
        assertThat(vm.uiState.value.subView).isEqualTo(ProjectsSubView.Hub)
        assertThat(vm.uiState.value.hasActiveOverlay).isFalse()
    }
}

private class FakeProjectRepository(private val today: LocalDate) : ProjectRepository {
    val projects = MutableStateFlow<List<Project>>(emptyList())
    val tasks = MutableStateFlow<List<ProjectTask>>(emptyList())
    var simulateSignalSlotsFull = false
    private var totalXp = 0
    private var seq = 0

    override fun observeProjectsWithTasks(): Flow<List<ProjectWithTasks>> =
        combine(projects, tasks) { projList, taskList ->
            val byProject = taskList.groupBy { it.projectId }
            projList.map { project ->
                val pTasks = byProject[project.id].orEmpty()
                ProjectWithTasks(
                    project = project,
                    tasks = pTasks,
                    completionFraction = ProjectEngine.completionFraction(project, pTasks),
                )
            }
        }

    override fun observeProjectTasks(projectId: String): Flow<List<ProjectTask>> =
        tasks.map { list -> list.filter { it.projectId == projectId } }

    override suspend fun createProject(name: String, colorHex: Long, deadlineDate: LocalDate?): Project {
        val project = Project(
            id = "p_${++seq}",
            name = name.trim(),
            colorHex = colorHex,
            deadlineDate = deadlineDate,
            clearBonusAwarded = false,
            createdAtEpochMs = seq.toLong(),
        )
        projects.value = projects.value + project
        return project
    }

    override suspend fun updateProject(
        projectId: String,
        name: String,
        colorHex: Long,
        deadlineDate: LocalDate?,
    ): Project? {
        val existing = projects.value.firstOrNull { it.id == projectId } ?: return null
        val updated = existing.copy(name = name.trim(), colorHex = colorHex, deadlineDate = deadlineDate)
        projects.value = projects.value.map { if (it.id == projectId) updated else it }
        return updated
    }

    override suspend fun deleteProject(projectId: String): GamificationFeedback {
        projects.value = projects.value.filterNot { it.id == projectId }
        tasks.value = tasks.value.filterNot { it.projectId == projectId }
        return GamificationFeedback.EMPTY
    }

    override suspend fun addProjectTask(projectId: String, title: String, kind: TaskKind): ProjectTask {
        val task = ProjectTask("pt_${++seq}", projectId, title.trim(), kind)
        tasks.value = tasks.value + task
        return task
    }

    override suspend fun toggleProjectTaskKind(taskId: String): ToggleProjectTaskKindResult {
        val current = tasks.value.firstOrNull { it.id == taskId } ?: return ToggleProjectTaskKindResult.NotFound
        val targetKind = if (current.kind == TaskKind.SIGNAL) TaskKind.NOISE else TaskKind.SIGNAL
        if (targetKind == TaskKind.SIGNAL && simulateSignalSlotsFull && current.pushedToTodayDate == today) {
            return ToggleProjectTaskKindResult.BlockedByTodaySignalCap(3, 3)
        }
        val toggled = current.copy(kind = targetKind)
        tasks.value = tasks.value.map { if (it.id == taskId) toggled else it }
        return ToggleProjectTaskKindResult.Updated(toggled)
    }

    override suspend fun toggleProjectTaskCompletion(taskId: String): GamificationFeedback {
        val current = tasks.value.firstOrNull { it.id == taskId } ?: return GamificationFeedback.EMPTY
        val nowDone = !current.isCompleted
        val updatedTask = current.copy(isCompleted = nowDone)
        tasks.value = tasks.value.map { if (it.id == taskId) updatedTask else it }

        var delta = if (nowDone) XpEconomy.taskBaseXp(current.kind) else -XpEconomy.taskBaseXp(current.kind)
        var clearAwarded = false
        if (nowDone) {
            val project = projects.value.firstOrNull { it.id == current.projectId }
            if (project != null) {
                val pTasks = tasks.value.filter { it.projectId == project.id }
                val eval = ProjectEngine.evaluateClearBonus(project, pTasks)
                if (eval is ProjectClearEvaluation.AwardClearBonus) {
                    projects.value = projects.value.map { if (it.id == project.id) eval.updatedProject else it }
                    delta += eval.bonusXp
                    clearAwarded = true
                }
            }
        }
        totalXp = (totalXp + delta).coerceAtLeast(0)
        return GamificationFeedback(
            xpDelta = delta,
            newTotalXp = totalXp,
            projectClearBonusAwarded = clearAwarded,
        )
    }

    override suspend fun deleteProjectTask(taskId: String): GamificationFeedback {
        val current = tasks.value.firstOrNull { it.id == taskId } ?: return GamificationFeedback.EMPTY
        tasks.value = tasks.value.filterNot { it.id == taskId }
        return if (current.isCompleted) {
            val delta = -XpEconomy.taskBaseXp(current.kind)
            totalXp = (totalXp + delta).coerceAtLeast(0)
            GamificationFeedback(xpDelta = delta, newTotalXp = totalXp)
        } else {
            GamificationFeedback.EMPTY
        }
    }

    override suspend fun pushProjectTaskToToday(taskId: String, kindOverride: TaskKind?): AddTodayTaskResult {
        val current = tasks.value.firstOrNull { it.id == taskId }
            ?: throw IllegalArgumentException("Missing $taskId")
        val effectiveKind = kindOverride ?: current.kind
        if (effectiveKind == TaskKind.SIGNAL && simulateSignalSlotsFull) {
            return AddTodayTaskResult.SignalSlotsFull(3, 3)
        }
        val updated = current.copy(kind = effectiveKind, pushedToTodayDate = today)
        tasks.value = tasks.value.map { if (it.id == taskId) updated else it }
        return AddTodayTaskResult.Added(
            TodayTask("td_${++seq}", today, updated.title, effectiveKind, TaskOrigin.PROJECT, updated.id),
        )
    }
}

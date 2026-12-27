package app.promise.core.data.repository

import app.promise.core.data.local.TransactionRunner
import app.promise.core.data.local.dao.GamificationStateDao
import app.promise.core.data.local.dao.ProjectDao
import app.promise.core.data.local.dao.SyncOutboxDao
import app.promise.core.data.local.dao.TodayTaskDao
import app.promise.core.data.local.dao.XpLedgerDao
import app.promise.core.data.local.mapper.PromiseJson
import app.promise.core.data.local.mapper.toActiveBooster
import app.promise.core.data.local.mapper.toDomain
import app.promise.core.data.local.mapper.toEntity
import app.promise.core.data.sync.SyncCollections
import app.promise.core.data.sync.SyncCoordinator
import app.promise.core.data.sync.SyncScheduler
import app.promise.core.domain.model.Project
import app.promise.core.domain.model.ProjectTask
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TaskOrigin
import app.promise.core.domain.project.ProjectClearEvaluation
import app.promise.core.domain.project.ProjectEngine
import app.promise.core.domain.time.DayClock
import app.promise.core.domain.xp.XpEconomy
import app.promise.core.domain.xp.XpEvent
import app.promise.core.domain.xp.XpLedger
import app.promise.core.domain.xp.XpReference
import app.promise.core.domain.xp.XpSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class ProjectWithTasks(
    val project: Project,
    val tasks: List<ProjectTask>,
    val completionFraction: Float,
) {
    val completedCount: Int get() = tasks.count { it.isCompleted }
    val totalCount: Int get() = tasks.size
}

interface ProjectRepository {
    fun observeProjectsWithTasks(): Flow<List<ProjectWithTasks>>
    fun observeProjectTasks(projectId: String): Flow<List<ProjectTask>>

    suspend fun createProject(name: String, colorHex: Long, deadlineDate: LocalDate? = null): Project
    suspend fun deleteProject(projectId: String)

    suspend fun addProjectTask(projectId: String, title: String, kind: TaskKind): ProjectTask
    suspend fun toggleProjectTaskKind(taskId: String): ProjectTask?
    suspend fun toggleProjectTaskCompletion(taskId: String): GamificationFeedback
    suspend fun pushProjectTaskToToday(taskId: String): AddTodayTaskResult
}

@Singleton
class DefaultProjectRepository @Inject constructor(
    private val dayClock: DayClock,
    private val transactionRunner: TransactionRunner,
    private val projectDao: ProjectDao,
    private val todayTaskDao: TodayTaskDao,
    private val xpLedgerDao: XpLedgerDao,
    private val gamificationStateDao: GamificationStateDao,
    private val syncOutboxDao: SyncOutboxDao,
    private val todayRepository: TodayRepository,
    private val sideEffects: GamificationSideEffectProcessor,
    private val syncScheduler: SyncScheduler,
) : ProjectRepository {

    override fun observeProjectsWithTasks(): Flow<List<ProjectWithTasks>> =
        combine(
            projectDao.observeProjects(),
            projectDao.observeAllActiveTasks(),
        ) { projects, allTasks ->
            val tasksByProject = allTasks.map { it.toDomain() }.groupBy { it.projectId }
            projects.map { projEntity ->
                val project = projEntity.toDomain()
                val tasks = tasksByProject[project.id].orEmpty()
                ProjectWithTasks(
                    project = project,
                    tasks = tasks,
                    completionFraction = ProjectEngine.completionFraction(project, tasks),
                )
            }
        }

    override fun observeProjectTasks(projectId: String): Flow<List<ProjectTask>> =
        projectDao.observeTasksForProject(projectId).map { list -> list.map { it.toDomain() } }

    override suspend fun createProject(
        name: String,
        colorHex: Long,
        deadlineDate: LocalDate?,
    ): Project {
        val now = dayClock.nowInstant().toEpochMilli()
        val project = Project(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            colorHex = colorHex,
            deadlineDate = deadlineDate,
            clearBonusAwarded = false,
            createdAtEpochMs = now,
        )
        transactionRunner.runInTransaction {
            val entity = project.toEntity(now)
            projectDao.upsertProject(entity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.PROJECTS, entity.id, PromiseJson.instance.encodeToString(entity), now,
                ),
            )
        }
        syncScheduler.requestImmediateSync()
        return project
    }

    override suspend fun deleteProject(projectId: String) {
        val now = dayClock.nowInstant().toEpochMilli()
        transactionRunner.runInTransaction {
            val existing = projectDao.getProjectById(projectId) ?: return@runInTransaction
            val tombstoned = existing.copy(isDeleted = true, updatedAtEpochMs = now)
            projectDao.upsertProject(tombstoned)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.PROJECTS, tombstoned.id, PromiseJson.instance.encodeToString(tombstoned), now, isDeleted = true,
                ),
            )
        }
        syncScheduler.requestImmediateSync()
    }

    override suspend fun addProjectTask(projectId: String, title: String, kind: TaskKind): ProjectTask {
        val now = dayClock.nowInstant().toEpochMilli()
        val task = ProjectTask(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            title = title.trim(),
            kind = kind,
            isCompleted = false,
        )
        transactionRunner.runInTransaction {
            val entity = task.toEntity(now)
            projectDao.upsertTask(entity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.PROJECT_TASKS, entity.id, PromiseJson.instance.encodeToString(entity), now,
                ),
            )
        }
        syncScheduler.requestImmediateSync()
        return task
    }

    override suspend fun toggleProjectTaskKind(taskId: String): ProjectTask? {
        val now = dayClock.nowInstant().toEpochMilli()
        val updated = transactionRunner.runInTransaction {
            val existing = projectDao.getTaskById(taskId) ?: return@runInTransaction null
            val current = existing.toDomain()
            val toggled = current.copy(
                kind = if (current.kind == TaskKind.SIGNAL) TaskKind.NOISE else TaskKind.SIGNAL,
            )
            val entity = toggled.toEntity(now)
            projectDao.upsertTask(entity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.PROJECT_TASKS, entity.id, PromiseJson.instance.encodeToString(entity), now,
                ),
            )
            toggled
        }
        if (updated != null) syncScheduler.requestImmediateSync()
        return updated
    }

    override suspend fun toggleProjectTaskCompletion(taskId: String): GamificationFeedback {
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()

        val feedback = transactionRunner.runInTransaction {
            val existing = projectDao.getTaskById(taskId)
                ?: return@runInTransaction GamificationFeedback.EMPTY
            val task = existing.toDomain()
            val newCompleted = !task.isCompleted
            val updatedTask = task.copy(isCompleted = newCompleted)
            val updatedTaskEntity = updatedTask.toEntity(now)
            projectDao.upsertTask(updatedTaskEntity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.PROJECT_TASKS,
                    updatedTaskEntity.id,
                    PromiseJson.instance.encodeToString(updatedTaskEntity),
                    now,
                ),
            )

            // Bidirectional sync with Today if this project task was pushed to Today
            val syncedToday = todayTaskDao.getByOriginAndSource(TaskOrigin.PROJECT.name, taskId)
            for (todayItem in syncedToday) {
                val updatedToday = todayItem.copy(
                    isCompleted = newCompleted,
                    completedAtEpochMs = if (newCompleted) now else null,
                    updatedAtEpochMs = now,
                )
                todayTaskDao.upsert(updatedToday)
                syncOutboxDao.enqueue(
                    SyncCoordinator.outboxUpsert(
                        SyncCollections.TODAY_TASKS,
                        updatedToday.id,
                        PromiseJson.instance.encodeToString(updatedToday),
                        now,
                    ),
                )
            }

            // Evaluate strict one-time Project Clear Bonus (+150 XP)
            var projectClearAwarded = false
            if (newCompleted) {
                val project = projectDao.getProjectById(task.projectId)?.toDomain()
                if (project != null) {
                    val projectTasks = projectDao.getTasksForProject(project.id).map { it.toDomain() }
                    val clearEval = ProjectEngine.evaluateClearBonus(project, projectTasks)
                    if (clearEval is ProjectClearEvaluation.AwardClearBonus) {
                        val updatedProjectEntity = clearEval.updatedProject.toEntity(now)
                        projectDao.upsertProject(updatedProjectEntity)
                        syncOutboxDao.enqueue(
                            SyncCoordinator.outboxUpsert(
                                SyncCollections.PROJECTS,
                                updatedProjectEntity.id,
                                PromiseJson.instance.encodeToString(updatedProjectEntity),
                                now,
                            ),
                        )
                        projectClearAwarded = true
                    }
                }
            }

            val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }
            val activeBooster = gamificationStateDao.getState()?.toActiveBooster()
            val isSuper = sideEffects.isSuperStreakActiveFor(today)
            val refId = XpReference.projectTask(task.id)

            val events = mutableListOf<XpEvent>()
            if (newCompleted) {
                val source = if (task.kind == TaskKind.SIGNAL) XpSource.SIGNAL_TASK else XpSource.NOISE_TASK
                events += XpLedger.planEarn(
                    existingEvents = previousLedger,
                    logicalDate = today,
                    timestampEpochMs = now,
                    source = source,
                    referenceId = refId,
                    baseXp = XpEconomy.taskBaseXp(task.kind),
                    activeBooster = activeBooster,
                    isSuperStreakActiveForDay = isSuper,
                )
                if (projectClearAwarded) {
                    events += XpLedger.planEarn(
                        existingEvents = previousLedger + events,
                        logicalDate = today,
                        timestampEpochMs = now,
                        source = XpSource.PROJECT_CLEAR_BONUS,
                        referenceId = XpReference.projectClear(task.projectId),
                        baseXp = XpEconomy.PROJECT_CLEAR_BONUS_XP,
                        activeBooster = activeBooster,
                        isSuperStreakActiveForDay = isSuper,
                    )
                }
            } else {
                events += XpLedger.planRevoke(
                    existingEvents = previousLedger,
                    referenceId = refId,
                    timestampEpochMs = now,
                    isSuperStreakActiveAfterRevoke = isSuper,
                )
            }

            sideEffects.commitEventsAndProcessSideEffects(
                previousLedger = previousLedger,
                primaryEvents = events,
                logicalDate = today,
                nowEpochMs = now,
                projectClearBonusAwarded = projectClearAwarded,
            )
        }

        syncScheduler.requestImmediateSync()
        return feedback
    }

    override suspend fun pushProjectTaskToToday(taskId: String): AddTodayTaskResult {
        val pt = projectDao.getTaskById(taskId)?.toDomain()
            ?: throw IllegalArgumentException("ProjectTask $taskId not found.")
        val today = dayClock.logicalDateAt()
        val addResult = todayRepository.addTask(
            logicalDate = today,
            title = pt.title,
            kind = pt.kind,
            origin = TaskOrigin.PROJECT,
            sourceId = pt.id,
        )
        if (addResult is AddTodayTaskResult.Added) {
            val now = dayClock.nowInstant().toEpochMilli()
            transactionRunner.runInTransaction {
                val updated = pt.copy(pushedToTodayDate = today).toEntity(now)
                projectDao.upsertTask(updated)
                syncOutboxDao.enqueue(
                    SyncCoordinator.outboxUpsert(
                        SyncCollections.PROJECT_TASKS, updated.id, PromiseJson.instance.encodeToString(updated), now,
                    ),
                )
            }
            syncScheduler.requestImmediateSync()
        }
        return addResult
    }
}

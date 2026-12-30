package app.promise.core.data.repository

import app.promise.core.data.local.TransactionRunner
import app.promise.core.data.local.dao.GamificationStateDao
import app.promise.core.data.local.dao.ProjectDao
import app.promise.core.data.local.dao.RoutineDao
import app.promise.core.data.local.dao.StudyDao
import app.promise.core.data.local.dao.SyncOutboxDao
import app.promise.core.data.local.dao.TodayTaskDao
import app.promise.core.data.local.dao.XpLedgerDao
import app.promise.core.data.local.entity.UserGamificationStateEntity
import app.promise.core.data.local.mapper.PromiseJson
import app.promise.core.data.local.mapper.toActiveBooster
import app.promise.core.data.local.mapper.toClaimedAchievements
import app.promise.core.data.local.mapper.toDomain
import app.promise.core.data.local.mapper.toEntity
import app.promise.core.data.local.mapper.toStreakState
import app.promise.core.data.sync.SyncCollections
import app.promise.core.data.sync.SyncCoordinator
import app.promise.core.data.sync.SyncScheduler
import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TaskOrigin
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.model.XpBooster
import app.promise.core.domain.project.ProjectClearEvaluation
import app.promise.core.domain.project.ProjectEngine
import app.promise.core.domain.rollover.DayClosureInput
import app.promise.core.domain.rollover.RolloverEngine
import app.promise.core.domain.rollover.RolloverResult
import app.promise.core.domain.rollover.RolloverTasksPlan
import app.promise.core.domain.signal.ConvertTaskKindResult
import app.promise.core.domain.signal.SignalCapDecision
import app.promise.core.domain.signal.SignalCapEngine
import app.promise.core.domain.streak.DailyActivitySnapshot
import app.promise.core.domain.streak.DailyStreakEvaluation
import app.promise.core.domain.streak.StreakEngine
import app.promise.core.domain.time.DayClock
import app.promise.core.domain.xp.XpEconomy
import app.promise.core.domain.xp.XpLedger
import app.promise.core.domain.xp.XpReference
import app.promise.core.domain.xp.XpSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.encodeToString
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class TodaySnapshot(
    val logicalDate: LocalDate,
    val tasks: List<TodayTask>,
    val loggedStudyMinutes: Int,
    val occupiedSignalSlots: Int,
    val remainingSignalSlots: Int,
    val streakEvaluation: DailyStreakEvaluation,
    val displayedMainStreak: Int,
    val streakState: StreakState,
    val totalXp: Int,
    val activeBooster: XpBooster?,
)

sealed interface AddTodayTaskResult {
    data class Added(val task: TodayTask) : AddTodayTaskResult
    data class SignalSlotsFull(val occupiedSlots: Int, val maxSlots: Int) : AddTodayTaskResult
}

data class DeleteTodayTaskResult(
    val removedTask: TodayTask,
    val freedSignalSlot: Boolean,
    val feedback: GamificationFeedback,
)

interface TodayRepository {
    fun observeTodaySnapshot(logicalDate: LocalDate): Flow<TodaySnapshot>
    suspend fun addTask(
        logicalDate: LocalDate,
        title: String,
        kind: TaskKind,
        origin: TaskOrigin = TaskOrigin.MANUAL,
        sourceId: String? = null,
    ): AddTodayTaskResult

    suspend fun updateTaskTitle(taskId: String, newTitle: String): TodayTask? = null
    suspend fun toggleTaskCompletion(taskId: String): GamificationFeedback
    suspend fun deleteTask(taskId: String): DeleteTodayTaskResult?
    suspend fun convertTaskKind(taskId: String, targetKind: TaskKind): ConvertTaskKindResult
    suspend fun runLazyRolloverIfNeeded(): RolloverResult
    suspend fun getUnfinishedTasksForDate(logicalDate: LocalDate): List<TodayTask> = emptyList()
    suspend fun moveYesterdayTasksToToday(
        taskIds: List<String>,
        downgradeOverflowSignalsToNoise: Boolean = false,
    ): RolloverTasksPlan
}

@Singleton
class DefaultTodayRepository @Inject constructor(
    private val dayClock: DayClock,
    private val transactionRunner: TransactionRunner,
    private val todayTaskDao: TodayTaskDao,
    private val projectDao: ProjectDao,
    private val studyDao: StudyDao,
    private val routineDao: RoutineDao,
    private val xpLedgerDao: XpLedgerDao,
    private val gamificationStateDao: GamificationStateDao,
    private val syncOutboxDao: SyncOutboxDao,
    private val sideEffects: GamificationSideEffectProcessor,
    private val syncScheduler: SyncScheduler,
    private val celebrationBus: CelebrationEventBus,
) : TodayRepository {

    override fun observeTodaySnapshot(logicalDate: LocalDate): Flow<TodaySnapshot> {
        val dateStr = logicalDate.toString()
        return combine(
            todayTaskDao.observeForDate(dateStr),
            studyDao.observeStudyMinutesForDate(dateStr),
            xpLedgerDao.observeTotalXp(),
            gamificationStateDao.observeState(),
        ) { taskEntities, studyMinutes, rawTotalXp, stateEntity ->
            val tasks = taskEntities.map { it.toDomain() }
            val snap = DailyActivitySnapshot.from(logicalDate, tasks, studyMinutes)
            val eval = StreakEngine.evaluate(snap)
            val streakState = stateEntity?.toStreakState() ?: StreakState()
            val totalXp = rawTotalXp.coerceAtLeast(0)
            val booster = stateEntity?.toActiveBooster()?.takeIf {
                it.isActiveAt(dayClock.nowInstant().toEpochMilli())
            }

            TodaySnapshot(
                logicalDate = logicalDate,
                tasks = tasks,
                loggedStudyMinutes = studyMinutes,
                occupiedSignalSlots = SignalCapEngine.occupiedSignalSlots(tasks, logicalDate),
                remainingSignalSlots = SignalCapEngine.remainingSignalSlots(tasks, logicalDate),
                streakEvaluation = eval,
                displayedMainStreak = StreakEngine.displayedMainStreak(streakState.currentMainStreak, eval.tier),
                streakState = streakState,
                totalXp = totalXp,
                activeBooster = booster,
            )
        }
    }

    override suspend fun addTask(
        logicalDate: LocalDate,
        title: String,
        kind: TaskKind,
        origin: TaskOrigin,
        sourceId: String?,
    ): AddTodayTaskResult {
        val trimmed = title.trim()
        require(trimmed.isNotEmpty()) { "Task title must not be blank." }
        val now = dayClock.nowInstant().toEpochMilli()

        val result = transactionRunner.runInTransaction {
            val existingForDay = todayTaskDao.getForDate(logicalDate.toString()).map { it.toDomain() }
            when (val decision = SignalCapEngine.canAddTask(existingForDay, logicalDate, kind)) {
                is SignalCapDecision.SlotsFull -> {
                    AddTodayTaskResult.SignalSlotsFull(decision.occupiedSlots, decision.maxSlots)
                }

                SignalCapDecision.Allowed -> {
                    val task = TodayTask(
                        id = UUID.randomUUID().toString(),
                        logicalDate = logicalDate,
                        title = trimmed,
                        kind = kind,
                        origin = origin,
                        sourceId = sourceId,
                        isCompleted = false,
                        completedAtEpochMs = null,
                    )
                    val entity = task.toEntity(updatedAtEpochMs = now, isDeleted = false)
                    todayTaskDao.upsert(entity)
                    syncOutboxDao.enqueue(
                        SyncCoordinator.outboxUpsert(
                            collection = SyncCollections.TODAY_TASKS,
                            documentId = entity.id,
                            payloadJson = PromiseJson.instance.encodeToString(entity),
                            timestampEpochMs = now,
                        ),
                    )
                    AddTodayTaskResult.Added(task)
                }
            }
        }

        if (result is AddTodayTaskResult.Added) syncScheduler.requestImmediateSync()
        return result
    }

    override suspend fun updateTaskTitle(taskId: String, newTitle: String): TodayTask? {
        val trimmed = newTitle.trim()
        require(trimmed.isNotEmpty()) { "Task title must not be blank." }
        val now = dayClock.nowInstant().toEpochMilli()

        val updated = transactionRunner.runInTransaction {
            val existing = todayTaskDao.getById(taskId) ?: return@runInTransaction null
            if (existing.isDeleted) return@runInTransaction null
            val updatedEntity = existing.copy(title = trimmed, updatedAtEpochMs = now)
            todayTaskDao.upsert(updatedEntity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    collection = SyncCollections.TODAY_TASKS,
                    documentId = updatedEntity.id,
                    payloadJson = PromiseJson.instance.encodeToString(updatedEntity),
                    timestampEpochMs = now,
                ),
            )
            if (existing.origin == TaskOrigin.PROJECT.name && existing.sourceId != null) {
                projectDao.getTaskById(existing.sourceId)?.let { pt ->
                    val updatedPt = pt.copy(title = trimmed, updatedAtEpochMs = now)
                    projectDao.upsertTask(updatedPt)
                    syncOutboxDao.enqueue(
                        SyncCoordinator.outboxUpsert(
                            collection = SyncCollections.PROJECT_TASKS,
                            documentId = updatedPt.id,
                            payloadJson = PromiseJson.instance.encodeToString(updatedPt),
                            timestampEpochMs = now,
                        ),
                    )
                }
            }
            updatedEntity.toDomain()
        }

        if (updated != null) syncScheduler.requestImmediateSync()
        return updated
    }

    override suspend fun toggleTaskCompletion(taskId: String): GamificationFeedback {
        val now = dayClock.nowInstant().toEpochMilli()

        val feedback = transactionRunner.runInTransaction {
            val entity = todayTaskDao.getById(taskId) ?: return@runInTransaction GamificationFeedback.EMPTY
            if (entity.isDeleted) return@runInTransaction GamificationFeedback.EMPTY

            val currentTask = entity.toDomain()
            val wasSuperBefore = sideEffects.isSuperStreakActiveFor(currentTask.logicalDate)
            val newCompleted = !currentTask.isCompleted
            val updatedTask = currentTask.copy(
                isCompleted = newCompleted,
                completedAtEpochMs = if (newCompleted) now else null,
            )
            val updatedEntity = updatedTask.toEntity(updatedAtEpochMs = now, isDeleted = false)
            todayTaskDao.upsert(updatedEntity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    collection = SyncCollections.TODAY_TASKS,
                    documentId = updatedEntity.id,
                    payloadJson = PromiseJson.instance.encodeToString(updatedEntity),
                    timestampEpochMs = now,
                ),
            )

            // Bidirectional sync with origin entity (Project task / Homework / Exam chapter stage)
            var projectClearBonusAwarded = false
            var clearedProjectId: String? = null
            when (currentTask.origin) {
                TaskOrigin.PROJECT -> {
                    val projectTaskId = currentTask.sourceId
                    if (projectTaskId != null) {
                        projectDao.getTaskById(projectTaskId)?.let { ptEntity ->
                            val updatedPt = ptEntity.copy(isCompleted = newCompleted, updatedAtEpochMs = now)
                            projectDao.upsertTask(updatedPt)
                            syncOutboxDao.enqueue(
                                SyncCoordinator.outboxUpsert(
                                    collection = SyncCollections.PROJECT_TASKS,
                                    documentId = updatedPt.id,
                                    payloadJson = PromiseJson.instance.encodeToString(updatedPt),
                                    timestampEpochMs = now,
                                ),
                            )
                            if (newCompleted) {
                                val project = projectDao.getProjectById(updatedPt.projectId)?.toDomain()
                                if (project != null) {
                                    val allTasks = projectDao.getTasksForProject(project.id).map { it.toDomain() }
                                    val clearEval = ProjectEngine.evaluateClearBonus(project, allTasks)
                                    if (clearEval is ProjectClearEvaluation.AwardClearBonus) {
                                        val updatedProjEntity = clearEval.updatedProject.toEntity(now)
                                        projectDao.upsertProject(updatedProjEntity)
                                        syncOutboxDao.enqueue(
                                            SyncCoordinator.outboxUpsert(
                                                collection = SyncCollections.PROJECTS,
                                                documentId = updatedProjEntity.id,
                                                payloadJson = PromiseJson.instance.encodeToString(updatedProjEntity),
                                                timestampEpochMs = now,
                                            ),
                                        )
                                        projectClearBonusAwarded = true
                                        clearedProjectId = project.id
                                    }
                                }
                            }
                        }
                    }
                }

                TaskOrigin.HOMEWORK -> {
                    val hwId = currentTask.sourceId
                    if (hwId != null) {
                        studyDao.getHomeworkById(hwId)?.let { hwEntity ->
                            val updatedHw = hwEntity.copy(isCompleted = newCompleted, updatedAtEpochMs = now)
                            studyDao.upsertHomework(updatedHw)
                            syncOutboxDao.enqueue(
                                SyncCoordinator.outboxUpsert(
                                    collection = SyncCollections.HOMEWORKS,
                                    documentId = updatedHw.id,
                                    payloadJson = PromiseJson.instance.encodeToString(updatedHw),
                                    timestampEpochMs = now,
                                ),
                            )
                        }
                    }
                }

                TaskOrigin.EXAM_STAGE -> {
                    val parsed = parseExamStageSourceId(currentTask.sourceId)
                    if (parsed != null) {
                        val (examId, chapterId, stage) = parsed
                        val currentProgress = studyDao.getExamChapterProgress(examId, chapterId)?.toDomain()
                        if (currentProgress != null) {
                            val updatedProgress = currentProgress.withStage(stage, newCompleted).toEntity(now)
                            studyDao.upsertExamChapterProgress(updatedProgress)
                            syncOutboxDao.enqueue(
                                SyncCoordinator.outboxUpsert(
                                    collection = SyncCollections.EXAM_CHAPTER_PROGRESS,
                                    documentId = updatedProgress.documentId(),
                                    payloadJson = PromiseJson.instance.encodeToString(updatedProgress),
                                    timestampEpochMs = now,
                                ),
                            )
                        }
                    }
                }

                TaskOrigin.MANUAL -> Unit
            }

            // Compute XP Ledger events strictly inside :core:domain
            val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }
            val stateEntity = gamificationStateDao.getState()
            val activeBooster = stateEntity?.toActiveBooster()
            val isSuperNow = sideEffects.isSuperStreakActiveFor(updatedTask.logicalDate)
            val referenceId = SignalCapEngine.xpReferenceFor(updatedTask)

            val primaryEvents = mutableListOf<app.promise.core.domain.xp.XpEvent>()
            if (newCompleted) {
                val (source, baseXp) = xpSourceAndBaseFor(updatedTask)
                primaryEvents += XpLedger.planEarn(
                    existingEvents = previousLedger,
                    logicalDate = updatedTask.logicalDate,
                    timestampEpochMs = now,
                    source = source,
                    referenceId = referenceId,
                    baseXp = baseXp,
                    activeBooster = activeBooster,
                    isSuperStreakActiveForDay = isSuperNow,
                )
                val awardedProjectId = clearedProjectId
                if (projectClearBonusAwarded && awardedProjectId != null) {
                    primaryEvents += XpLedger.planEarn(
                        existingEvents = previousLedger + primaryEvents,
                        logicalDate = updatedTask.logicalDate,
                        timestampEpochMs = now,
                        source = XpSource.PROJECT_CLEAR_BONUS,
                        referenceId = XpReference.projectClear(awardedProjectId),
                        baseXp = XpEconomy.PROJECT_CLEAR_BONUS_XP,
                        activeBooster = activeBooster,
                        isSuperStreakActiveForDay = isSuperNow,
                    )
                }
            } else {
                primaryEvents += XpLedger.planRevoke(
                    existingEvents = previousLedger,
                    referenceId = referenceId,
                    timestampEpochMs = now,
                    isSuperStreakActiveAfterRevoke = isSuperNow,
                )
            }

            val commitFeedback = sideEffects.commitEventsAndProcessSideEffects(
                previousLedger = previousLedger,
                primaryEvents = primaryEvents,
                logicalDate = updatedTask.logicalDate,
                nowEpochMs = now,
                projectClearBonusAwarded = projectClearBonusAwarded,
            )
            if (newCompleted && !wasSuperBefore && isSuperNow) {
                val currentStreak = stateEntity?.currentMainStreak ?: 0
                val studyMin = studyDao.getStudyMinutesForDate(updatedTask.logicalDate.toString())
                celebrationBus.enqueueSuperStreak(
                    streakDays = StreakEngine.displayedMainStreak(
                        currentStreak,
                        app.promise.core.domain.model.DailyStreakTier.SUPER_STREAK,
                    ),
                    studyMinutes = studyMin,
                )
            }
            commitFeedback
        }

        syncScheduler.requestImmediateSync()
        return feedback
    }

    override suspend fun deleteTask(taskId: String): DeleteTodayTaskResult? {
        val now = dayClock.nowInstant().toEpochMilli()

        val result = transactionRunner.runInTransaction {
            val targetEntity = todayTaskDao.getById(taskId) ?: return@runInTransaction null
            if (targetEntity.isDeleted) return@runInTransaction null

            val targetDate = LocalDate.parse(targetEntity.logicalDate)
            val tasksForDay = todayTaskDao.getForDate(targetEntity.logicalDate).map { it.toDomain() }
            val studyMinutes = studyDao.getStudyMinutesForDate(targetEntity.logicalDate)
            val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }

            val deletePlan = SignalCapEngine.planDeleteTask(
                tasksForDay = tasksForDay,
                taskId = taskId,
                existingLedger = previousLedger,
                timestampEpochMs = now,
                isSuperStreakAfterDelete = { remaining ->
                    StreakEngine.evaluate(
                        DailyActivitySnapshot.from(targetDate, remaining, studyMinutes),
                    ).isSuperStreakQualified
                },
            ) ?: return@runInTransaction null

            // Tombstone the task so offline delete propagates cleanly to cloud
            val tombstoned = targetEntity.copy(isDeleted = true, updatedAtEpochMs = now)
            todayTaskDao.upsert(tombstoned)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    collection = SyncCollections.TODAY_TASKS,
                    documentId = tombstoned.id,
                    payloadJson = PromiseJson.instance.encodeToString(tombstoned),
                    timestampEpochMs = now,
                    isDeleted = true,
                ),
            )

            // If deleting a completed synced item, also revert origin completion state so XP and state stay coherent;
            // always clear pushedToTodayDate for Project tasks so Projects immediately reflects removal from Today.
            if (deletePlan.removedTask.isCompleted) {
                revertOriginOnDelete(deletePlan.removedTask, now)
            } else if (deletePlan.removedTask.origin == TaskOrigin.PROJECT) {
                clearProjectPushedDateOnDelete(deletePlan.removedTask, now)
            }

            val feedback = sideEffects.commitEventsAndProcessSideEffects(
                previousLedger = previousLedger,
                primaryEvents = deletePlan.ledgerEventsToAppend,
                logicalDate = targetDate,
                nowEpochMs = now,
            )

            DeleteTodayTaskResult(
                removedTask = deletePlan.removedTask,
                freedSignalSlot = deletePlan.freedSignalSlot,
                feedback = feedback,
            )
        }

        if (result != null) syncScheduler.requestImmediateSync()
        return result
    }

    override suspend fun convertTaskKind(taskId: String, targetKind: TaskKind): ConvertTaskKindResult {
        val now = dayClock.nowInstant().toEpochMilli()

        val result = transactionRunner.runInTransaction {
            val targetEntity = todayTaskDao.getById(taskId)
                ?: return@runInTransaction ConvertTaskKindResult.TaskNotFound
            if (targetEntity.isDeleted) return@runInTransaction ConvertTaskKindResult.TaskNotFound

            val targetDate = LocalDate.parse(targetEntity.logicalDate)
            val tasksForDay = todayTaskDao.getForDate(targetEntity.logicalDate).map { it.toDomain() }
            val studyMinutes = studyDao.getStudyMinutesForDate(targetEntity.logicalDate)
            val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }
            val activeBooster = gamificationStateDao.getState()?.toActiveBooster()

            val convertResult = SignalCapEngine.planConvertKind(
                tasksForDay = tasksForDay,
                taskId = taskId,
                targetKind = targetKind,
                existingLedger = previousLedger,
                timestampEpochMs = now,
                activeBooster = activeBooster,
                isSuperStreakAfterConvert = { updated ->
                    StreakEngine.evaluate(
                        DailyActivitySnapshot.from(targetDate, updated, studyMinutes),
                    ).isSuperStreakQualified
                },
            )

            if (convertResult is ConvertTaskKindResult.Converted) {
                val updatedEntity = convertResult.updatedTask.toEntity(updatedAtEpochMs = now)
                todayTaskDao.upsert(updatedEntity)
                syncOutboxDao.enqueue(
                    SyncCoordinator.outboxUpsert(
                        collection = SyncCollections.TODAY_TASKS,
                        documentId = updatedEntity.id,
                        payloadJson = PromiseJson.instance.encodeToString(updatedEntity),
                        timestampEpochMs = now,
                    ),
                )
                if (convertResult.updatedTask.origin == TaskOrigin.PROJECT) {
                    val projectTaskId = convertResult.updatedTask.sourceId
                    if (projectTaskId != null) {
                        projectDao.getTaskById(projectTaskId)?.let { pt ->
                            val updatedPt = pt.copy(kind = targetKind.name, updatedAtEpochMs = now)
                            projectDao.upsertTask(updatedPt)
                            syncOutboxDao.enqueue(
                                SyncCoordinator.outboxUpsert(
                                    collection = SyncCollections.PROJECT_TASKS,
                                    documentId = updatedPt.id,
                                    payloadJson = PromiseJson.instance.encodeToString(updatedPt),
                                    timestampEpochMs = now,
                                ),
                            )
                        }
                    }
                }
                sideEffects.commitEventsAndProcessSideEffects(
                    previousLedger = previousLedger,
                    primaryEvents = convertResult.ledgerEventsToAppend,
                    logicalDate = targetDate,
                    nowEpochMs = now,
                )
            }
            convertResult
        }

        if (result is ConvertTaskKindResult.Converted) syncScheduler.requestImmediateSync()
        return result
    }

    override suspend fun runLazyRolloverIfNeeded(): RolloverResult {
        val currentLogicalDate = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()

        val result = transactionRunner.runInTransaction {
            val stateEntity = gamificationStateDao.getState() ?: UserGamificationStateEntity()
            val previousState = stateEntity.toStreakState()
            val routines = routineDao.getActiveRoutines().map { it.toDomain() }

            val lastActive = previousState.lastActiveLogicalDate
            val historyByDate = if (lastActive != null && lastActive.isBefore(currentLogicalDate)) {
                val fromStr = lastActive.toString()
                val toStr = currentLogicalDate.toString()
                val tasksByDate = todayTaskDao.getInDateRange(fromStr, toStr)
                    .map { it.toDomain() }
                    .groupBy { it.logicalDate }
                val minutesByDate = studyDao.getSessionsInDateRange(fromStr, toStr)
                    .groupBy { LocalDate.parse(it.logicalDate) }
                    .mapValues { (_, list) -> list.sumOf { it.durationMinutes } }
                val logsByDate = routineDao.getLogsInDateRange(fromStr, toStr)
                    .map { it.toDomain() }
                    .groupBy { it.logicalDate }

                buildMap<LocalDate, DayClosureInput> {
                    var cursor: LocalDate = lastActive
                    while (cursor.isBefore(currentLogicalDate)) {
                        val dayTasks = tasksByDate[cursor].orEmpty()
                        val dayMinutes = minutesByDate[cursor] ?: 0
                        val dayLogs = logsByDate[cursor].orEmpty().associateBy { it.routineId }
                        put(
                            cursor,
                            DayClosureInput(
                                activity = DailyActivitySnapshot.from(cursor, dayTasks, dayMinutes),
                                routineLogsById = dayLogs,
                                unfinishedTodayTasks = dayTasks.filter { !it.isCompleted },
                            ),
                        )
                        cursor = cursor.plusDays(1)
                    }
                }
            } else {
                emptyMap()
            }

            val rollover = RolloverEngine.settleUpTo(
                previousState = previousState,
                routines = routines,
                currentLogicalDate = currentLogicalDate,
                historyByDate = historyByDate,
            )

            if (!rollover.clockRollbackDetected &&
                (rollover.processedDays.isNotEmpty() || previousState.lastActiveLogicalDate == null)
            ) {
                val updatedStateEntity = rollover.updatedStreakState.toEntity(
                    booster = stateEntity.toActiveBooster(),
                    claimedAchievements = stateEntity.toClaimedAchievements(),
                    updatedAtEpochMs = now,
                )
                gamificationStateDao.upsertState(updatedStateEntity)
                syncOutboxDao.enqueue(
                    SyncCoordinator.outboxUpsert(
                        collection = SyncCollections.GAMIFICATION_STATE,
                        documentId = updatedStateEntity.id,
                        payloadJson = PromiseJson.instance.encodeToString(updatedStateEntity),
                        timestampEpochMs = now,
                    ),
                )

                val updatedRoutineEntities = rollover.updatedRoutines.map { it.toEntity(now) }
                if (updatedRoutineEntities.isNotEmpty()) {
                    routineDao.upsertRoutines(updatedRoutineEntities)
                    syncOutboxDao.enqueueAll(
                        updatedRoutineEntities.map { r ->
                            SyncCoordinator.outboxUpsert(
                                collection = SyncCollections.ROUTINES,
                                documentId = r.id,
                                payloadJson = PromiseJson.instance.encodeToString(r),
                                timestampEpochMs = now,
                            )
                        },
                    )
                }

                // Award any routine milestone XP reached during rollover
                if (rollover.routineMilestonesAwarded.isNotEmpty()) {
                    val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }
                    var runningLedger = previousLedger
                    val milestoneEvents = mutableListOf<app.promise.core.domain.xp.XpEvent>()
                    for (milestone in rollover.routineMilestonesAwarded) {
                        val evs = XpLedger.planEarn(
                            existingEvents = runningLedger,
                            logicalDate = milestone.logicalDate,
                            timestampEpochMs = now,
                            source = XpSource.ROUTINE_MILESTONE,
                            referenceId = XpReference.routineMilestone(milestone.routineId, milestone.milestoneDays),
                            baseXp = milestone.xpAmount,
                            activeBooster = null,
                            isSuperStreakActiveForDay = false,
                        )
                        milestoneEvents += evs
                        runningLedger = runningLedger + evs
                    }
                    sideEffects.commitEventsAndProcessSideEffects(
                        previousLedger = previousLedger,
                        primaryEvents = milestoneEvents,
                        logicalDate = currentLogicalDate,
                        nowEpochMs = now,
                    )
                } else {
                    // Still refresh Weekly Quest / Achievement state for new day
                    sideEffects.commitEventsAndProcessSideEffects(
                        previousLedger = xpLedgerDao.getAll().map { it.toDomain() },
                        primaryEvents = emptyList(),
                        logicalDate = currentLogicalDate,
                        nowEpochMs = now,
                    )
                }
            }

            // Ensure current Saturday weekly quest cycle exists
            sideEffects.ensureCurrentWeeklyQuestCycle(currentLogicalDate, now)
            rollover
        }

        if (result.processedDays.isNotEmpty()) syncScheduler.requestImmediateSync()
        return result
    }

    override suspend fun getUnfinishedTasksForDate(logicalDate: LocalDate): List<TodayTask> =
        todayTaskDao.getForDate(logicalDate.toString())
            .filter { !it.isCompleted }
            .map { it.toDomain() }

    override suspend fun moveYesterdayTasksToToday(
        taskIds: List<String>,
        downgradeOverflowSignalsToNoise: Boolean,
    ): RolloverTasksPlan {
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()

        val plan = transactionRunner.runInTransaction {
            val selected = taskIds.mapNotNull { todayTaskDao.getById(it) }
                .filter { !it.isDeleted && !it.isCompleted }
                .map { it.toDomain() }
            val existingToday = todayTaskDao.getForDate(today.toString()).map { it.toDomain() }

            val movePlan = RolloverEngine.planMoveTasksToToday(
                selectedTasks = selected,
                existingTodayTasks = existingToday,
                targetLogicalDate = today,
                downgradeOverflowSignalsToNoise = downgradeOverflowSignalsToNoise,
            )

            if (movePlan.movedTasks.isNotEmpty()) {
                val entities = movePlan.movedTasks.map { it.toEntity(updatedAtEpochMs = now) }
                todayTaskDao.upsertAll(entities)
                syncOutboxDao.enqueueAll(
                    entities.map { entity ->
                        SyncCoordinator.outboxUpsert(
                            collection = SyncCollections.TODAY_TASKS,
                            documentId = entity.id,
                            payloadJson = PromiseJson.instance.encodeToString(entity),
                            timestampEpochMs = now,
                        )
                    },
                )
            }
            movePlan
        }

        if (plan.movedTasks.isNotEmpty()) syncScheduler.requestImmediateSync()
        return plan
    }

    private suspend fun clearProjectPushedDateOnDelete(task: TodayTask, now: Long) {
        val ptId = task.sourceId ?: return
        projectDao.getTaskById(ptId)?.let { pt ->
            val updated = pt.copy(pushedToTodayDate = null, updatedAtEpochMs = now)
            projectDao.upsertTask(updated)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.PROJECT_TASKS,
                    updated.id,
                    PromiseJson.instance.encodeToString(updated),
                    now,
                ),
            )
        }
    }

    private suspend fun revertOriginOnDelete(task: TodayTask, now: Long) {
        when (task.origin) {
            TaskOrigin.PROJECT -> {
                val ptId = task.sourceId ?: return
                projectDao.getTaskById(ptId)?.let { pt ->
                    val reverted = pt.copy(isCompleted = false, pushedToTodayDate = null, updatedAtEpochMs = now)
                    projectDao.upsertTask(reverted)
                    syncOutboxDao.enqueue(
                        SyncCoordinator.outboxUpsert(
                            SyncCollections.PROJECT_TASKS,
                            reverted.id,
                            PromiseJson.instance.encodeToString(reverted),
                            now,
                        ),
                    )
                }
            }

            TaskOrigin.HOMEWORK -> {
                val hwId = task.sourceId ?: return
                studyDao.getHomeworkById(hwId)?.let { hw ->
                    val reverted = hw.copy(isCompleted = false, updatedAtEpochMs = now)
                    studyDao.upsertHomework(reverted)
                    syncOutboxDao.enqueue(
                        SyncCoordinator.outboxUpsert(
                            SyncCollections.HOMEWORKS,
                            reverted.id,
                            PromiseJson.instance.encodeToString(reverted),
                            now,
                        ),
                    )
                }
            }

            TaskOrigin.EXAM_STAGE -> {
                val parsed = parseExamStageSourceId(task.sourceId) ?: return
                val (examId, chapterId, stage) = parsed
                studyDao.getExamChapterProgress(examId, chapterId)?.toDomain()?.let { progress ->
                    val reverted = progress.withStage(stage, false).toEntity(now)
                    studyDao.upsertExamChapterProgress(reverted)
                    syncOutboxDao.enqueue(
                        SyncCoordinator.outboxUpsert(
                            SyncCollections.EXAM_CHAPTER_PROGRESS,
                            reverted.documentId(),
                            PromiseJson.instance.encodeToString(reverted),
                            now,
                        ),
                    )
                }
            }

            TaskOrigin.MANUAL -> Unit
        }
    }

    private fun xpSourceAndBaseFor(task: TodayTask): Pair<XpSource, Int> = when (task.origin) {
        TaskOrigin.MANUAL, TaskOrigin.PROJECT -> {
            val source = if (task.kind == TaskKind.SIGNAL) XpSource.SIGNAL_TASK else XpSource.NOISE_TASK
            source to XpEconomy.taskBaseXp(task.kind)
        }

        TaskOrigin.HOMEWORK -> XpSource.HOMEWORK to XpEconomy.HOMEWORK_XP
        TaskOrigin.EXAM_STAGE -> XpSource.EXAM_STAGE to XpEconomy.EXAM_STAGE_XP
    }

    private fun parseExamStageSourceId(sourceId: String?): Triple<String, String, ExamStage>? {
        if (sourceId == null) return null
        // Canonical format: "exam_stage:$examId:$chapterId:$stage"
        val parts = sourceId.split(':')
        if (parts.size != 4 || parts[0] != "exam_stage") return null
        val stage = runCatching { ExamStage.valueOf(parts[3]) }.getOrNull() ?: return null
        return Triple(parts[1], parts[2], stage)
    }
}

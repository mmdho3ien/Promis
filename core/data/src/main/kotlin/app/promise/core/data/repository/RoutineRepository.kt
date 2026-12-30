package app.promise.core.data.repository

import app.promise.core.data.local.TransactionRunner
import app.promise.core.data.local.dao.GamificationStateDao
import app.promise.core.data.local.dao.RoutineDao
import app.promise.core.data.local.dao.SyncOutboxDao
import app.promise.core.data.local.dao.XpLedgerDao
import app.promise.core.data.local.mapper.PromiseJson
import app.promise.core.data.local.mapper.toActiveBooster
import app.promise.core.data.local.mapper.toDomain
import app.promise.core.data.local.mapper.toEntity
import app.promise.core.data.sync.SyncCollections
import app.promise.core.data.sync.SyncCoordinator
import app.promise.core.data.sync.SyncScheduler
import app.promise.core.domain.model.Routine
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineDayLog
import app.promise.core.domain.model.RoutineMode
import app.promise.core.domain.routine.RoutineEngine
import app.promise.core.domain.time.DayClock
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

data class RoutineWithTodayLog(
    val routine: Routine,
    val log: RoutineDayLog,
    val displayedStreak: Int,
) {
    val isCompletedToday: Boolean get() = log.isCompleted
}

data class RoutineFreezeSummary(
    val routineFreezeWallet: Int = 0,
    val maxRoutineFreezes: Int = app.promise.core.domain.model.StreakState.MAX_ROUTINE_FREEZES,
    val consecutivePerfectRoutineDays: Int = 0,
    val daysPerFreezeEarn: Int = app.promise.core.domain.model.StreakState.DAYS_PER_FREEZE_EARN,
    val totalPerfectRoutineDays: Int = 0,
)

interface RoutineRepository {
    fun observeRoutinesForDate(logicalDate: LocalDate): Flow<List<RoutineWithTodayLog>>
    fun observeRoutineFreezeSummary(): Flow<RoutineFreezeSummary>
    suspend fun createRoutine(title: String, bucket: RoutineBucket, mode: RoutineMode, targetCount: Int = 1): Routine
    suspend fun updateRoutine(routineId: String, title: String, bucket: RoutineBucket, targetCount: Int)
    suspend fun deleteRoutine(routineId: String)
    suspend fun tapRoutine(routineId: String, logicalDate: LocalDate): GamificationFeedback
    suspend fun decrementCounter(routineId: String, logicalDate: LocalDate): GamificationFeedback
}

@Singleton
class DefaultRoutineRepository @Inject constructor(
    private val dayClock: DayClock,
    private val transactionRunner: TransactionRunner,
    private val routineDao: RoutineDao,
    private val xpLedgerDao: XpLedgerDao,
    private val gamificationStateDao: GamificationStateDao,
    private val syncOutboxDao: SyncOutboxDao,
    private val sideEffects: GamificationSideEffectProcessor,
    private val syncScheduler: SyncScheduler,
    private val celebrationBus: CelebrationEventBus,
) : RoutineRepository {

    override fun observeRoutineFreezeSummary(): Flow<RoutineFreezeSummary> =
        gamificationStateDao.observeState().map { entity ->
            if (entity == null) {
                RoutineFreezeSummary()
            } else {
                RoutineFreezeSummary(
                    routineFreezeWallet = entity.routineFreezeWallet,
                    consecutivePerfectRoutineDays = entity.consecutivePerfectRoutineDays,
                    totalPerfectRoutineDays = entity.totalPerfectRoutineDays,
                )
            }
        }

    override fun observeRoutinesForDate(logicalDate: LocalDate): Flow<List<RoutineWithTodayLog>> =
        combine(
            routineDao.observeActiveRoutines(),
            routineDao.observeLogsForDate(logicalDate.toString()),
        ) { routineEntities, logEntities ->
            val logsById = logEntities.map { it.toDomain() }.associateBy { it.routineId }
            routineEntities.map { entity ->
                val routine = entity.toDomain()
                val log = logsById[routine.id] ?: RoutineDayLog(
                    routineId = routine.id,
                    logicalDate = logicalDate,
                    currentCount = 0,
                    targetCount = routine.targetCount,
                )
                RoutineWithTodayLog(
                    routine = routine,
                    log = log,
                    displayedStreak = RoutineEngine.displayedStreak(routine, log),
                )
            }
        }

    override suspend fun createRoutine(
        title: String,
        bucket: RoutineBucket,
        mode: RoutineMode,
        targetCount: Int,
    ): Routine {
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()
        val effectiveTarget = if (mode == RoutineMode.CHECK) 1 else targetCount.coerceAtLeast(1)
        val routine = Routine(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            bucket = bucket,
            mode = mode,
            targetCount = effectiveTarget,
            createdLogicalDate = today,
        )
        transactionRunner.runInTransaction {
            val entity = routine.toEntity(now)
            routineDao.upsertRoutine(entity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.ROUTINES, entity.id, PromiseJson.instance.encodeToString(entity), now,
                ),
            )
        }
        syncScheduler.requestImmediateSync()
        return routine
    }

    override suspend fun updateRoutine(
        routineId: String,
        title: String,
        bucket: RoutineBucket,
        targetCount: Int,
    ) {
        val now = dayClock.nowInstant().toEpochMilli()
        transactionRunner.runInTransaction {
            val existing = routineDao.getById(routineId)?.toDomain() ?: return@runInTransaction
            val effectiveTarget = if (existing.mode == RoutineMode.CHECK) 1 else targetCount.coerceAtLeast(1)
            val updated = existing.copy(
                title = title.trim(),
                bucket = bucket,
                targetCount = effectiveTarget,
            ).toEntity(now)
            routineDao.upsertRoutine(updated)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.ROUTINES, updated.id, PromiseJson.instance.encodeToString(updated), now,
                ),
            )
        }
        syncScheduler.requestImmediateSync()
    }

    override suspend fun deleteRoutine(routineId: String) {
        val now = dayClock.nowInstant().toEpochMilli()
        transactionRunner.runInTransaction {
            val existing = routineDao.getById(routineId) ?: return@runInTransaction
            val tombstoned = existing.copy(isActive = false, isDeleted = true, updatedAtEpochMs = now)
            routineDao.upsertRoutine(tombstoned)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.ROUTINES, tombstoned.id, PromiseJson.instance.encodeToString(tombstoned), now, isDeleted = true,
                ),
            )
        }
        syncScheduler.requestImmediateSync()
    }

    override suspend fun tapRoutine(routineId: String, logicalDate: LocalDate): GamificationFeedback =
        applyRoutineLogMutation(routineId, logicalDate) { routine, log ->
            RoutineEngine.tapRoutine(routine, log, logicalDate)
        }

    override suspend fun decrementCounter(routineId: String, logicalDate: LocalDate): GamificationFeedback =
        applyRoutineLogMutation(routineId, logicalDate) { routine, log ->
            RoutineEngine.decrementCounter(routine, log, logicalDate)
        }

    private suspend fun applyRoutineLogMutation(
        routineId: String,
        logicalDate: LocalDate,
        transform: (Routine, RoutineDayLog?) -> RoutineDayLog,
    ): GamificationFeedback {
        val now = dayClock.nowInstant().toEpochMilli()

        val feedback = transactionRunner.runInTransaction {
            val routine = routineDao.getById(routineId)?.toDomain()
                ?: return@runInTransaction GamificationFeedback.EMPTY
            val currentLog = routineDao.getLog(routineId, logicalDate.toString())?.toDomain()
            val updatedLog = transform(routine, currentLog)
            val updatedLogEntity = updatedLog.toEntity(now)
            routineDao.upsertLog(updatedLogEntity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.ROUTINE_DAY_LOGS,
                    updatedLogEntity.documentId(),
                    PromiseJson.instance.encodeToString(updatedLogEntity),
                    now,
                ),
            )

            // Daily routine check-offs award 0 direct XP; check live consistency milestones (14/30/60/100d)
            val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }
            val primaryEvents = mutableListOf<XpEvent>()

            if (updatedLog.isCompleted) {
                val effectiveStreak = RoutineEngine.displayedStreak(routine, updatedLog)
                val newlyReached = RoutineEngine.newlyReachedMilestones(routine, effectiveStreak, logicalDate)
                if (newlyReached.isNotEmpty()) {
                    val activeBooster = gamificationStateDao.getState()?.toActiveBooster()
                    val isSuper = sideEffects.isSuperStreakActiveFor(logicalDate)
                    var runningLedger = previousLedger
                    for (milestone in newlyReached) {
                        val evs = XpLedger.planEarn(
                            existingEvents = runningLedger,
                            logicalDate = logicalDate,
                            timestampEpochMs = now,
                            source = XpSource.ROUTINE_MILESTONE,
                            referenceId = XpReference.routineMilestone(routine.id, milestone.milestoneDays),
                            baseXp = milestone.xpAmount,
                            activeBooster = activeBooster,
                            isSuperStreakActiveForDay = isSuper,
                        )
                        primaryEvents += evs
                        runningLedger = runningLedger + evs
                        celebrationBus.enqueueRoutineMilestone(
                            routineTitle = routine.title,
                            milestoneDays = milestone.milestoneDays,
                            xpReward = milestone.xpAmount,
                        )
                    }

                    val updatedRoutineEntity = routine.copy(
                        awardedMilestones = routine.awardedMilestones + newlyReached.map { it.milestoneDays },
                    ).toEntity(now)
                    routineDao.upsertRoutine(updatedRoutineEntity)
                    syncOutboxDao.enqueue(
                        SyncCoordinator.outboxUpsert(
                            SyncCollections.ROUTINES,
                            updatedRoutineEntity.id,
                            PromiseJson.instance.encodeToString(updatedRoutineEntity),
                            now,
                        ),
                    )
                }
            }

            sideEffects.commitEventsAndProcessSideEffects(
                previousLedger = previousLedger,
                primaryEvents = primaryEvents,
                logicalDate = logicalDate,
                nowEpochMs = now,
            )
        }

        syncScheduler.requestImmediateSync()
        return feedback
    }
}

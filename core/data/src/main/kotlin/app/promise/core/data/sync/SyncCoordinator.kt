package app.promise.core.data.sync

import app.promise.core.data.auth.AuthRepository
import app.promise.core.data.local.TransactionRunner
import app.promise.core.data.local.dao.GamificationStateDao
import app.promise.core.data.local.dao.ProjectDao
import app.promise.core.data.local.dao.RoutineDao
import app.promise.core.data.local.dao.StudyDao
import app.promise.core.data.local.dao.SyncOutboxDao
import app.promise.core.data.local.dao.TodayTaskDao
import app.promise.core.data.local.dao.XpLedgerDao
import app.promise.core.data.local.entity.BookEntity
import app.promise.core.data.local.entity.ChapterEntity
import app.promise.core.data.local.entity.ExamChapterProgressEntity
import app.promise.core.data.local.entity.ExamEntity
import app.promise.core.data.local.entity.HomeworkEntity
import app.promise.core.data.local.entity.ProjectEntity
import app.promise.core.data.local.entity.ProjectTaskEntity
import app.promise.core.data.local.entity.RoutineDayLogEntity
import app.promise.core.data.local.entity.RoutineEntity
import app.promise.core.data.local.entity.StudySessionEntity
import app.promise.core.data.local.entity.SyncOutboxEntity
import app.promise.core.data.local.entity.TodayTaskEntity
import app.promise.core.data.local.entity.UserGamificationStateEntity
import app.promise.core.data.local.entity.UserPreferencesEntity
import app.promise.core.data.local.entity.WeeklyQuestCycleEntity
import app.promise.core.data.local.entity.XpEventEntity
import app.promise.core.data.local.mapper.PromiseJson
import app.promise.core.data.time.TestModeClockController
import app.promise.core.domain.time.DayClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates two-way offline-first cloud sync between local Room and Cloud Firestore:
 * 1. Push pending [SyncOutboxEntity] batches to Firestore.
 * 2. Pull remote changes updated since `lastSyncEpochMs` (with a 5-minute skew overlap).
 * 3. Merge into Room atomically via [SyncMergePolicy] (append-only XP union + LWW + monotonic guards).
 *
 * Never blocks UI; degrades cleanly to [SyncStatus.LocalOnly] when signed out, unconfigured,
 * or while QA Test Mode is active (preventing test mutations from polluting Firestore).
 */
@Singleton
class SyncCoordinator @Inject constructor(
    private val authRepository: AuthRepository,
    private val remoteDataSource: CloudSyncRemoteDataSource,
    private val transactionRunner: TransactionRunner,
    private val dayClock: DayClock,
    private val todayTaskDao: TodayTaskDao,
    private val projectDao: ProjectDao,
    private val studyDao: StudyDao,
    private val routineDao: RoutineDao,
    private val xpLedgerDao: XpLedgerDao,
    private val gamificationStateDao: GamificationStateDao,
    private val syncOutboxDao: SyncOutboxDao,
    private val testModeClockController: TestModeClockController,
) {
    private val syncMutex = Mutex()
    private val _syncStatus = MutableStateFlow<SyncStatus>(SyncStatus.LocalOnly)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    suspend fun syncNow(): SyncRunOutcome = syncMutex.withLock {
        if (testModeClockController.testModeEnabled.value) {
            _syncStatus.value = SyncStatus.LocalOnly
            return@withLock SyncRunOutcome.SkippedLocalOnly
        }
        val userId = authRepository.currentUserIdOrNull()
        if (userId == null || !remoteDataSource.isAvailable()) {
            _syncStatus.value = SyncStatus.LocalOnly
            return@withLock SyncRunOutcome.SkippedLocalOnly
        }

        _syncStatus.value = SyncStatus.Syncing
        var pushedTotal = 0
        var pulledTotal = 0

        try {
            // 1. Drain outbox batches -> Cloud Firestore
            while (true) {
                val pending = syncOutboxDao.getPending(limit = 200)
                if (pending.isEmpty()) break

                val docs = pending.map { item ->
                    RemoteSyncDocument(
                        collectionName = item.collectionName,
                        documentId = item.documentId,
                        payloadJson = item.payloadJson,
                        updatedAtEpochMs = item.createdAtEpochMs,
                        isDeleted = item.operation == SyncOutboxEntity.OP_DELETE,
                    )
                }
                remoteDataSource.pushDocuments(userId, docs)
                syncOutboxDao.deleteByKeys(pending.map { it.key })
                pushedTotal += pending.size
            }

            // 2. Pull incremental remote changes since lastSyncEpochMs (with 5-min clock-skew overlap)
            val currentPrefs = gamificationStateDao.getPreferences() ?: UserPreferencesEntity()
            val sinceEpochMs = currentPrefs.lastSyncEpochMs
            val pullSinceEpochMs = if (sinceEpochMs > 0L) {
                (sinceEpochMs - PULL_CLOCK_SKEW_OVERLAP_MS).coerceAtLeast(0L)
            } else {
                0L
            }
            val pulledByCollection = LinkedHashMap<String, List<RemoteSyncDocument>>()
            for (collection in SyncCollections.ALL_COLLECTIONS) {
                val docs = remoteDataSource.pullDocumentsSince(userId, collection, pullSinceEpochMs)
                if (docs.isNotEmpty()) {
                    pulledByCollection[collection] = docs
                    pulledTotal += docs.size
                }
            }

            // 3. Apply merged remote docs into Room atomically
            val syncedAt = dayClock.nowInstant().toEpochMilli()
            transactionRunner.runInTransaction {
                applyPulledDocuments(pulledByCollection)
                val latestPrefs = gamificationStateDao.getPreferences() ?: UserPreferencesEntity()
                gamificationStateDao.upsertPreferences(
                    latestPrefs.copy(lastSyncEpochMs = syncedAt),
                )
            }

            _syncStatus.value = SyncStatus.Idle(lastSyncEpochMs = syncedAt)
            SyncRunOutcome.Success(
                pushedCount = pushedTotal,
                pulledCount = pulledTotal,
                syncedAtEpochMs = syncedAt,
            )
        } catch (t: Throwable) {
            val pending = syncOutboxDao.getPending(limit = 200)
            val message = t.localizedMessage ?: "Cloud sync interrupted"
            if (pending.isNotEmpty()) {
                syncOutboxDao.recordFailures(pending.map { it.key }, message)
            }
            val remaining = syncOutboxDao.getPendingCount()
            _syncStatus.value = SyncStatus.Error(message = message, pendingCount = remaining)
            SyncRunOutcome.TransientFailure(message)
        }
    }

    /**
     * Resets the incremental sync pull cursor so the next sync performs a full cloud pull
     * (used on first Google Sign-In or when switching Google accounts).
     */
    suspend fun resetLastSyncCursor() {
        transactionRunner.runInTransaction {
            val current = gamificationStateDao.getPreferences() ?: UserPreferencesEntity()
            gamificationStateDao.upsertPreferences(current.copy(lastSyncEpochMs = 0L))
        }
    }

    /**
     * Clears pending outbox records (e.g., before switching to a different Google account).
     */
    suspend fun clearLocalOutbox() {
        syncOutboxDao.clearAll()
    }

    /**
     * Enqueues a full local snapshot into [SyncOutboxDao] (useful immediately after first Google Sign-In
     * so offline progress created before sign-in backs up to Firestore).
     */
    suspend fun enqueueFullLocalBackup() {
        val now = dayClock.nowInstant().toEpochMilli()
        val items = mutableListOf<SyncOutboxEntity>()

        todayTaskDao.getAllIncludingDeleted().forEach {
            items += outboxUpsert(SyncCollections.TODAY_TASKS, it.id, PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), it.isDeleted)
        }
        projectDao.getAllProjectsIncludingDeleted().forEach {
            items += outboxUpsert(SyncCollections.PROJECTS, it.id, PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), it.isDeleted)
        }
        projectDao.getAllTasksIncludingDeleted().forEach {
            items += outboxUpsert(SyncCollections.PROJECT_TASKS, it.id, PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), it.isDeleted)
        }
        studyDao.getAllBooksIncludingDeleted().forEach {
            items += outboxUpsert(SyncCollections.BOOKS, it.id, PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), it.isDeleted)
        }
        studyDao.getAllChaptersIncludingDeleted().forEach {
            items += outboxUpsert(SyncCollections.CHAPTERS, it.id, PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), it.isDeleted)
        }
        studyDao.getAllHomeworksIncludingDeleted().forEach {
            items += outboxUpsert(SyncCollections.HOMEWORKS, it.id, PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), it.isDeleted)
        }
        studyDao.getAllExamsIncludingDeleted().forEach {
            items += outboxUpsert(SyncCollections.EXAMS, it.id, PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), it.isDeleted)
        }
        studyDao.getAllExamProgressIncludingDeleted().forEach {
            items += outboxUpsert(SyncCollections.EXAM_CHAPTER_PROGRESS, it.documentId(), PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), it.isDeleted)
        }
        studyDao.getAllSessionsIncludingDeleted().forEach {
            items += outboxUpsert(SyncCollections.STUDY_SESSIONS, it.id, PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), it.isDeleted)
        }
        routineDao.getAllIncludingDeleted().forEach {
            items += outboxUpsert(SyncCollections.ROUTINES, it.id, PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), it.isDeleted)
        }
        routineDao.getAllLogs().forEach {
            items += outboxUpsert(SyncCollections.ROUTINE_DAY_LOGS, it.documentId(), PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), false)
        }
        xpLedgerDao.getAll().forEach {
            items += outboxUpsert(SyncCollections.XP_EVENTS, it.id, PromiseJson.instance.encodeToString(it), maxOf(it.timestampEpochMs, now), false)
        }
        gamificationStateDao.getState()?.let {
            items += outboxUpsert(SyncCollections.GAMIFICATION_STATE, it.id, PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), false)
        }
        gamificationStateDao.getAllWeeklyQuestCycles().forEach {
            items += outboxUpsert(SyncCollections.WEEKLY_QUEST_CYCLES, it.weekAnchorSaturday, PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), false)
        }
        gamificationStateDao.getPreferences()?.let {
            items += outboxUpsert(SyncCollections.USER_PREFERENCES, it.id, PromiseJson.instance.encodeToString(it), maxOf(it.updatedAtEpochMs, now), false)
        }

        if (items.isNotEmpty()) {
            syncOutboxDao.enqueueAll(items)
        }
    }

    private suspend fun applyPulledDocuments(
        pulledByCollection: Map<String, List<RemoteSyncDocument>>,
    ) {
        pulledByCollection[SyncCollections.TODAY_TASKS]?.let { docs ->
            val merged = docs.mapNotNull { doc ->
                decodeOrNull<TodayTaskEntity>(doc.payloadJson)?.let { remote ->
                    SyncMergePolicy.mergeLww(todayTaskDao.getById(remote.id), remote) { it.updatedAtEpochMs }
                }
            }
            if (merged.isNotEmpty()) todayTaskDao.upsertAll(merged)
        }

        pulledByCollection[SyncCollections.PROJECTS]?.let { docs ->
            val merged = docs.mapNotNull { doc ->
                decodeOrNull<ProjectEntity>(doc.payloadJson)?.let { remote ->
                    SyncMergePolicy.mergeProject(projectDao.getProjectById(remote.id), remote)
                }
            }
            if (merged.isNotEmpty()) projectDao.upsertProjects(merged)
        }

        pulledByCollection[SyncCollections.PROJECT_TASKS]?.let { docs ->
            val merged = docs.mapNotNull { doc ->
                decodeOrNull<ProjectTaskEntity>(doc.payloadJson)?.let { remote ->
                    SyncMergePolicy.mergeLww(projectDao.getTaskById(remote.id), remote) { it.updatedAtEpochMs }
                }
            }
            if (merged.isNotEmpty()) projectDao.upsertTasks(merged)
        }

        pulledByCollection[SyncCollections.BOOKS]?.let { docs ->
            val merged = docs.mapNotNull { doc ->
                decodeOrNull<BookEntity>(doc.payloadJson)?.let { remote ->
                    SyncMergePolicy.mergeLww(studyDao.getBookById(remote.id), remote) { it.updatedAtEpochMs }
                }
            }
            if (merged.isNotEmpty()) studyDao.upsertBooks(merged)
        }

        pulledByCollection[SyncCollections.CHAPTERS]?.let { docs ->
            val merged = docs.mapNotNull { doc ->
                decodeOrNull<ChapterEntity>(doc.payloadJson)?.let { remote ->
                    SyncMergePolicy.mergeLww(studyDao.getChapterById(remote.id), remote) { it.updatedAtEpochMs }
                }
            }
            if (merged.isNotEmpty()) studyDao.upsertChapters(merged)
        }

        pulledByCollection[SyncCollections.HOMEWORKS]?.let { docs ->
            val merged = docs.mapNotNull { doc ->
                decodeOrNull<HomeworkEntity>(doc.payloadJson)?.let { remote ->
                    SyncMergePolicy.mergeLww(studyDao.getHomeworkById(remote.id), remote) { it.updatedAtEpochMs }
                }
            }
            if (merged.isNotEmpty()) studyDao.upsertHomeworks(merged)
        }

        pulledByCollection[SyncCollections.EXAMS]?.let { docs ->
            val merged = docs.mapNotNull { doc ->
                decodeOrNull<ExamEntity>(doc.payloadJson)?.let { remote ->
                    SyncMergePolicy.mergeLww(studyDao.getExamById(remote.id), remote) { it.updatedAtEpochMs }
                }
            }
            if (merged.isNotEmpty()) studyDao.upsertExams(merged)
        }

        pulledByCollection[SyncCollections.EXAM_CHAPTER_PROGRESS]?.let { docs ->
            val merged = docs.mapNotNull { doc ->
                decodeOrNull<ExamChapterProgressEntity>(doc.payloadJson)?.let { remote ->
                    val local = studyDao.getExamChapterProgress(remote.examId, remote.chapterId)
                    SyncMergePolicy.mergeLww(local, remote) { it.updatedAtEpochMs }
                }
            }
            if (merged.isNotEmpty()) studyDao.upsertExamChapterProgressList(merged)
        }

        pulledByCollection[SyncCollections.STUDY_SESSIONS]?.let { docs ->
            val existingById = studyDao.getAllSessionsIncludingDeleted().associateBy { it.id }
            val merged = docs.mapNotNull { doc ->
                decodeOrNull<StudySessionEntity>(doc.payloadJson)?.let { remote ->
                    SyncMergePolicy.mergeLww(existingById[remote.id], remote) { it.updatedAtEpochMs }
                }
            }
            if (merged.isNotEmpty()) studyDao.upsertSessions(merged)
        }

        pulledByCollection[SyncCollections.ROUTINES]?.let { docs ->
            val merged = docs.mapNotNull { doc ->
                decodeOrNull<RoutineEntity>(doc.payloadJson)?.let { remote ->
                    SyncMergePolicy.mergeRoutine(routineDao.getById(remote.id), remote)
                }
            }
            if (merged.isNotEmpty()) routineDao.upsertRoutines(merged)
        }

        pulledByCollection[SyncCollections.ROUTINE_DAY_LOGS]?.let { docs ->
            val merged = docs.mapNotNull { doc ->
                decodeOrNull<RoutineDayLogEntity>(doc.payloadJson)?.let { remote ->
                    val local = routineDao.getLog(remote.routineId, remote.logicalDate)
                    SyncMergePolicy.mergeLww(local, remote) { it.updatedAtEpochMs }
                }
            }
            if (merged.isNotEmpty()) routineDao.upsertLogs(merged)
        }

        // Append-only XP Ledger union merge (never drops or overwrites events)
        pulledByCollection[SyncCollections.XP_EVENTS]?.let { docs ->
            val remoteEvents = docs.mapNotNull { doc -> decodeOrNull<XpEventEntity>(doc.payloadJson) }
            if (remoteEvents.isNotEmpty()) {
                val merged = SyncMergePolicy.mergeXpEvents(xpLedgerDao.getAll(), remoteEvents)
                xpLedgerDao.insertAll(merged)
            }
        }

        pulledByCollection[SyncCollections.GAMIFICATION_STATE]?.let { docs ->
            docs.mapNotNull { doc -> decodeOrNull<UserGamificationStateEntity>(doc.payloadJson) }
                .forEach { remote ->
                    val merged = SyncMergePolicy.mergeGamificationState(gamificationStateDao.getState(), remote)
                    gamificationStateDao.upsertState(merged)
                }
        }

        pulledByCollection[SyncCollections.WEEKLY_QUEST_CYCLES]?.let { docs ->
            val merged = docs.mapNotNull { doc ->
                decodeOrNull<WeeklyQuestCycleEntity>(doc.payloadJson)?.let { remote ->
                    val local = gamificationStateDao.getWeeklyQuestCycle(remote.weekAnchorSaturday)
                    SyncMergePolicy.mergeWeeklyQuestCycle(local, remote)
                }
            }
            if (merged.isNotEmpty()) gamificationStateDao.upsertWeeklyQuestCycles(merged)
        }

        pulledByCollection[SyncCollections.USER_PREFERENCES]?.let { docs ->
            docs.mapNotNull { doc -> decodeOrNull<UserPreferencesEntity>(doc.payloadJson) }
                .forEach { remote ->
                    val local = gamificationStateDao.getPreferences()
                    val merged = SyncMergePolicy.mergeLww(local, remote) { it.updatedAtEpochMs }
                    // Preserve local lastSyncEpochMs cursor
                    gamificationStateDao.upsertPreferences(
                        merged.copy(lastSyncEpochMs = maxOf(local?.lastSyncEpochMs ?: 0L, remote.lastSyncEpochMs)),
                    )
                }
        }
    }

    private inline fun <reified T> decodeOrNull(json: String): T? =
        runCatching { PromiseJson.instance.decodeFromString<T>(json) }
            .onFailure { err ->
                runCatching {
                    android.util.Log.w("PromiseSync", "Skipping corrupt ${T::class.simpleName} payload: ${err.message}")
                }
            }
            .getOrNull()

    companion object {
        const val PULL_CLOCK_SKEW_OVERLAP_MS: Long = 5L * 60L * 1000L

        fun outboxUpsert(
            collection: String,
            documentId: String,
            payloadJson: String,
            timestampEpochMs: Long,
            isDeleted: Boolean = false,
        ): SyncOutboxEntity = SyncOutboxEntity(
            key = SyncOutboxEntity.keyFor(collection, documentId),
            collectionName = collection,
            documentId = documentId,
            operation = if (isDeleted) SyncOutboxEntity.OP_DELETE else SyncOutboxEntity.OP_UPSERT,
            payloadJson = payloadJson,
            createdAtEpochMs = timestampEpochMs,
        )
    }
}

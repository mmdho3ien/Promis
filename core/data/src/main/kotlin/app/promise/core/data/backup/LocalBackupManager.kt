package app.promise.core.data.backup

import app.promise.core.data.local.LocalDatabaseResetter
import app.promise.core.data.local.TransactionRunner
import app.promise.core.data.local.dao.GamificationStateDao
import app.promise.core.data.local.dao.ProjectDao
import app.promise.core.data.local.dao.RoutineDao
import app.promise.core.data.local.dao.StudyDao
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
import app.promise.core.data.local.entity.TodayTaskEntity
import app.promise.core.data.local.entity.UserGamificationStateEntity
import app.promise.core.data.local.entity.UserPreferencesEntity
import app.promise.core.data.local.entity.WeeklyQuestCycleEntity
import app.promise.core.data.local.entity.XpEventEntity
import app.promise.core.data.local.mapper.PromiseJson
import app.promise.core.data.sync.SyncCoordinator
import app.promise.core.data.sync.SyncMergePolicy
import app.promise.core.data.sync.SyncScheduler
import app.promise.core.data.time.TestModeClockController
import app.promise.core.domain.time.DayClock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class PromiseLocalBackupSnapshot(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val exportedAtEpochMs: Long,
    val todayTasks: List<TodayTaskEntity> = emptyList(),
    val projects: List<ProjectEntity> = emptyList(),
    val projectTasks: List<ProjectTaskEntity> = emptyList(),
    val books: List<BookEntity> = emptyList(),
    val chapters: List<ChapterEntity> = emptyList(),
    val homeworks: List<HomeworkEntity> = emptyList(),
    val exams: List<ExamEntity> = emptyList(),
    val examChapterProgress: List<ExamChapterProgressEntity> = emptyList(),
    val studySessions: List<StudySessionEntity> = emptyList(),
    val routines: List<RoutineEntity> = emptyList(),
    val routineDayLogs: List<RoutineDayLogEntity> = emptyList(),
    val xpEvents: List<XpEventEntity> = emptyList(),
    val gamificationState: UserGamificationStateEntity? = null,
    val weeklyQuestCycles: List<WeeklyQuestCycleEntity> = emptyList(),
    val userPreferences: UserPreferencesEntity? = null,
) {
    fun totalRecordCount(): Int =
        todayTasks.size +
            projects.size +
            projectTasks.size +
            books.size +
            chapters.size +
            homeworks.size +
            exams.size +
            examChapterProgress.size +
            studySessions.size +
            routines.size +
            routineDayLogs.size +
            xpEvents.size +
            (if (gamificationState != null) 1 else 0) +
            weeklyQuestCycles.size +
            (if (userPreferences != null) 1 else 0)

    companion object {
        const val CURRENT_FORMAT_VERSION = 1
    }
}

sealed interface LocalBackupImportResult {
    data class Restored(val recordsImported: Int) : LocalBackupImportResult
    data class InvalidBackup(val reason: String) : LocalBackupImportResult
}

/**
 * Exports and restores complete offline Promise backups as portable JSON files without requiring
 * Google Sign-In or mutating the locked Room schema v1.
 */
@Singleton
class LocalBackupManager @Inject constructor(
    private val dayClock: DayClock,
    private val transactionRunner: TransactionRunner,
    private val databaseResetter: LocalDatabaseResetter,
    private val todayTaskDao: TodayTaskDao,
    private val projectDao: ProjectDao,
    private val studyDao: StudyDao,
    private val routineDao: RoutineDao,
    private val xpLedgerDao: XpLedgerDao,
    private val gamificationStateDao: GamificationStateDao,
    private val syncCoordinator: SyncCoordinator,
    private val syncScheduler: SyncScheduler,
    private val testModeClockController: TestModeClockController,
) {
    suspend fun exportBackupJson(): String {
        val snapshot = PromiseLocalBackupSnapshot(
            formatVersion = PromiseLocalBackupSnapshot.CURRENT_FORMAT_VERSION,
            exportedAtEpochMs = dayClock.nowInstant().toEpochMilli(),
            todayTasks = todayTaskDao.getAllIncludingDeleted(),
            projects = projectDao.getAllProjectsIncludingDeleted(),
            projectTasks = projectDao.getAllTasksIncludingDeleted(),
            books = studyDao.getAllBooksIncludingDeleted(),
            chapters = studyDao.getAllChaptersIncludingDeleted(),
            homeworks = studyDao.getAllHomeworksIncludingDeleted(),
            exams = studyDao.getAllExamsIncludingDeleted(),
            examChapterProgress = studyDao.getAllExamProgressIncludingDeleted(),
            studySessions = studyDao.getAllSessionsIncludingDeleted(),
            routines = routineDao.getAllIncludingDeleted(),
            routineDayLogs = routineDao.getAllLogs(),
            xpEvents = xpLedgerDao.getAll(),
            gamificationState = gamificationStateDao.getState(),
            weeklyQuestCycles = gamificationStateDao.getAllWeeklyQuestCycles(),
            userPreferences = gamificationStateDao.getPreferences(),
        )
        return PromiseJson.instance.encodeToString(snapshot)
    }

    suspend fun importBackupJson(
        rawJson: String,
        replaceExisting: Boolean = false,
    ): LocalBackupImportResult {
        val snapshot = runCatching {
            PromiseJson.instance.decodeFromString<PromiseLocalBackupSnapshot>(rawJson)
        }.getOrElse { err ->
            return LocalBackupImportResult.InvalidBackup(
                err.localizedMessage ?: "Unrecognized Promise backup file.",
            )
        }

        if (snapshot.formatVersion != PromiseLocalBackupSnapshot.CURRENT_FORMAT_VERSION) {
            return LocalBackupImportResult.InvalidBackup(
                "Unsupported backup version ${snapshot.formatVersion}.",
            )
        }

        if (replaceExisting) {
            databaseResetter.clearAllLocalTables()
        }

        transactionRunner.runInTransaction {
            if (snapshot.todayTasks.isNotEmpty()) {
                val merged = snapshot.todayTasks.map { remote ->
                    SyncMergePolicy.mergeLww(todayTaskDao.getById(remote.id), remote) { it.updatedAtEpochMs }
                }
                todayTaskDao.upsertAll(merged)
            }
            if (snapshot.projects.isNotEmpty()) {
                val merged = snapshot.projects.map { remote ->
                    SyncMergePolicy.mergeProject(projectDao.getProjectById(remote.id), remote)
                }
                projectDao.upsertProjects(merged)
            }
            if (snapshot.projectTasks.isNotEmpty()) {
                val merged = snapshot.projectTasks.map { remote ->
                    SyncMergePolicy.mergeLww(projectDao.getTaskById(remote.id), remote) { it.updatedAtEpochMs }
                }
                projectDao.upsertTasks(merged)
            }
            if (snapshot.books.isNotEmpty()) {
                val merged = snapshot.books.map { remote ->
                    SyncMergePolicy.mergeLww(studyDao.getBookById(remote.id), remote) { it.updatedAtEpochMs }
                }
                studyDao.upsertBooks(merged)
            }
            if (snapshot.chapters.isNotEmpty()) {
                val merged = snapshot.chapters.map { remote ->
                    SyncMergePolicy.mergeLww(studyDao.getChapterById(remote.id), remote) { it.updatedAtEpochMs }
                }
                studyDao.upsertChapters(merged)
            }
            if (snapshot.homeworks.isNotEmpty()) {
                val merged = snapshot.homeworks.map { remote ->
                    SyncMergePolicy.mergeLww(studyDao.getHomeworkById(remote.id), remote) { it.updatedAtEpochMs }
                }
                studyDao.upsertHomeworks(merged)
            }
            if (snapshot.exams.isNotEmpty()) {
                val merged = snapshot.exams.map { remote ->
                    SyncMergePolicy.mergeLww(studyDao.getExamById(remote.id), remote) { it.updatedAtEpochMs }
                }
                studyDao.upsertExams(merged)
            }
            if (snapshot.examChapterProgress.isNotEmpty()) {
                val merged = snapshot.examChapterProgress.map { remote ->
                    val local = studyDao.getExamChapterProgress(remote.examId, remote.chapterId)
                    SyncMergePolicy.mergeLww(local, remote) { it.updatedAtEpochMs }
                }
                studyDao.upsertExamChapterProgressList(merged)
            }
            if (snapshot.studySessions.isNotEmpty()) {
                val existingById = studyDao.getAllSessionsIncludingDeleted().associateBy { it.id }
                val merged = snapshot.studySessions.map { remote ->
                    SyncMergePolicy.mergeLww(existingById[remote.id], remote) { it.updatedAtEpochMs }
                }
                studyDao.upsertSessions(merged)
            }
            if (snapshot.routines.isNotEmpty()) {
                val merged = snapshot.routines.map { remote ->
                    SyncMergePolicy.mergeRoutine(routineDao.getById(remote.id), remote)
                }
                routineDao.upsertRoutines(merged)
            }
            if (snapshot.routineDayLogs.isNotEmpty()) {
                val merged = snapshot.routineDayLogs.map { remote ->
                    val local = routineDao.getLog(remote.routineId, remote.logicalDate)
                    SyncMergePolicy.mergeLww(local, remote) { it.updatedAtEpochMs }
                }
                routineDao.upsertLogs(merged)
            }
            if (snapshot.xpEvents.isNotEmpty()) {
                val merged = SyncMergePolicy.mergeXpEvents(xpLedgerDao.getAll(), snapshot.xpEvents)
                xpLedgerDao.insertAll(merged)
            }
            snapshot.gamificationState?.let { remote ->
                val merged = SyncMergePolicy.mergeGamificationState(gamificationStateDao.getState(), remote)
                gamificationStateDao.upsertState(merged)
            }
            if (snapshot.weeklyQuestCycles.isNotEmpty()) {
                val merged = snapshot.weeklyQuestCycles.map { remote ->
                    val local = gamificationStateDao.getWeeklyQuestCycle(remote.weekAnchorSaturday)
                    SyncMergePolicy.mergeWeeklyQuestCycle(local, remote)
                }
                gamificationStateDao.upsertWeeklyQuestCycles(merged)
            }
            snapshot.userPreferences?.let { remote ->
                val local = gamificationStateDao.getPreferences()
                val merged = SyncMergePolicy.mergeLww(local, remote) { it.updatedAtEpochMs }
                gamificationStateDao.upsertPreferences(
                    merged.copy(lastSyncEpochMs = local?.lastSyncEpochMs ?: 0L),
                )
            }
        }

        if (!testModeClockController.testModeEnabled.value) {
            syncCoordinator.enqueueFullLocalBackup()
            syncScheduler.requestImmediateSync()
        }

        return LocalBackupImportResult.Restored(recordsImported = snapshot.totalRecordCount())
    }
}

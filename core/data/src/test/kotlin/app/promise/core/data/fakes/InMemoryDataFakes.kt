package app.promise.core.data.fakes

import app.promise.core.data.auth.AuthRepository
import app.promise.core.data.auth.AuthResult
import app.promise.core.data.auth.AuthState
import app.promise.core.data.auth.AuthUser
import app.promise.core.data.local.LocalAppSettings
import app.promise.core.data.local.LocalAppSettingsStore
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
import app.promise.core.data.sync.CloudSyncRemoteDataSource
import app.promise.core.data.sync.RemoteSyncDocument
import app.promise.core.data.sync.SyncScheduler
import app.promise.core.data.time.TestModeClockController
import app.promise.core.domain.time.DayClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId

class FakeDayClock(
    var currentInstant: Instant = Instant.parse("2026-12-27T12:00:00Z"),
    private val zone: ZoneId = ZoneId.of("UTC"),
) : DayClock {
    override fun nowInstant(): Instant = currentInstant
    override fun zoneId(): ZoneId = zone
}

class FakeTestModeClockController(initialEnabled: Boolean = false) : TestModeClockController {
    private val _testModeEnabled = MutableStateFlow(initialEnabled)
    override val testModeEnabled: StateFlow<Boolean> = _testModeEnabled.asStateFlow()

    private val _dayOffsetDays = MutableStateFlow(0)
    override val dayOffsetDays: StateFlow<Int> = _dayOffsetDays.asStateFlow()

    override fun setTestModeEnabled(enabled: Boolean) {
        _testModeEnabled.value = enabled
        if (!enabled) _dayOffsetDays.value = 0
    }

    override fun shiftDays(deltaDays: Int) {
        _dayOffsetDays.value += deltaDays
    }

    override fun resetOffset() {
        _dayOffsetDays.value = 0
    }
}

class FakeLocalAppSettingsStore(initial: LocalAppSettings = LocalAppSettings()) : LocalAppSettingsStore {
    private val _settings = MutableStateFlow(initial)
    override val settings: StateFlow<LocalAppSettings> = _settings.asStateFlow()

    override fun setLastSignedInUid(uid: String?) {
        _settings.value = _settings.value.copy(lastSignedInUid = uid)
    }

    override fun setLocalDisplayName(name: String) {
        _settings.value = _settings.value.copy(localDisplayName = name.trim())
    }

    override fun setPomodoroPresets(workMinutes: Int, breakMinutes: Int) {
        _settings.value = _settings.value.copy(
            pomodoroWorkMinutes = workMinutes.coerceIn(5, 180),
            pomodoroBreakMinutes = breakMinutes.coerceIn(1, 60),
        )
    }

    override fun setActiveTimerSnapshotJson(snapshotJson: String?) {
        _settings.value = _settings.value.copy(activeTimerSnapshotJson = snapshotJson)
    }

    override fun setFlameReminder(enabled: Boolean, hour: Int, minute: Int) {
        _settings.value = _settings.value.copy(
            flameReminderEnabled = enabled,
            flameReminderHour = hour.coerceIn(0, 23),
            flameReminderMinute = minute.coerceIn(0, 59),
        )
    }

    override fun setQaLabUnlocked(unlocked: Boolean) {
        _settings.value = _settings.value.copy(qaLabUnlocked = unlocked)
    }
}

class ImmediateTransactionRunner : TransactionRunner {
    override suspend fun <R> runInTransaction(block: suspend () -> R): R = block()
}

class FakeSyncScheduler : SyncScheduler {
    var immediateSyncRequests: Int = 0
    var periodicScheduled: Boolean = false
    override fun requestImmediateSync() { immediateSyncRequests++ }
    override fun schedulePeriodicSync() { periodicScheduled = true }
    override fun cancelAllSync() { periodicScheduled = false }
}

class FakeAuthRepository(initialState: AuthState = AuthState.SignedOut) : AuthRepository {
    private val _state = MutableStateFlow(initialState)
    override val authState: StateFlow<AuthState> = _state.asStateFlow()

    fun setState(state: AuthState) { _state.value = state }

    override fun currentUserIdOrNull(): String? = (_state.value as? AuthState.SignedIn)?.user?.uid

    override suspend fun signInWithGoogleIdToken(idToken: String): AuthResult {
        val user = AuthUser(uid = "uid_$idToken", email = "user@promise.app", displayName = "Promise User", photoUrl = null)
        _state.value = AuthState.SignedIn(user)
        return AuthResult.Success(user)
    }

    override suspend fun signOut() {
        _state.value = AuthState.SignedOut
    }
}

class FakeCloudSyncRemoteDataSource(var available: Boolean = true) : CloudSyncRemoteDataSource {
    val store = LinkedHashMap<String, MutableMap<String, RemoteSyncDocument>>() // "$uid/$collection" -> (docId -> doc)
    var failNextPushWith: Throwable? = null
    var pushCallCount: Int = 0
    var lastPullSinceByCollection = LinkedHashMap<String, Long>()

    override fun isAvailable(): Boolean = available

    override suspend fun pushDocuments(userId: String, documents: List<RemoteSyncDocument>) {
        pushCallCount++
        failNextPushWith?.let { err ->
            failNextPushWith = null
            throw err
        }
        for (doc in documents) {
            val bucket = store.getOrPut("$userId/${doc.collectionName}") { LinkedHashMap() }
            bucket[doc.documentId] = doc
        }
    }

    override suspend fun pullDocumentsSince(
        userId: String,
        collectionName: String,
        sinceEpochMs: Long,
    ): List<RemoteSyncDocument> {
        lastPullSinceByCollection[collectionName] = sinceEpochMs
        val bucket = store["$userId/$collectionName"] ?: return emptyList()
        return bucket.values.filter { sinceEpochMs == 0L || it.updatedAtEpochMs > sinceEpochMs }
    }
}

class FakeTodayTaskDao : TodayTaskDao {
    private val items = MutableStateFlow<Map<String, TodayTaskEntity>>(emptyMap())

    override fun observeForDate(logicalDate: String): Flow<List<TodayTaskEntity>> =
        items.map { map -> map.values.filter { it.logicalDate == logicalDate && !it.isDeleted } }

    override suspend fun getForDate(logicalDate: String): List<TodayTaskEntity> =
        items.value.values.filter { it.logicalDate == logicalDate && !it.isDeleted }

    override fun observeInDateRange(fromDate: String, toDateExclusive: String): Flow<List<TodayTaskEntity>> =
        items.map { map ->
            map.values.filter { !it.isDeleted && it.logicalDate >= fromDate && it.logicalDate < toDateExclusive }
        }

    override suspend fun getInDateRange(fromDate: String, toDateExclusive: String): List<TodayTaskEntity> =
        items.value.values.filter { !it.isDeleted && it.logicalDate >= fromDate && it.logicalDate < toDateExclusive }

    override suspend fun getById(id: String): TodayTaskEntity? = items.value[id]

    override suspend fun getByOriginAndSource(origin: String, sourceId: String): List<TodayTaskEntity> =
        items.value.values.filter { !it.isDeleted && it.origin == origin && it.sourceId == sourceId }

    override suspend fun getAllCompleted(): List<TodayTaskEntity> =
        items.value.values.filter { !it.isDeleted && it.isCompleted }

    override suspend fun getAllIncludingDeleted(): List<TodayTaskEntity> = items.value.values.toList()

    override suspend fun upsert(task: TodayTaskEntity) {
        items.value = items.value + (task.id to task)
    }

    override suspend fun upsertAll(tasks: List<TodayTaskEntity>) {
        items.value = items.value + tasks.associateBy { it.id }
    }

    fun clear() { items.value = emptyMap() }
}

class FakeProjectDao : ProjectDao {
    private val projects = MutableStateFlow<Map<String, ProjectEntity>>(emptyMap())
    private val tasks = MutableStateFlow<Map<String, ProjectTaskEntity>>(emptyMap())

    override fun observeProjects(): Flow<List<ProjectEntity>> =
        projects.map { m -> m.values.filter { !it.isDeleted } }

    override suspend fun getProjectById(projectId: String): ProjectEntity? = projects.value[projectId]
    override suspend fun getActiveProjects(): List<ProjectEntity> = projects.value.values.filter { !it.isDeleted }
    override suspend fun getAllProjectsIncludingDeleted(): List<ProjectEntity> = projects.value.values.toList()
    override suspend fun upsertProject(project: ProjectEntity) { projects.value = projects.value + (project.id to project) }
    override suspend fun upsertProjects(projects: List<ProjectEntity>) { this.projects.value = this.projects.value + projects.associateBy { it.id } }

    override fun observeTasksForProject(projectId: String): Flow<List<ProjectTaskEntity>> =
        tasks.map { m -> m.values.filter { it.projectId == projectId && !it.isDeleted } }

    override fun observeAllActiveTasks(): Flow<List<ProjectTaskEntity>> =
        tasks.map { m -> m.values.filter { !it.isDeleted } }

    override suspend fun getTasksForProject(projectId: String): List<ProjectTaskEntity> =
        tasks.value.values.filter { it.projectId == projectId && !it.isDeleted }

    override suspend fun getAllCompletedTasks(): List<ProjectTaskEntity> =
        tasks.value.values.filter { !it.isDeleted && it.isCompleted }

    override suspend fun getTaskById(taskId: String): ProjectTaskEntity? = tasks.value[taskId]
    override suspend fun getAllTasksIncludingDeleted(): List<ProjectTaskEntity> = tasks.value.values.toList()
    override suspend fun upsertTask(task: ProjectTaskEntity) { tasks.value = tasks.value + (task.id to task) }
    override suspend fun upsertTasks(tasks: List<ProjectTaskEntity>) { this.tasks.value = this.tasks.value + tasks.associateBy { it.id } }

    fun clear() {
        projects.value = emptyMap()
        tasks.value = emptyMap()
    }
}

class FakeStudyDao : StudyDao {
    private val books = MutableStateFlow<Map<String, BookEntity>>(emptyMap())
    private val chapters = MutableStateFlow<Map<String, ChapterEntity>>(emptyMap())
    private val homeworks = MutableStateFlow<Map<String, HomeworkEntity>>(emptyMap())
    private val exams = MutableStateFlow<Map<String, ExamEntity>>(emptyMap())
    private val progress = MutableStateFlow<Map<String, ExamChapterProgressEntity>>(emptyMap())
    private val sessions = MutableStateFlow<Map<String, StudySessionEntity>>(emptyMap())

    override fun observeBooks(): Flow<List<BookEntity>> = books.map { m -> m.values.filter { !it.isDeleted } }
    override suspend fun getBookById(bookId: String): BookEntity? = books.value[bookId]
    override suspend fun getAllBooksIncludingDeleted(): List<BookEntity> = books.value.values.toList()
    override suspend fun upsertBook(book: BookEntity) { books.value = books.value + (book.id to book) }
    override suspend fun upsertBooks(books: List<BookEntity>) { this.books.value = this.books.value + books.associateBy { it.id } }

    override fun observeAllChapters(): Flow<List<ChapterEntity>> =
        chapters.map { m ->
            m.values.filter { !it.isDeleted }
                .sortedWith(compareBy<ChapterEntity> { it.bookId }.thenBy { it.chapterIndex })
        }
    override fun observeChaptersForBook(bookId: String): Flow<List<ChapterEntity>> =
        chapters.map { m -> m.values.filter { it.bookId == bookId && !it.isDeleted }.sortedBy { it.chapterIndex } }
    override suspend fun getChaptersForBook(bookId: String): List<ChapterEntity> =
        chapters.value.values.filter { it.bookId == bookId && !it.isDeleted }.sortedBy { it.chapterIndex }
    override suspend fun getChapterById(chapterId: String): ChapterEntity? = chapters.value[chapterId]
    override suspend fun getAllChaptersIncludingDeleted(): List<ChapterEntity> = chapters.value.values.toList()
    override suspend fun upsertChapter(chapter: ChapterEntity) { chapters.value = chapters.value + (chapter.id to chapter) }
    override suspend fun upsertChapters(chapters: List<ChapterEntity>) { this.chapters.value = this.chapters.value + chapters.associateBy { it.id } }

    override fun observeHomeworks(): Flow<List<HomeworkEntity>> = homeworks.map { m -> m.values.filter { !it.isDeleted } }
    override suspend fun getAllCompletedHomeworks(): List<HomeworkEntity> =
        homeworks.value.values.filter { !it.isDeleted && it.isCompleted }
    override suspend fun getHomeworkById(homeworkId: String): HomeworkEntity? = homeworks.value[homeworkId]
    override suspend fun getAllHomeworksIncludingDeleted(): List<HomeworkEntity> = homeworks.value.values.toList()
    override suspend fun upsertHomework(homework: HomeworkEntity) { homeworks.value = homeworks.value + (homework.id to homework) }
    override suspend fun upsertHomeworks(homeworks: List<HomeworkEntity>) { this.homeworks.value = this.homeworks.value + homeworks.associateBy { it.id } }

    override fun observeExams(): Flow<List<ExamEntity>> = exams.map { m -> m.values.filter { !it.isDeleted } }
    override suspend fun getExamById(examId: String): ExamEntity? = exams.value[examId]
    override suspend fun getActiveAndArchivedExams(): List<ExamEntity> = exams.value.values.filter { !it.isDeleted }
    override suspend fun getAllExamsIncludingDeleted(): List<ExamEntity> = exams.value.values.toList()
    override suspend fun upsertExam(exam: ExamEntity) { exams.value = exams.value + (exam.id to exam) }
    override suspend fun upsertExams(exams: List<ExamEntity>) { this.exams.value = this.exams.value + exams.associateBy { it.id } }

    override fun observeProgressForExam(examId: String): Flow<List<ExamChapterProgressEntity>> =
        progress.map { m -> m.values.filter { it.examId == examId && !it.isDeleted } }
    override fun observeAllExamProgress(): Flow<List<ExamChapterProgressEntity>> =
        progress.map { m -> m.values.filter { !it.isDeleted } }
    override suspend fun getExamChapterProgress(examId: String, chapterId: String): ExamChapterProgressEntity? =
        progress.value["${examId}__${chapterId}"]
    override suspend fun getAllActiveExamProgress(): List<ExamChapterProgressEntity> =
        progress.value.values.filter { !it.isDeleted }
    override suspend fun getAllExamProgressIncludingDeleted(): List<ExamChapterProgressEntity> = progress.value.values.toList()
    override suspend fun upsertExamChapterProgress(progress: ExamChapterProgressEntity) {
        this.progress.value = this.progress.value + (progress.documentId() to progress)
    }
    override suspend fun upsertExamChapterProgressList(list: List<ExamChapterProgressEntity>) {
        this.progress.value = this.progress.value + list.associateBy { it.documentId() }
    }

    override fun observeSessionsForDate(logicalDate: String): Flow<List<StudySessionEntity>> =
        sessions.map { m -> m.values.filter { it.logicalDate == logicalDate && !it.isDeleted } }
    override fun observeSessionsInDateRange(fromDate: String, toDateExclusive: String): Flow<List<StudySessionEntity>> =
        sessions.map { m ->
            m.values.filter { !it.isDeleted && it.logicalDate >= fromDate && it.logicalDate < toDateExclusive }
                .sortedByDescending { it.completedAtEpochMs }
        }
    override suspend fun getSessionsForDate(logicalDate: String): List<StudySessionEntity> =
        sessions.value.values.filter { it.logicalDate == logicalDate && !it.isDeleted }
    override suspend fun getSessionsInDateRange(fromDate: String, toDateExclusive: String): List<StudySessionEntity> =
        sessions.value.values.filter { !it.isDeleted && it.logicalDate >= fromDate && it.logicalDate < toDateExclusive }
    override fun observeStudyMinutesForDate(logicalDate: String): Flow<Int> =
        sessions.map { m -> m.values.filter { it.logicalDate == logicalDate && !it.isDeleted }.sumOf { it.durationMinutes } }
    override suspend fun getStudyMinutesForDate(logicalDate: String): Int =
        sessions.value.values.filter { it.logicalDate == logicalDate && !it.isDeleted }.sumOf { it.durationMinutes }
    override suspend fun getTotalStudyMinutes(): Int =
        sessions.value.values.filter { !it.isDeleted }.sumOf { it.durationMinutes }
    override suspend fun getAllSessionsIncludingDeleted(): List<StudySessionEntity> = sessions.value.values.toList()
    override suspend fun upsertSession(session: StudySessionEntity) { sessions.value = sessions.value + (session.id to session) }
    override suspend fun upsertSessions(sessions: List<StudySessionEntity>) { this.sessions.value = this.sessions.value + sessions.associateBy { it.id } }

    fun clear() {
        books.value = emptyMap()
        chapters.value = emptyMap()
        homeworks.value = emptyMap()
        exams.value = emptyMap()
        progress.value = emptyMap()
        sessions.value = emptyMap()
    }
}

class FakeRoutineDao : RoutineDao {
    private val routines = MutableStateFlow<Map<String, RoutineEntity>>(emptyMap())
    private val logs = MutableStateFlow<Map<String, RoutineDayLogEntity>>(emptyMap())

    override fun observeActiveRoutines(): Flow<List<RoutineEntity>> =
        routines.map { m -> m.values.filter { !it.isDeleted && it.isActive } }
    override suspend fun getActiveRoutines(): List<RoutineEntity> =
        routines.value.values.filter { !it.isDeleted && it.isActive }
    override suspend fun getById(routineId: String): RoutineEntity? = routines.value[routineId]
    override suspend fun getAllIncludingDeleted(): List<RoutineEntity> = routines.value.values.toList()
    override suspend fun upsertRoutine(routine: RoutineEntity) { routines.value = routines.value + (routine.id to routine) }
    override suspend fun upsertRoutines(routines: List<RoutineEntity>) { this.routines.value = this.routines.value + routines.associateBy { it.id } }

    override fun observeLogsForDate(logicalDate: String): Flow<List<RoutineDayLogEntity>> =
        logs.map { m -> m.values.filter { it.logicalDate == logicalDate } }
    override suspend fun getLogsForDate(logicalDate: String): List<RoutineDayLogEntity> =
        logs.value.values.filter { it.logicalDate == logicalDate }
    override suspend fun getLogsInDateRange(fromDate: String, toDateExclusive: String): List<RoutineDayLogEntity> =
        logs.value.values.filter { it.logicalDate >= fromDate && it.logicalDate < toDateExclusive }
    override suspend fun getLog(routineId: String, logicalDate: String): RoutineDayLogEntity? =
        logs.value["${routineId}__${logicalDate}"]
    override suspend fun getAllLogs(): List<RoutineDayLogEntity> = logs.value.values.toList()
    override suspend fun upsertLog(log: RoutineDayLogEntity) { logs.value = logs.value + (log.documentId() to log) }
    override suspend fun upsertLogs(logs: List<RoutineDayLogEntity>) { this.logs.value = this.logs.value + logs.associateBy { it.documentId() } }

    fun clear() {
        routines.value = emptyMap()
        logs.value = emptyMap()
    }
}

class FakeXpLedgerDao : XpLedgerDao {
    private val events = MutableStateFlow<Map<String, XpEventEntity>>(emptyMap())

    override fun observeTotalXp(): Flow<Int> =
        events.map { m -> m.values.sumOf { it.deltaXp } }
    override fun observeAll(): Flow<List<XpEventEntity>> =
        events.map { m -> m.values.sortedBy { it.timestampEpochMs } }
    override suspend fun getAll(): List<XpEventEntity> = events.value.values.sortedBy { it.timestampEpochMs }
    override suspend fun getInDateRange(fromDate: String, toDateExclusive: String): List<XpEventEntity> =
        events.value.values
            .filter { it.logicalDate >= fromDate && it.logicalDate < toDateExclusive }
            .sortedBy { it.timestampEpochMs }
    override suspend fun getForDate(logicalDate: String): List<XpEventEntity> =
        events.value.values.filter { it.logicalDate == logicalDate }.sortedBy { it.timestampEpochMs }
    override suspend fun getForReference(referenceId: String): List<XpEventEntity> =
        events.value.values.filter { it.referenceId == referenceId }.sortedBy { it.timestampEpochMs }
    override suspend fun insertAll(events: List<XpEventEntity>) {
        // OnConflictStrategy.IGNORE behavior
        val mutable = this.events.value.toMutableMap()
        for (e in events) mutable.putIfAbsent(e.id, e)
        this.events.value = mutable
    }

    fun clear() { events.value = emptyMap() }
}

class FakeGamificationStateDao : GamificationStateDao {
    private val state = MutableStateFlow<UserGamificationStateEntity?>(null)
    private val cycles = MutableStateFlow<Map<String, WeeklyQuestCycleEntity>>(emptyMap())
    private val prefs = MutableStateFlow<UserPreferencesEntity?>(null)

    override fun observeState(id: String): Flow<UserGamificationStateEntity?> = state
    override suspend fun getState(id: String): UserGamificationStateEntity? = state.value
    override suspend fun upsertState(state: UserGamificationStateEntity) { this.state.value = state }

    override fun observeWeeklyQuestCycle(weekAnchor: String): Flow<WeeklyQuestCycleEntity?> =
        cycles.map { it[weekAnchor] }
    override suspend fun getWeeklyQuestCycle(weekAnchor: String): WeeklyQuestCycleEntity? = cycles.value[weekAnchor]
    override suspend fun getAllWeeklyQuestCycles(): List<WeeklyQuestCycleEntity> = cycles.value.values.toList()
    override suspend fun upsertWeeklyQuestCycle(cycle: WeeklyQuestCycleEntity) {
        cycles.value = cycles.value + (cycle.weekAnchorSaturday to cycle)
    }
    override suspend fun upsertWeeklyQuestCycles(cycles: List<WeeklyQuestCycleEntity>) {
        this.cycles.value = this.cycles.value + cycles.associateBy { it.weekAnchorSaturday }
    }

    override fun observePreferences(id: String): Flow<UserPreferencesEntity?> = prefs
    override suspend fun getPreferences(id: String): UserPreferencesEntity? = prefs.value
    override suspend fun upsertPreferences(preferences: UserPreferencesEntity) { prefs.value = preferences }

    fun clear() {
        state.value = null
        cycles.value = emptyMap()
        prefs.value = null
    }
}

class FakeSyncOutboxDao : SyncOutboxDao {
    private val items = MutableStateFlow<Map<String, SyncOutboxEntity>>(emptyMap())

    override suspend fun enqueue(item: SyncOutboxEntity) { items.value = items.value + (item.key to item) }
    override suspend fun enqueueAll(items: List<SyncOutboxEntity>) {
        this.items.value = this.items.value + items.associateBy { it.key }
    }
    override suspend fun getPending(limit: Int): List<SyncOutboxEntity> =
        items.value.values.sortedBy { it.createdAtEpochMs }.take(limit)
    override fun observePendingCount(): Flow<Int> = items.map { it.size }
    override suspend fun getPendingCount(): Int = items.value.size
    override suspend fun deleteByKeys(keys: List<String>) { items.value = items.value - keys.toSet() }
    override suspend fun recordFailures(keys: List<String>, error: String?) {
        val updated = items.value.toMutableMap()
        for (k in keys) {
            updated[k]?.let { updated[k] = it.copy(attemptCount = it.attemptCount + 1, lastError = error) }
        }
        items.value = updated
    }
    override suspend fun clearAll() { items.value = emptyMap() }

    fun clear() { items.value = emptyMap() }
}

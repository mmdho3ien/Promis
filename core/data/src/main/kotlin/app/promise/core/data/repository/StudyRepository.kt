package app.promise.core.data.repository

import app.promise.core.data.local.TransactionRunner
import app.promise.core.data.local.dao.GamificationStateDao
import app.promise.core.data.local.dao.StudyDao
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
import app.promise.core.domain.model.Book
import app.promise.core.domain.model.Chapter
import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.model.Exam
import app.promise.core.domain.model.ExamChapterProgress
import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.Homework
import app.promise.core.domain.model.StudyOutputTag
import app.promise.core.domain.model.StudySession
import app.promise.core.domain.model.StudyTargetType
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TaskOrigin
import app.promise.core.domain.streak.StreakEngine
import app.promise.core.domain.study.ExamEngine
import app.promise.core.domain.study.ExamReadinessPulse
import app.promise.core.domain.study.StudySessionEvaluation
import app.promise.core.domain.study.StudyTimerEngine
import app.promise.core.domain.time.DayClock
import app.promise.core.domain.xp.XpEconomy
import app.promise.core.domain.xp.XpLedger
import app.promise.core.domain.xp.XpReference
import app.promise.core.domain.xp.XpSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class ExamWithReadiness(
    val exam: Exam,
    val chaptersProgress: List<ExamChapterProgress>,
    val readiness: ExamReadinessPulse,
)

sealed interface LogStudySessionResult {
    data class Logged(
        val session: StudySession,
        val feedback: GamificationFeedback,
    ) : LogStudySessionResult

    data class BelowMinimumDuration(
        val durationMinutes: Int,
        val minimumRequiredMinutes: Int = XpEconomy.STUDY_MIN_LOG_MINUTES,
    ) : LogStudySessionResult
}

interface StudyRepository {
    fun observeBooks(): Flow<List<Book>>
    fun observeAllChapters(): Flow<List<Chapter>>
    fun observeChapters(bookId: String): Flow<List<Chapter>>
    fun observeHomeworks(): Flow<List<Homework>>
    fun observeExamsWithReadiness(currentLogicalDate: LocalDate): Flow<List<ExamWithReadiness>>
    fun observeStudySessionsForDate(logicalDate: LocalDate): Flow<List<StudySession>>
    fun observeStudySessionsInRange(fromDate: LocalDate, toDateExclusive: LocalDate): Flow<List<StudySession>> =
        flowOf(emptyList())

    suspend fun createBookWithChapters(title: String, colorHex: Long, chapterCount: Int): Book
    suspend fun updateBook(bookId: String, title: String, colorHex: Long): Book? = null
    suspend fun addChapterToBook(bookId: String, title: String): Chapter? = null
    suspend fun renameChapter(chapterId: String, newTitle: String)
    suspend fun deleteChapter(chapterId: String) {}
    suspend fun deleteBook(bookId: String)

    suspend fun createHomework(bookId: String?, subjectName: String, title: String, dueDate: LocalDate?): Homework
    suspend fun updateHomework(
        homeworkId: String,
        bookId: String?,
        subjectName: String,
        title: String,
        dueDate: LocalDate?,
    ): Homework? = null
    suspend fun toggleHomeworkCompletion(homeworkId: String): GamificationFeedback
    suspend fun deleteHomework(homeworkId: String): GamificationFeedback
    suspend fun pushHomeworkToToday(homeworkId: String, kind: TaskKind = TaskKind.NOISE): AddTodayTaskResult

    suspend fun createExam(bookId: String, title: String, examDate: LocalDate, chapterIds: List<String>): Exam
    suspend fun updateExam(examId: String, title: String, examDate: LocalDate, chapterIds: List<String>): Exam? = null
    suspend fun toggleExamStage(examId: String, chapterId: String, stage: ExamStage): GamificationFeedback
    suspend fun pushExamStageToToday(examId: String, chapterId: String, stage: ExamStage, kind: TaskKind = TaskKind.SIGNAL): AddTodayTaskResult
    suspend fun logExamScore(examId: String, score: Int): GamificationFeedback
    suspend fun deleteExam(examId: String)

    suspend fun logStudySession(
        targetType: StudyTargetType,
        targetId: String,
        durationMinutes: Int,
        outputTag: StudyOutputTag,
        note: String? = null,
    ): LogStudySessionResult
}

@Singleton
class DefaultStudyRepository @Inject constructor(
    private val dayClock: DayClock,
    private val transactionRunner: TransactionRunner,
    private val studyDao: StudyDao,
    private val todayTaskDao: TodayTaskDao,
    private val xpLedgerDao: XpLedgerDao,
    private val gamificationStateDao: GamificationStateDao,
    private val syncOutboxDao: SyncOutboxDao,
    private val todayRepository: TodayRepository,
    private val sideEffects: GamificationSideEffectProcessor,
    private val syncScheduler: SyncScheduler,
    private val celebrationBus: CelebrationEventBus,
) : StudyRepository {

    override fun observeBooks(): Flow<List<Book>> =
        studyDao.observeBooks().map { list -> list.map { it.toDomain() } }

    override fun observeAllChapters(): Flow<List<Chapter>> =
        studyDao.observeAllChapters().map { list -> list.map { it.toDomain() } }

    override fun observeChapters(bookId: String): Flow<List<Chapter>> =
        studyDao.observeChaptersForBook(bookId).map { list -> list.map { it.toDomain() } }

    override fun observeHomeworks(): Flow<List<Homework>> =
        studyDao.observeHomeworks().map { list -> list.map { it.toDomain() } }

    override fun observeExamsWithReadiness(currentLogicalDate: LocalDate): Flow<List<ExamWithReadiness>> =
        combine(
            studyDao.observeExams(),
            studyDao.observeAllExamProgress(),
        ) { examEntities, progressEntities ->
            val progressByExam = progressEntities.map { it.toDomain() }.groupBy { it.examId }
            examEntities.map { entity ->
                val exam = entity.toDomain()
                val chapters = progressByExam[exam.id].orEmpty()
                ExamWithReadiness(
                    exam = exam,
                    chaptersProgress = chapters,
                    readiness = ExamEngine.calculateReadiness(exam, chapters, currentLogicalDate),
                )
            }
        }

    override fun observeStudySessionsForDate(logicalDate: LocalDate): Flow<List<StudySession>> =
        studyDao.observeSessionsForDate(logicalDate.toString()).map { list -> list.map { it.toDomain() } }

    override fun observeStudySessionsInRange(
        fromDate: LocalDate,
        toDateExclusive: LocalDate,
    ): Flow<List<StudySession>> =
        studyDao.observeSessionsInDateRange(fromDate.toString(), toDateExclusive.toString())
            .map { list -> list.map { it.toDomain() } }

    override suspend fun createBookWithChapters(title: String, colorHex: Long, chapterCount: Int): Book {
        val now = dayClock.nowInstant().toEpochMilli()
        val book = Book(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            colorHex = colorHex,
            chapterCount = chapterCount,
        )
        val chapters = ExamEngine.generateDefaultChapters(book.id, chapterCount)

        transactionRunner.runInTransaction {
            val bookEntity = book.toEntity(now)
            val chapterEntities = chapters.map { it.toEntity(now) }
            studyDao.upsertBook(bookEntity)
            studyDao.upsertChapters(chapterEntities)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.BOOKS, bookEntity.id, PromiseJson.instance.encodeToString(bookEntity), now,
                ),
            )
            syncOutboxDao.enqueueAll(
                chapterEntities.map { ch ->
                    SyncCoordinator.outboxUpsert(
                        SyncCollections.CHAPTERS, ch.id, PromiseJson.instance.encodeToString(ch), now,
                    )
                },
            )
        }
        syncScheduler.requestImmediateSync()
        return book
    }

    override suspend fun updateBook(bookId: String, title: String, colorHex: Long): Book? {
        val trimmed = title.trim()
        require(trimmed.isNotEmpty()) { "Book title must not be blank." }
        val now = dayClock.nowInstant().toEpochMilli()
        val updated = transactionRunner.runInTransaction {
            val existing = studyDao.getBookById(bookId) ?: return@runInTransaction null
            if (existing.isDeleted) return@runInTransaction null
            val next = existing.copy(title = trimmed, colorHex = colorHex, updatedAtEpochMs = now)
            studyDao.upsertBook(next)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.BOOKS, next.id, PromiseJson.instance.encodeToString(next), now,
                ),
            )
            next.toDomain()
        }
        if (updated != null) syncScheduler.requestImmediateSync()
        return updated
    }

    override suspend fun addChapterToBook(bookId: String, title: String): Chapter? {
        val trimmed = title.trim()
        require(trimmed.isNotEmpty()) { "Chapter title must not be blank." }
        val now = dayClock.nowInstant().toEpochMilli()
        val created = transactionRunner.runInTransaction {
            val book = studyDao.getBookById(bookId) ?: return@runInTransaction null
            if (book.isDeleted) return@runInTransaction null
            val activeChapters = studyDao.getChaptersForBook(bookId)
            val nextIndex = (activeChapters.maxOfOrNull { it.chapterIndex } ?: 0) + 1
            val chapter = Chapter(
                id = UUID.randomUUID().toString(),
                bookId = bookId,
                index = nextIndex,
                title = trimmed,
            )
            val chEntity = chapter.toEntity(now)
            studyDao.upsertChapter(chEntity)
            val updatedBook = book.copy(chapterCount = activeChapters.size + 1, updatedAtEpochMs = now)
            studyDao.upsertBook(updatedBook)
            syncOutboxDao.enqueueAll(
                listOf(
                    SyncCoordinator.outboxUpsert(
                        SyncCollections.CHAPTERS, chEntity.id, PromiseJson.instance.encodeToString(chEntity), now,
                    ),
                    SyncCoordinator.outboxUpsert(
                        SyncCollections.BOOKS, updatedBook.id, PromiseJson.instance.encodeToString(updatedBook), now,
                    ),
                ),
            )
            chapter
        }
        if (created != null) syncScheduler.requestImmediateSync()
        return created
    }

    override suspend fun renameChapter(chapterId: String, newTitle: String) {
        val now = dayClock.nowInstant().toEpochMilli()
        transactionRunner.runInTransaction {
            val existing = studyDao.getChapterById(chapterId) ?: return@runInTransaction
            val updated = existing.copy(title = newTitle.trim(), updatedAtEpochMs = now)
            studyDao.upsertChapter(updated)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.CHAPTERS, updated.id, PromiseJson.instance.encodeToString(updated), now,
                ),
            )
        }
        syncScheduler.requestImmediateSync()
    }

    override suspend fun deleteChapter(chapterId: String) {
        val now = dayClock.nowInstant().toEpochMilli()
        var deleted = false
        transactionRunner.runInTransaction {
            val existing = studyDao.getChapterById(chapterId) ?: return@runInTransaction
            if (existing.isDeleted) return@runInTransaction
            val tombstoned = existing.copy(isDeleted = true, updatedAtEpochMs = now)
            studyDao.upsertChapter(tombstoned)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.CHAPTERS, tombstoned.id, PromiseJson.instance.encodeToString(tombstoned), now, isDeleted = true,
                ),
            )
            studyDao.getBookById(existing.bookId)?.let { book ->
                val remainingCount = studyDao.getChaptersForBook(book.id).size
                val updatedBook = book.copy(chapterCount = remainingCount, updatedAtEpochMs = now)
                studyDao.upsertBook(updatedBook)
                syncOutboxDao.enqueue(
                    SyncCoordinator.outboxUpsert(
                        SyncCollections.BOOKS, updatedBook.id, PromiseJson.instance.encodeToString(updatedBook), now,
                    ),
                )
            }
            val affectedProgress = studyDao.getAllActiveExamProgress().filter { it.chapterId == chapterId }
            if (affectedProgress.isNotEmpty()) {
                val tombstonedProgress = affectedProgress.map { it.copy(isDeleted = true, updatedAtEpochMs = now) }
                studyDao.upsertExamChapterProgressList(tombstonedProgress)
                syncOutboxDao.enqueueAll(
                    tombstonedProgress.map { p ->
                        SyncCoordinator.outboxUpsert(
                            SyncCollections.EXAM_CHAPTER_PROGRESS,
                            p.documentId(),
                            PromiseJson.instance.encodeToString(p),
                            now,
                            isDeleted = true,
                        )
                    },
                )
            }
            deleted = true
        }
        if (deleted) syncScheduler.requestImmediateSync()
    }

    override suspend fun deleteBook(bookId: String) {
        val now = dayClock.nowInstant().toEpochMilli()
        transactionRunner.runInTransaction {
            val existing = studyDao.getBookById(bookId) ?: return@runInTransaction
            val tombstoned = existing.copy(isDeleted = true, updatedAtEpochMs = now)
            studyDao.upsertBook(tombstoned)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.BOOKS, tombstoned.id, PromiseJson.instance.encodeToString(tombstoned), now, isDeleted = true,
                ),
            )
        }
        syncScheduler.requestImmediateSync()
    }

    override suspend fun createHomework(
        bookId: String?,
        subjectName: String,
        title: String,
        dueDate: LocalDate?,
    ): Homework {
        val now = dayClock.nowInstant().toEpochMilli()
        val hw = Homework(
            id = UUID.randomUUID().toString(),
            bookId = bookId,
            subjectName = subjectName.trim(),
            title = title.trim(),
            dueDate = dueDate,
            isCompleted = false,
        )
        transactionRunner.runInTransaction {
            val entity = hw.toEntity(now)
            studyDao.upsertHomework(entity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.HOMEWORKS, entity.id, PromiseJson.instance.encodeToString(entity), now,
                ),
            )
        }
        syncScheduler.requestImmediateSync()
        return hw
    }

    override suspend fun updateHomework(
        homeworkId: String,
        bookId: String?,
        subjectName: String,
        title: String,
        dueDate: LocalDate?,
    ): Homework? {
        val trimmedTitle = title.trim()
        val trimmedSubject = subjectName.trim()
        require(trimmedTitle.isNotEmpty()) { "Homework title must not be blank." }
        val now = dayClock.nowInstant().toEpochMilli()
        val updated = transactionRunner.runInTransaction {
            val existing = studyDao.getHomeworkById(homeworkId) ?: return@runInTransaction null
            if (existing.isDeleted) return@runInTransaction null
            val next = existing.copy(
                bookId = bookId,
                subjectName = trimmedSubject.ifEmpty { existing.subjectName },
                title = trimmedTitle,
                dueDate = dueDate?.toString(),
                updatedAtEpochMs = now,
            )
            studyDao.upsertHomework(next)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.HOMEWORKS, next.id, PromiseJson.instance.encodeToString(next), now,
                ),
            )
            val syncedToday = todayTaskDao.getByOriginAndSource(TaskOrigin.HOMEWORK.name, homeworkId)
            for (todayItem in syncedToday) {
                val renamed = todayItem.copy(
                    title = "${next.subjectName}: ${next.title}",
                    updatedAtEpochMs = now,
                )
                todayTaskDao.upsert(renamed)
                syncOutboxDao.enqueue(
                    SyncCoordinator.outboxUpsert(
                        SyncCollections.TODAY_TASKS, renamed.id, PromiseJson.instance.encodeToString(renamed), now,
                    ),
                )
            }
            next.toDomain()
        }
        if (updated != null) syncScheduler.requestImmediateSync()
        return updated
    }

    override suspend fun toggleHomeworkCompletion(homeworkId: String): GamificationFeedback {
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()

        val feedback = transactionRunner.runInTransaction {
            val existing = studyDao.getHomeworkById(homeworkId)
                ?: return@runInTransaction GamificationFeedback.EMPTY
            val newCompleted = !existing.isCompleted
            val updated = existing.copy(isCompleted = newCompleted, updatedAtEpochMs = now)
            studyDao.upsertHomework(updated)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.HOMEWORKS, updated.id, PromiseJson.instance.encodeToString(updated), now,
                ),
            )

            // Bidirectional sync with any Today proxy tasks
            val syncedToday = todayTaskDao.getByOriginAndSource(TaskOrigin.HOMEWORK.name, homeworkId)
            for (todayItem in syncedToday) {
                val updatedToday = todayItem.copy(
                    isCompleted = newCompleted,
                    completedAtEpochMs = if (newCompleted) now else null,
                    updatedAtEpochMs = now,
                )
                todayTaskDao.upsert(updatedToday)
                syncOutboxDao.enqueue(
                    SyncCoordinator.outboxUpsert(
                        SyncCollections.TODAY_TASKS, updatedToday.id, PromiseJson.instance.encodeToString(updatedToday), now,
                    ),
                )
            }

            val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }
            val activeBooster = gamificationStateDao.getState()?.toActiveBooster()
            val isSuper = sideEffects.isSuperStreakActiveFor(today)
            val refId = XpReference.homework(homeworkId)

            val events = if (newCompleted) {
                XpLedger.planEarn(
                    existingEvents = previousLedger,
                    logicalDate = today,
                    timestampEpochMs = now,
                    source = XpSource.HOMEWORK,
                    referenceId = refId,
                    baseXp = XpEconomy.HOMEWORK_XP,
                    activeBooster = activeBooster,
                    isSuperStreakActiveForDay = isSuper,
                )
            } else {
                XpLedger.planRevoke(
                    existingEvents = previousLedger,
                    referenceId = refId,
                    timestampEpochMs = now,
                    isSuperStreakActiveAfterRevoke = isSuper,
                )
            }

            sideEffects.commitEventsAndProcessSideEffects(previousLedger, events, today, now)
        }

        syncScheduler.requestImmediateSync()
        return feedback
    }

    override suspend fun deleteHomework(homeworkId: String): GamificationFeedback {
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()

        val feedback = transactionRunner.runInTransaction {
            val existing = studyDao.getHomeworkById(homeworkId)
                ?: return@runInTransaction GamificationFeedback.EMPTY
            if (existing.isDeleted) return@runInTransaction GamificationFeedback.EMPTY

            val wasCompleted = existing.isCompleted
            val tombstoned = existing.copy(isDeleted = true, updatedAtEpochMs = now)
            studyDao.upsertHomework(tombstoned)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.HOMEWORKS,
                    tombstoned.id,
                    PromiseJson.instance.encodeToString(tombstoned),
                    now,
                    isDeleted = true,
                ),
            )

            // Tombstone any linked Today proxy tasks
            val syncedToday = todayTaskDao.getByOriginAndSource(TaskOrigin.HOMEWORK.name, homeworkId)
            for (todayItem in syncedToday) {
                val tombstonedToday = todayItem.copy(isDeleted = true, updatedAtEpochMs = now)
                todayTaskDao.upsert(tombstonedToday)
                syncOutboxDao.enqueue(
                    SyncCoordinator.outboxUpsert(
                        SyncCollections.TODAY_TASKS,
                        tombstonedToday.id,
                        PromiseJson.instance.encodeToString(tombstonedToday),
                        now,
                        isDeleted = true,
                    ),
                )
            }

            if (wasCompleted) {
                val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }
                val isSuper = sideEffects.isSuperStreakActiveFor(today)
                val events = XpLedger.planRevoke(
                    existingEvents = previousLedger,
                    referenceId = XpReference.homework(homeworkId),
                    timestampEpochMs = now,
                    isSuperStreakActiveAfterRevoke = isSuper,
                )
                sideEffects.commitEventsAndProcessSideEffects(previousLedger, events, today, now)
            } else {
                GamificationFeedback.EMPTY
            }
        }

        syncScheduler.requestImmediateSync()
        return feedback
    }

    override suspend fun pushHomeworkToToday(homeworkId: String, kind: TaskKind): AddTodayTaskResult {
        val hw = studyDao.getHomeworkById(homeworkId)
            ?: throw IllegalArgumentException("Homework $homeworkId not found.")
        return todayRepository.addTask(
            logicalDate = dayClock.logicalDateAt(),
            title = "${hw.subjectName}: ${hw.title}",
            kind = kind,
            origin = TaskOrigin.HOMEWORK,
            sourceId = hw.id,
        )
    }

    override suspend fun createExam(
        bookId: String,
        title: String,
        examDate: LocalDate,
        chapterIds: List<String>,
    ): Exam {
        val now = dayClock.nowInstant().toEpochMilli()
        val exam = Exam(
            id = UUID.randomUUID().toString(),
            bookId = bookId,
            title = title.trim(),
            examDate = examDate,
        )
        transactionRunner.runInTransaction {
            val examEntity = exam.toEntity(now)
            studyDao.upsertExam(examEntity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.EXAMS, examEntity.id, PromiseJson.instance.encodeToString(examEntity), now,
                ),
            )
            val progressEntities = chapterIds.distinct().map { chId ->
                ExamChapterProgress(examId = exam.id, chapterId = chId).toEntity(now)
            }
            if (progressEntities.isNotEmpty()) {
                studyDao.upsertExamChapterProgressList(progressEntities)
                syncOutboxDao.enqueueAll(
                    progressEntities.map { p ->
                        SyncCoordinator.outboxUpsert(
                            SyncCollections.EXAM_CHAPTER_PROGRESS,
                            p.documentId(),
                            PromiseJson.instance.encodeToString(p),
                            now,
                        )
                    },
                )
            }
        }
        syncScheduler.requestImmediateSync()
        return exam
    }

    override suspend fun updateExam(
        examId: String,
        title: String,
        examDate: LocalDate,
        chapterIds: List<String>,
    ): Exam? {
        val trimmed = title.trim()
        require(trimmed.isNotEmpty()) { "Exam title must not be blank." }
        val now = dayClock.nowInstant().toEpochMilli()
        val updated = transactionRunner.runInTransaction {
            val existing = studyDao.getExamById(examId) ?: return@runInTransaction null
            if (existing.isDeleted) return@runInTransaction null
            val nextExam = existing.copy(
                title = trimmed,
                examDate = examDate.toString(),
                updatedAtEpochMs = now,
            )
            studyDao.upsertExam(nextExam)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.EXAMS, nextExam.id, PromiseJson.instance.encodeToString(nextExam), now,
                ),
            )

            val desiredChapterSet = chapterIds.distinct().toSet()
            val allExistingProgress = studyDao.getAllExamProgressIncludingDeleted()
                .filter { it.examId == examId }
                .associateBy { it.chapterId }

            val progressToUpsert = mutableListOf<app.promise.core.data.local.entity.ExamChapterProgressEntity>()
            val outboxItems = mutableListOf<app.promise.core.data.local.entity.SyncOutboxEntity>()

            // Soft-delete removed chapters
            for ((chId, entity) in allExistingProgress) {
                if (chId !in desiredChapterSet && !entity.isDeleted) {
                    val tombstoned = entity.copy(isDeleted = true, updatedAtEpochMs = now)
                    progressToUpsert += tombstoned
                    outboxItems += SyncCoordinator.outboxUpsert(
                        SyncCollections.EXAM_CHAPTER_PROGRESS,
                        tombstoned.documentId(),
                        PromiseJson.instance.encodeToString(tombstoned),
                        now,
                        isDeleted = true,
                    )
                }
            }
            // Add or restore desired chapters
            for (chId in desiredChapterSet) {
                val existingProg = allExistingProgress[chId]
                when {
                    existingProg == null -> {
                        val fresh = ExamChapterProgress(examId = examId, chapterId = chId).toEntity(now)
                        progressToUpsert += fresh
                        outboxItems += SyncCoordinator.outboxUpsert(
                            SyncCollections.EXAM_CHAPTER_PROGRESS,
                            fresh.documentId(),
                            PromiseJson.instance.encodeToString(fresh),
                            now,
                        )
                    }

                    existingProg.isDeleted -> {
                        val restored = existingProg.copy(isDeleted = false, updatedAtEpochMs = now)
                        progressToUpsert += restored
                        outboxItems += SyncCoordinator.outboxUpsert(
                            SyncCollections.EXAM_CHAPTER_PROGRESS,
                            restored.documentId(),
                            PromiseJson.instance.encodeToString(restored),
                            now,
                        )
                    }
                }
            }
            if (progressToUpsert.isNotEmpty()) {
                studyDao.upsertExamChapterProgressList(progressToUpsert)
                syncOutboxDao.enqueueAll(outboxItems)
            }
            nextExam.toDomain()
        }
        if (updated != null) syncScheduler.requestImmediateSync()
        return updated
    }

    override suspend fun toggleExamStage(
        examId: String,
        chapterId: String,
        stage: ExamStage,
    ): GamificationFeedback {
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()

        val feedback = transactionRunner.runInTransaction {
            val current = studyDao.getExamChapterProgress(examId, chapterId)?.toDomain()
                ?: return@runInTransaction GamificationFeedback.EMPTY
            val newCompleted = !current.isStageDone(stage)
            val updated = current.withStage(stage, newCompleted).toEntity(now)
            studyDao.upsertExamChapterProgress(updated)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.EXAM_CHAPTER_PROGRESS,
                    updated.documentId(),
                    PromiseJson.instance.encodeToString(updated),
                    now,
                ),
            )

            // Bidirectional sync with Today
            val canonicalSourceId = XpReference.examStage(examId, chapterId, stage)
            val syncedToday = todayTaskDao.getByOriginAndSource(TaskOrigin.EXAM_STAGE.name, canonicalSourceId)
            for (todayItem in syncedToday) {
                val updatedToday = todayItem.copy(
                    isCompleted = newCompleted,
                    completedAtEpochMs = if (newCompleted) now else null,
                    updatedAtEpochMs = now,
                )
                todayTaskDao.upsert(updatedToday)
                syncOutboxDao.enqueue(
                    SyncCoordinator.outboxUpsert(
                        SyncCollections.TODAY_TASKS, updatedToday.id, PromiseJson.instance.encodeToString(updatedToday), now,
                    ),
                )
            }

            val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }
            val activeBooster = gamificationStateDao.getState()?.toActiveBooster()
            val isSuper = sideEffects.isSuperStreakActiveFor(today)

            val events = if (newCompleted) {
                XpLedger.planEarn(
                    existingEvents = previousLedger,
                    logicalDate = today,
                    timestampEpochMs = now,
                    source = XpSource.EXAM_STAGE,
                    referenceId = canonicalSourceId,
                    baseXp = XpEconomy.EXAM_STAGE_XP,
                    activeBooster = activeBooster,
                    isSuperStreakActiveForDay = isSuper,
                )
            } else {
                XpLedger.planRevoke(
                    existingEvents = previousLedger,
                    referenceId = canonicalSourceId,
                    timestampEpochMs = now,
                    isSuperStreakActiveAfterRevoke = isSuper,
                )
            }

            sideEffects.commitEventsAndProcessSideEffects(previousLedger, events, today, now)
        }

        syncScheduler.requestImmediateSync()
        return feedback
    }

    override suspend fun pushExamStageToToday(
        examId: String,
        chapterId: String,
        stage: ExamStage,
        kind: TaskKind,
    ): AddTodayTaskResult {
        val exam = studyDao.getExamById(examId) ?: throw IllegalArgumentException("Exam $examId not found.")
        val chapter = studyDao.getChapterById(chapterId)
        val label = "${exam.title} · ${chapter?.title ?: chapterId} (${stage.name.lowercase().replaceFirstChar { it.uppercase() }})"
        return todayRepository.addTask(
            logicalDate = dayClock.logicalDateAt(),
            title = label,
            kind = kind,
            origin = TaskOrigin.EXAM_STAGE,
            sourceId = XpReference.examStage(examId, chapterId, stage),
        )
    }

    override suspend fun logExamScore(examId: String, score: Int): GamificationFeedback {
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()

        val feedback = transactionRunner.runInTransaction {
            val exam = studyDao.getExamById(examId)?.toDomain()
                ?: return@runInTransaction GamificationFeedback.EMPTY
            val closure = ExamEngine.logScoreAndArchive(exam, score)
            val archivedEntity = closure.archivedExam.toEntity(now)
            studyDao.upsertExam(archivedEntity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.EXAMS, archivedEntity.id, PromiseJson.instance.encodeToString(archivedEntity), now,
                ),
            )

            val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }
            val activeBooster = gamificationStateDao.getState()?.toActiveBooster()
            val isSuper = sideEffects.isSuperStreakActiveFor(today)
            val events = XpLedger.planEarn(
                existingEvents = previousLedger,
                logicalDate = today,
                timestampEpochMs = now,
                source = XpSource.EXAM_SCORE_CLOSURE,
                referenceId = XpReference.examScore(examId),
                baseXp = closure.closureXp,
                activeBooster = activeBooster,
                isSuperStreakActiveForDay = isSuper,
            )

            sideEffects.commitEventsAndProcessSideEffects(previousLedger, events, today, now)
        }

        syncScheduler.requestImmediateSync()
        return feedback
    }

    override suspend fun deleteExam(examId: String) {
        val now = dayClock.nowInstant().toEpochMilli()
        transactionRunner.runInTransaction {
            val existing = studyDao.getExamById(examId) ?: return@runInTransaction
            if (existing.isDeleted) return@runInTransaction
            val tombstoned = existing.copy(isDeleted = true, updatedAtEpochMs = now)
            studyDao.upsertExam(tombstoned)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.EXAMS,
                    tombstoned.id,
                    PromiseJson.instance.encodeToString(tombstoned),
                    now,
                    isDeleted = true,
                ),
            )
        }
        syncScheduler.requestImmediateSync()
    }

    override suspend fun logStudySession(
        targetType: StudyTargetType,
        targetId: String,
        durationMinutes: Int,
        outputTag: StudyOutputTag,
        note: String?,
    ): LogStudySessionResult {
        val evaluation = StudyTimerEngine.evaluateSessionMinutes(durationMinutes)
        if (evaluation is StudySessionEvaluation.BelowMinimum) {
            return LogStudySessionResult.BelowMinimumDuration(
                durationMinutes = evaluation.durationMinutes,
                minimumRequiredMinutes = evaluation.minimumRequiredMinutes,
            )
        }

        val loggable = evaluation as StudySessionEvaluation.Loggable
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()
        val session = StudySession(
            id = UUID.randomUUID().toString(),
            logicalDate = today,
            targetType = targetType,
            targetId = targetId,
            durationMinutes = loggable.durationMinutes,
            outputTag = outputTag,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            completedAtEpochMs = now,
        )

        val feedback = transactionRunner.runInTransaction {
            val wasSuperBefore = sideEffects.isSuperStreakActiveFor(today)
            val entity = session.toEntity(now)
            studyDao.upsertSession(entity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.STUDY_SESSIONS, entity.id, PromiseJson.instance.encodeToString(entity), now,
                ),
            )

            val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }
            val stateEntity = gamificationStateDao.getState()
            val activeBooster = stateEntity?.toActiveBooster()
            val isSuper = sideEffects.isSuperStreakActiveFor(today)

            val events = XpLedger.planEarn(
                existingEvents = previousLedger,
                logicalDate = today,
                timestampEpochMs = now,
                source = XpSource.STUDY_TIMER,
                referenceId = XpReference.studySession(session.id),
                baseXp = loggable.baseXp,
                activeBooster = activeBooster,
                isSuperStreakActiveForDay = isSuper,
            )

            val commitFeedback = sideEffects.commitEventsAndProcessSideEffects(previousLedger, events, today, now)
            if (!wasSuperBefore && isSuper) {
                val studyMin = studyDao.getStudyMinutesForDate(today.toString())
                val currentStreak = stateEntity?.currentMainStreak ?: 0
                celebrationBus.enqueueSuperStreak(
                    streakDays = StreakEngine.displayedMainStreak(currentStreak, DailyStreakTier.SUPER_STREAK),
                    studyMinutes = studyMin,
                )
            }
            commitFeedback
        }

        syncScheduler.requestImmediateSync()
        return LogStudySessionResult.Logged(session = session, feedback = feedback)
    }
}

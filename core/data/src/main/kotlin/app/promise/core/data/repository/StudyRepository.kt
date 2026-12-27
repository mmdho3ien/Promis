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
import app.promise.core.domain.model.Exam
import app.promise.core.domain.model.ExamChapterProgress
import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.Homework
import app.promise.core.domain.model.StudyOutputTag
import app.promise.core.domain.model.StudySession
import app.promise.core.domain.model.StudyTargetType
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TaskOrigin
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

    suspend fun createBookWithChapters(title: String, colorHex: Long, chapterCount: Int): Book
    suspend fun renameChapter(chapterId: String, newTitle: String)
    suspend fun deleteBook(bookId: String)

    suspend fun createHomework(bookId: String?, subjectName: String, title: String, dueDate: LocalDate?): Homework
    suspend fun toggleHomeworkCompletion(homeworkId: String): GamificationFeedback
    suspend fun deleteHomework(homeworkId: String): GamificationFeedback
    suspend fun pushHomeworkToToday(homeworkId: String, kind: TaskKind = TaskKind.NOISE): AddTodayTaskResult

    suspend fun createExam(bookId: String, title: String, examDate: LocalDate, chapterIds: List<String>): Exam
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
            val entity = session.toEntity(now)
            studyDao.upsertSession(entity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    SyncCollections.STUDY_SESSIONS, entity.id, PromiseJson.instance.encodeToString(entity), now,
                ),
            )

            val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }
            val activeBooster = gamificationStateDao.getState()?.toActiveBooster()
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

            sideEffects.commitEventsAndProcessSideEffects(previousLedger, events, today, now)
        }

        syncScheduler.requestImmediateSync()
        return LogStudySessionResult.Logged(session = session, feedback = feedback)
    }
}

package app.promise.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.promise.core.data.local.entity.BookEntity
import app.promise.core.data.local.entity.ChapterEntity
import app.promise.core.data.local.entity.ExamChapterProgressEntity
import app.promise.core.data.local.entity.ExamEntity
import app.promise.core.data.local.entity.HomeworkEntity
import app.promise.core.data.local.entity.StudySessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StudyDao {
    // --- Books & Chapters ---
    @Query("SELECT * FROM books WHERE isDeleted = 0 ORDER BY title ASC")
    fun observeBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :bookId LIMIT 1")
    suspend fun getBookById(bookId: String): BookEntity?

    @Query("SELECT * FROM books")
    suspend fun getAllBooksIncludingDeleted(): List<BookEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBook(book: BookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBooks(books: List<BookEntity>)

    @Query("SELECT * FROM chapters WHERE isDeleted = 0 ORDER BY bookId ASC, chapterIndex ASC")
    fun observeAllChapters(): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters WHERE bookId = :bookId AND isDeleted = 0 ORDER BY chapterIndex ASC")
    fun observeChaptersForBook(bookId: String): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters WHERE bookId = :bookId AND isDeleted = 0 ORDER BY chapterIndex ASC")
    suspend fun getChaptersForBook(bookId: String): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE id = :chapterId LIMIT 1")
    suspend fun getChapterById(chapterId: String): ChapterEntity?

    @Query("SELECT * FROM chapters")
    suspend fun getAllChaptersIncludingDeleted(): List<ChapterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChapter(chapter: ChapterEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChapters(chapters: List<ChapterEntity>)

    // --- Homeworks ---
    @Query("SELECT * FROM homeworks WHERE isDeleted = 0 ORDER BY isCompleted ASC, dueDate ASC")
    fun observeHomeworks(): Flow<List<HomeworkEntity>>

    @Query("SELECT * FROM homeworks WHERE isDeleted = 0 AND isCompleted = 1")
    suspend fun getAllCompletedHomeworks(): List<HomeworkEntity>

    @Query("SELECT * FROM homeworks WHERE id = :homeworkId LIMIT 1")
    suspend fun getHomeworkById(homeworkId: String): HomeworkEntity?

    @Query("SELECT * FROM homeworks")
    suspend fun getAllHomeworksIncludingDeleted(): List<HomeworkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHomework(homework: HomeworkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHomeworks(homeworks: List<HomeworkEntity>)

    // --- Exams & 3-Stage Chapter Progress ---
    @Query("SELECT * FROM exams WHERE isDeleted = 0 ORDER BY isArchived ASC, examDate ASC")
    fun observeExams(): Flow<List<ExamEntity>>

    @Query("SELECT * FROM exams WHERE id = :examId LIMIT 1")
    suspend fun getExamById(examId: String): ExamEntity?

    @Query("SELECT * FROM exams WHERE isDeleted = 0")
    suspend fun getActiveAndArchivedExams(): List<ExamEntity>

    @Query("SELECT * FROM exams")
    suspend fun getAllExamsIncludingDeleted(): List<ExamEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExam(exam: ExamEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExams(exams: List<ExamEntity>)

    @Query("SELECT * FROM exam_chapter_progress WHERE examId = :examId AND isDeleted = 0")
    fun observeProgressForExam(examId: String): Flow<List<ExamChapterProgressEntity>>

    @Query("SELECT * FROM exam_chapter_progress WHERE isDeleted = 0")
    fun observeAllExamProgress(): Flow<List<ExamChapterProgressEntity>>

    @Query("SELECT * FROM exam_chapter_progress WHERE examId = :examId AND chapterId = :chapterId LIMIT 1")
    suspend fun getExamChapterProgress(examId: String, chapterId: String): ExamChapterProgressEntity?

    @Query("SELECT * FROM exam_chapter_progress WHERE isDeleted = 0")
    suspend fun getAllActiveExamProgress(): List<ExamChapterProgressEntity>

    @Query("SELECT * FROM exam_chapter_progress")
    suspend fun getAllExamProgressIncludingDeleted(): List<ExamChapterProgressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExamChapterProgress(progress: ExamChapterProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExamChapterProgressList(list: List<ExamChapterProgressEntity>)

    // --- Study Sessions ---
    @Query("SELECT * FROM study_sessions WHERE logicalDate = :logicalDate AND isDeleted = 0 ORDER BY completedAtEpochMs DESC")
    fun observeSessionsForDate(logicalDate: String): Flow<List<StudySessionEntity>>

    @Query("SELECT * FROM study_sessions WHERE logicalDate >= :fromDate AND logicalDate < :toDateExclusive AND isDeleted = 0 ORDER BY completedAtEpochMs DESC")
    fun observeSessionsInDateRange(fromDate: String, toDateExclusive: String): Flow<List<StudySessionEntity>>

    @Query("SELECT * FROM study_sessions WHERE logicalDate = :logicalDate AND isDeleted = 0")
    suspend fun getSessionsForDate(logicalDate: String): List<StudySessionEntity>

    @Query("SELECT * FROM study_sessions WHERE logicalDate >= :fromDate AND logicalDate < :toDateExclusive AND isDeleted = 0")
    suspend fun getSessionsInDateRange(fromDate: String, toDateExclusive: String): List<StudySessionEntity>

    @Query("SELECT COALESCE(SUM(durationMinutes), 0) FROM study_sessions WHERE logicalDate = :logicalDate AND isDeleted = 0")
    fun observeStudyMinutesForDate(logicalDate: String): Flow<Int>

    @Query("SELECT COALESCE(SUM(durationMinutes), 0) FROM study_sessions WHERE logicalDate = :logicalDate AND isDeleted = 0")
    suspend fun getStudyMinutesForDate(logicalDate: String): Int

    @Query("SELECT COALESCE(SUM(durationMinutes), 0) FROM study_sessions WHERE isDeleted = 0")
    suspend fun getTotalStudyMinutes(): Int

    @Query("SELECT * FROM study_sessions")
    suspend fun getAllSessionsIncludingDeleted(): List<StudySessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: StudySessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSessions(sessions: List<StudySessionEntity>)
}

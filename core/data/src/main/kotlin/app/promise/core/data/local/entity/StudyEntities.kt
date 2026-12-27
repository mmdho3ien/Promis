package app.promise.core.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "books",
    indices = [Index(value = ["isDeleted"])],
)
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val colorHex: Long,
    val chapterCount: Int,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
)

@Serializable
@Entity(
    tableName = "chapters",
    indices = [Index(value = ["bookId", "isDeleted"])],
)
data class ChapterEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val title: String,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
)

@Serializable
@Entity(
    tableName = "homeworks",
    indices = [Index(value = ["isDeleted", "isCompleted"])],
)
data class HomeworkEntity(
    @PrimaryKey val id: String,
    val bookId: String? = null,
    val subjectName: String,
    val title: String,
    val dueDate: String? = null, // ISO-8601 LocalDate
    val isCompleted: Boolean = false,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
)

@Serializable
@Entity(
    tableName = "exams",
    indices = [Index(value = ["isDeleted", "isArchived"])],
)
data class ExamEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val title: String,
    val examDate: String, // ISO-8601 LocalDate
    val score: Int? = null,
    val isArchived: Boolean = false,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
)

@Serializable
@Entity(
    tableName = "exam_chapter_progress",
    primaryKeys = ["examId", "chapterId"],
    indices = [Index(value = ["examId"])],
)
data class ExamChapterProgressEntity(
    val examId: String,
    val chapterId: String,
    val readDone: Boolean = false,
    val practiceDone: Boolean = false,
    val reviewDone: Boolean = false,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
) {
    fun documentId(): String = "${examId}__${chapterId}"
}

@Serializable
@Entity(
    tableName = "study_sessions",
    indices = [Index(value = ["logicalDate", "isDeleted"])],
)
data class StudySessionEntity(
    @PrimaryKey val id: String,
    val logicalDate: String, // ISO-8601 LocalDate
    val targetType: String, // StudyTargetType.name
    val targetId: String,
    val durationMinutes: Int,
    val outputTag: String, // StudyOutputTag.name
    val note: String? = null,
    val completedAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
)

package app.promise.core.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "today_tasks",
    indices = [
        Index(value = ["logicalDate", "isDeleted"]),
        Index(value = ["origin", "sourceId"]),
    ],
)
data class TodayTaskEntity(
    @PrimaryKey val id: String,
    val logicalDate: String, // ISO-8601 LocalDate (yyyy-MM-dd)
    val title: String,
    val kind: String, // TaskKind.name
    val origin: String, // TaskOrigin.name
    val sourceId: String? = null,
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long? = null,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
)

@Serializable
@Entity(
    tableName = "projects",
    indices = [Index(value = ["isDeleted"])],
)
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: Long,
    val deadlineDate: String? = null, // ISO-8601 LocalDate
    val clearBonusAwarded: Boolean = false,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
)

@Serializable
@Entity(
    tableName = "project_tasks",
    indices = [Index(value = ["projectId", "isDeleted"])],
)
data class ProjectTaskEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val kind: String, // TaskKind.name
    val isCompleted: Boolean = false,
    val pushedToTodayDate: String? = null, // ISO-8601 LocalDate
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
)

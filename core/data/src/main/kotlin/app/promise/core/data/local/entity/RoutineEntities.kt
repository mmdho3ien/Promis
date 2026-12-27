package app.promise.core.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "routines",
    indices = [Index(value = ["isDeleted", "isActive"])],
)
data class RoutineEntity(
    @PrimaryKey val id: String,
    val title: String,
    val bucket: String, // RoutineBucket.name
    val mode: String, // RoutineMode.name
    val targetCount: Int,
    val currentStreak: Int,
    val longestStreak: Int,
    val awardedMilestonesCsv: String = "", // e.g. "14,30"
    val createdLogicalDate: String, // ISO-8601 LocalDate
    val isActive: Boolean = true,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
)

@Serializable
@Entity(
    tableName = "routine_day_logs",
    primaryKeys = ["routineId", "logicalDate"],
    indices = [Index(value = ["logicalDate"])],
)
data class RoutineDayLogEntity(
    val routineId: String,
    val logicalDate: String, // ISO-8601 LocalDate
    val currentCount: Int,
    val targetCount: Int,
    val updatedAtEpochMs: Long,
) {
    fun documentId(): String = "${routineId}__${logicalDate}"
}

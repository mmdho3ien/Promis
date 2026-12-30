package app.promise.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.promise.core.data.local.entity.TodayTaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TodayTaskDao {
    @Query("SELECT * FROM today_tasks WHERE logicalDate = :logicalDate AND isDeleted = 0 ORDER BY kind DESC, updatedAtEpochMs ASC")
    fun observeForDate(logicalDate: String): Flow<List<TodayTaskEntity>>

    @Query("SELECT * FROM today_tasks WHERE logicalDate = :logicalDate AND isDeleted = 0")
    suspend fun getForDate(logicalDate: String): List<TodayTaskEntity>

    @Query("SELECT * FROM today_tasks WHERE logicalDate >= :fromDate AND logicalDate < :toDateExclusive AND isDeleted = 0")
    fun observeInDateRange(fromDate: String, toDateExclusive: String): Flow<List<TodayTaskEntity>>

    @Query("SELECT * FROM today_tasks WHERE logicalDate >= :fromDate AND logicalDate < :toDateExclusive AND isDeleted = 0")
    suspend fun getInDateRange(fromDate: String, toDateExclusive: String): List<TodayTaskEntity>

    @Query("SELECT * FROM today_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TodayTaskEntity?

    @Query("SELECT * FROM today_tasks WHERE origin = :origin AND sourceId = :sourceId AND isDeleted = 0")
    suspend fun getByOriginAndSource(origin: String, sourceId: String): List<TodayTaskEntity>

    @Query("SELECT * FROM today_tasks WHERE isDeleted = 0 AND isCompleted = 1")
    suspend fun getAllCompleted(): List<TodayTaskEntity>

    @Query("SELECT * FROM today_tasks")
    suspend fun getAllIncludingDeleted(): List<TodayTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TodayTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tasks: List<TodayTaskEntity>)
}

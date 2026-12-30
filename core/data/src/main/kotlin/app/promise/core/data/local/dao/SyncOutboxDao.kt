package app.promise.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.promise.core.data.local.entity.SyncOutboxEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncOutboxDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: SyncOutboxEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueAll(items: List<SyncOutboxEntity>)

    @Query("SELECT * FROM sync_outbox ORDER BY createdAtEpochMs ASC LIMIT :limit")
    suspend fun getPending(limit: Int = 200): List<SyncOutboxEntity>

    @Query("SELECT COUNT(*) FROM sync_outbox")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_outbox")
    suspend fun getPendingCount(): Int

    @Query("DELETE FROM sync_outbox WHERE key IN (:keys)")
    suspend fun deleteByKeys(keys: List<String>)

    @Query("UPDATE sync_outbox SET attemptCount = attemptCount + 1, lastError = :error WHERE key IN (:keys)")
    suspend fun recordFailures(keys: List<String>, error: String?)

    @Query("DELETE FROM sync_outbox")
    suspend fun clearAll()
}

package app.promise.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.promise.core.data.local.entity.XpEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface XpLedgerDao {
    @Query("SELECT COALESCE(SUM(deltaXp), 0) FROM xp_events")
    fun observeTotalXp(): Flow<Int>

    @Query("SELECT * FROM xp_events ORDER BY timestampEpochMs ASC")
    fun observeAll(): Flow<List<XpEventEntity>>

    @Query("SELECT * FROM xp_events ORDER BY timestampEpochMs ASC")
    suspend fun getAll(): List<XpEventEntity>

    @Query("SELECT * FROM xp_events WHERE logicalDate >= :fromDate AND logicalDate < :toDateExclusive ORDER BY timestampEpochMs ASC")
    suspend fun getInDateRange(fromDate: String, toDateExclusive: String): List<XpEventEntity>

    @Query("SELECT * FROM xp_events WHERE logicalDate = :logicalDate ORDER BY timestampEpochMs ASC")
    suspend fun getForDate(logicalDate: String): List<XpEventEntity>

    @Query("SELECT * FROM xp_events WHERE referenceId = :referenceId ORDER BY timestampEpochMs ASC")
    suspend fun getForReference(referenceId: String): List<XpEventEntity>

    /**
     * Append-only insert: IGNORE ensures existing immutable event IDs are never overwritten on cloud sync merge.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(events: List<XpEventEntity>)
}

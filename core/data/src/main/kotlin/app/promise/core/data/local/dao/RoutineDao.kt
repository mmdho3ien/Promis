package app.promise.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.promise.core.data.local.entity.RoutineDayLogEntity
import app.promise.core.data.local.entity.RoutineEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routines WHERE isDeleted = 0 AND isActive = 1 ORDER BY bucket ASC, title ASC")
    fun observeActiveRoutines(): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM routines WHERE isDeleted = 0 AND isActive = 1")
    suspend fun getActiveRoutines(): List<RoutineEntity>

    @Query("SELECT * FROM routines WHERE id = :routineId LIMIT 1")
    suspend fun getById(routineId: String): RoutineEntity?

    @Query("SELECT * FROM routines")
    suspend fun getAllIncludingDeleted(): List<RoutineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoutine(routine: RoutineEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoutines(routines: List<RoutineEntity>)

    @Query("SELECT * FROM routine_day_logs WHERE logicalDate = :logicalDate")
    fun observeLogsForDate(logicalDate: String): Flow<List<RoutineDayLogEntity>>

    @Query("SELECT * FROM routine_day_logs WHERE logicalDate = :logicalDate")
    suspend fun getLogsForDate(logicalDate: String): List<RoutineDayLogEntity>

    @Query("SELECT * FROM routine_day_logs WHERE logicalDate >= :fromDate AND logicalDate < :toDateExclusive")
    suspend fun getLogsInDateRange(fromDate: String, toDateExclusive: String): List<RoutineDayLogEntity>

    @Query("SELECT * FROM routine_day_logs WHERE routineId = :routineId AND logicalDate = :logicalDate LIMIT 1")
    suspend fun getLog(routineId: String, logicalDate: String): RoutineDayLogEntity?

    @Query("SELECT * FROM routine_day_logs")
    suspend fun getAllLogs(): List<RoutineDayLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLog(log: RoutineDayLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLogs(logs: List<RoutineDayLogEntity>)
}

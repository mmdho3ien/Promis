package app.promise.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.promise.core.data.local.entity.UserGamificationStateEntity
import app.promise.core.data.local.entity.UserPreferencesEntity
import app.promise.core.data.local.entity.WeeklyQuestCycleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GamificationStateDao {
    @Query("SELECT * FROM user_gamification_state WHERE id = :id LIMIT 1")
    fun observeState(id: String = UserGamificationStateEntity.SINGLETON_ID): Flow<UserGamificationStateEntity?>

    @Query("SELECT * FROM user_gamification_state WHERE id = :id LIMIT 1")
    suspend fun getState(id: String = UserGamificationStateEntity.SINGLETON_ID): UserGamificationStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertState(state: UserGamificationStateEntity)

    @Query("SELECT * FROM weekly_quest_cycles WHERE weekAnchorSaturday = :weekAnchor LIMIT 1")
    fun observeWeeklyQuestCycle(weekAnchor: String): Flow<WeeklyQuestCycleEntity?>

    @Query("SELECT * FROM weekly_quest_cycles WHERE weekAnchorSaturday = :weekAnchor LIMIT 1")
    suspend fun getWeeklyQuestCycle(weekAnchor: String): WeeklyQuestCycleEntity?

    @Query("SELECT * FROM weekly_quest_cycles")
    suspend fun getAllWeeklyQuestCycles(): List<WeeklyQuestCycleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWeeklyQuestCycle(cycle: WeeklyQuestCycleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWeeklyQuestCycles(cycles: List<WeeklyQuestCycleEntity>)

    @Query("SELECT * FROM user_preferences WHERE id = :id LIMIT 1")
    fun observePreferences(id: String = UserPreferencesEntity.SINGLETON_ID): Flow<UserPreferencesEntity?>

    @Query("SELECT * FROM user_preferences WHERE id = :id LIMIT 1")
    suspend fun getPreferences(id: String = UserPreferencesEntity.SINGLETON_ID): UserPreferencesEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreferences(preferences: UserPreferencesEntity)
}

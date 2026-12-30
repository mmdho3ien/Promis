package app.promise.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.promise.core.data.local.entity.ProjectEntity
import app.promise.core.data.local.entity.ProjectTaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE isDeleted = 0 ORDER BY createdAtEpochMs DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: String): ProjectEntity?

    @Query("SELECT * FROM projects WHERE isDeleted = 0")
    suspend fun getActiveProjects(): List<ProjectEntity>

    @Query("SELECT * FROM projects")
    suspend fun getAllProjectsIncludingDeleted(): List<ProjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProjects(projects: List<ProjectEntity>)

    @Query("SELECT * FROM project_tasks WHERE projectId = :projectId AND isDeleted = 0 ORDER BY updatedAtEpochMs ASC")
    fun observeTasksForProject(projectId: String): Flow<List<ProjectTaskEntity>>

    @Query("SELECT * FROM project_tasks WHERE isDeleted = 0")
    fun observeAllActiveTasks(): Flow<List<ProjectTaskEntity>>

    @Query("SELECT * FROM project_tasks WHERE projectId = :projectId AND isDeleted = 0")
    suspend fun getTasksForProject(projectId: String): List<ProjectTaskEntity>

    @Query("SELECT * FROM project_tasks WHERE isDeleted = 0 AND isCompleted = 1")
    suspend fun getAllCompletedTasks(): List<ProjectTaskEntity>

    @Query("SELECT * FROM project_tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTaskById(taskId: String): ProjectTaskEntity?

    @Query("SELECT * FROM project_tasks")
    suspend fun getAllTasksIncludingDeleted(): List<ProjectTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: ProjectTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTasks(tasks: List<ProjectTaskEntity>)
}

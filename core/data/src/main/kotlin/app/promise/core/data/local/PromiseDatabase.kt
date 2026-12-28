package app.promise.core.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import app.promise.core.data.local.dao.GamificationStateDao
import app.promise.core.data.local.dao.ProjectDao
import app.promise.core.data.local.dao.RoutineDao
import app.promise.core.data.local.dao.StudyDao
import app.promise.core.data.local.dao.SyncOutboxDao
import app.promise.core.data.local.dao.TodayTaskDao
import app.promise.core.data.local.dao.XpLedgerDao
import app.promise.core.data.local.entity.BookEntity
import app.promise.core.data.local.entity.ChapterEntity
import app.promise.core.data.local.entity.ExamChapterProgressEntity
import app.promise.core.data.local.entity.ExamEntity
import app.promise.core.data.local.entity.HomeworkEntity
import app.promise.core.data.local.entity.ProjectEntity
import app.promise.core.data.local.entity.ProjectTaskEntity
import app.promise.core.data.local.entity.RoutineDayLogEntity
import app.promise.core.data.local.entity.RoutineEntity
import app.promise.core.data.local.entity.StudySessionEntity
import app.promise.core.data.local.entity.SyncOutboxEntity
import app.promise.core.data.local.entity.TodayTaskEntity
import app.promise.core.data.local.entity.UserGamificationStateEntity
import app.promise.core.data.local.entity.UserPreferencesEntity
import app.promise.core.data.local.entity.WeeklyQuestCycleEntity
import app.promise.core.data.local.entity.XpEventEntity

/**
 * Authoritative local-first SQLite database for Promise (PRD v1.3 §1 & §5).
 * Every user interaction commits atomically here (<16ms) before syncing quietly to Firestore.
 */
@Database(
    entities = [
        TodayTaskEntity::class,
        ProjectEntity::class,
        ProjectTaskEntity::class,
        BookEntity::class,
        ChapterEntity::class,
        HomeworkEntity::class,
        ExamEntity::class,
        ExamChapterProgressEntity::class,
        StudySessionEntity::class,
        RoutineEntity::class,
        RoutineDayLogEntity::class,
        XpEventEntity::class,
        UserGamificationStateEntity::class,
        WeeklyQuestCycleEntity::class,
        UserPreferencesEntity::class,
        SyncOutboxEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class PromiseDatabase : RoomDatabase() {
    abstract fun todayTaskDao(): TodayTaskDao
    abstract fun projectDao(): ProjectDao
    abstract fun studyDao(): StudyDao
    abstract fun routineDao(): RoutineDao
    abstract fun xpLedgerDao(): XpLedgerDao
    abstract fun gamificationStateDao(): GamificationStateDao
    abstract fun syncOutboxDao(): SyncOutboxDao

    companion object {
        const val DATABASE_NAME = "promise_local.db"
    }
}

/**
 * Abstraction over Room's [withTransaction] so repository transactions remain fast and
 * unit-testable on the JVM without Robolectric.
 */
interface TransactionRunner {
    suspend fun <R> runInTransaction(block: suspend () -> R): R
}

class RoomTransactionRunner(
    private val database: PromiseDatabase,
) : TransactionRunner {
    override suspend fun <R> runInTransaction(block: suspend () -> R): R =
        database.withTransaction { block() }
}

/**
 * Clears all local Room tables for QA Lab factory-reset testing without mutating schema.
 */
interface LocalDatabaseResetter {
    suspend fun clearAllLocalTables()
}

class RoomDatabaseResetter(
    private val database: PromiseDatabase,
    private val ioDispatcher: kotlinx.coroutines.CoroutineDispatcher,
) : LocalDatabaseResetter {
    override suspend fun clearAllLocalTables() {
        kotlinx.coroutines.withContext(ioDispatcher) {
            database.clearAllTables()
        }
    }
}

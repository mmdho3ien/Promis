package app.promise.core.data.di

import android.content.Context
import androidx.room.Room
import app.promise.core.data.local.LocalDatabaseResetter
import app.promise.core.data.local.PromiseDatabase
import app.promise.core.data.local.RoomDatabaseResetter
import app.promise.core.data.local.RoomTransactionRunner
import app.promise.core.data.local.TransactionRunner
import app.promise.core.data.local.dao.GamificationStateDao
import app.promise.core.data.local.dao.ProjectDao
import app.promise.core.data.local.dao.RoutineDao
import app.promise.core.data.local.dao.StudyDao
import app.promise.core.data.local.dao.SyncOutboxDao
import app.promise.core.data.local.dao.TodayTaskDao
import app.promise.core.data.local.dao.XpLedgerDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun providePromiseDatabase(
        @ApplicationContext context: Context,
    ): PromiseDatabase = Room.databaseBuilder(
        context,
        PromiseDatabase::class.java,
        PromiseDatabase.DATABASE_NAME,
    ).build()

    @Provides
    @Singleton
    fun provideTransactionRunner(database: PromiseDatabase): TransactionRunner =
        RoomTransactionRunner(database)

    @Provides
    @Singleton
    fun provideLocalDatabaseResetter(
        database: PromiseDatabase,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): LocalDatabaseResetter = RoomDatabaseResetter(database, ioDispatcher)

    @Provides
    fun provideTodayTaskDao(db: PromiseDatabase): TodayTaskDao = db.todayTaskDao()

    @Provides
    fun provideProjectDao(db: PromiseDatabase): ProjectDao = db.projectDao()

    @Provides
    fun provideStudyDao(db: PromiseDatabase): StudyDao = db.studyDao()

    @Provides
    fun provideRoutineDao(db: PromiseDatabase): RoutineDao = db.routineDao()

    @Provides
    fun provideXpLedgerDao(db: PromiseDatabase): XpLedgerDao = db.xpLedgerDao()

    @Provides
    fun provideGamificationStateDao(db: PromiseDatabase): GamificationStateDao = db.gamificationStateDao()

    @Provides
    fun provideSyncOutboxDao(db: PromiseDatabase): SyncOutboxDao = db.syncOutboxDao()
}

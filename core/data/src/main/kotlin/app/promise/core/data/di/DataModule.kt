package app.promise.core.data.di

import app.promise.core.data.auth.AuthRepository
import app.promise.core.data.auth.FirebaseAuthRepository
import app.promise.core.data.repository.DefaultPreferencesRepository
import app.promise.core.data.repository.DefaultProgressRepository
import app.promise.core.data.repository.DefaultProjectRepository
import app.promise.core.data.repository.DefaultRoutineRepository
import app.promise.core.data.repository.DefaultStudyRepository
import app.promise.core.data.repository.DefaultTestModeRepository
import app.promise.core.data.repository.DefaultTodayRepository
import app.promise.core.data.repository.PreferencesRepository
import app.promise.core.data.repository.ProgressRepository
import app.promise.core.data.repository.ProjectRepository
import app.promise.core.data.repository.RoutineRepository
import app.promise.core.data.repository.StudyRepository
import app.promise.core.data.repository.TestModeRepository
import app.promise.core.data.repository.TodayRepository
import app.promise.core.data.sync.CloudSyncRemoteDataSource
import app.promise.core.data.sync.FirestoreSyncRemoteDataSource
import app.promise.core.data.sync.SyncScheduler
import app.promise.core.data.sync.WorkManagerSyncScheduler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindingsModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: FirebaseAuthRepository): AuthRepository

    @Binds
    @Singleton
    abstract fun bindCloudSyncRemoteDataSource(impl: FirestoreSyncRemoteDataSource): CloudSyncRemoteDataSource

    @Binds
    @Singleton
    abstract fun bindSyncScheduler(impl: WorkManagerSyncScheduler): SyncScheduler

    @Binds
    @Singleton
    abstract fun bindTodayRepository(impl: DefaultTodayRepository): TodayRepository

    @Binds
    @Singleton
    abstract fun bindStudyRepository(impl: DefaultStudyRepository): StudyRepository

    @Binds
    @Singleton
    abstract fun bindProjectRepository(impl: DefaultProjectRepository): ProjectRepository

    @Binds
    @Singleton
    abstract fun bindRoutineRepository(impl: DefaultRoutineRepository): RoutineRepository

    @Binds
    @Singleton
    abstract fun bindProgressRepository(impl: DefaultProgressRepository): ProgressRepository

    @Binds
    @Singleton
    abstract fun bindPreferencesRepository(impl: DefaultPreferencesRepository): PreferencesRepository

    @Binds
    @Singleton
    abstract fun bindTestModeRepository(impl: DefaultTestModeRepository): TestModeRepository

    @Binds
    @Singleton
    abstract fun bindLocalAppSettingsStore(impl: app.promise.core.data.local.SharedPrefsLocalAppSettingsStore): app.promise.core.data.local.LocalAppSettingsStore
}

@Module
@InstallIn(SingletonComponent::class)
object CoroutineDispatchersModule {
    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default
}

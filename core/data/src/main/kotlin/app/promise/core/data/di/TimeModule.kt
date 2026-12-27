package app.promise.core.data.di

import app.promise.core.domain.time.DayClock
import app.promise.core.domain.time.SystemDayClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TimeModule {
    @Provides
    @Singleton
    fun provideDayClock(): DayClock = SystemDayClock()
}

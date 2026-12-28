package app.promise.core.data.di

import android.content.Context
import app.promise.core.data.time.AdjustableDayClock
import app.promise.core.data.time.TestModeClockController
import app.promise.core.domain.time.DayClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TimeModule {

    @Provides
    @Singleton
    fun provideAdjustableDayClock(
        @ApplicationContext context: Context,
    ): AdjustableDayClock = AdjustableDayClock(context)

    @Provides
    @Singleton
    fun provideDayClock(clock: AdjustableDayClock): DayClock = clock

    @Provides
    @Singleton
    fun provideTestModeClockController(clock: AdjustableDayClock): TestModeClockController = clock
}

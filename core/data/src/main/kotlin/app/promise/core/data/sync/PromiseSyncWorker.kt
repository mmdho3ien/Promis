package app.promise.core.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hilt-injected WorkManager worker executing quiet background Firestore sync whenever online.
 */
@HiltWorker
class PromiseSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val syncCoordinator: SyncCoordinator,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return when (syncCoordinator.syncNow()) {
            is SyncRunOutcome.Success,
            SyncRunOutcome.SkippedLocalOnly,
            -> Result.success()

            is SyncRunOutcome.TransientFailure -> {
                if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
            }
        }
    }

    companion object {
        const val IMMEDIATE_WORK_NAME = "promise_cloud_sync_immediate"
        const val PERIODIC_WORK_NAME = "promise_cloud_sync_periodic"
        private const val MAX_RETRY_ATTEMPTS = 5
    }
}

@Singleton
class WorkManagerSyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : SyncScheduler {

    private val connectedConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    private val periodicConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()

    override fun requestImmediateSync() {
        val request = OneTimeWorkRequestBuilder<PromiseSyncWorker>()
            .setConstraints(connectedConstraints)
            .setInitialDelay(IMMEDIATE_SYNC_DEBOUNCE_SECONDS, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            PromiseSyncWorker.IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun schedulePeriodicSync() {
        val request = PeriodicWorkRequestBuilder<PromiseSyncWorker>(PERIODIC_SYNC_INTERVAL_HOURS, TimeUnit.HOURS)
            .setConstraints(periodicConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PromiseSyncWorker.PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    companion object {
        private const val IMMEDIATE_SYNC_DEBOUNCE_SECONDS = 10L
        private const val PERIODIC_SYNC_INTERVAL_HOURS = 6L
    }

    override fun cancelAllSync() {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(PromiseSyncWorker.IMMEDIATE_WORK_NAME)
        wm.cancelUniqueWork(PromiseSyncWorker.PERIODIC_WORK_NAME)
    }
}

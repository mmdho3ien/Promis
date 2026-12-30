package app.promise.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.promise.MainActivity
import app.promise.R
import app.promise.core.data.local.LocalAppSettingsStore
import app.promise.core.data.local.dao.StudyDao
import app.promise.core.data.local.dao.TodayTaskDao
import app.promise.core.data.local.mapper.toDomain
import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.streak.DailyActivitySnapshot
import app.promise.core.domain.streak.StreakEngine
import app.promise.core.domain.time.DayClock
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules a single daily gentle evening reminder via WorkManager.
 * Fires ONLY if the user opted in AND today's flame is still unlit (`DailyStreakTier.NONE`).
 */
@Singleton
class FlameReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun scheduleNext(hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        var nextRun = now.withHour(safeHour).withMinute(safeMinute).withSecond(0).withNano(0)
        if (!nextRun.isAfter(now.plusMinutes(1))) {
            nextRun = nextRun.plusDays(1)
        }
        enqueueWithDelay(Duration.between(now, nextRun).toMillis())
    }

    fun scheduleTomorrow(hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        val tomorrowRun = now.plusDays(1)
            .withHour(safeHour)
            .withMinute(safeMinute)
            .withSecond(0)
            .withNano(0)
        enqueueWithDelay(Duration.between(now, tomorrowRun).toMillis())
    }

    fun cancel() {
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }

    private fun enqueueWithDelay(delayMs: Long) {
        val request = OneTimeWorkRequestBuilder<FlameReminderWorker>()
            .setInitialDelay(delayMs.coerceAtLeast(60_000L), TimeUnit.MILLISECONDS)
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "promise_gentle_flame_reminder"
    }
}

@HiltWorker
class FlameReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val localAppSettingsStore: LocalAppSettingsStore,
    private val dayClock: DayClock,
    private val todayTaskDao: TodayTaskDao,
    private val studyDao: StudyDao,
    private val reminderScheduler: FlameReminderScheduler,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = localAppSettingsStore.settings.value
        if (!settings.flameReminderEnabled) {
            return Result.success()
        }

        val today = dayClock.logicalDateAt()
        val tasks = todayTaskDao.getForDate(today.toString()).map { it.toDomain() }
        val studyMinutes = studyDao.getStudyMinutesForDate(today.toString())
        val evaluation = StreakEngine.evaluate(
            DailyActivitySnapshot.from(
                logicalDate = today,
                tasksForDay = tasks,
                loggedStudyMinutes = studyMinutes,
            ),
        )

        if (evaluation.tier == DailyStreakTier.NONE) {
            val body = when {
                evaluation.meetsTaskConditionForStreak && evaluation.remainingStudyMinutesForStreak > 0 -> {
                    "${evaluation.remainingStudyMinutesForStreak}m of focus left to light today's flame."
                }

                evaluation.meetsStudyConditionForStreak -> {
                    "Complete 1 Signal task to light today's flame before 4:00 AM."
                }

                else -> {
                    "1 Signal task + ${evaluation.remainingStudyMinutesForStreak}m focus lights today's flame before 4:00 AM."
                }
            }
            postReminderNotification(body)
        }

        reminderScheduler.scheduleTomorrow(settings.flameReminderHour, settings.flameReminderMinute)
        return Result.success()
    }

    private fun postReminderNotification(body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val nm = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_REMINDER_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_REMINDER_ID,
                "Gentle Flame Reminder",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Optional evening check-in sent only when today's flame is still unlit."
            }
            nm.createNotificationChannel(channel)
        }

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            applicationContext,
            101,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_REMINDER_ID)
            .setSmallIcon(R.drawable.ic_stat_flame)
            .setContentTitle("Keep your flame alive")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentIntent)
            .build()

        runCatching { nm.notify(NOTIFICATION_ID, notification) }
    }

    companion object {
        const val CHANNEL_REMINDER_ID = "promise_flame_reminder"
        private const val NOTIFICATION_ID = 4201
    }
}

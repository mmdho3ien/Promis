package app.promise.feature.study.timer

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.promise.core.domain.model.TimerMode
import app.promise.feature.study.R
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android 14+ `specialUse` Foreground Service keeping Study Focus Timer accurate
 * across screen lock, app switching, and Doze (PRD v1.3 §3.2).
 * Zero exit/lock penalty: stopping or locking the screen never forfeits XP.
 */
@AndroidEntryPoint
class StudyFocusTimerService : Service() {

    @Inject
    lateinit var timerController: FocusTimerController

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> timerController.pause()
            ACTION_RESUME -> timerController.resume()
            ACTION_STOP -> {
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
        }

        val currentState = timerController.state.value
        if (currentState.phase == FocusTimerPhase.IDLE || currentState.phase == FocusTimerPhase.AWAITING_LOG) {
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }

        startForegroundSafely(buildNotification(currentState))
        startTickLoop()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        tickJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startTickLoop() {
        if (tickJob?.isActive == true) return
        tickJob = serviceScope.launch {
            while (isActive) {
                val beforePhase = timerController.state.value.phase
                timerController.tick()
                val state = timerController.state.value
                if (beforePhase != FocusTimerPhase.AWAITING_LOG && state.phase == FocusTimerPhase.AWAITING_LOG) {
                    val mins = state.completedFocusMinutes(timerController.currentElapsedMs())
                    val target = state.target?.label ?: "Study Session"
                    postCompletionAlert(
                        title = "Focus session complete (${mins}m)",
                        body = "Tap to log your XP for $target",
                    )
                } else if (beforePhase == FocusTimerPhase.BREAK_RUNNING && state.isBreakCompleted) {
                    postCompletionAlert(
                        title = "Break complete",
                        body = "Ready for your next focus session",
                    )
                }
                if (state.phase == FocusTimerPhase.IDLE || state.phase == FocusTimerPhase.AWAITING_LOG) {
                    stopForegroundAndSelf()
                    break
                }
                updateNotificationSafely(buildNotification(state))
                delay(1_000L)
            }
        }
    }

    private fun startForegroundSafely(notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        }
    }

    private fun canPostNotifications(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    private fun updateNotificationSafely(notification: Notification) {
        if (!canPostNotifications()) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.notify(NOTIFICATION_ID, notification) }
    }

    private fun postCompletionAlert(title: String, body: String) {
        if (!canPostNotifications()) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                2,
                it,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        val alert = NotificationCompat.Builder(this, CHANNEL_ALERTS_ID)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .apply { if (contentIntent != null) setContentIntent(contentIntent) }
            .build()
        runCatching { nm.notify(ALERT_NOTIFICATION_ID, alert) }
    }

    private fun stopForegroundAndSelf() {
        tickJob?.cancel()
        tickJob = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Study Focus Timer",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Live countdown and stopwatch notification for active Study sessions."
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            nm.createNotificationChannel(channel)
        }
        if (nm.getNotificationChannel(CHANNEL_ALERTS_ID) == null) {
            val alertChannel = NotificationChannel(
                CHANNEL_ALERTS_ID,
                "Focus Session Alerts",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Sound and vibration alert when a Pomodoro or break completes."
                enableVibration(true)
            }
            nm.createNotificationChannel(alertChannel)
        }
    }

    private fun buildNotification(state: FocusTimerState): Notification {
        val now = timerController.currentElapsedMs()
        val timeText = formatTimerSeconds(state.displayedSeconds(now))
        val targetLabel = state.target?.label ?: "Study Session"
        val title = when (state.phase) {
            FocusTimerPhase.RUNNING -> if (state.mode == TimerMode.POMODORO) {
                "$timeText remaining"
            } else {
                "$timeText focused"
            }

            FocusTimerPhase.PAUSED -> "Paused · $timeText"
            FocusTimerPhase.BREAK_RUNNING -> "Break · $timeText left"
            FocusTimerPhase.BREAK_PAUSED -> "Break paused · $timeText"
            FocusTimerPhase.AWAITING_LOG -> "Session complete"
            FocusTimerPhase.IDLE -> "Focus Timer"
        }

        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(title)
            .setContentText(targetLabel)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        if (contentIntent != null) {
            builder.setContentIntent(contentIntent)
        }

        val toggleAction = if (state.isPaused) ACTION_RESUME else ACTION_PAUSE
        val toggleLabel = if (state.isPaused) "Resume" else "Pause"
        val toggleIntent = Intent(this, StudyFocusTimerService::class.java).apply {
            action = toggleAction
        }
        val togglePending = PendingIntent.getService(
            this,
            1,
            toggleIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        builder.addAction(0, toggleLabel, togglePending)

        return builder.build()
    }

    companion object {
        const val CHANNEL_ID = "promise_focus_timer"
        const val CHANNEL_ALERTS_ID = "promise_focus_alerts"
        const val NOTIFICATION_ID = 7001
        const val ALERT_NOTIFICATION_ID = 7002
        const val ACTION_START = "app.promise.action.FOCUS_START"
        const val ACTION_PAUSE = "app.promise.action.FOCUS_PAUSE"
        const val ACTION_RESUME = "app.promise.action.FOCUS_RESUME"
        const val ACTION_STOP = "app.promise.action.FOCUS_STOP"
    }
}

@Singleton
class AndroidFocusTimerServiceBridge @Inject constructor(
    @ApplicationContext private val context: Context,
) : FocusTimerServiceBridge {

    override fun startForegroundTimer() {
        val intent = Intent(context, StudyFocusTimerService::class.java).apply {
            action = StudyFocusTimerService.ACTION_START
        }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }
    }

    override fun stopForegroundTimer() {
        val intent = Intent(context, StudyFocusTimerService::class.java).apply {
            action = StudyFocusTimerService.ACTION_STOP
        }
        runCatching {
            context.startService(intent)
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class StudyTimerModule {
    @Binds
    @Singleton
    abstract fun bindFocusTimerServiceBridge(
        impl: AndroidFocusTimerServiceBridge,
    ): FocusTimerServiceBridge

    @Binds
    @Singleton
    abstract fun bindFocusTimerPersistence(
        impl: SharedPrefsFocusTimerPersistence,
    ): FocusTimerPersistence
}

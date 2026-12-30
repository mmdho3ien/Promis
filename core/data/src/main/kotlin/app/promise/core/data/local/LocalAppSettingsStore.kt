package app.promise.core.data.local

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Immutable snapshot of device-local app preferences stored outside Room so the locked
 * v1 Room schema (1.json) remains 100% untouched.
 */
data class LocalAppSettings(
    val lastSignedInUid: String? = null,
    val localDisplayName: String = "",
    val pomodoroWorkMinutes: Int = DEFAULT_POMODORO_WORK_MINUTES,
    val pomodoroBreakMinutes: Int = DEFAULT_POMODORO_BREAK_MINUTES,
    val activeTimerSnapshotJson: String? = null,
    val flameReminderEnabled: Boolean = false,
    val flameReminderHour: Int = DEFAULT_FLAME_REMINDER_HOUR,
    val flameReminderMinute: Int = DEFAULT_FLAME_REMINDER_MINUTE,
    val qaLabUnlocked: Boolean = false,
) {
    companion object {
        const val DEFAULT_POMODORO_WORK_MINUTES = 25
        const val DEFAULT_POMODORO_BREAK_MINUTES = 5
        const val DEFAULT_FLAME_REMINDER_HOUR = 21
        const val DEFAULT_FLAME_REMINDER_MINUTE = 0
    }
}

/**
 * Reactive store for device-local preferences (display name, Pomodoro presets, focus timer
 * process-death snapshot, gentle flame reminder schedule, account-switch tracking, QA Lab unlock).
 */
interface LocalAppSettingsStore {
    val settings: StateFlow<LocalAppSettings>

    fun setLastSignedInUid(uid: String?)
    fun setLocalDisplayName(name: String)
    fun setPomodoroPresets(workMinutes: Int, breakMinutes: Int)
    fun setActiveTimerSnapshotJson(snapshotJson: String?)
    fun setFlameReminder(enabled: Boolean, hour: Int = settings.value.flameReminderHour, minute: Int = settings.value.flameReminderMinute)
    fun setQaLabUnlocked(unlocked: Boolean)
}

@Singleton
class SharedPrefsLocalAppSettingsStore @Inject constructor(
    @ApplicationContext context: Context,
) : LocalAppSettingsStore {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSnapshot())
    override val settings: StateFlow<LocalAppSettings> = _settings.asStateFlow()

    override fun setLastSignedInUid(uid: String?) {
        val clean = uid?.trim()?.takeIf { it.isNotEmpty() }
        prefs.edit().apply {
            if (clean == null) remove(KEY_LAST_SIGNED_IN_UID) else putString(KEY_LAST_SIGNED_IN_UID, clean)
        }.apply()
        _settings.value = _settings.value.copy(lastSignedInUid = clean)
    }

    override fun setLocalDisplayName(name: String) {
        val clean = name.trim().take(40)
        prefs.edit().putString(KEY_LOCAL_DISPLAY_NAME, clean).apply()
        _settings.value = _settings.value.copy(localDisplayName = clean)
    }

    override fun setPomodoroPresets(workMinutes: Int, breakMinutes: Int) {
        val safeWork = workMinutes.coerceIn(5, 180)
        val safeBreak = breakMinutes.coerceIn(1, 60)
        prefs.edit()
            .putInt(KEY_POMODORO_WORK_MINUTES, safeWork)
            .putInt(KEY_POMODORO_BREAK_MINUTES, safeBreak)
            .apply()
        _settings.value = _settings.value.copy(
            pomodoroWorkMinutes = safeWork,
            pomodoroBreakMinutes = safeBreak,
        )
    }

    override fun setActiveTimerSnapshotJson(snapshotJson: String?) {
        prefs.edit().apply {
            if (snapshotJson == null) remove(KEY_ACTIVE_TIMER_SNAPSHOT) else putString(KEY_ACTIVE_TIMER_SNAPSHOT, snapshotJson)
        }.apply()
        _settings.value = _settings.value.copy(activeTimerSnapshotJson = snapshotJson)
    }

    override fun setFlameReminder(enabled: Boolean, hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        prefs.edit()
            .putBoolean(KEY_FLAME_REMINDER_ENABLED, enabled)
            .putInt(KEY_FLAME_REMINDER_HOUR, safeHour)
            .putInt(KEY_FLAME_REMINDER_MINUTE, safeMinute)
            .apply()
        _settings.value = _settings.value.copy(
            flameReminderEnabled = enabled,
            flameReminderHour = safeHour,
            flameReminderMinute = safeMinute,
        )
    }

    override fun setQaLabUnlocked(unlocked: Boolean) {
        prefs.edit().putBoolean(KEY_QA_LAB_UNLOCKED, unlocked).apply()
        _settings.value = _settings.value.copy(qaLabUnlocked = unlocked)
    }

    private fun readSnapshot(): LocalAppSettings = LocalAppSettings(
        lastSignedInUid = prefs.getString(KEY_LAST_SIGNED_IN_UID, null),
        localDisplayName = prefs.getString(KEY_LOCAL_DISPLAY_NAME, "") ?: "",
        pomodoroWorkMinutes = prefs.getInt(
            KEY_POMODORO_WORK_MINUTES,
            LocalAppSettings.DEFAULT_POMODORO_WORK_MINUTES,
        ).coerceIn(5, 180),
        pomodoroBreakMinutes = prefs.getInt(
            KEY_POMODORO_BREAK_MINUTES,
            LocalAppSettings.DEFAULT_POMODORO_BREAK_MINUTES,
        ).coerceIn(1, 60),
        activeTimerSnapshotJson = prefs.getString(KEY_ACTIVE_TIMER_SNAPSHOT, null),
        flameReminderEnabled = prefs.getBoolean(KEY_FLAME_REMINDER_ENABLED, false),
        flameReminderHour = prefs.getInt(
            KEY_FLAME_REMINDER_HOUR,
            LocalAppSettings.DEFAULT_FLAME_REMINDER_HOUR,
        ).coerceIn(0, 23),
        flameReminderMinute = prefs.getInt(
            KEY_FLAME_REMINDER_MINUTE,
            LocalAppSettings.DEFAULT_FLAME_REMINDER_MINUTE,
        ).coerceIn(0, 59),
        qaLabUnlocked = prefs.getBoolean(KEY_QA_LAB_UNLOCKED, false),
    )

    companion object {
        const val PREFS_NAME = "promise_local_settings_prefs"
        private const val KEY_LAST_SIGNED_IN_UID = "last_signed_in_uid"
        private const val KEY_LOCAL_DISPLAY_NAME = "local_display_name"
        private const val KEY_POMODORO_WORK_MINUTES = "pomodoro_work_minutes"
        private const val KEY_POMODORO_BREAK_MINUTES = "pomodoro_break_minutes"
        private const val KEY_ACTIVE_TIMER_SNAPSHOT = "active_timer_snapshot_json"
        private const val KEY_FLAME_REMINDER_ENABLED = "flame_reminder_enabled"
        private const val KEY_FLAME_REMINDER_HOUR = "flame_reminder_hour"
        private const val KEY_FLAME_REMINDER_MINUTE = "flame_reminder_minute"
        private const val KEY_QA_LAB_UNLOCKED = "qa_lab_unlocked"
    }
}

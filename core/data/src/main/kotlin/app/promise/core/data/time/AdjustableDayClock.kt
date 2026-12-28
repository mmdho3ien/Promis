package app.promise.core.data.time

import android.content.Context
import app.promise.core.domain.time.DayClock
import app.promise.core.domain.time.SystemDayClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Runtime controller for Settings -> Test Mode & QA Lab simulated time travel.
 * Lives outside Room so the locked v1 Room schema (1.json) remains completely untouched.
 */
interface TestModeClockController {
    val testModeEnabled: StateFlow<Boolean>
    val dayOffsetDays: StateFlow<Int>

    fun setTestModeEnabled(enabled: Boolean)
    fun shiftDays(deltaDays: Int)
    fun resetOffset()
}

/**
 * [DayClock] backed by live system time plus an optional simulated day offset persisted in
 * private [SharedPreferences] for QA Lab time-travel testing (04:00 AM daily rollover,
 * missed-day freeze/streak-break checks, and Saturday weekly quest resets).
 */
class AdjustableDayClock(
    context: Context,
    private val baseClock: DayClock = SystemDayClock(),
) : DayClock, TestModeClockController {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _testModeEnabled = MutableStateFlow(prefs.getBoolean(KEY_TEST_MODE_ENABLED, false))
    override val testModeEnabled: StateFlow<Boolean> = _testModeEnabled.asStateFlow()

    private val _dayOffsetDays = MutableStateFlow(
        if (_testModeEnabled.value) prefs.getInt(KEY_DAY_OFFSET_DAYS, 0) else 0,
    )
    override val dayOffsetDays: StateFlow<Int> = _dayOffsetDays.asStateFlow()

    override fun nowInstant(): Instant {
        val offset = _dayOffsetDays.value
        val base = baseClock.nowInstant()
        return if (offset == 0) base else base.plus(offset.toLong(), ChronoUnit.DAYS)
    }

    override fun zoneId(): ZoneId = baseClock.zoneId()

    override fun setTestModeEnabled(enabled: Boolean) {
        _testModeEnabled.value = enabled
        val editor = prefs.edit().putBoolean(KEY_TEST_MODE_ENABLED, enabled)
        if (!enabled) {
            _dayOffsetDays.value = 0
            editor.putInt(KEY_DAY_OFFSET_DAYS, 0)
        }
        editor.apply()
    }

    override fun shiftDays(deltaDays: Int) {
        if (deltaDays == 0) return
        val next = (_dayOffsetDays.value + deltaDays).coerceIn(MIN_OFFSET_DAYS, MAX_OFFSET_DAYS)
        _dayOffsetDays.value = next
        prefs.edit().putInt(KEY_DAY_OFFSET_DAYS, next).apply()
    }

    override fun resetOffset() {
        _dayOffsetDays.value = 0
        prefs.edit().putInt(KEY_DAY_OFFSET_DAYS, 0).apply()
    }

    companion object {
        private const val PREFS_NAME = "promise_test_mode_prefs"
        private const val KEY_TEST_MODE_ENABLED = "test_mode_enabled"
        private const val KEY_DAY_OFFSET_DAYS = "day_offset_days"
        private const val MIN_OFFSET_DAYS = -365
        private const val MAX_OFFSET_DAYS = 365
    }
}

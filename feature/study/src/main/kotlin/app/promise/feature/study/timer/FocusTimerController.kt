package app.promise.feature.study.timer

import android.os.SystemClock
import app.promise.core.domain.model.StudyOutputTag
import app.promise.core.domain.model.StudyTargetType
import app.promise.core.domain.model.TimerMode
import app.promise.core.domain.study.StudySessionEvaluation
import app.promise.core.domain.study.StudyTimerEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

data class FocusTarget(
    val type: StudyTargetType,
    val id: String,
    val label: String,
    val defaultOutputTag: StudyOutputTag,
)

enum class FocusTimerPhase {
    IDLE,
    RUNNING,
    PAUSED,
    BREAK_RUNNING,
    BREAK_PAUSED,
    AWAITING_LOG,
}

data class FocusTimerState(
    val phase: FocusTimerPhase = FocusTimerPhase.IDLE,
    val mode: TimerMode = TimerMode.POMODORO,
    val pomodoroWorkMinutes: Int = DEFAULT_WORK_MINUTES,
    val pomodoroBreakMinutes: Int = DEFAULT_BREAK_MINUTES,
    val target: FocusTarget? = null,
    val accumulatedFocusMs: Long = 0L,
    val segmentStartElapsedMs: Long? = null,
    val breakAccumulatedMs: Long = 0L,
    val breakStartElapsedMs: Long? = null,
    val belowMinimumWarningMinutes: Int? = null,
    val isBreakCompleted: Boolean = false,
) {
    val workDurationMs: Long
        get() = pomodoroWorkMinutes * 60_000L

    val breakDurationMs: Long
        get() = pomodoroBreakMinutes * 60_000L

    val isActiveSession: Boolean
        get() = phase != FocusTimerPhase.IDLE

    val isInBreak: Boolean
        get() = phase == FocusTimerPhase.BREAK_RUNNING || phase == FocusTimerPhase.BREAK_PAUSED

    val isTicking: Boolean
        get() = phase == FocusTimerPhase.RUNNING || phase == FocusTimerPhase.BREAK_RUNNING

    val isPaused: Boolean
        get() = phase == FocusTimerPhase.PAUSED || phase == FocusTimerPhase.BREAK_PAUSED

    fun focusElapsedMs(nowElapsedMs: Long): Long {
        val runningSegment = if (phase == FocusTimerPhase.RUNNING && segmentStartElapsedMs != null) {
            (nowElapsedMs - segmentStartElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val total = accumulatedFocusMs + runningSegment
        return if (mode == TimerMode.POMODORO) {
            total.coerceAtMost(workDurationMs)
        } else {
            total
        }
    }

    fun breakElapsedMs(nowElapsedMs: Long): Long {
        val runningSegment = if (phase == FocusTimerPhase.BREAK_RUNNING && breakStartElapsedMs != null) {
            (nowElapsedMs - breakStartElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        return (breakAccumulatedMs + runningSegment).coerceAtMost(breakDurationMs)
    }

    fun displayedSeconds(nowElapsedMs: Long): Long = when (phase) {
        FocusTimerPhase.IDLE -> if (mode == TimerMode.POMODORO) pomodoroWorkMinutes * 60L else 0L
        FocusTimerPhase.RUNNING, FocusTimerPhase.PAUSED, FocusTimerPhase.AWAITING_LOG -> {
            val elapsedMs = focusElapsedMs(nowElapsedMs)
            if (mode == TimerMode.POMODORO) {
                val remainingMs = (workDurationMs - elapsedMs).coerceAtLeast(0L)
                // Round up partial seconds so countdown reads 25:00 -> 24:59 smoothly
                (remainingMs + 999L) / 1_000L
            } else {
                elapsedMs / 1_000L
            }
        }

        FocusTimerPhase.BREAK_RUNNING, FocusTimerPhase.BREAK_PAUSED -> {
            val remainingMs = (breakDurationMs - breakElapsedMs(nowElapsedMs)).coerceAtLeast(0L)
            (remainingMs + 999L) / 1_000L
        }
    }

    fun progressFraction(nowElapsedMs: Long): Float = when (phase) {
        FocusTimerPhase.IDLE -> 0f
        FocusTimerPhase.RUNNING, FocusTimerPhase.PAUSED, FocusTimerPhase.AWAITING_LOG -> {
            if (mode == TimerMode.POMODORO) {
                (focusElapsedMs(nowElapsedMs).toFloat() / workDurationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                // Visual cycle fills smoothly toward 30m Streak threshold (or wraps after 90m)
                val minutes = focusElapsedMs(nowElapsedMs) / 60_000f
                val target = if (minutes <= 30f) 30f else 90f
                (minutes / target).coerceIn(0f, 1f)
            }
        }

        FocusTimerPhase.BREAK_RUNNING, FocusTimerPhase.BREAK_PAUSED -> {
            (breakElapsedMs(nowElapsedMs).toFloat() / breakDurationMs.toFloat()).coerceIn(0f, 1f)
        }
    }

    fun completedFocusMinutes(nowElapsedMs: Long): Int =
        StudyTimerEngine.elapsedMinutesFromSeconds(focusElapsedMs(nowElapsedMs) / 1_000L)

    companion object {
        const val DEFAULT_WORK_MINUTES = 25
        const val DEFAULT_BREAK_MINUTES = 5
        const val MIN_WORK_MINUTES = 5
        const val MAX_WORK_MINUTES = 120
        const val MIN_BREAK_MINUTES = 1
        const val MAX_BREAK_MINUTES = 30
    }
}

fun formatTimerSeconds(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hours = safe / 3_600L
    val minutes = (safe % 3_600L) / 60L
    val seconds = safe % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

/**
 * Persistence seam for [FocusTimerController] so custom Pomodoro presets and active timer sessions
 * survive Android process death while keeping [FocusTimerController] 100% JVM-testable.
 */
interface FocusTimerPersistence {
    fun loadPomodoroWorkMinutes(): Int
    fun loadPomodoroBreakMinutes(): Int
    fun savePomodoroPresets(workMinutes: Int, breakMinutes: Int)
    fun loadActiveSnapshot(): String?
    fun saveActiveSnapshot(serialized: String?)
}

object NoOpFocusTimerPersistence : FocusTimerPersistence {
    override fun loadPomodoroWorkMinutes(): Int = FocusTimerState.DEFAULT_WORK_MINUTES
    override fun loadPomodoroBreakMinutes(): Int = FocusTimerState.DEFAULT_BREAK_MINUTES
    override fun savePomodoroPresets(workMinutes: Int, breakMinutes: Int) = Unit
    override fun loadActiveSnapshot(): String? = null
    override fun saveActiveSnapshot(serialized: String?) = Unit
}

@Singleton
class SharedPrefsFocusTimerPersistence @Inject constructor(
    private val settingsStore: app.promise.core.data.local.LocalAppSettingsStore,
) : FocusTimerPersistence {
    override fun loadPomodoroWorkMinutes(): Int = settingsStore.settings.value.pomodoroWorkMinutes
    override fun loadPomodoroBreakMinutes(): Int = settingsStore.settings.value.pomodoroBreakMinutes
    override fun savePomodoroPresets(workMinutes: Int, breakMinutes: Int) {
        settingsStore.setPomodoroPresets(workMinutes, breakMinutes)
    }
    override fun loadActiveSnapshot(): String? = settingsStore.settings.value.activeTimerSnapshotJson
    override fun saveActiveSnapshot(serialized: String?) {
        settingsStore.setActiveTimerSnapshotJson(serialized)
    }
}

/**
 * Monotonic, lock-screen-safe study focus timer state machine (PRD v1.3 §3.2).
 * Driven by [elapsedRealtimeProvider] (`SystemClock.elapsedRealtime()` on device) so
 * screen locking, Doze, backgrounding, or wall-clock jumps never distort elapsed duration.
 * Persists Pomodoro presets and active session checkpoints via [FocusTimerPersistence] so
 * active sessions recover seamlessly across Android process death.
 */
@Singleton
class FocusTimerController internal constructor(
    private val elapsedRealtimeProvider: () -> Long,
    private val wallClockProvider: () -> Long = { System.currentTimeMillis() },
    private val persistence: FocusTimerPersistence = NoOpFocusTimerPersistence,
) {
    @Inject
    constructor(persistence: FocusTimerPersistence) : this(
        elapsedRealtimeProvider = { SystemClock.elapsedRealtime() },
        wallClockProvider = { System.currentTimeMillis() },
        persistence = persistence,
    )

    private val _state = MutableStateFlow(restoreInitialState())
    val state: StateFlow<FocusTimerState> = _state.asStateFlow()

    init {
        if (_state.value.isTicking) {
            tick()
        }
    }

    fun currentElapsedMs(): Long = elapsedRealtimeProvider()

    fun selectTarget(target: FocusTarget) {
        _state.update { it.copy(target = target) }
        persistIfActive(_state.value)
    }

    fun clearTargetIfMatches(targetId: String) {
        _state.update { current ->
            if (current.target?.id == targetId && current.phase == FocusTimerPhase.IDLE) {
                current.copy(target = null)
            } else {
                current
            }
        }
    }

    fun selectMode(mode: TimerMode) {
        _state.update { current ->
            if (current.phase != FocusTimerPhase.IDLE) current else current.copy(mode = mode)
        }
    }

    fun setPomodoroDurations(workMinutes: Int, breakMinutes: Int) {
        val safeWork = workMinutes.coerceIn(
            FocusTimerState.MIN_WORK_MINUTES,
            FocusTimerState.MAX_WORK_MINUTES,
        )
        val safeBreak = breakMinutes.coerceIn(
            FocusTimerState.MIN_BREAK_MINUTES,
            FocusTimerState.MAX_BREAK_MINUTES,
        )
        _state.update { current ->
            if (current.phase != FocusTimerPhase.IDLE) {
                current
            } else {
                current.copy(
                    pomodoroWorkMinutes = safeWork,
                    pomodoroBreakMinutes = safeBreak,
                )
            }
        }
        if (_state.value.phase == FocusTimerPhase.IDLE) {
            persistence.savePomodoroPresets(safeWork, safeBreak)
        }
    }

    fun startFocus(): Boolean {
        val current = _state.value
        if (current.target == null) return false
        if (current.phase != FocusTimerPhase.IDLE) return false

        val now = elapsedRealtimeProvider()
        val next = current.copy(
            phase = FocusTimerPhase.RUNNING,
            accumulatedFocusMs = 0L,
            segmentStartElapsedMs = now,
            breakAccumulatedMs = 0L,
            breakStartElapsedMs = null,
            belowMinimumWarningMinutes = null,
            isBreakCompleted = false,
        )
        _state.value = next
        persistIfActive(next)
        return true
    }

    fun pause() {
        val now = elapsedRealtimeProvider()
        _state.update { current ->
            when (current.phase) {
                FocusTimerPhase.RUNNING -> current.copy(
                    phase = FocusTimerPhase.PAUSED,
                    accumulatedFocusMs = current.focusElapsedMs(now),
                    segmentStartElapsedMs = null,
                )

                FocusTimerPhase.BREAK_RUNNING -> current.copy(
                    phase = FocusTimerPhase.BREAK_PAUSED,
                    breakAccumulatedMs = current.breakElapsedMs(now),
                    breakStartElapsedMs = null,
                )

                else -> current
            }
        }
        persistIfActive(_state.value)
    }

    fun resume() {
        val now = elapsedRealtimeProvider()
        _state.update { current ->
            when (current.phase) {
                FocusTimerPhase.PAUSED -> current.copy(
                    phase = FocusTimerPhase.RUNNING,
                    segmentStartElapsedMs = now,
                    belowMinimumWarningMinutes = null,
                )

                FocusTimerPhase.BREAK_PAUSED -> current.copy(
                    phase = FocusTimerPhase.BREAK_RUNNING,
                    breakStartElapsedMs = now,
                )

                else -> current
            }
        }
        persistIfActive(_state.value)
    }

    fun tick() {
        val now = elapsedRealtimeProvider()
        val before = _state.value
        _state.update { current ->
            when {
                current.phase == FocusTimerPhase.RUNNING && current.mode == TimerMode.POMODORO -> {
                    val elapsed = current.focusElapsedMs(now)
                    if (elapsed >= current.workDurationMs) {
                        current.copy(
                            phase = FocusTimerPhase.AWAITING_LOG,
                            accumulatedFocusMs = current.workDurationMs,
                            segmentStartElapsedMs = null,
                            belowMinimumWarningMinutes = null,
                        )
                    } else {
                        current
                    }
                }

                current.phase == FocusTimerPhase.BREAK_RUNNING -> {
                    val elapsed = current.breakElapsedMs(now)
                    if (elapsed >= current.breakDurationMs) {
                        current.copy(
                            phase = FocusTimerPhase.IDLE,
                            accumulatedFocusMs = 0L,
                            segmentStartElapsedMs = null,
                            breakAccumulatedMs = 0L,
                            breakStartElapsedMs = null,
                            belowMinimumWarningMinutes = null,
                            isBreakCompleted = true,
                        )
                    } else {
                        current
                    }
                }

                else -> current
            }
        }
        if (_state.value.phase != before.phase) {
            persistIfActive(_state.value)
        }
    }

    /**
     * Freezes elapsed focus time and evaluates whether it meets the 5-minute XP floor.
     * Never auto-discards sessions below 5 minutes; surfaces [FocusTimerState.belowMinimumWarningMinutes]
     * so the user chooses Keep Focusing or Discard.
     */
    fun requestFinishAndLog(): StudySessionEvaluation {
        val now = elapsedRealtimeProvider()
        val current = _state.value
        val elapsedMs = current.focusElapsedMs(now)
        val evaluation = StudyTimerEngine.evaluateSessionSeconds(elapsedMs / 1_000L)

        val next = when (evaluation) {
            is StudySessionEvaluation.Loggable -> current.copy(
                phase = FocusTimerPhase.AWAITING_LOG,
                accumulatedFocusMs = elapsedMs,
                segmentStartElapsedMs = null,
                belowMinimumWarningMinutes = null,
            )

            is StudySessionEvaluation.BelowMinimum -> current.copy(
                phase = FocusTimerPhase.PAUSED,
                accumulatedFocusMs = elapsedMs,
                segmentStartElapsedMs = null,
                belowMinimumWarningMinutes = evaluation.durationMinutes,
            )
        }
        _state.value = next
        persistIfActive(next)
        return evaluation
    }

    fun dismissBelowMinimumWarning() {
        _state.update { it.copy(belowMinimumWarningMinutes = null) }
    }

    fun startBreakAfterLog() {
        val now = elapsedRealtimeProvider()
        _state.update { current ->
            current.copy(
                phase = FocusTimerPhase.BREAK_RUNNING,
                accumulatedFocusMs = 0L,
                segmentStartElapsedMs = null,
                breakAccumulatedMs = 0L,
                breakStartElapsedMs = now,
                belowMinimumWarningMinutes = null,
                isBreakCompleted = false,
            )
        }
        persistIfActive(_state.value)
    }

    fun resetAfterLogOrDiscard() {
        _state.update { current ->
            current.copy(
                phase = FocusTimerPhase.IDLE,
                accumulatedFocusMs = 0L,
                segmentStartElapsedMs = null,
                breakAccumulatedMs = 0L,
                breakStartElapsedMs = null,
                belowMinimumWarningMinutes = null,
                isBreakCompleted = false,
            )
        }
        persistence.saveActiveSnapshot(null)
    }

    private fun persistIfActive(state: FocusTimerState) {
        if (state.phase == FocusTimerPhase.IDLE) {
            persistence.saveActiveSnapshot(null)
            return
        }
        val nowElapsed = elapsedRealtimeProvider()
        val nowWall = wallClockProvider()
        val focusAccum = state.focusElapsedMs(nowElapsed)
        val breakAccum = state.breakElapsedMs(nowElapsed)
        val encoded = buildString {
            append("v=1\n")
            append("phase=${state.phase.name}\n")
            append("mode=${state.mode.name}\n")
            append("work=${state.pomodoroWorkMinutes}\n")
            append("brk=${state.pomodoroBreakMinutes}\n")
            append("focusMs=$focusAccum\n")
            append("breakMs=$breakAccum\n")
            append("savedElapsed=$nowElapsed\n")
            append("savedWall=$nowWall\n")
            state.target?.let { t ->
                append("tType=${t.type.name}\n")
                append("tId=${escapeLine(t.id)}\n")
                append("tLabel=${escapeLine(t.label)}\n")
                append("tTag=${t.defaultOutputTag.name}\n")
            }
        }
        persistence.saveActiveSnapshot(encoded)
    }

    private fun restoreInitialState(): FocusTimerState {
        val workMin = persistence.loadPomodoroWorkMinutes().coerceIn(
            FocusTimerState.MIN_WORK_MINUTES,
            FocusTimerState.MAX_WORK_MINUTES,
        )
        val breakMin = persistence.loadPomodoroBreakMinutes().coerceIn(
            FocusTimerState.MIN_BREAK_MINUTES,
            FocusTimerState.MAX_BREAK_MINUTES,
        )
        val raw = persistence.loadActiveSnapshot()
            ?: return FocusTimerState(
                pomodoroWorkMinutes = workMin,
                pomodoroBreakMinutes = breakMin,
            )

        return runCatching {
            val map = raw.lineSequence()
                .mapNotNull { line ->
                    val idx = line.indexOf('=')
                    if (idx <= 0) null else line.substring(0, idx) to line.substring(idx + 1)
                }
                .toMap()
            val phase = FocusTimerPhase.valueOf(map["phase"] ?: return@runCatching null)
            if (phase == FocusTimerPhase.IDLE) return@runCatching null
            val mode = TimerMode.valueOf(map["mode"] ?: TimerMode.POMODORO.name)
            val snapWork = map["work"]?.toIntOrNull()?.coerceIn(
                FocusTimerState.MIN_WORK_MINUTES,
                FocusTimerState.MAX_WORK_MINUTES,
            ) ?: workMin
            val snapBreak = map["brk"]?.toIntOrNull()?.coerceIn(
                FocusTimerState.MIN_BREAK_MINUTES,
                FocusTimerState.MAX_BREAK_MINUTES,
            ) ?: breakMin
            val savedFocusMs = map["focusMs"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val savedBreakMs = map["breakMs"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val savedElapsed = map["savedElapsed"]?.toLongOrNull() ?: 0L
            val savedWall = map["savedWall"]?.toLongOrNull() ?: 0L

            val target = map["tType"]?.let { typeName ->
                val tId = map["tId"]?.let(::unescapeLine)
                val tLabel = map["tLabel"]?.let(::unescapeLine)
                val tTag = map["tTag"]?.let { StudyOutputTag.valueOf(it) }
                if (tId != null && tLabel != null && tTag != null) {
                    FocusTarget(StudyTargetType.valueOf(typeName), tId, tLabel, tTag)
                } else {
                    null
                }
            }

            val nowElapsed = elapsedRealtimeProvider()
            val nowWall = wallClockProvider()
            val deltaMs = if (nowElapsed >= savedElapsed) {
                (nowElapsed - savedElapsed).coerceAtLeast(0L)
            } else {
                // Device rebooted: fall back cleanly to wall-clock elapsed delta
                (nowWall - savedWall).coerceAtLeast(0L)
            }

            when (phase) {
                FocusTimerPhase.RUNNING -> FocusTimerState(
                    phase = FocusTimerPhase.RUNNING,
                    mode = mode,
                    pomodoroWorkMinutes = snapWork,
                    pomodoroBreakMinutes = snapBreak,
                    target = target,
                    accumulatedFocusMs = savedFocusMs + deltaMs,
                    segmentStartElapsedMs = nowElapsed,
                )

                FocusTimerPhase.BREAK_RUNNING -> FocusTimerState(
                    phase = FocusTimerPhase.BREAK_RUNNING,
                    mode = mode,
                    pomodoroWorkMinutes = snapWork,
                    pomodoroBreakMinutes = snapBreak,
                    target = target,
                    breakAccumulatedMs = savedBreakMs + deltaMs,
                    breakStartElapsedMs = nowElapsed,
                )

                FocusTimerPhase.PAUSED,
                FocusTimerPhase.BREAK_PAUSED,
                FocusTimerPhase.AWAITING_LOG,
                -> FocusTimerState(
                    phase = phase,
                    mode = mode,
                    pomodoroWorkMinutes = snapWork,
                    pomodoroBreakMinutes = snapBreak,
                    target = target,
                    accumulatedFocusMs = savedFocusMs,
                    breakAccumulatedMs = savedBreakMs,
                )

                FocusTimerPhase.IDLE -> null
            }
        }.getOrNull() ?: FocusTimerState(
            pomodoroWorkMinutes = workMin,
            pomodoroBreakMinutes = breakMin,
        )
    }

    private fun escapeLine(raw: String): String =
        raw.replace("\\", "\\\\").replace("\n", "\\n")

    private fun unescapeLine(encoded: String): String =
        encoded.replace("\\n", "\n").replace("\\\\", "\\")
}

/**
 * Seam between ViewModel and Android Foreground Service so ViewModels remain 100% JVM-testable.
 */
interface FocusTimerServiceBridge {
    fun startForegroundTimer()
    fun stopForegroundTimer()
}

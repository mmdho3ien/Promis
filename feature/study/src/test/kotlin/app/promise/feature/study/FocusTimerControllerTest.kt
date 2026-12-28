package app.promise.feature.study.timer

import app.promise.core.domain.model.StudyOutputTag
import app.promise.core.domain.model.StudyTargetType
import app.promise.core.domain.model.TimerMode
import app.promise.core.domain.study.StudySessionEvaluation
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FocusTimerControllerTest {
    private var fakeElapsedMs = 1_000_000L
    private val sampleTarget = FocusTarget(
        type = StudyTargetType.BOOK,
        id = "book_1",
        label = "Linear Algebra",
        defaultOutputTag = StudyOutputTag.READING,
    )

    private fun controller() = FocusTimerController(elapsedRealtimeProvider = { fakeElapsedMs })

    @Test
    fun `startFocus requires a linked target`() {
        val c = controller()
        assertThat(c.startFocus()).isFalse()
        assertThat(c.state.value.phase).isEqualTo(FocusTimerPhase.IDLE)

        c.selectTarget(sampleTarget)
        assertThat(c.startFocus()).isTrue()
        assertThat(c.state.value.phase).isEqualTo(FocusTimerPhase.RUNNING)
    }

    @Test
    fun `Pomodoro survives 60-minute screen lock jump accurately and transitions to AWAITING_LOG`() {
        val c = controller()
        c.selectTarget(sampleTarget)
        c.setPomodoroDurations(workMinutes = 60, breakMinutes = 10)
        c.startFocus()

        // Simulate phone locked for 30 minutes
        fakeElapsedMs += 30L * 60_000L
        assertThat(c.state.value.displayedSeconds(fakeElapsedMs)).isEqualTo(30L * 60L)
        assertThat(c.state.value.completedFocusMinutes(fakeElapsedMs)).isEqualTo(30)
        assertThat(c.state.value.progressFraction(fakeElapsedMs)).isWithin(0.001f).of(0.5f)
        c.tick()
        assertThat(c.state.value.phase).isEqualTo(FocusTimerPhase.RUNNING)

        // Simulate another 30+ minutes locked (total 61 min elapsed -> capped at 60m block)
        fakeElapsedMs += 31L * 60_000L
        c.tick()
        assertThat(c.state.value.phase).isEqualTo(FocusTimerPhase.AWAITING_LOG)
        assertThat(c.state.value.completedFocusMinutes(fakeElapsedMs)).isEqualTo(60)
        assertThat(c.state.value.displayedSeconds(fakeElapsedMs)).isEqualTo(0L)
    }

    @Test
    fun `pause and resume across multiple segments preserve exact elapsed milliseconds`() {
        val c = controller()
        c.selectTarget(sampleTarget)
        c.selectMode(TimerMode.STOPWATCH)
        c.startFocus()

        fakeElapsedMs += 10L * 60_000L
        c.pause()
        assertThat(c.state.value.phase).isEqualTo(FocusTimerPhase.PAUSED)

        // Time passes while paused -> must NOT add to focus elapsed time
        fakeElapsedMs += 15L * 60_000L
        assertThat(c.state.value.completedFocusMinutes(fakeElapsedMs)).isEqualTo(10)

        c.resume()
        fakeElapsedMs += 5L * 60_000L
        assertThat(c.state.value.completedFocusMinutes(fakeElapsedMs)).isEqualTo(15)
        assertThat(c.state.value.displayedSeconds(fakeElapsedMs)).isEqualTo(15L * 60L)
    }

    @Test
    fun `Stopwatch counts up accurately across 90 minutes`() {
        val c = controller()
        c.selectTarget(sampleTarget)
        c.selectMode(TimerMode.STOPWATCH)
        c.startFocus()

        fakeElapsedMs += 90L * 60_000L
        assertThat(c.state.value.displayedSeconds(fakeElapsedMs)).isEqualTo(90L * 60L)
        assertThat(formatTimerSeconds(c.state.value.displayedSeconds(fakeElapsedMs))).isEqualTo("1:30:00")
        assertThat(c.state.value.completedFocusMinutes(fakeElapsedMs)).isEqualTo(90)

        val eval = c.requestFinishAndLog() as StudySessionEvaluation.Loggable
        assertThat(eval.durationMinutes).isEqualTo(90)
        assertThat(eval.baseXp).isEqualTo(270)
        assertThat(c.state.value.phase).isEqualTo(FocusTimerPhase.AWAITING_LOG)
    }

    @Test
    fun `finishing before 5 minutes warns without discarding session`() {
        val c = controller()
        c.selectTarget(sampleTarget)
        c.selectMode(TimerMode.STOPWATCH)
        c.startFocus()

        fakeElapsedMs += 4L * 60_000L + 59_000L
        val eval = c.requestFinishAndLog()
        assertThat(eval).isInstanceOf(StudySessionEvaluation.BelowMinimum::class.java)
        assertThat(c.state.value.phase).isEqualTo(FocusTimerPhase.PAUSED)
        assertThat(c.state.value.belowMinimumWarningMinutes).isEqualTo(4)

        // Resuming clears warning and lets user cross 5-minute threshold
        c.resume()
        assertThat(c.state.value.belowMinimumWarningMinutes).isNull()
        fakeElapsedMs += 2_000L
        val loggable = c.requestFinishAndLog() as StudySessionEvaluation.Loggable
        assertThat(loggable.durationMinutes).isEqualTo(5)
        assertThat(loggable.baseXp).isEqualTo(15)
        assertThat(c.state.value.phase).isEqualTo(FocusTimerPhase.AWAITING_LOG)
    }

    @Test
    fun `mode switching and custom durations work when idle and are ignored while running`() {
        val c = controller()
        c.selectTarget(sampleTarget)
        c.setPomodoroDurations(workMinutes = 50, breakMinutes = 10)
        assertThat(c.state.value.pomodoroWorkMinutes).isEqualTo(50)
        assertThat(c.state.value.pomodoroBreakMinutes).isEqualTo(10)

        c.startFocus()
        c.selectMode(TimerMode.STOPWATCH)
        c.setPomodoroDurations(workMinutes = 15, breakMinutes = 2)

        assertThat(c.state.value.mode).isEqualTo(TimerMode.POMODORO)
        assertThat(c.state.value.pomodoroWorkMinutes).isEqualTo(50)
        assertThat(c.state.value.pomodoroBreakMinutes).isEqualTo(10)
    }

    @Test
    fun `Pomodoro break counts down and completes cleanly back to IDLE`() {
        val c = controller()
        c.selectTarget(sampleTarget)
        c.setPomodoroDurations(workMinutes = 25, breakMinutes = 5)
        c.startFocus()
        fakeElapsedMs += 25L * 60_000L
        c.tick()
        assertThat(c.state.value.phase).isEqualTo(FocusTimerPhase.AWAITING_LOG)

        c.startBreakAfterLog()
        assertThat(c.state.value.phase).isEqualTo(FocusTimerPhase.BREAK_RUNNING)
        fakeElapsedMs += 5L * 60_000L
        c.tick()
        assertThat(c.state.value.phase).isEqualTo(FocusTimerPhase.IDLE)
        assertThat(c.state.value.isBreakCompleted).isTrue()
        assertThat(c.state.value.target).isEqualTo(sampleTarget)
    }
}

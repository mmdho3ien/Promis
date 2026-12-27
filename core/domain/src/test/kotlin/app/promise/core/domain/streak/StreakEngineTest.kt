package app.promise.core.domain.streak

import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TodayTask
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class StreakEngineTest {
    private val day = LocalDate.of(2026, 12, 27)

    private fun snap(
        totalTasks: Int = 0,
        doneTasks: Int = 0,
        totalSignals: Int = 0,
        doneSignals: Int = 0,
        studyMinutes: Int = 0,
    ) = DailyActivitySnapshot(
        logicalDate = day,
        totalTodayTasks = totalTasks,
        completedTodayTasks = doneTasks,
        totalSignalTasks = totalSignals,
        completedSignalTasks = doneSignals,
        loggedStudyMinutes = studyMinutes,
    )

    @Test
    fun `LOCKED PRECEDENCE - 50 percent tasks with only 29 min study does NOT qualify for Streak`() {
        val eval = StreakEngine.evaluate(snap(totalTasks = 2, doneTasks = 2, studyMinutes = 29))
        assertThat(eval.tier).isEqualTo(DailyStreakTier.NONE)
        assertThat(eval.meetsTaskConditionForStreak).isTrue()
        assertThat(eval.meetsStudyConditionForStreak).isFalse()
        assertThat(eval.remainingStudyMinutesForStreak).isEqualTo(1)
    }

    @Test
    fun `LOCKED PRECEDENCE - 1 completed Signal with only 29 min study does NOT qualify for Streak`() {
        val eval = StreakEngine.evaluate(
            snap(totalTasks = 3, doneTasks = 1, totalSignals = 3, doneSignals = 1, studyMinutes = 29),
        )
        assertThat(eval.tier).isEqualTo(DailyStreakTier.NONE)
        assertThat(eval.meetsAtLeastOneSignal).isTrue()
        assertThat(eval.meetsStudyConditionForStreak).isFalse()
    }

    @Test
    fun `exact 50 percent Noise tasks AND 30 min study qualifies for Normal Streak`() {
        val eval = StreakEngine.evaluate(snap(totalTasks = 2, doneTasks = 1, studyMinutes = 30))
        assertThat(eval.tier).isEqualTo(DailyStreakTier.STREAK)
        assertThat(eval.meetsFiftyPercentTasks).isTrue()
        assertThat(eval.meetsAtLeastOneSignal).isFalse()
        assertThat(eval.remainingStudyMinutesForStreak).isEqualTo(0)
    }

    @Test
    fun `odd task count integer arithmetic checks exact 50 percent threshold`() {
        // 1 of 3 = 33.3% -> fails
        val oneOfThree = StreakEngine.evaluate(snap(totalTasks = 3, doneTasks = 1, studyMinutes = 30))
        assertThat(oneOfThree.tier).isEqualTo(DailyStreakTier.NONE)
        assertThat(oneOfThree.meetsFiftyPercentTasks).isFalse()

        // 2 of 3 = 66.7% -> passes
        val twoOfThree = StreakEngine.evaluate(snap(totalTasks = 3, doneTasks = 2, studyMinutes = 30))
        assertThat(twoOfThree.tier).isEqualTo(DailyStreakTier.STREAK)
        assertThat(twoOfThree.meetsFiftyPercentTasks).isTrue()
    }

    @Test
    fun `1 Signal completed out of 5 total tasks (20 percent) AND 30 min study qualifies via OR clause`() {
        val eval = StreakEngine.evaluate(
            snap(totalTasks = 5, doneTasks = 1, totalSignals = 2, doneSignals = 1, studyMinutes = 30),
        )
        assertThat(eval.tier).isEqualTo(DailyStreakTier.STREAK)
        assertThat(eval.meetsFiftyPercentTasks).isFalse()
        assertThat(eval.meetsAtLeastOneSignal).isTrue()
    }

    @Test
    fun `zero tasks with 90 min study does NOT trivially satisfy 50 percent rule`() {
        val eval = StreakEngine.evaluate(snap(totalTasks = 0, doneTasks = 0, studyMinutes = 90))
        assertThat(eval.tier).isEqualTo(DailyStreakTier.NONE)
        assertThat(eval.meetsFiftyPercentTasks).isFalse()
        assertThat(eval.needsAdditionalSignalsScheduledForSuper).isEqualTo(2)
    }

    @Test
    fun `1 of 1 Signal with 90 min study is Normal Streak NOT Super Streak (minimum floor 2 Signals)`() {
        val eval = StreakEngine.evaluate(
            snap(totalTasks = 1, doneTasks = 1, totalSignals = 1, doneSignals = 1, studyMinutes = 90),
        )
        assertThat(eval.tier).isEqualTo(DailyStreakTier.STREAK)
        assertThat(eval.meetsSignalConditionForSuper).isFalse()
        assertThat(eval.needsAdditionalSignalsScheduledForSuper).isEqualTo(1)
        assertThat(eval.remainingSignalCompletionsForSuper).isEqualTo(1)
    }

    @Test
    fun `2 of 2 Signals AND 90 min study qualifies for Super Streak`() {
        val eval = StreakEngine.evaluate(
            snap(totalTasks = 2, doneTasks = 2, totalSignals = 2, doneSignals = 2, studyMinutes = 90),
        )
        assertThat(eval.tier).isEqualTo(DailyStreakTier.SUPER_STREAK)
        assertThat(eval.isSuperStreakQualified).isTrue()
        assertThat(eval.remainingStudyMinutesForSuper).isEqualTo(0)
        assertThat(eval.remainingSignalCompletionsForSuper).isEqualTo(0)
    }

    @Test
    fun `2 of 3 Signals with 90 min study is Normal Streak because Super Streak requires 100 percent Signals`() {
        val eval = StreakEngine.evaluate(
            snap(totalTasks = 3, doneTasks = 2, totalSignals = 3, doneSignals = 2, studyMinutes = 90),
        )
        assertThat(eval.tier).isEqualTo(DailyStreakTier.STREAK)
        assertThat(eval.meetsSignalConditionForSuper).isFalse()
        assertThat(eval.remainingSignalCompletionsForSuper).isEqualTo(1)
    }

    @Test
    fun `3 of 3 Signals AND 90 min study qualifies for Super Streak`() {
        val eval = StreakEngine.evaluate(
            snap(totalTasks = 3, doneTasks = 3, totalSignals = 3, doneSignals = 3, studyMinutes = 90),
        )
        assertThat(eval.tier).isEqualTo(DailyStreakTier.SUPER_STREAK)
    }

    @Test
    fun `2 of 2 Signals with 89 min study falls short of Super Streak by 1 minute`() {
        val eval = StreakEngine.evaluate(
            snap(totalTasks = 2, doneTasks = 2, totalSignals = 2, doneSignals = 2, studyMinutes = 89),
        )
        assertThat(eval.tier).isEqualTo(DailyStreakTier.STREAK)
        assertThat(eval.remainingStudyMinutesForSuper).isEqualTo(1)
    }

    @Test
    fun `unfinished Noise tasks do not block Super Streak when all Signals and 90m study are complete`() {
        val eval = StreakEngine.evaluate(
            snap(totalTasks = 7, doneTasks = 2, totalSignals = 2, doneSignals = 2, studyMinutes = 95),
        )
        assertThat(eval.tier).isEqualTo(DailyStreakTier.SUPER_STREAK)
    }

    @Test
    fun `DailyActivitySnapshot from filters tasks strictly to target logical date`() {
        val tasks = listOf(
            TodayTask("1", day, "S1", TaskKind.SIGNAL, isCompleted = true),
            TodayTask("2", day, "S2", TaskKind.SIGNAL, isCompleted = true),
            TodayTask("3", day, "N1", TaskKind.NOISE, isCompleted = false),
            TodayTask("old", day.minusDays(1), "Old", TaskKind.SIGNAL, isCompleted = false),
        )
        val snapshot = DailyActivitySnapshot.from(day, tasks, loggedStudyMinutes = 90)
        assertThat(snapshot.totalTodayTasks).isEqualTo(3)
        assertThat(snapshot.completedTodayTasks).isEqualTo(2)
        assertThat(snapshot.totalSignalTasks).isEqualTo(2)
        assertThat(snapshot.completedSignalTasks).isEqualTo(2)
        assertThat(StreakEngine.evaluate(snapshot).tier).isEqualTo(DailyStreakTier.SUPER_STREAK)
    }

    @Test
    fun `displayedMainStreak shows live +1 only when today qualifies`() {
        assertThat(StreakEngine.displayedMainStreak(12, DailyStreakTier.NONE)).isEqualTo(12)
        assertThat(StreakEngine.displayedMainStreak(12, DailyStreakTier.STREAK)).isEqualTo(13)
        assertThat(StreakEngine.displayedMainStreak(12, DailyStreakTier.SUPER_STREAK)).isEqualTo(13)
    }
}

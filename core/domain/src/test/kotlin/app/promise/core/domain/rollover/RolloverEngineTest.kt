package app.promise.core.domain.rollover

import app.promise.core.domain.model.Routine
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineDayLog
import app.promise.core.domain.model.RoutineMode
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.streak.DailyActivitySnapshot
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class RolloverEngineTest {
    private val day1 = LocalDate.of(2026, 12, 1)

    private fun streakDay(date: LocalDate) = DayClosureInput(
        activity = DailyActivitySnapshot(
            logicalDate = date,
            totalTodayTasks = 2,
            completedTodayTasks = 1,
            totalSignalTasks = 1,
            completedSignalTasks = 1,
            loggedStudyMinutes = 30,
        ),
    )

    private fun superStreakDay(date: LocalDate) = DayClosureInput(
        activity = DailyActivitySnapshot(
            logicalDate = date,
            totalTodayTasks = 2,
            completedTodayTasks = 2,
            totalSignalTasks = 2,
            completedSignalTasks = 2,
            loggedStudyMinutes = 90,
        ),
    )

    private fun missedDay(date: LocalDate) = DayClosureInput(
        activity = DailyActivitySnapshot.empty(date),
    )

    private fun checkRoutine(
        id: String,
        streak: Int = 0,
        created: LocalDate = day1,
        awarded: Set<Int> = emptySet(),
    ) = Routine(
        id = id,
        title = "Routine $id",
        bucket = RoutineBucket.MORNING,
        mode = RoutineMode.CHECK,
        targetCount = 1,
        currentStreak = streak,
        longestStreak = streak,
        awardedMilestones = awarded,
        createdLogicalDate = created,
    )

    @Test
    fun `Day-0 brand-new account initializes lastActiveLogicalDate without streak loss or freeze consumption`() {
        val brandNew = StreakState(mainFreezeWallet = 2, routineFreezeWallet = 2, lastActiveLogicalDate = null)
        val result = RolloverEngine.settleUpTo(
            previousState = brandNew,
            routines = listOf(checkRoutine("r1", streak = 0, created = day1)),
            currentLogicalDate = day1,
        )

        assertThat(result.updatedStreakState.lastActiveLogicalDate).isEqualTo(day1)
        assertThat(result.updatedStreakState.currentMainStreak).isEqualTo(0)
        assertThat(result.updatedStreakState.mainFreezeWallet).isEqualTo(2)
        assertThat(result.updatedStreakState.routineFreezeWallet).isEqualTo(2)
        assertThat(result.processedDays).isEmpty()
        assertThat(result.clockRollbackDetected).isFalse()
    }

    @Test
    fun `same logical day is a strict no-op`() {
        val state = StreakState(currentMainStreak = 5, lastActiveLogicalDate = day1)
        val result = RolloverEngine.settleUpTo(state, emptyList(), day1)
        assertThat(result.updatedStreakState).isEqualTo(state)
        assertThat(result.processedDays).isEmpty()
    }

    @Test
    fun `device clock moving backwards triggers clockRollbackDetected without corrupting state`() {
        val state = StreakState(
            currentMainStreak = 14,
            mainFreezeWallet = 2,
            lastActiveLogicalDate = day1.plusDays(5),
        )
        val result = RolloverEngine.settleUpTo(state, emptyList(), day1.plusDays(2))

        assertThat(result.clockRollbackDetected).isTrue()
        assertThat(result.updatedStreakState).isEqualTo(state)
        assertThat(result.processedDays).isEmpty()
    }

    @Test
    fun `7 consecutive freeze-free Streak days earn +1 Main Freeze capped at 3`() {
        val history = (0L until 7L).associate { offset ->
            val d = day1.plusDays(offset)
            d to streakDay(d)
        }
        val start = StreakState(mainFreezeWallet = 0, lastActiveLogicalDate = day1)
        val result = RolloverEngine.settleUpTo(start, emptyList(), day1.plusDays(7), history)

        assertThat(result.updatedStreakState.currentMainStreak).isEqualTo(7)
        assertThat(result.updatedStreakState.longestMainStreak).isEqualTo(7)
        assertThat(result.updatedStreakState.mainFreezeWallet).isEqualTo(1)
        assertThat(result.updatedStreakState.consecutiveFreezeFreeStreakDays).isEqualTo(0)
        assertThat(result.totalMainFreezesEarned).isEqualTo(1)
    }

    @Test
    fun `Main Freeze wallet never exceeds hard cap of 3`() {
        val history = (0L until 7L).associate { offset ->
            val d = day1.plusDays(offset)
            d to superStreakDay(d)
        }
        val start = StreakState(mainFreezeWallet = 2, lastActiveLogicalDate = day1)
        val result = RolloverEngine.settleUpTo(start, emptyList(), day1.plusDays(7), history)

        assertThat(result.updatedStreakState.mainFreezeWallet).isEqualTo(3)
        assertThat(result.totalMainFreezesEarned).isEqualTo(1) // +2 capped from 2 -> 3
    }

    @Test
    fun `7 consecutive freeze-free Super Streak days earn +2 Main Freezes without double-awarding +1`() {
        val history = (0L until 7L).associate { offset ->
            val d = day1.plusDays(offset)
            d to superStreakDay(d)
        }
        val start = StreakState(mainFreezeWallet = 0, lastActiveLogicalDate = day1)
        val result = RolloverEngine.settleUpTo(start, emptyList(), day1.plusDays(7), history)

        assertThat(result.updatedStreakState.currentMainStreak).isEqualTo(7)
        assertThat(result.updatedStreakState.totalSuperStreakDays).isEqualTo(7)
        assertThat(result.updatedStreakState.mainFreezeWallet).isEqualTo(2) // +2, NOT +3!
        assertThat(result.updatedStreakState.consecutiveFreezeFreeSuperStreakDays).isEqualTo(0)
        assertThat(result.updatedStreakState.consecutiveFreezeFreeStreakDays).isEqualTo(0)
    }

    @Test
    fun `mixed 3 Streak + 7 Super Streak days award +1 on day 7 then +2 on day 10`() {
        val history = buildMap {
            for (i in 0L until 3L) put(day1.plusDays(i), streakDay(day1.plusDays(i)))
            for (i in 3L until 10L) put(day1.plusDays(i), superStreakDay(day1.plusDays(i)))
        }
        val start = StreakState(mainFreezeWallet = 0, lastActiveLogicalDate = day1)
        val result = RolloverEngine.settleUpTo(start, emptyList(), day1.plusDays(10), history)

        // Day 7 (index 6): 7 streak days -> +1 freeze (wallet = 1), superDays = 4
        // Day 10 (index 9): 7 consecutive super days -> +2 freezes (wallet = 3)
        assertThat(result.processedDays[6].mainFreezesEarned).isEqualTo(1)
        assertThat(result.processedDays[9].mainFreezesEarned).isEqualTo(2)
        assertThat(result.updatedStreakState.mainFreezeWallet).isEqualTo(3)
    }

    @Test
    fun `missed day with Main Freeze preserves streak and resets freeze-free counters`() {
        val start = StreakState(
            currentMainStreak = 12,
            longestMainStreak = 12,
            consecutiveFreezeFreeStreakDays = 6,
            consecutiveFreezeFreeSuperStreakDays = 4,
            mainFreezeWallet = 2,
            lastActiveLogicalDate = day1,
        )
        val result = RolloverEngine.settleUpTo(start, emptyList(), day1.plusDays(1), mapOf(day1 to missedDay(day1)))

        assertThat(result.updatedStreakState.currentMainStreak).isEqualTo(12)
        assertThat(result.updatedStreakState.mainFreezeWallet).isEqualTo(1)
        assertThat(result.updatedStreakState.consecutiveFreezeFreeStreakDays).isEqualTo(0)
        assertThat(result.updatedStreakState.consecutiveFreezeFreeSuperStreakDays).isEqualTo(0)
        assertThat(result.processedDays.single().mainOutcome).isEqualTo(MainDayOutcome.FROZEN)
    }

    @Test
    fun `missed day with empty Main Freeze wallet resets streak to 0 while preserving longestMainStreak`() {
        val start = StreakState(
            currentMainStreak = 20,
            longestMainStreak = 20,
            mainFreezeWallet = 0,
            lastActiveLogicalDate = day1,
        )
        val result = RolloverEngine.settleUpTo(start, emptyList(), day1.plusDays(1))

        assertThat(result.updatedStreakState.currentMainStreak).isEqualTo(0)
        assertThat(result.updatedStreakState.longestMainStreak).isEqualTo(20)
        assertThat(result.processedDays.single().mainOutcome).isEqualTo(MainDayOutcome.BROKEN)
    }

    @Test
    fun `Main Freeze is NEVER wasted when currentMainStreak is already 0`() {
        val start = StreakState(
            currentMainStreak = 0,
            mainFreezeWallet = 3,
            lastActiveLogicalDate = day1,
        )
        val result = RolloverEngine.settleUpTo(start, emptyList(), day1.plusDays(3))

        assertThat(result.updatedStreakState.mainFreezeWallet).isEqualTo(3)
        assertThat(result.totalMainFreezesConsumed).isEqualTo(0)
        assertThat(result.processedDays.all { it.mainOutcome == MainDayOutcome.INACTIVE }).isTrue()
    }

    @Test
    fun `multi-day absence of 4 days with 2 Main Freezes freezes days 1-2 breaks day 3 and leaves day 4 inactive`() {
        val start = StreakState(
            currentMainStreak = 10,
            longestMainStreak = 10,
            mainFreezeWallet = 2,
            lastActiveLogicalDate = day1,
        )
        val result = RolloverEngine.settleUpTo(start, emptyList(), day1.plusDays(4))

        assertThat(result.processedDays.map { it.mainOutcome }).containsExactly(
            MainDayOutcome.FROZEN,
            MainDayOutcome.FROZEN,
            MainDayOutcome.BROKEN,
            MainDayOutcome.INACTIVE,
        ).inOrder()
        assertThat(result.updatedStreakState.mainFreezeWallet).isEqualTo(0)
        assertThat(result.updatedStreakState.currentMainStreak).isEqualTo(0)
        assertThat(result.updatedStreakState.longestMainStreak).isEqualTo(10)
    }

    @Test
    fun `routine reaching 14d milestone emits +100 XP award and records awardedMilestones once`() {
        val routine = checkRoutine("r1", streak = 13, created = day1.minusDays(20))
        val history = mapOf(
            day1 to DayClosureInput(
                activity = DailyActivitySnapshot.empty(day1),
                routineLogsById = mapOf("r1" to RoutineDayLog("r1", day1, 1, 1)),
            ),
        )
        val result = RolloverEngine.settleUpTo(
            previousState = StreakState(lastActiveLogicalDate = day1),
            routines = listOf(routine),
            currentLogicalDate = day1.plusDays(1),
            historyByDate = history,
        )

        val updated = result.updatedRoutines.single()
        assertThat(updated.currentStreak).isEqualTo(14)
        assertThat(updated.awardedMilestones).containsExactly(14)
        assertThat(result.routineMilestonesAwarded).hasSize(1)
        assertThat(result.routineMilestonesAwarded.single().xpAmount).isEqualTo(100)
    }

    @Test
    fun `routine missed with scarce Routine Freeze saves higher-streak routine first`() {
        val low = checkRoutine("a_low", streak = 3, created = day1.minusDays(5))
        val high = checkRoutine("z_high", streak = 45, created = day1.minusDays(50))

        val result = RolloverEngine.settleUpTo(
            previousState = StreakState(routineFreezeWallet = 1, lastActiveLogicalDate = day1),
            routines = listOf(low, high),
            currentLogicalDate = day1.plusDays(1),
            historyByDate = mapOf(day1 to missedDay(day1)),
        )

        val byId = result.updatedRoutines.associateBy { it.id }
        assertThat(byId.getValue("z_high").currentStreak).isEqualTo(45) // Saved by freeze!
        assertThat(byId.getValue("a_low").currentStreak).isEqualTo(0)   // Reset because wallet emptied
        assertThat(result.updatedStreakState.routineFreezeWallet).isEqualTo(0)
        assertThat(result.totalRoutineFreezesConsumed).isEqualTo(1)
    }

    @Test
    fun `Routine Freeze is NEVER wasted on a 0-streak routine`() {
        val r0 = checkRoutine("r0", streak = 0, created = day1.minusDays(2))
        val result = RolloverEngine.settleUpTo(
            previousState = StreakState(routineFreezeWallet = 2, lastActiveLogicalDate = day1),
            routines = listOf(r0),
            currentLogicalDate = day1.plusDays(2),
        )

        assertThat(result.updatedStreakState.routineFreezeWallet).isEqualTo(2)
        assertThat(result.totalRoutineFreezesConsumed).isEqualTo(0)
    }

    @Test
    fun `routine created on day 3 is not penalized for days 1 and 2 during multi-day rollover`() {
        val futureRoutine = checkRoutine("new_r", streak = 0, created = day1.plusDays(2))
        val oldRoutine = checkRoutine("old_r", streak = 5, created = day1.minusDays(5))

        val history = (0L until 3L).associate { offset ->
            val d = day1.plusDays(offset)
            val logs = buildMap {
                put("old_r", RoutineDayLog("old_r", d, 1, 1))
                if (offset >= 2L) put("new_r", RoutineDayLog("new_r", d, 1, 1))
            }
            d to DayClosureInput(activity = DailyActivitySnapshot.empty(d), routineLogsById = logs)
        }

        val result = RolloverEngine.settleUpTo(
            previousState = StreakState(lastActiveLogicalDate = day1),
            routines = listOf(oldRoutine, futureRoutine),
            currentLogicalDate = day1.plusDays(3),
            historyByDate = history,
        )

        assertThat(result.updatedStreakState.consecutivePerfectRoutineDays).isEqualTo(3)
        assertThat(result.updatedStreakState.totalPerfectRoutineDays).isEqualTo(3)
        assertThat(result.updatedRoutines.first { it.id == "new_r" }.currentStreak).isEqualTo(1)
    }

    @Test
    fun `7 consecutive 100 percent routine days earn +1 Routine Freeze capped at 3`() {
        val r1 = checkRoutine("r1", streak = 0, created = day1)
        val r2 = checkRoutine("r2", streak = 0, created = day1)
        val history = (0L until 7L).associate { offset ->
            val d = day1.plusDays(offset)
            d to DayClosureInput(
                activity = DailyActivitySnapshot.empty(d),
                routineLogsById = mapOf(
                    "r1" to RoutineDayLog("r1", d, 1, 1),
                    "r2" to RoutineDayLog("r2", d, 1, 1),
                ),
            )
        }

        val result = RolloverEngine.settleUpTo(
            previousState = StreakState(routineFreezeWallet = 0, lastActiveLogicalDate = day1),
            routines = listOf(r1, r2),
            currentLogicalDate = day1.plusDays(7),
            historyByDate = history,
        )

        assertThat(result.updatedStreakState.routineFreezeWallet).isEqualTo(1)
        assertThat(result.updatedStreakState.consecutivePerfectRoutineDays).isEqualTo(0)
        assertThat(result.updatedStreakState.totalPerfectRoutineDays).isEqualTo(7)
    }

    @Test
    fun `yesterday rollover banner surfaces only unfinished tasks from yesterday`() {
        val yesterday = day1
        val today = day1.plusDays(1)
        val unfinished = TodayTask("u1", yesterday, "Unfinished Signal", TaskKind.SIGNAL, isCompleted = false)
        val done = TodayTask("d1", yesterday, "Done Signal", TaskKind.SIGNAL, isCompleted = true)

        val result = RolloverEngine.settleUpTo(
            previousState = StreakState(lastActiveLogicalDate = yesterday),
            routines = emptyList(),
            currentLogicalDate = today,
            historyByDate = mapOf(
                yesterday to DayClosureInput(
                    activity = DailyActivitySnapshot.empty(yesterday),
                    unfinishedTodayTasks = listOf(unfinished, done),
                ),
            ),
        )

        assertThat(result.shouldShowYesterdayBanner).isTrue()
        assertThat(result.yesterdayUnfinishedTasks).containsExactly(unfinished)
    }

    @Test
    fun `planMoveTasksToToday enforces Signal 3-slot cap and supports downgrade to Noise`() {
        val yesterday = day1
        val today = day1.plusDays(1)
        val existingToday = listOf(
            TodayTask("t1", today, "S1", TaskKind.SIGNAL, isCompleted = true),
            TodayTask("t2", today, "S2", TaskKind.SIGNAL, isCompleted = false),
        )
        val selectedFromYesterday = listOf(
            TodayTask("y1", yesterday, "YSignal 1", TaskKind.SIGNAL, isCompleted = false),
            TodayTask("y2", yesterday, "YSignal 2", TaskKind.SIGNAL, isCompleted = false),
            TodayTask("y3", yesterday, "YNoise 1", TaskKind.NOISE, isCompleted = false),
        )

        // Strict mode: y1 fits slot 3/3, y2 is blocked, y3 (Noise) moves cleanly
        val strictPlan = RolloverEngine.planMoveTasksToToday(
            selectedTasks = selectedFromYesterday,
            existingTodayTasks = existingToday,
            targetLogicalDate = today,
            downgradeOverflowSignalsToNoise = false,
        )
        assertThat(strictPlan.movedTasks.map { it.id }).containsExactly("y1", "y3")
        assertThat(strictPlan.blockedSignalTasks.map { it.id }).containsExactly("y2")

        // Downgrade mode: y2 moves as NOISE
        val downgradePlan = RolloverEngine.planMoveTasksToToday(
            selectedTasks = selectedFromYesterday,
            existingTodayTasks = existingToday,
            targetLogicalDate = today,
            downgradeOverflowSignalsToNoise = true,
        )
        assertThat(downgradePlan.blockedSignalTasks).isEmpty()
        assertThat(downgradePlan.movedTasks.first { it.id == "y2" }.kind).isEqualTo(TaskKind.NOISE)
    }
}

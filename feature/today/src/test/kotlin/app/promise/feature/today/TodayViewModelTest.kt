package app.promise.feature.today

import app.promise.core.data.repository.AddTodayTaskResult
import app.promise.core.data.repository.DeleteTodayTaskResult
import app.promise.core.data.repository.GamificationFeedback
import app.promise.core.data.repository.RoutineRepository
import app.promise.core.data.repository.RoutineWithTodayLog
import app.promise.core.data.repository.TodayRepository
import app.promise.core.data.repository.TodaySnapshot
import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.model.Routine
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineDayLog
import app.promise.core.domain.model.RoutineMode
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TaskOrigin
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.rollover.RolloverEngine
import app.promise.core.domain.rollover.RolloverResult
import app.promise.core.domain.rollover.RolloverTasksPlan
import app.promise.core.domain.signal.ConvertTaskKindResult
import app.promise.core.domain.signal.SignalCapDecision
import app.promise.core.domain.signal.SignalCapEngine
import app.promise.core.domain.streak.DailyActivitySnapshot
import app.promise.core.domain.streak.StreakEngine
import app.promise.core.domain.time.DayClock
import app.promise.core.domain.xp.XpEconomy
import app.promise.core.domain.xp.XpEvent
import app.promise.core.domain.xp.XpLedger
import app.promise.core.domain.xp.XpSource
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val today = LocalDate.of(2026, 12, 27)
    private lateinit var fakeTodayRepo: FakeTodayRepository
    private lateinit var fakeRoutineRepo: FakeRoutineRepository
    private lateinit var clock: DayClock

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        clock = object : DayClock {
            override fun nowInstant(): Instant = Instant.parse("2026-12-27T10:00:00Z")
            override fun zoneId(): ZoneId = ZoneId.of("UTC")
        }
        fakeTodayRepo = FakeTodayRepository(today)
        fakeRoutineRepo = FakeRoutineRepository(today)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.createStartedViewModel(): TodayViewModel {
        val vm = TodayViewModel(fakeTodayRepo, fakeRoutineRepo, clock)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return vm
    }

    @Test
    fun `initial load settles rollover and renders Day-1 empty Today state`() = runTest {
        val vm = createStartedViewModel()
        val state = vm.uiState.value

        assertThat(state.isLoading).isFalse()
        assertThat(state.signalTasks).isEmpty()
        assertThat(state.noiseTasks).isEmpty()
        assertThat(state.occupiedSignalSlots).isEqualTo(0)
        assertThat(state.flameHero.headline).isEqualTo("Ignite Today")
        assertThat(state.showYesterdayBanner).isFalse()
    }

    @Test
    fun `completing 3 Signals keeps 3_3 occupied and attempting a 4th opens SignalSlotsFull modal`() = runTest {
        val vm = createStartedViewModel()

        listOf("S1", "S2", "S3").forEach { title ->
            vm.onIntent(TodayIntent.OpenAddTask(TaskKind.SIGNAL))
            vm.onIntent(TodayIntent.UpdateDraftTitle(title))
            vm.onIntent(TodayIntent.SubmitNewTask)
            advanceUntilIdle()
        }

        // Complete all 3 Signals -> +240 XP, still 3/3 slots occupied!
        vm.uiState.value.signalTasks.forEach { task ->
            vm.onIntent(TodayIntent.ToggleTask(task.id))
            advanceUntilIdle()
        }
        assertThat(vm.uiState.value.totalXp).isEqualTo(240)
        assertThat(vm.uiState.value.occupiedSignalSlots).isEqualTo(3)

        // Attempt 4th Signal -> opens SignalSlotsFull modal directly
        vm.onIntent(TodayIntent.OpenAddTask(TaskKind.SIGNAL))
        advanceUntilIdle()
        assertThat(vm.uiState.value.activeModal).isInstanceOf(TodayModal.SignalSlotsFull::class.java)
    }

    @Test
    fun `SignalSlotsFull modal allows adding pending task as Noise OR deleting a completed Signal with XP revocation`() = runTest {
        val vm = createStartedViewModel()

        // Fill 3/3 Signal slots and complete Signal #1
        listOf("S1", "S2", "S3").forEach { title ->
            fakeTodayRepo.addTask(today, title, TaskKind.SIGNAL)
        }
        advanceUntilIdle()
        val s1 = vm.uiState.value.signalTasks.first { it.title == "S1" }
        vm.onIntent(TodayIntent.ToggleTask(s1.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.totalXp).isEqualTo(80)

        // Open Add Noise sheet, switch toggle to Signal, type "S4", submit -> triggers SignalSlotsFull("S4")
        vm.onIntent(TodayIntent.OpenAddTask(TaskKind.NOISE))
        vm.onIntent(TodayIntent.SelectDraftKind(TaskKind.SIGNAL))
        vm.onIntent(TodayIntent.UpdateDraftTitle("S4"))
        vm.onIntent(TodayIntent.SubmitNewTask)
        advanceUntilIdle()

        val fullModal = vm.uiState.value.activeModal as TodayModal.SignalSlotsFull
        assertThat(fullModal.pendingTitle).isEqualTo("S4")

        // Replace completed S1 with S4 -> revokes -80 XP, frees slot, inserts S4!
        vm.onIntent(TodayIntent.DeleteSignalAndReplace(s1.id, "S4"))
        advanceUntilIdle()

        assertThat(vm.uiState.value.activeModal).isEqualTo(TodayModal.None)
        assertThat(vm.uiState.value.totalXp).isEqualTo(0)
        assertThat(vm.uiState.value.signalTasks.map { it.title }).contains("S4")
        assertThat(vm.uiState.value.signalTasks.map { it.title }).doesNotContain("S1")
        assertThat(vm.uiState.value.toast?.tone).isEqualTo(TodayToastTone.REVOKED)
    }

    @Test
    fun `AddPendingAsNoise inside SignalSlotsFull adds task to Noise list`() = runTest {
        val vm = createStartedViewModel()
        listOf("S1", "S2", "S3").forEach { fakeTodayRepo.addTask(today, it, TaskKind.SIGNAL) }
        advanceUntilIdle()

        vm.onIntent(TodayIntent.AddPendingAsNoise("Quick errands"))
        advanceUntilIdle()

        assertThat(vm.uiState.value.noiseTasks.map { it.title }).containsExactly("Quick errands")
        assertThat(vm.uiState.value.activeModal).isEqualTo(TodayModal.None)
    }

    @Test
    fun `converting Noise to Signal when 3_3 full opens SignalSlotsFull and replacing promotes Noise`() = runTest {
        val vm = createStartedViewModel()
        listOf("S1", "S2", "S3").forEach { fakeTodayRepo.addTask(today, it, TaskKind.SIGNAL) }
        val noise = (fakeTodayRepo.addTask(today, "Upgrade Me", TaskKind.NOISE) as AddTodayTaskResult.Added).task
        advanceUntilIdle()

        vm.onIntent(TodayIntent.ConvertTaskKind(noise.id, TaskKind.SIGNAL))
        advanceUntilIdle()

        val modal = vm.uiState.value.activeModal as TodayModal.SignalSlotsFull
        assertThat(modal.pendingConvertTaskId).isEqualTo(noise.id)

        val s3 = vm.uiState.value.signalTasks.first { it.title == "S3" }
        vm.onIntent(TodayIntent.DeleteSignalAndReplace(s3.id, ""))
        advanceUntilIdle()

        assertThat(vm.uiState.value.signalTasks.map { it.title }).contains("Upgrade Me")
        assertThat(vm.uiState.value.noiseTasks).isEmpty()
    }

    @Test
    fun `Living Flame Hero upgrades cleanly from NONE to STREAK to SUPER_STREAK`() = runTest {
        val vm = createStartedViewModel()
        val s1 = (fakeTodayRepo.addTask(today, "Deep Study", TaskKind.SIGNAL) as AddTodayTaskResult.Added).task
        val s2 = (fakeTodayRepo.addTask(today, "Write Spec", TaskKind.SIGNAL) as AddTodayTaskResult.Added).task
        advanceUntilIdle()

        // 1 Signal + 30m study -> Normal STREAK
        vm.onIntent(TodayIntent.ToggleTask(s1.id))
        fakeTodayRepo.setStudyMinutes(30)
        advanceUntilIdle()
        assertThat(vm.uiState.value.flameHero.tier).isEqualTo(DailyStreakTier.STREAK)
        assertThat(vm.uiState.value.flameHero.headline).contains("1-Day Streak")

        // 2/2 Signals + 90m study -> SUPER_STREAK (+50% XP)
        fakeTodayRepo.setStudyMinutes(90)
        vm.onIntent(TodayIntent.ToggleTask(s2.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.flameHero.tier).isEqualTo(DailyStreakTier.SUPER_STREAK)
        assertThat(vm.uiState.value.flameHero.trailingStat).isEqualTo("+50% XP")
        assertThat(vm.uiState.value.flameHero.progress).isEqualTo(1f)
    }

    @Test
    fun `yesterday rollover banner surfaces unfinished tasks and moves them while enforcing Signal cap`() = runTest {
        val yesterday = today.minusDays(1)
        fakeTodayRepo.pendingRolloverYesterdayTasks = listOf(
            TodayTask("y1", yesterday, "Carryover Signal", TaskKind.SIGNAL),
            TodayTask("y2", yesterday, "Carryover Noise", TaskKind.NOISE),
        )

        val vm = createStartedViewModel()
        assertThat(vm.uiState.value.showYesterdayBanner).isTrue()
        assertThat(vm.uiState.value.yesterdayUnfinishedTasks).hasSize(2)

        vm.onIntent(TodayIntent.OpenRolloverReview)
        advanceUntilIdle()
        assertThat(vm.uiState.value.activeModal).isInstanceOf(TodayModal.RolloverReview::class.java)

        vm.onIntent(TodayIntent.ConfirmRolloverMove(downgradeOverflowToNoise = false))
        advanceUntilIdle()

        assertThat(vm.uiState.value.showYesterdayBanner).isFalse()
        assertThat(vm.uiState.value.signalTasks.map { it.title }).containsExactly("Carryover Signal")
        assertThat(vm.uiState.value.noiseTasks.map { it.title }).containsExactly("Carryover Noise")
    }

    @Test
    fun `tapping a Routine chip updates live completion state on Today`() = runTest {
        val routine = fakeRoutineRepo.createRoutine("Hydrate", RoutineBucket.MORNING, RoutineMode.COUNTER, 2)
        val vm = createStartedViewModel()

        vm.onIntent(TodayIntent.TapRoutine(routine.id))
        advanceUntilIdle()
        val afterOne = vm.uiState.value.allTodayRoutines.single()
        assertThat(afterOne.log.currentCount).isEqualTo(1)
        assertThat(afterOne.isCompletedToday).isFalse()

        vm.onIntent(TodayIntent.TapRoutine(routine.id))
        advanceUntilIdle()
        val afterTwo = vm.uiState.value.allTodayRoutines.single()
        assertThat(afterTwo.log.currentCount).isEqualTo(2)
        assertThat(afterTwo.isCompletedToday).isTrue()
    }
}

private class FakeTodayRepository(private val today: LocalDate) : TodayRepository {
    private val tasks = MutableStateFlow<List<TodayTask>>(emptyList())
    private val studyMinutes = MutableStateFlow(0)
    private val ledger = MutableStateFlow<List<XpEvent>>(emptyList())
    private var seq = 0
    var pendingRolloverYesterdayTasks: List<TodayTask> = emptyList()

    fun setStudyMinutes(minutes: Int) { studyMinutes.value = minutes }

    override fun observeTodaySnapshot(logicalDate: LocalDate): Flow<TodaySnapshot> =
        combine(tasks, studyMinutes, ledger) { taskList, mins, events ->
            val dayTasks = taskList.filter { it.logicalDate == logicalDate }
            val snap = DailyActivitySnapshot.from(logicalDate, dayTasks, mins)
            val eval = StreakEngine.evaluate(snap)
            TodaySnapshot(
                logicalDate = logicalDate,
                tasks = dayTasks,
                loggedStudyMinutes = mins,
                occupiedSignalSlots = SignalCapEngine.occupiedSignalSlots(dayTasks, logicalDate),
                remainingSignalSlots = SignalCapEngine.remainingSignalSlots(dayTasks, logicalDate),
                streakEvaluation = eval,
                displayedMainStreak = StreakEngine.displayedMainStreak(0, eval.tier),
                streakState = StreakState(lastActiveLogicalDate = logicalDate),
                totalXp = XpLedger.totalXp(events),
                activeBooster = null,
            )
        }

    override suspend fun addTask(
        logicalDate: LocalDate,
        title: String,
        kind: TaskKind,
        origin: TaskOrigin,
        sourceId: String?,
    ): AddTodayTaskResult {
        val decision = SignalCapEngine.canAddTask(tasks.value, logicalDate, kind)
        if (decision is SignalCapDecision.SlotsFull) {
            return AddTodayTaskResult.SignalSlotsFull(decision.occupiedSlots, decision.maxSlots)
        }
        val created = TodayTask("t_${++seq}", logicalDate, title.trim(), kind, origin, sourceId)
        tasks.value = tasks.value + created
        return AddTodayTaskResult.Added(created)
    }

    override suspend fun toggleTaskCompletion(taskId: String): GamificationFeedback {
        val current = tasks.value.firstOrNull { it.id == taskId } ?: return GamificationFeedback.EMPTY
        val toggled = current.copy(isCompleted = !current.isCompleted)
        tasks.value = tasks.value.map { if (it.id == taskId) toggled else it }

        val prevTotal = XpLedger.totalXp(ledger.value)
        val isSuper = StreakEngine.evaluate(
            DailyActivitySnapshot.from(toggled.logicalDate, tasks.value, studyMinutes.value),
        ).isSuperStreakQualified

        val ref = SignalCapEngine.xpReferenceFor(toggled)
        val newEvents = if (toggled.isCompleted) {
            val source = if (toggled.kind == TaskKind.SIGNAL) XpSource.SIGNAL_TASK else XpSource.NOISE_TASK
            XpLedger.planEarn(ledger.value, toggled.logicalDate, ++seq * 100L, source, ref, XpEconomy.taskBaseXp(toggled.kind), null, isSuper)
        } else {
            XpLedger.planRevoke(ledger.value, ref, ++seq * 100L, isSuper)
        }
        ledger.value = ledger.value + newEvents
        val newTotal = XpLedger.totalXp(ledger.value)
        return GamificationFeedback(xpDelta = newTotal - prevTotal, newTotalXp = newTotal)
    }

    override suspend fun deleteTask(taskId: String): DeleteTodayTaskResult? {
        val prevTotal = XpLedger.totalXp(ledger.value)
        val plan = SignalCapEngine.planDeleteTask(
            tasksForDay = tasks.value,
            taskId = taskId,
            existingLedger = ledger.value,
            timestampEpochMs = ++seq * 100L,
            isSuperStreakAfterDelete = { remaining ->
                StreakEngine.evaluate(DailyActivitySnapshot.from(today, remaining, studyMinutes.value)).isSuperStreakQualified
            },
        ) ?: return null
        tasks.value = plan.remainingTasksForDay
        ledger.value = ledger.value + plan.ledgerEventsToAppend
        val newTotal = XpLedger.totalXp(ledger.value)
        return DeleteTodayTaskResult(
            removedTask = plan.removedTask,
            freedSignalSlot = plan.freedSignalSlot,
            feedback = GamificationFeedback(xpDelta = newTotal - prevTotal, newTotalXp = newTotal),
        )
    }

    override suspend fun convertTaskKind(taskId: String, targetKind: TaskKind): ConvertTaskKindResult {
        val res = SignalCapEngine.planConvertKind(
            tasksForDay = tasks.value,
            taskId = taskId,
            targetKind = targetKind,
            existingLedger = ledger.value,
            timestampEpochMs = ++seq * 100L,
            isSuperStreakAfterConvert = { updated ->
                StreakEngine.evaluate(DailyActivitySnapshot.from(today, updated, studyMinutes.value)).isSuperStreakQualified
            },
        )
        if (res is ConvertTaskKindResult.Converted) {
            tasks.value = res.updatedTasksForDay
            ledger.value = ledger.value + res.ledgerEventsToAppend
        }
        return res
    }

    override suspend fun runLazyRolloverIfNeeded(): RolloverResult = RolloverResult(
        updatedStreakState = StreakState(lastActiveLogicalDate = today),
        updatedRoutines = emptyList(),
        processedDays = emptyList(),
        routineMilestonesAwarded = emptyList(),
        yesterdayUnfinishedTasks = pendingRolloverYesterdayTasks,
    )

    override suspend fun moveYesterdayTasksToToday(
        taskIds: List<String>,
        downgradeOverflowSignalsToNoise: Boolean,
    ): RolloverTasksPlan {
        val selected = pendingRolloverYesterdayTasks.filter { it.id in taskIds }
        val plan = RolloverEngine.planMoveTasksToToday(selected, tasks.value, today, downgradeOverflowSignalsToNoise)
        tasks.value = plan.resultingTodayTasks
        pendingRolloverYesterdayTasks = pendingRolloverYesterdayTasks.filterNot { y ->
            plan.movedTasks.any { it.id == y.id }
        }
        return plan
    }
}

private class FakeRoutineRepository(private val today: LocalDate) : RoutineRepository {
    private val routines = MutableStateFlow<List<Routine>>(emptyList())
    private val logs = MutableStateFlow<Map<String, RoutineDayLog>>(emptyMap())
    private var seq = 0

    override fun observeRoutinesForDate(logicalDate: LocalDate): Flow<List<RoutineWithTodayLog>> =
        combine(routines, logs) { list, logMap ->
            list.map { r ->
                val log = logMap[r.id] ?: RoutineDayLog(r.id, logicalDate, 0, r.targetCount)
                RoutineWithTodayLog(r, log, if (log.isCompleted) r.currentStreak + 1 else r.currentStreak)
            }
        }

    override fun observeRoutineFreezeSummary(): Flow<app.promise.core.data.repository.RoutineFreezeSummary> =
        MutableStateFlow(app.promise.core.data.repository.RoutineFreezeSummary())

    override suspend fun createRoutine(
        title: String,
        bucket: RoutineBucket,
        mode: RoutineMode,
        targetCount: Int,
    ): Routine {
        val r = Routine("r_${++seq}", title, bucket, mode, targetCount, createdLogicalDate = today)
        routines.value = routines.value + r
        return r
    }

    override suspend fun updateRoutine(routineId: String, title: String, bucket: RoutineBucket, targetCount: Int) = Unit
    override suspend fun deleteRoutine(routineId: String) = Unit

    override suspend fun tapRoutine(routineId: String, logicalDate: LocalDate): GamificationFeedback {
        val r = routines.value.firstOrNull { it.id == routineId } ?: return GamificationFeedback.EMPTY
        val current = logs.value[routineId]
        val nextCount = if (r.mode == RoutineMode.CHECK) {
            if ((current?.currentCount ?: 0) >= 1) 0 else 1
        } else {
            ((current?.currentCount ?: 0) + 1).coerceAtMost(r.targetCount)
        }
        logs.value = logs.value + (routineId to RoutineDayLog(routineId, logicalDate, nextCount, r.targetCount))
        return GamificationFeedback.EMPTY
    }

    override suspend fun decrementCounter(routineId: String, logicalDate: LocalDate): GamificationFeedback =
        GamificationFeedback.EMPTY
}

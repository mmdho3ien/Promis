package app.promise.feature.routines

import app.promise.core.data.repository.GamificationFeedback
import app.promise.core.data.repository.RoutineFreezeSummary
import app.promise.core.data.repository.RoutineRepository
import app.promise.core.data.repository.RoutineWithTodayLog
import app.promise.core.domain.model.Routine
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineDayLog
import app.promise.core.domain.model.RoutineMode
import app.promise.core.domain.routine.RoutineEngine
import app.promise.core.domain.time.DayClock
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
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
class RoutinesViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val today = LocalDate.of(2026, 12, 27)
    private var currentInstant = Instant.parse("2026-12-27T09:00:00Z")
    private lateinit var fakeRepo: FakeRoutinesManagerRepository
    private lateinit var clock: DayClock

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        currentInstant = Instant.parse("2026-12-27T09:00:00Z")
        clock = object : DayClock {
            override fun nowInstant(): Instant = currentInstant
            override fun zoneId(): ZoneId = ZoneId.of("UTC")
        }
        fakeRepo = FakeRoutinesManagerRepository(today)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.createStartedVm(): RoutinesViewModel {
        val vm = RoutinesViewModel(fakeRepo, clock)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return vm
    }

    @Test
    fun `initial state shows empty routines and live Shared Routine Freeze Wallet summary`() = runTest {
        fakeRepo.freezeSummary.value = RoutineFreezeSummary(
            routineFreezeWallet = 2,
            consecutivePerfectRoutineDays = 5,
        )
        val vm = createStartedVm()
        val state = vm.uiState.value

        assertThat(state.isLoading).isFalse()
        assertThat(state.isEmpty).isTrue()
        assertThat(state.freezeSummary.routineFreezeWallet).isEqualTo(2)
        assertThat(state.freezeSummary.consecutivePerfectRoutineDays).isEqualTo(5)
    }

    @Test
    fun `creating CHECK and COUNTER routines validates empty title and groups by bucket`() = runTest {
        val vm = createStartedVm()

        // Blank title rejected cleanly
        vm.onIntent(RoutinesIntent.OpenCreate(RoutineBucket.MORNING))
        vm.onIntent(RoutinesIntent.SubmitEditor)
        advanceUntilIdle()
        val errEditor = vm.uiState.value.activeModal as RoutinesModal.Editor
        assertThat(errEditor.validationError).isNotNull()

        // Valid Morning CHECK routine
        vm.onIntent(RoutinesIntent.UpdateDraftTitle("Stretch"))
        vm.onIntent(RoutinesIntent.SubmitEditor)
        advanceUntilIdle()

        // Valid Day COUNTER routine (target = 4)
        vm.onIntent(RoutinesIntent.OpenCreate(RoutineBucket.DAY))
        vm.onIntent(RoutinesIntent.UpdateDraftTitle("Drink Water"))
        vm.onIntent(RoutinesIntent.SelectDraftMode(RoutineMode.COUNTER))
        vm.onIntent(RoutinesIntent.SelectDraftTargetCount(4))
        vm.onIntent(RoutinesIntent.SubmitEditor)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertThat(state.activeModal).isEqualTo(RoutinesModal.None)
        assertThat(state.totalActiveCount).isEqualTo(2)
        assertThat(state.routinesByBucket[RoutineBucket.MORNING]?.map { it.routine.title }).containsExactly("Stretch")
        assertThat(state.routinesByBucket[RoutineBucket.DAY]?.single()?.routine?.targetCount).isEqualTo(4)
    }

    @Test
    fun `tapping CHECK and COUNTER routines updates live mini-streaks isPerfectToday and Actions modal`() = runTest {
        val check = fakeRepo.createRoutine("Meditate", RoutineBucket.MORNING, RoutineMode.CHECK, 1)
        val counter = fakeRepo.createRoutine("Water", RoutineBucket.DAY, RoutineMode.COUNTER, 2)
        val vm = createStartedVm()

        // Complete Check routine -> displayedStreak becomes 1, not yet perfect today
        vm.onIntent(RoutinesIntent.TapRoutine(check.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.completedTodayCount).isEqualTo(1)
        assertThat(vm.uiState.value.isPerfectToday).isFalse()

        // Open Actions modal for Counter and tap +1 twice -> modal stays live-synced & reaches 100%
        val counterItem = vm.uiState.value.routinesByBucket[RoutineBucket.DAY]!!.single()
        vm.onIntent(RoutinesIntent.OpenActions(counterItem))
        advanceUntilIdle()

        vm.onIntent(RoutinesIntent.TapRoutine(counter.id))
        vm.onIntent(RoutinesIntent.TapRoutine(counter.id))
        advanceUntilIdle()

        assertThat(vm.uiState.value.isPerfectToday).isTrue()
        val syncedActions = vm.uiState.value.activeModal as RoutinesModal.Actions
        assertThat(syncedActions.item.log.currentCount).isEqualTo(2)
        assertThat(syncedActions.item.displayedStreak).isEqualTo(1)

        // Decrement back to 1 -> no longer perfect today
        vm.onIntent(RoutinesIntent.DecrementCounter(counter.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.isPerfectToday).isFalse()
        assertThat((vm.uiState.value.activeModal as RoutinesModal.Actions).item.log.currentCount).isEqualTo(1)
    }

    @Test
    fun `hitting 14-day milestone emits MILESTONE_XP toast`() = runTest {
        val r = fakeRepo.createRoutine("Journal", RoutineBucket.NIGHT, RoutineMode.CHECK, 1)
        fakeRepo.nextTapFeedback = GamificationFeedback(xpDelta = 100, newTotalXp = 100)
        val vm = createStartedVm()

        vm.onIntent(RoutinesIntent.TapRoutine(r.id))
        advanceUntilIdle()

        assertThat(vm.uiState.value.toast?.tone).isEqualTo(RoutinesToastTone.MILESTONE_XP)
        assertThat(vm.uiState.value.toast?.message).contains("+100 XP")
    }

    @Test
    fun `editing and deleting a routine persists changes and closes modal`() = runTest {
        fakeRepo.createRoutine("Old Name", RoutineBucket.MORNING, RoutineMode.COUNTER, 3)
        val vm = createStartedVm()
        val item = vm.uiState.value.routinesByBucket[RoutineBucket.MORNING]!!.single()

        vm.onIntent(RoutinesIntent.OpenEdit(item))
        vm.onIntent(RoutinesIntent.UpdateDraftTitle("Hydrate"))
        vm.onIntent(RoutinesIntent.SelectDraftBucket(RoutineBucket.NIGHT))
        vm.onIntent(RoutinesIntent.SelectDraftTargetCount(6))
        vm.onIntent(RoutinesIntent.SubmitEditor)
        advanceUntilIdle()

        val updated = vm.uiState.value.routinesByBucket[RoutineBucket.NIGHT]!!.single().routine
        assertThat(updated.title).isEqualTo("Hydrate")
        assertThat(updated.targetCount).isEqualTo(6)

        vm.onIntent(RoutinesIntent.DeleteRoutine(updated.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.isEmpty).isTrue()
        assertThat(vm.uiState.value.activeModal).isEqualTo(RoutinesModal.None)
    }

    @Test
    fun `RefreshDate updates logical date after 4 AM rollover`() = runTest {
        val vm = createStartedVm()
        assertThat(vm.uiState.value.logicalDate).isEqualTo(LocalDate.of(2026, 12, 27))

        currentInstant = Instant.parse("2026-12-28T05:00:00Z")
        vm.onIntent(RoutinesIntent.RefreshDate)
        advanceUntilIdle()

        assertThat(vm.uiState.value.logicalDate).isEqualTo(LocalDate.of(2026, 12, 28))
    }
}

private class FakeRoutinesManagerRepository(private val today: LocalDate) : RoutineRepository {
    private val routines = MutableStateFlow<List<Routine>>(emptyList())
    private val logs = MutableStateFlow<Map<String, RoutineDayLog>>(emptyMap())
    val freezeSummary = MutableStateFlow(RoutineFreezeSummary())
    var nextTapFeedback: GamificationFeedback = GamificationFeedback.EMPTY
    private var seq = 0

    override fun observeRoutinesForDate(logicalDate: LocalDate): Flow<List<RoutineWithTodayLog>> =
        combine(routines, logs) { list, logMap ->
            list.map { r ->
                val log = logMap[r.id] ?: RoutineDayLog(r.id, logicalDate, 0, r.targetCount)
                RoutineWithTodayLog(r, log, RoutineEngine.displayedStreak(r, log))
            }
        }

    override fun observeRoutineFreezeSummary(): Flow<RoutineFreezeSummary> = freezeSummary

    override suspend fun createRoutine(
        title: String,
        bucket: RoutineBucket,
        mode: RoutineMode,
        targetCount: Int,
    ): Routine {
        val r = Routine("rt_${++seq}", title.trim(), bucket, mode, targetCount, createdLogicalDate = today)
        routines.value = routines.value + r
        return r
    }

    override suspend fun updateRoutine(routineId: String, title: String, bucket: RoutineBucket, targetCount: Int) {
        routines.value = routines.value.map { r ->
            if (r.id == routineId) r.copy(title = title.trim(), bucket = bucket, targetCount = targetCount) else r
        }
    }

    override suspend fun deleteRoutine(routineId: String) {
        routines.value = routines.value.filterNot { it.id == routineId }
    }

    override suspend fun tapRoutine(routineId: String, logicalDate: LocalDate): GamificationFeedback {
        val r = routines.value.firstOrNull { it.id == routineId } ?: return GamificationFeedback.EMPTY
        val updated = RoutineEngine.tapRoutine(r, logs.value[routineId], logicalDate)
        logs.value = logs.value + (routineId to updated)
        val fb = nextTapFeedback
        nextTapFeedback = GamificationFeedback.EMPTY
        return fb
    }

    override suspend fun decrementCounter(routineId: String, logicalDate: LocalDate): GamificationFeedback {
        val r = routines.value.firstOrNull { it.id == routineId } ?: return GamificationFeedback.EMPTY
        val updated = RoutineEngine.decrementCounter(r, logs.value[routineId], logicalDate)
        logs.value = logs.value + (routineId to updated)
        return GamificationFeedback.EMPTY
    }
}

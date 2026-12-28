package app.promise.feature.progress

import app.promise.core.data.repository.OpenChestOutcome
import app.promise.core.data.repository.ProgressOverview
import app.promise.core.data.repository.ProgressRepository
import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.achievement.AchievementEngine
import app.promise.core.domain.achievement.AchievementStats
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.model.XpBooster
import app.promise.core.domain.quest.ActiveWeeklyQuest
import app.promise.core.domain.quest.ChestOpenResult
import app.promise.core.domain.quest.ChestReward
import app.promise.core.domain.quest.QuestEngine
import app.promise.core.domain.quest.QuestRerollResult
import app.promise.core.domain.quest.QuestTemplate
import app.promise.core.domain.quest.QuestTier
import app.promise.core.domain.quest.WeeklyQuestCycle
import app.promise.core.domain.rank.RankLadder
import app.promise.core.domain.rank.RankTier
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
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private var currentInstant = Instant.parse("2026-12-27T10:00:00Z")
    private val today = LocalDate.of(2026, 12, 27)
    private lateinit var clock: DayClock
    private lateinit var fakeRepo: FakeProgressRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        currentInstant = Instant.parse("2026-12-27T10:00:00Z")
        clock = object : DayClock {
            override fun nowInstant(): Instant = currentInstant
            override fun zoneId(): ZoneId = ZoneId.of("UTC")
        }
        fakeRepo = FakeProgressRepository(clock)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.createStartedVm(): ProgressViewModel {
        val vm = ProgressViewModel(fakeRepo, clock)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return vm
    }

    @Test
    fun `initial load calls ensureWeeklyQuestsReady and renders Day-1 Novice with all 8 achievements`() = runTest {
        val vm = createStartedVm()
        val state = vm.uiState.value

        assertThat(fakeRepo.ensureCalls).isEqualTo(1)
        assertThat(state.isLoading).isFalse()
        assertThat(state.overview?.rankProgress?.currentRank).isEqualTo(RankTier.NOVICE)
        assertThat(state.overview?.achievements).hasSize(8)
        assertThat(state.overview?.weeklyQuestCycle).isNotNull()
        assertThat(state.totalAchievementLevelsUnlocked).isEqualTo(0)
        assertThat(state.activeBoosterRemainingLabel).isNull()
    }

    @Test
    fun `displays active 2x XP booster remaining time and Freeze wallets accurately`() = runTest {
        val nowMs = currentInstant.toEpochMilli()
        fakeRepo.streakState.value = StreakState(mainFreezeWallet = 2, routineFreezeWallet = 3)
        fakeRepo.booster.value = XpBooster(
            grantedAtEpochMs = nowMs - 60_000L,
            expiresAtEpochMs = nowMs + (3L * 60L + 25L) * 60_000L,
        )
        fakeRepo.totalXp.value = 4_820

        val vm = createStartedVm()
        val state = vm.uiState.value

        assertThat(state.overview?.rankProgress?.currentRank).isEqualTo(RankTier.STRIKER)
        assertThat(state.overview?.streakState?.mainFreezeWallet).isEqualTo(2)
        assertThat(state.overview?.streakState?.routineFreezeWallet).isEqualTo(3)
        assertThat(state.activeBoosterRemainingLabel).isEqualTo("2x XP Booster · 3h 25m left")
    }

    @Test
    fun `rerolling an uncompleted weekly quest swaps template and enforces 1x weekly limit`() = runTest {
        val vm = createStartedVm()
        val initialBronze = vm.uiState.value.overview!!.weeklyQuestCycle!!.bronze.template

        vm.onIntent(ProgressIntent.OpenRerollQuest(QuestTier.BRONZE))
        advanceUntilIdle()
        assertThat(vm.uiState.value.activeModal).isInstanceOf(ProgressModal.ConfirmReroll::class.java)

        vm.onIntent(ProgressIntent.ConfirmRerollQuest(QuestTier.BRONZE))
        advanceUntilIdle()

        val updatedCycle = vm.uiState.value.overview!!.weeklyQuestCycle!!
        assertThat(updatedCycle.rerollUsed).isTrue()
        assertThat(updatedCycle.bronze.template).isNotEqualTo(initialBronze)
        assertThat(vm.uiState.value.activeModal).isEqualTo(ProgressModal.None)

        // Second reroll attempt warns cleanly without opening modal
        vm.onIntent(ProgressIntent.OpenRerollQuest(QuestTier.SILVER))
        advanceUntilIdle()
        assertThat(vm.uiState.value.activeModal).isEqualTo(ProgressModal.None)
        assertThat(vm.uiState.value.toast?.tone).isEqualTo(ProgressToastTone.WARNING)
        assertThat(vm.uiState.value.toast?.message).contains("already used")
    }

    @Test
    fun `opening Weekly Reward Chest unlocks reward and updates cycle`() = runTest {
        val sat = clock.questWeekAnchorForDate(today)
        fakeRepo.cycle.value = WeeklyQuestCycle(
            weekAnchorSaturday = sat,
            bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_SIGNAL_4, 4, 0, true, true),
            silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SIGNAL_8, 8, 0, true, true),
            gold = ActiveWeeklyQuest(QuestTemplate.GOLD_SIGNAL_12, 12, 0, true, true),
            rerollUsed = false,
            chestOpened = false,
        )
        val vm = createStartedVm()
        assertThat(vm.uiState.value.overview!!.weeklyQuestCycle!!.isChestUnlocked).isTrue()

        vm.onIntent(ProgressIntent.OpenWeeklyChest)
        advanceUntilIdle()

        assertThat(fakeRepo.openChestCalls).isEqualTo(1)
        assertThat(vm.uiState.value.overview!!.weeklyQuestCycle!!.chestOpened).isTrue()
    }

    @Test
    fun `opening locked Weekly Reward Chest shows warning toast`() = runTest {
        val vm = createStartedVm()
        vm.onIntent(ProgressIntent.OpenWeeklyChest)
        advanceUntilIdle()

        assertThat(vm.uiState.value.toast?.tone).isEqualTo(ProgressToastTone.WARNING)
        assertThat(vm.uiState.value.toast?.message).contains("Complete all 3")
    }

    @Test
    fun `opening Rank Ladder Freeze Info and Achievement Detail modals work cleanly`() = runTest {
        val vm = createStartedVm()

        vm.onIntent(ProgressIntent.OpenRankLadder)
        advanceUntilIdle()
        assertThat(vm.uiState.value.activeModal).isEqualTo(ProgressModal.RankLadderOverview)

        vm.onIntent(ProgressIntent.OpenFreezeInfo)
        advanceUntilIdle()
        assertThat(vm.uiState.value.activeModal).isEqualTo(ProgressModal.FreezeWalletsInfo)

        vm.onIntent(ProgressIntent.OpenAchievementDetail(AchievementCategory.DEEP_SCHOLAR))
        advanceUntilIdle()
        val detail = vm.uiState.value.activeModal as ProgressModal.AchievementDetail
        assertThat(detail.progress.category).isEqualTo(AchievementCategory.DEEP_SCHOLAR)
    }

    @Test
    fun `HandleBack dismisses active modal cleanly`() = runTest {
        val vm = createStartedVm()
        vm.onIntent(ProgressIntent.OpenRankLadder)
        advanceUntilIdle()
        assertThat(vm.uiState.value.hasActiveOverlay).isTrue()

        vm.onIntent(ProgressIntent.HandleBack)
        advanceUntilIdle()
        assertThat(vm.uiState.value.activeModal).isEqualTo(ProgressModal.None)
        assertThat(vm.uiState.value.hasActiveOverlay).isFalse()
    }

    @Test
    fun `RefreshDate updates logical date and draws new Saturday quest cycle after 4 AM rollover`() = runTest {
        val vm = createStartedVm()
        assertThat(vm.uiState.value.logicalDate).isEqualTo(LocalDate.of(2026, 12, 27))
        assertThat(fakeRepo.ensureCalls).isEqualTo(1)

        // Advance past next Saturday 04:00 AM rollover
        currentInstant = Instant.parse("2027-01-02T05:00:00Z")
        vm.onIntent(ProgressIntent.RefreshDate)
        advanceUntilIdle()

        assertThat(vm.uiState.value.logicalDate).isEqualTo(LocalDate.of(2027, 1, 2))
        assertThat(fakeRepo.ensureCalls).isEqualTo(2)
    }
}

private class FakeProgressRepository(private val clock: DayClock) : ProgressRepository {
    val totalXp = MutableStateFlow(0)
    val streakState = MutableStateFlow(StreakState())
    val booster = MutableStateFlow<XpBooster?>(null)
    val cycle = MutableStateFlow<WeeklyQuestCycle?>(null)
    var ensureCalls = 0
    var openChestCalls = 0

    private val deterministicRandom = object : Random() {
        override fun nextBits(bitCount: Int): Int = 0
        override fun nextInt(until: Int): Int = 0
        override fun nextDouble(): Double = 0.25
    }

    override fun observeProgressOverview(currentLogicalDate: LocalDate): Flow<ProgressOverview> =
        combine(totalXp, streakState, booster, cycle) { xp, streak, activeBooster, currentCycle ->
            ProgressOverview(
                rankProgress = RankLadder.progressForXp(xp),
                streakState = streak,
                activeBooster = activeBooster,
                weeklyQuestCycle = currentCycle,
                achievements = AchievementEngine.evaluate(AchievementStats()).allAchievements,
            )
        }

    override suspend fun ensureWeeklyQuestsReady(logicalDate: LocalDate): WeeklyQuestCycle {
        ensureCalls++
        val existing = cycle.value
        if (existing != null) return existing
        val anchor = clock.questWeekAnchorForDate(logicalDate)
        val drawn = QuestEngine.drawWeeklyCycle(anchor, deterministicRandom)
        cycle.value = drawn
        return drawn
    }

    override suspend fun rerollWeeklyQuest(tier: QuestTier, random: Random): QuestRerollResult {
        val current = cycle.value ?: ensureWeeklyQuestsReady(clock.logicalDateAt())
        val result = QuestEngine.rerollQuest(current, tier, deterministicRandom)
        if (result is QuestRerollResult.Rerolled) {
            cycle.value = result.updatedCycle
        }
        return result
    }

    override suspend fun openWeeklyRewardChest(random: Random): OpenChestOutcome {
        openChestCalls++
        val current = cycle.value ?: ensureWeeklyQuestsReady(clock.logicalDateAt())
        val result = QuestEngine.openRewardChest(
            cycle = current,
            currentMainFreezeWallet = streakState.value.mainFreezeWallet,
            nowEpochMs = clock.nowInstant().toEpochMilli(),
            random = deterministicRandom,
        )
        if (result is ChestOpenResult.Opened) {
            cycle.value = result.updatedCycle
            if (result.reward is ChestReward.XpBonus) {
                totalXp.value += (result.reward as ChestReward.XpBonus).xpAmount
            }
        }
        return OpenChestOutcome(result = result)
    }
}

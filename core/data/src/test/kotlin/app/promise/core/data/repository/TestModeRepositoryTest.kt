package app.promise.core.data.repository

import app.promise.core.data.fakes.FakeGamificationStateDao
import app.promise.core.data.fakes.FakeProjectDao
import app.promise.core.data.fakes.FakeRoutineDao
import app.promise.core.data.fakes.FakeStudyDao
import app.promise.core.data.fakes.FakeSyncOutboxDao
import app.promise.core.data.fakes.FakeSyncScheduler
import app.promise.core.data.fakes.FakeTodayTaskDao
import app.promise.core.data.fakes.FakeXpLedgerDao
import app.promise.core.data.fakes.ImmediateTransactionRunner
import app.promise.core.data.local.LocalDatabaseResetter
import app.promise.core.data.time.TestModeClockController
import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.quest.ChestReward
import app.promise.core.domain.rank.RankTier
import app.promise.core.domain.time.DayClock
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private class FakeAdjustableDayClock(
    private val baseInstant: Instant = Instant.parse("2026-12-27T12:00:00Z"),
    private val zone: ZoneId = ZoneId.of("UTC"),
) : DayClock, TestModeClockController {

    private val _testModeEnabled = MutableStateFlow(false)
    override val testModeEnabled: StateFlow<Boolean> = _testModeEnabled.asStateFlow()

    private val _dayOffsetDays = MutableStateFlow(0)
    override val dayOffsetDays: StateFlow<Int> = _dayOffsetDays.asStateFlow()

    override fun nowInstant(): Instant = baseInstant.plus(_dayOffsetDays.value.toLong(), ChronoUnit.DAYS)
    override fun zoneId(): ZoneId = zone

    override fun setTestModeEnabled(enabled: Boolean) {
        _testModeEnabled.value = enabled
        if (!enabled) _dayOffsetDays.value = 0
    }

    override fun shiftDays(deltaDays: Int) {
        _dayOffsetDays.value += deltaDays
    }

    override fun resetOffset() {
        _dayOffsetDays.value = 0
    }
}

class TestModeRepositoryTest {

    private lateinit var clock: FakeAdjustableDayClock
    private lateinit var todayDao: FakeTodayTaskDao
    private lateinit var projectDao: FakeProjectDao
    private lateinit var studyDao: FakeStudyDao
    private lateinit var routineDao: FakeRoutineDao
    private lateinit var xpDao: FakeXpLedgerDao
    private lateinit var stateDao: FakeGamificationStateDao
    private lateinit var outboxDao: FakeSyncOutboxDao
    private lateinit var celebrationBus: CelebrationEventBus
    private lateinit var todayRepo: DefaultTodayRepository
    private lateinit var testModeRepo: DefaultTestModeRepository

    @Before
    fun setup() {
        clock = FakeAdjustableDayClock()
        todayDao = FakeTodayTaskDao()
        projectDao = FakeProjectDao()
        studyDao = FakeStudyDao()
        routineDao = FakeRoutineDao()
        xpDao = FakeXpLedgerDao()
        stateDao = FakeGamificationStateDao()
        outboxDao = FakeSyncOutboxDao()
        celebrationBus = CelebrationEventBus()
        val tx = ImmediateTransactionRunner()
        val syncScheduler = FakeSyncScheduler()

        val sideEffects = GamificationSideEffectProcessor(
            dayClock = clock,
            todayTaskDao = todayDao,
            projectDao = projectDao,
            studyDao = studyDao,
            routineDao = routineDao,
            xpLedgerDao = xpDao,
            gamificationStateDao = stateDao,
            syncOutboxDao = outboxDao,
            celebrationBus = celebrationBus,
        )
        todayRepo = DefaultTodayRepository(
            dayClock = clock,
            transactionRunner = tx,
            todayTaskDao = todayDao,
            projectDao = projectDao,
            studyDao = studyDao,
            routineDao = routineDao,
            xpLedgerDao = xpDao,
            gamificationStateDao = stateDao,
            syncOutboxDao = outboxDao,
            sideEffects = sideEffects,
            syncScheduler = syncScheduler,
            celebrationBus = celebrationBus,
        )
        val studyRepo = DefaultStudyRepository(
            dayClock = clock,
            transactionRunner = tx,
            studyDao = studyDao,
            todayTaskDao = todayDao,
            xpLedgerDao = xpDao,
            gamificationStateDao = stateDao,
            syncOutboxDao = outboxDao,
            todayRepository = todayRepo,
            sideEffects = sideEffects,
            syncScheduler = syncScheduler,
            celebrationBus = celebrationBus,
        )
        val projectRepo = DefaultProjectRepository(
            dayClock = clock,
            transactionRunner = tx,
            projectDao = projectDao,
            todayTaskDao = todayDao,
            xpLedgerDao = xpDao,
            gamificationStateDao = stateDao,
            syncOutboxDao = outboxDao,
            todayRepository = todayRepo,
            sideEffects = sideEffects,
            syncScheduler = syncScheduler,
        )
        val routineRepo = DefaultRoutineRepository(
            dayClock = clock,
            transactionRunner = tx,
            routineDao = routineDao,
            xpLedgerDao = xpDao,
            gamificationStateDao = stateDao,
            syncOutboxDao = outboxDao,
            sideEffects = sideEffects,
            syncScheduler = syncScheduler,
            celebrationBus = celebrationBus,
        )
        val resetter = object : LocalDatabaseResetter {
            override suspend fun clearAllLocalTables() {
                todayDao.clear()
                projectDao.clear()
                studyDao.clear()
                routineDao.clear()
                xpDao.clear()
                stateDao.clear()
                outboxDao.clear()
            }
        }

        testModeRepo = DefaultTestModeRepository(
            dayClock = clock,
            clockController = clock,
            transactionRunner = tx,
            databaseResetter = resetter,
            todayTaskDao = todayDao,
            projectDao = projectDao,
            studyDao = studyDao,
            routineDao = routineDao,
            xpLedgerDao = xpDao,
            gamificationStateDao = stateDao,
            syncOutboxDao = outboxDao,
            todayRepository = todayRepo,
            studyRepository = studyRepo,
            projectRepository = projectRepo,
            routineRepository = routineRepo,
            sideEffects = sideEffects,
            celebrationBus = celebrationBus,
        )
    }

    @Test
    fun `qualifyNormalStreakToday and qualifySuperStreakToday reach expected tiers and survive +1 day rollover`() = runTest {
        testModeRepo.qualifyNormalStreakToday()
        var snap = testModeRepo.observeSnapshot().first()
        assertThat(snap.todayStreakTier).isEqualTo(DailyStreakTier.STREAK)
        assertThat(snap.todayStudyMinutes).isAtLeast(30)

        testModeRepo.qualifySuperStreakToday()
        snap = testModeRepo.observeSnapshot().first()
        assertThat(snap.todayStreakTier).isEqualTo(DailyStreakTier.SUPER_STREAK)
        assertThat(snap.todayStudyMinutes).isAtLeast(90)

        val summary = testModeRepo.advanceDaysAndRollover(1)
        assertThat(summary).contains("Super Streak")
        snap = testModeRepo.observeSnapshot().first()
        assertThat(snap.logicalDate).isEqualTo(LocalDate.of(2026, 12, 28))
        assertThat(snap.streakState.currentMainStreak).isEqualTo(1)
    }

    @Test
    fun `missed days consume main freeze when available and resetClockToLive realigns lastActiveLogicalDate`() = runTest {
        testModeRepo.setTestModeEnabled(true)
        testModeRepo.setMainStreakDays(5)
        testModeRepo.setFreezeWallets(mainFreezes = 2, routineFreezes = 1)

        val summary = testModeRepo.advanceDaysAndRollover(2)
        assertThat(summary).contains("Main Freeze used")
        val afterMiss = testModeRepo.observeSnapshot().first()
        assertThat(afterMiss.streakState.currentMainStreak).isEqualTo(5)
        assertThat(afterMiss.streakState.mainFreezeWallet).isEqualTo(0)

        // Reset clock back to live -> lastActiveLogicalDate must realign so rollover isn't stuck in future
        testModeRepo.resetClockToLive()
        val live = testModeRepo.observeSnapshot().first()
        assertThat(live.dayOffsetDays).isEqualTo(0)
        assertThat(live.logicalDate).isEqualTo(LocalDate.of(2026, 12, 27))
        assertThat(live.streakState.lastActiveLogicalDate).isEqualTo(LocalDate.of(2026, 12, 27))
    }

    @Test
    fun `jumpToNextRank grants exact XP and enqueues real RankUp celebration`() = runTest {
        val msg = testModeRepo.jumpToNextRank()
        assertThat(msg).contains("Ember")

        val snap = testModeRepo.observeSnapshot().first()
        assertThat(snap.rankProgress.currentRank).isEqualTo(RankTier.EMBER)
        assertThat(snap.totalXp).isEqualTo(RankTier.EMBER.requiredXp)

        val celebration = celebrationBus.queue.value.firstOrNull()
        assertThat(celebration).isInstanceOf(PromiseCelebrationEvent.RankUp::class.java)
        val rankEvent = celebration as PromiseCelebrationEvent.RankUp
        assertThat(rankEvent.newRank).isEqualTo(RankTier.EMBER)
    }

    @Test
    fun `completeAllWeeklyQuests unlocks Weekly Chest and toggle2xBooster switches booster state`() = runTest {
        testModeRepo.completeAllWeeklyQuests()
        assertThat(outboxDao.getPendingCount()).isEqualTo(0)
        var snap = testModeRepo.observeSnapshot().first()
        assertThat(snap.completedQuestsCount).isEqualTo(3)
        assertThat(snap.weeklyChestOpened).isFalse()

        testModeRepo.toggle2xBooster()
        snap = testModeRepo.observeSnapshot().first()
        assertThat(snap.activeBooster).isNotNull()

        testModeRepo.toggle2xBooster()
        snap = testModeRepo.observeSnapshot().first()
        assertThat(snap.activeBooster).isNull()
    }

    @Test
    fun `preview helpers enqueue all celebration overlays without mutating XP ledger`() = runTest {
        testModeRepo.previewRankUp(RankTier.TITAN.level)
        testModeRepo.previewAchievement(AchievementCategory.INFERNO, level = 2)
        testModeRepo.previewProjectCleared()
        testModeRepo.previewWeeklyChest(TestChestPreview.XP_BOOSTER_2X)

        val queue = celebrationBus.queue.value
        assertThat(queue).hasSize(4)
        assertThat((queue[0] as PromiseCelebrationEvent.RankUp).newRank).isEqualTo(RankTier.TITAN)
        assertThat((queue[1] as PromiseCelebrationEvent.AchievementUnlocked).levelUp.category)
            .isEqualTo(AchievementCategory.INFERNO)
        assertThat(queue[2]).isInstanceOf(PromiseCelebrationEvent.ProjectCleared::class.java)
        assertThat((queue[3] as PromiseCelebrationEvent.WeeklyChestOpened).reward)
            .isInstanceOf(ChestReward.XpBooster2x::class.java)
        assertThat(xpDao.getAll()).isEmpty()
    }

    @Test
    fun `seedFullDemoWorkspace populates every module clears outbox and wipeAllLocalData resets cleanly`() = runTest {
        testModeRepo.seedFullDemoWorkspace()
        assertThat(outboxDao.getPendingCount()).isEqualTo(0)

        val today = clock.logicalDateAt()
        val snap = testModeRepo.observeSnapshot().first()
        assertThat(snap.streakState.currentMainStreak).isEqualTo(6)
        assertThat(snap.todayStudyMinutes).isEqualTo(35)
        assertThat(todayDao.getForDate(today.toString())).hasSize(4)
        assertThat(todayRepo.getUnfinishedTasksForDate(today.minusDays(1))).hasSize(1)
        assertThat(routineDao.getActiveRoutines()).hasSize(4)
        assertThat(studyDao.getAllBooksIncludingDeleted()).hasSize(2)
        assertThat(studyDao.getActiveAndArchivedExams()).hasSize(2)
        assertThat(projectDao.getActiveProjects()).hasSize(2)
        assertThat(celebrationBus.queue.value).isEmpty()

        testModeRepo.setTestModeEnabled(false)
        assertThat(outboxDao.getPendingCount()).isEqualTo(0)

        testModeRepo.wipeAllLocalData()
        assertThat(outboxDao.getPendingCount()).isEqualTo(0)
        val afterWipe = testModeRepo.observeSnapshot().first()
        assertThat(afterWipe.totalXp).isEqualTo(0)
        assertThat(afterWipe.streakState.currentMainStreak).isEqualTo(0)
        assertThat(todayDao.getForDate(today.toString())).isEmpty()
        assertThat(projectDao.getActiveProjects()).isEmpty()
    }
}

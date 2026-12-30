package app.promise.core.data.repository

import app.promise.core.data.auth.AuthState
import app.promise.core.data.backup.LocalBackupImportResult
import app.promise.core.data.backup.LocalBackupManager
import app.promise.core.data.fakes.FakeAuthRepository
import app.promise.core.data.fakes.FakeCloudSyncRemoteDataSource
import app.promise.core.data.fakes.FakeDayClock
import app.promise.core.data.fakes.FakeGamificationStateDao
import app.promise.core.data.fakes.FakeProjectDao
import app.promise.core.data.fakes.FakeRoutineDao
import app.promise.core.data.fakes.FakeStudyDao
import app.promise.core.data.fakes.FakeSyncOutboxDao
import app.promise.core.data.fakes.FakeSyncScheduler
import app.promise.core.data.fakes.FakeTestModeClockController
import app.promise.core.data.fakes.FakeTodayTaskDao
import app.promise.core.data.fakes.FakeXpLedgerDao
import app.promise.core.data.fakes.ImmediateTransactionRunner
import app.promise.core.data.local.LocalDatabaseResetter
import app.promise.core.data.local.entity.UserGamificationStateEntity
import app.promise.core.data.local.mapper.toDomain
import app.promise.core.data.local.mapper.toEntity
import app.promise.core.data.sync.SyncCoordinator
import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineMode
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.model.StudyOutputTag
import app.promise.core.domain.model.StudyTargetType
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.quest.ActiveWeeklyQuest
import app.promise.core.domain.quest.ChestOpenResult
import app.promise.core.domain.quest.ChestReward
import app.promise.core.domain.quest.QuestRerollResult
import app.promise.core.domain.quest.QuestTemplate
import app.promise.core.domain.quest.QuestTier
import app.promise.core.domain.quest.WeeklyQuestCycle
import app.promise.core.domain.rank.RankTier
import app.promise.core.domain.xp.XpLedger
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random

class OfflineFirstRepositoriesTest {
    private lateinit var clock: FakeDayClock
    private lateinit var todayDao: FakeTodayTaskDao
    private lateinit var projectDao: FakeProjectDao
    private lateinit var studyDao: FakeStudyDao
    private lateinit var routineDao: FakeRoutineDao
    private lateinit var xpDao: FakeXpLedgerDao
    private lateinit var stateDao: FakeGamificationStateDao
    private lateinit var outboxDao: FakeSyncOutboxDao
    private lateinit var syncScheduler: FakeSyncScheduler
    private lateinit var celebrationBus: CelebrationEventBus
    private lateinit var sideEffects: GamificationSideEffectProcessor

    private lateinit var todayRepo: DefaultTodayRepository
    private lateinit var studyRepo: DefaultStudyRepository
    private lateinit var projectRepo: DefaultProjectRepository
    private lateinit var routineRepo: DefaultRoutineRepository
    private lateinit var progressRepo: DefaultProgressRepository
    private lateinit var prefsRepo: DefaultPreferencesRepository
    private lateinit var backupManager: LocalBackupManager

    private val today = LocalDate.of(2026, 12, 27)

    @Before
    fun setup() {
        clock = FakeDayClock(Instant.parse("2026-12-27T12:00:00Z"))
        todayDao = FakeTodayTaskDao()
        projectDao = FakeProjectDao()
        studyDao = FakeStudyDao()
        routineDao = FakeRoutineDao()
        xpDao = FakeXpLedgerDao()
        stateDao = FakeGamificationStateDao()
        outboxDao = FakeSyncOutboxDao()
        syncScheduler = FakeSyncScheduler()
        celebrationBus = CelebrationEventBus()
        val tx = ImmediateTransactionRunner()
        val testModeClock = FakeTestModeClockController()

        sideEffects = GamificationSideEffectProcessor(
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

        studyRepo = DefaultStudyRepository(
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

        projectRepo = DefaultProjectRepository(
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

        routineRepo = DefaultRoutineRepository(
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

        progressRepo = DefaultProgressRepository(
            dayClock = clock,
            transactionRunner = tx,
            todayTaskDao = todayDao,
            studyDao = studyDao,
            xpLedgerDao = xpDao,
            gamificationStateDao = stateDao,
            syncOutboxDao = outboxDao,
            sideEffects = sideEffects,
            syncScheduler = syncScheduler,
            celebrationBus = celebrationBus,
        )

        prefsRepo = DefaultPreferencesRepository(
            dayClock = clock,
            transactionRunner = tx,
            gamificationStateDao = stateDao,
            syncOutboxDao = outboxDao,
            syncScheduler = syncScheduler,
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
        val coordinator = SyncCoordinator(
            authRepository = FakeAuthRepository(AuthState.SignedOut),
            remoteDataSource = FakeCloudSyncRemoteDataSource(available = false),
            transactionRunner = tx,
            dayClock = clock,
            todayTaskDao = todayDao,
            projectDao = projectDao,
            studyDao = studyDao,
            routineDao = routineDao,
            xpLedgerDao = xpDao,
            gamificationStateDao = stateDao,
            syncOutboxDao = outboxDao,
            testModeClockController = testModeClock,
        )
        backupManager = LocalBackupManager(
            dayClock = clock,
            transactionRunner = tx,
            databaseResetter = resetter,
            todayTaskDao = todayDao,
            projectDao = projectDao,
            studyDao = studyDao,
            routineDao = routineDao,
            xpLedgerDao = xpDao,
            gamificationStateDao = stateDao,
            syncCoordinator = coordinator,
            syncScheduler = syncScheduler,
            testModeClockController = testModeClock,
        )
    }

    @Test
    fun `TodayRepository enforces 3-slot Signal cap even when completed and revokes XP on delete`() = runTest {
        val s1 = (todayRepo.addTask(today, "Signal 1", TaskKind.SIGNAL) as AddTodayTaskResult.Added).task
        val s2 = (todayRepo.addTask(today, "Signal 2", TaskKind.SIGNAL) as AddTodayTaskResult.Added).task
        val s3 = (todayRepo.addTask(today, "Signal 3", TaskKind.SIGNAL) as AddTodayTaskResult.Added).task

        // Complete all 3 Signals -> +240 XP, still 3/3 slots occupied!
        todayRepo.toggleTaskCompletion(s1.id)
        todayRepo.toggleTaskCompletion(s2.id)
        todayRepo.toggleTaskCompletion(s3.id)

        assertThat(todayRepo.addTask(today, "Signal 4", TaskKind.SIGNAL))
            .isEqualTo(AddTodayTaskResult.SignalSlotsFull(3, 3))
        assertThat(XpLedger.totalXp(xpDao.getAll().map { it.toDomain() })).isEqualTo(240)

        // Delete completed Signal 3 -> frees slot AND immediately revokes 80 XP!
        val deleted = todayRepo.deleteTask(s3.id)!!
        assertThat(deleted.freedSignalSlot).isTrue()
        assertThat(deleted.feedback.xpDelta).isEqualTo(-80)
        assertThat(deleted.feedback.newTotalXp).isEqualTo(160)

        // Now a replacement Signal fits!
        assertThat(todayRepo.addTask(today, "Replacement Signal", TaskKind.SIGNAL))
            .isInstanceOf(AddTodayTaskResult.Added::class.java)
        assertThat(outboxDao.getPendingCount()).isGreaterThan(0)
        assertThat(syncScheduler.immediateSyncRequests).isGreaterThan(0)
    }

    @Test
    fun `2 Signals + 90m StudySession triggers retroactive Super Streak +50 percent and Novice to Ember rank-up`() = runTest {
        // Seed a deterministic WeeklyQuestCycle that won't complete on 2 Signals / 90m study so XP is pure
        val sat = clock.questWeekAnchorAt()
        stateDao.upsertWeeklyQuestCycle(
            WeeklyQuestCycle(
                weekAnchorSaturday = sat,
                bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_STREAK_3),
                silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SUPER_STREAK_3),
                gold = ActiveWeeklyQuest(QuestTemplate.GOLD_FULL_WEEK_STREAK_7),
            ).toEntity(1L),
        )

        val book = studyRepo.createBookWithChapters("Algorithms", 0xFF9178E6, 5)
        val s1 = (todayRepo.addTask(today, "S1", TaskKind.SIGNAL) as AddTodayTaskResult.Added).task
        val s2 = (todayRepo.addTask(today, "S2", TaskKind.SIGNAL) as AddTodayTaskResult.Added).task
        todayRepo.toggleTaskCompletion(s1.id)
        todayRepo.toggleTaskCompletion(s2.id)

        // Sub-5m study rejected cleanly
        val tooShort = studyRepo.logStudySession(StudyTargetType.BOOK, book.id, 4, StudyOutputTag.READING)
        assertThat(tooShort).isInstanceOf(LogStudySessionResult.BelowMinimumDuration::class.java)

        // 90m study -> triggers Super Streak (+50% retroactive across 160 + 270 = 430 -> 645 XP!) -> Rank-up to Ember!
        val logged = studyRepo.logStudySession(StudyTargetType.BOOK, book.id, 90, StudyOutputTag.PRACTICE)
            as LogStudySessionResult.Logged
        assertThat(logged.feedback.newTotalXp).isEqualTo(645)
        assertThat(logged.feedback.rankUp?.newRank).isEqualTo(RankTier.EMBER)

        val snapshot = todayRepo.observeTodaySnapshot(today).first()
        assertThat(snapshot.streakEvaluation.tier).isEqualTo(DailyStreakTier.SUPER_STREAK)
        assertThat(snapshot.displayedMainStreak).isEqualTo(1)
    }

    @Test
    fun `bidirectional Project-Today sync updates both sides and awards one-time +150 XP Project Clear Bonus`() = runTest {
        val sat = clock.questWeekAnchorAt()
        stateDao.upsertWeeklyQuestCycle(
            WeeklyQuestCycle(
                weekAnchorSaturday = sat,
                bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_STREAK_3),
                silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SUPER_STREAK_3),
                gold = ActiveWeeklyQuest(QuestTemplate.GOLD_FULL_WEEK_STREAK_7),
            ).toEntity(1L),
        )

        val project = projectRepo.createProject("Launch", 0xFF9178E6)
        val pt1 = projectRepo.addProjectTask(project.id, "Core Engine", TaskKind.SIGNAL)
        val pt2 = projectRepo.addProjectTask(project.id, "Polish", TaskKind.NOISE)

        // Push pt1 to Today and complete it from Today
        val pushed = (projectRepo.pushProjectTaskToToday(pt1.id) as AddTodayTaskResult.Added).task
        todayRepo.toggleTaskCompletion(pushed.id)
        assertThat(projectDao.getTaskById(pt1.id)!!.isCompleted).isTrue()

        // Complete pt2 from Project screen -> triggers +15 task + +150 Project Clear + +50 Finisher Lv1 = 295 total!
        val fb = projectRepo.toggleProjectTaskCompletion(pt2.id)
        assertThat(fb.projectClearBonusAwarded).isTrue()
        assertThat(fb.newlyUnlockedAchievements.map { it.category }).contains(AchievementCategory.FINISHER)
        assertThat(fb.newTotalXp).isEqualTo(80 + 15 + 150 + 50)

        // Uncheck pt1 from Project screen -> syncs back to Today and revokes exactly 80 XP (Clear Bonus stays awarded!)
        val undoFb = projectRepo.toggleProjectTaskCompletion(pt1.id)
        assertThat(todayDao.getById(pushed.id)!!.isCompleted).isFalse()
        assertThat(undoFb.xpDelta).isEqualTo(-80)
        assertThat(projectDao.getProjectById(project.id)!!.clearBonusAwarded).isTrue()
    }

    @Test
    fun `Exam 3-stage bidirectional sync and 19_20 score archival award exact XP + Ace Student Lv1`() = runTest {
        val sat = clock.questWeekAnchorAt()
        stateDao.upsertWeeklyQuestCycle(
            WeeklyQuestCycle(
                weekAnchorSaturday = sat,
                bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_STREAK_3),
                silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SUPER_STREAK_3),
                gold = ActiveWeeklyQuest(QuestTemplate.GOLD_FULL_WEEK_STREAK_7),
            ).toEntity(1L),
        )

        val book = studyRepo.createBookWithChapters("Physics", 0xFF52D187, 2)
        val chapters = studyRepo.observeChapters(book.id).first()
        val exam = studyRepo.createExam(book.id, "Midterm", today.plusDays(3), chapters.map { it.id })

        val todayStage = (studyRepo.pushExamStageToToday(exam.id, chapters[0].id, ExamStage.READ) as AddTodayTaskResult.Added).task
        todayRepo.toggleTaskCompletion(todayStage.id)
        assertThat(studyDao.getExamChapterProgress(exam.id, chapters[0].id)!!.readDone).isTrue()

        val scoreFb = studyRepo.logExamScore(exam.id, 19)
        // 40 (stage) + 120 (19/20 score) + 50 (Ace Student Lv1) = 210
        assertThat(scoreFb.newTotalXp).isEqualTo(210)
        assertThat(studyDao.getExamById(exam.id)!!.isArchived).isTrue()
    }

    @Test
    fun `Routine check-off awards 0 direct daily XP and awards 14d milestone once`() = runTest {
        val sat = clock.questWeekAnchorAt()
        stateDao.upsertWeeklyQuestCycle(
            WeeklyQuestCycle(
                weekAnchorSaturday = sat,
                bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_STREAK_3),
                silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SUPER_STREAK_3),
                gold = ActiveWeeklyQuest(QuestTemplate.GOLD_FULL_WEEK_STREAK_7),
            ).toEntity(1L),
        )

        val r = routineRepo.createRoutine("Stretch", RoutineBucket.MORNING, RoutineMode.CHECK)
        val fbDay1 = routineRepo.tapRoutine(r.id, today)
        assertThat(fbDay1.xpDelta).isEqualTo(0)

        // Simulate routine at 13d streak -> tapping today hits 14d -> +100 XP milestone once!
        val entity13 = routineDao.getById(r.id)!!.copy(currentStreak = 13)
        routineDao.upsertRoutine(entity13)
        routineRepo.tapRoutine(r.id, today) // toggle off
        val fbDay14 = routineRepo.tapRoutine(r.id, today) // toggle on -> hits 14d!
        assertThat(fbDay14.xpDelta).isEqualTo(100)

        // Toggling off and back on must NOT re-award 14d milestone!
        routineRepo.tapRoutine(r.id, today)
        val fbRetry = routineRepo.tapRoutine(r.id, today)
        assertThat(fbRetry.xpDelta).isEqualTo(0)
    }

    @Test
    fun `Reward Chest overflow at 3_3 Main Freezes activates 24h 2x Booster and doubles next Signal XP`() = runTest {
        val sat = clock.questWeekAnchorAt()
        stateDao.upsertState(
            StreakState(mainFreezeWallet = 3, lastActiveLogicalDate = today).toEntity(null, emptyMap(), 1L),
        )
        stateDao.upsertWeeklyQuestCycle(
            WeeklyQuestCycle(
                weekAnchorSaturday = sat,
                bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_SIGNAL_4, 4, 0, true, true),
                silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SIGNAL_8, 8, 0, true, true),
                gold = ActiveWeeklyQuest(QuestTemplate.GOLD_SIGNAL_12, 12, 0, true, true),
            ).toEntity(1L),
        )

        val freezeRoll = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextDouble(): Double = 0.80
        }
        val chestOutcome = progressRepo.openWeeklyRewardChest(freezeRoll)
        val opened = chestOutcome.result as ChestOpenResult.Opened
        assertThat(opened.reward).isInstanceOf(ChestReward.XpBooster2x::class.java)

        // Next Signal task earns 2x (160 XP)!
        val s1 = (todayRepo.addTask(today, "Boosted Signal", TaskKind.SIGNAL) as AddTodayTaskResult.Added).task
        val fb = todayRepo.toggleTaskCompletion(s1.id)
        assertThat(fb.xpDelta).isEqualTo(160)
    }

    @Test
    fun `Lazy Rollover handles Day-0 cleanly settles next day and moves yesterday unfinished tasks`() = runTest {
        // Day 0 init
        val day0 = todayRepo.runLazyRolloverIfNeeded()
        assertThat(day0.processedDays).isEmpty()
        assertThat(day0.updatedStreakState.lastActiveLogicalDate).isEqualTo(today)

        // Add 1 unfinished Signal on Day 0
        val unfinished = (todayRepo.addTask(today, "Carryover", TaskKind.SIGNAL) as AddTodayTaskResult.Added).task

        // Advance clock by 24h -> Day 1
        clock.currentInstant = Instant.parse("2026-12-28T12:00:00Z")
        val day1Rollover = todayRepo.runLazyRolloverIfNeeded()
        assertThat(day1Rollover.processedDays).hasSize(1)
        assertThat(day1Rollover.shouldShowYesterdayBanner).isTrue()
        assertThat(day1Rollover.yesterdayUnfinishedTasks.map { it.id }).containsExactly(unfinished.id)

        // Move unfinished task to Day 1
        val moved = todayRepo.moveYesterdayTasksToToday(listOf(unfinished.id))
        assertThat(moved.movedTasks).hasSize(1)
        assertThat(todayDao.getForDate("2026-12-28")).hasSize(1)

        // Preferences toggle persists cleanly
        prefsRepo.setHapticFeedback(false)
        prefsRepo.setSoundEffects(false)
        val prefs = prefsRepo.observePreferences().first()
        assertThat(prefs.hapticFeedbackEnabled).isFalse()
        assertThat(prefs.soundEffectsEnabled).isFalse()
    }

    @Test
    fun `deleteHomework revokes 40 XP when completed and tombstones linked Today tasks`() = runTest {
        val sat = clock.questWeekAnchorAt()
        stateDao.upsertWeeklyQuestCycle(
            WeeklyQuestCycle(
                weekAnchorSaturday = sat,
                bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_STREAK_3),
                silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SUPER_STREAK_3),
                gold = ActiveWeeklyQuest(QuestTemplate.GOLD_FULL_WEEK_STREAK_7),
            ).toEntity(1L),
        )

        val hw = studyRepo.createHomework(null, "Math", "Problem Set 5", today.plusDays(2))
        val pushed = (studyRepo.pushHomeworkToToday(hw.id) as AddTodayTaskResult.Added).task
        val earnFb = studyRepo.toggleHomeworkCompletion(hw.id)
        assertThat(earnFb.xpDelta).isEqualTo(40)
        assertThat(todayDao.getById(pushed.id)!!.isCompleted).isTrue()

        val delFb = studyRepo.deleteHomework(hw.id)
        assertThat(delFb.xpDelta).isEqualTo(-40)
        assertThat(delFb.newTotalXp).isEqualTo(0)
        assertThat(studyDao.getHomeworkById(hw.id)!!.isDeleted).isTrue()
        assertThat(todayDao.getById(pushed.id)!!.isDeleted).isTrue()
        assertThat(studyRepo.observeHomeworks().first()).isEmpty()
    }

    @Test
    fun `deleteProjectTask revokes completed XP and tombstones linked Today task`() = runTest {
        val sat = clock.questWeekAnchorAt()
        stateDao.upsertWeeklyQuestCycle(
            WeeklyQuestCycle(
                weekAnchorSaturday = sat,
                bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_STREAK_3),
                silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SUPER_STREAK_3),
                gold = ActiveWeeklyQuest(QuestTemplate.GOLD_FULL_WEEK_STREAK_7),
            ).toEntity(1L),
        )

        val project = projectRepo.createProject("Launch", 0xFFFC7D5A)
        val pt = projectRepo.addProjectTask(project.id, "Ship sync", TaskKind.SIGNAL)
        projectRepo.addProjectTask(project.id, "Keep project open", TaskKind.NOISE)
        val pushed = (projectRepo.pushProjectTaskToToday(pt.id) as AddTodayTaskResult.Added).task
        val earnFb = todayRepo.toggleTaskCompletion(pushed.id)
        assertThat(earnFb.xpDelta).isEqualTo(80)
        assertThat(projectDao.getTaskById(pt.id)!!.isCompleted).isTrue()

        val delFb = projectRepo.deleteProjectTask(pt.id)
        assertThat(delFb.xpDelta).isEqualTo(-80)
        assertThat(delFb.newTotalXp).isEqualTo(0)
        assertThat(projectDao.getTaskById(pt.id)!!.isDeleted).isTrue()
        assertThat(todayDao.getById(pushed.id)!!.isDeleted).isTrue()
        assertThat(todayRepo.observeTodaySnapshot(today).first().occupiedSignalSlots).isEqualTo(0)
    }

    @Test
    fun `project update idempotent push Push-as-Noise fallback and linked kind toggle cap`() = runTest {
        val project = projectRepo.createProject("Alpha", 0xFF5FA0FE)
        val t1 = projectRepo.addProjectTask(project.id, "Core spec", TaskKind.SIGNAL)
        projectRepo.toggleProjectTaskCompletion(t1.id)
        assertThat(projectDao.getProjectById(project.id)!!.clearBonusAwarded).isTrue()

        val updated = projectRepo.updateProject(project.id, "Alpha v2", 0xFF75E3BE, today.plusDays(7))
        assertThat(updated?.name).isEqualTo("Alpha v2")
        assertThat(updated?.colorHex).isEqualTo(0xFF75E3BE)
        assertThat(updated?.deadlineDate).isEqualTo(today.plusDays(7))
        assertThat(updated?.clearBonusAwarded).isTrue()

        val s1 = projectRepo.addProjectTask(project.id, "Signal 1", TaskKind.SIGNAL)
        val s2 = projectRepo.addProjectTask(project.id, "Signal 2", TaskKind.SIGNAL)
        val s3 = projectRepo.addProjectTask(project.id, "Signal 3", TaskKind.SIGNAL)
        val s4 = projectRepo.addProjectTask(project.id, "Signal 4", TaskKind.SIGNAL)

        val pushFirst = projectRepo.pushProjectTaskToToday(s1.id) as AddTodayTaskResult.Added
        val pushSecond = projectRepo.pushProjectTaskToToday(s1.id) as AddTodayTaskResult.Added
        assertThat(pushSecond.task.id).isEqualTo(pushFirst.task.id)
        assertThat(todayDao.getForDate(today.toString())).hasSize(1)

        projectRepo.pushProjectTaskToToday(s2.id)
        projectRepo.pushProjectTaskToToday(s3.id)

        // 4th Signal blocked by 3/3 Today Signal cap
        assertThat(projectRepo.pushProjectTaskToToday(s4.id))
            .isEqualTo(AddTodayTaskResult.SignalSlotsFull(3, 3))

        // Push-as-Noise fallback succeeds and converts Project task to NOISE
        val noisePush = projectRepo.pushProjectTaskToToday(s4.id, kindOverride = TaskKind.NOISE) as AddTodayTaskResult.Added
        assertThat(noisePush.task.kind).isEqualTo(TaskKind.NOISE)
        assertThat(projectDao.getTaskById(s4.id)!!.kind).isEqualTo(TaskKind.NOISE.name)

        // Toggling linked NOISE task back to SIGNAL is blocked while Today is at 3/3
        assertThat(projectRepo.toggleProjectTaskKind(s4.id))
            .isEqualTo(ToggleProjectTaskKindResult.BlockedByTodaySignalCap(3, 3))

        // Deleting Today task clears pushedToTodayDate on linked Project task
        todayRepo.deleteTask(noisePush.task.id)
        assertThat(projectDao.getTaskById(s4.id)!!.pushedToTodayDate).isNull()
    }

    @Test
    fun `rerollWeeklyQuest replaces uncompleted quest once and immediately evaluates current week metrics`() = runTest {
        val sat = clock.questWeekAnchorAt()
        stateDao.upsertWeeklyQuestCycle(
            WeeklyQuestCycle(
                weekAnchorSaturday = sat,
                bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_EXAM_STAGE_4),
                silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SUPER_STREAK_3),
                gold = ActiveWeeklyQuest(QuestTemplate.GOLD_FULL_WEEK_STREAK_7),
            ).toEntity(1L),
        )

        val book = studyRepo.createBookWithChapters("Algorithms", 0xFF5FA0FE, 2)
        studyRepo.logStudySession(StudyTargetType.BOOK, book.id, 120, StudyOutputTag.READING)

        val pickFirst = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(until: Int): Int = 0
        }

        val reroll = progressRepo.rerollWeeklyQuest(QuestTier.BRONZE, pickFirst) as QuestRerollResult.Rerolled
        assertThat(reroll.previousTemplate).isEqualTo(QuestTemplate.BRONZE_EXAM_STAGE_4)
        assertThat(reroll.newTemplate).isEqualTo(QuestTemplate.BRONZE_STUDY_120)
        assertThat(reroll.updatedCycle.rerollUsed).isTrue()
        assertThat(reroll.updatedCycle.bronze.currentValue).isEqualTo(120)
        assertThat(reroll.updatedCycle.bronze.isCompleted).isTrue()

        assertThat(progressRepo.rerollWeeklyQuest(QuestTier.SILVER, pickFirst))
            .isEqualTo(QuestRerollResult.RerollAlreadyUsed)
    }

    @Test
    fun `CelebrationEventBus queues WeeklyChestOpened RankUp ProjectCleared and AchievementUnlocked in deterministic order`() = runTest {
        val sat = clock.questWeekAnchorAt()
        stateDao.upsertWeeklyQuestCycle(
            WeeklyQuestCycle(
                weekAnchorSaturday = sat,
                bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_STREAK_3),
                silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SUPER_STREAK_3),
                gold = ActiveWeeklyQuest(QuestTemplate.GOLD_FULL_WEEK_STREAK_7),
            ).toEntity(1L),
        )

        val project = projectRepo.createProject("Launch", 0xFFFC7D5A)
        val task = projectRepo.addProjectTask(project.id, "Ship v1", TaskKind.SIGNAL)
        projectRepo.toggleProjectTaskCompletion(task.id)

        val projectQueue = celebrationBus.queue.value
        assertThat(projectQueue.any { it is PromiseCelebrationEvent.ProjectCleared }).isTrue()
        assertThat(
            projectQueue.any {
                it is PromiseCelebrationEvent.AchievementUnlocked &&
                    it.levelUp.category == AchievementCategory.FINISHER &&
                    it.levelUp.newLevel == 1
            },
        ).isTrue()

        celebrationBus.clearAll()

        // Mark all 3 weekly quests completed so Reward Chest can open (+500 XP pushes 280 -> 780 Novice to Ember)
        stateDao.upsertWeeklyQuestCycle(
            WeeklyQuestCycle(
                weekAnchorSaturday = sat,
                bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_SIGNAL_4, 4, 0, true, true),
                silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SIGNAL_8, 8, 0, true, true),
                gold = ActiveWeeklyQuest(QuestTemplate.GOLD_SIGNAL_12, 12, 0, true, true),
            ).toEntity(2L),
        )
        val xpRoll = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextDouble(): Double = 0.10
        }
        val outcome = progressRepo.openWeeklyRewardChest(xpRoll)
        assertThat(outcome.result).isInstanceOf(ChestOpenResult.Opened::class.java)

        val chestQueue = celebrationBus.queue.value
        assertThat(chestQueue).hasSize(2)
        val first = chestQueue[0] as PromiseCelebrationEvent.WeeklyChestOpened
        assertThat(first.reward).isEqualTo(ChestReward.XpBonus(500))
        val second = chestQueue[1] as PromiseCelebrationEvent.RankUp
        assertThat(second.previousRank).isEqualTo(RankTier.NOVICE)
        assertThat(second.newRank).isEqualTo(RankTier.EMBER)
    }

    @Test
    fun `ProgressOverview displayedMainStreak matches Today live streak and builds 7d study and 28d flame history`() = runTest {
        val sat = clock.questWeekAnchorAt()
        stateDao.upsertWeeklyQuestCycle(
            WeeklyQuestCycle(
                weekAnchorSaturday = sat,
                bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_STREAK_3),
                silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SUPER_STREAK_3),
                gold = ActiveWeeklyQuest(QuestTemplate.GOLD_FULL_WEEK_STREAK_7),
            ).toEntity(1L),
        )

        val book = studyRepo.createBookWithChapters("Systems", 0xFF9178E6, 2)
        val s1 = (todayRepo.addTask(today, "Ship feature", TaskKind.SIGNAL) as AddTodayTaskResult.Added).task
        todayRepo.toggleTaskCompletion(s1.id)
        studyRepo.logStudySession(StudyTargetType.BOOK, book.id, 45, StudyOutputTag.PRACTICE)

        val todaySnap = todayRepo.observeTodaySnapshot(today).first()
        val progressOverview = progressRepo.observeProgressOverview(today).first()

        assertThat(todaySnap.displayedMainStreak).isEqualTo(1)
        assertThat(progressOverview.displayedMainStreak).isEqualTo(todaySnap.displayedMainStreak)
        assertThat(progressOverview.todayStreakTier).isEqualTo(DailyStreakTier.STREAK)
        assertThat(progressOverview.last7DaysStudy).hasSize(7)
        assertThat(progressOverview.last7DaysStudy.last().minutes).isEqualTo(45)
        assertThat(progressOverview.last28DaysFlame).hasSize(28)
        assertThat(progressOverview.last28DaysFlame.last().tier).isEqualTo(DailyStreakTier.STREAK)
    }

    @Test
    fun `Task Crusher counts direct Project and Homework completions without double-counting Today-linked ones`() = runTest {
        val sat = clock.questWeekAnchorAt()
        stateDao.upsertWeeklyQuestCycle(
            WeeklyQuestCycle(
                weekAnchorSaturday = sat,
                bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_STREAK_3),
                silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SUPER_STREAK_3),
                gold = ActiveWeeklyQuest(QuestTemplate.GOLD_FULL_WEEK_STREAK_7),
            ).toEntity(1L),
        )

        // 1) Manual Today task (counts as 1)
        val t1 = (todayRepo.addTask(today, "Manual", TaskKind.NOISE) as AddTodayTaskResult.Added).task
        todayRepo.toggleTaskCompletion(t1.id)

        // 2) Direct ProjectTask NOT pushed to Today (counts as 1)
        val project = projectRepo.createProject("Build", 0xFFFC7D5A)
        val ptDirect = projectRepo.addProjectTask(project.id, "Direct Project Task", TaskKind.NOISE)
        projectRepo.toggleProjectTaskCompletion(ptDirect.id)

        // 3) Linked ProjectTask pushed to Today and completed (must count ONCE, not twice!)
        val ptLinked = projectRepo.addProjectTask(project.id, "Linked Project Task", TaskKind.NOISE)
        projectRepo.pushProjectTaskToToday(ptLinked.id)
        projectRepo.toggleProjectTaskCompletion(ptLinked.id)

        // 4) Direct Homework NOT pushed to Today (counts as 1)
        val hwDirect = studyRepo.createHomework(null, "Physics", "Lab 1", today.plusDays(2))
        studyRepo.toggleHomeworkCompletion(hwDirect.id)

        // 5) Linked Homework pushed to Today and completed (must count ONCE, not twice!)
        val hwLinked = studyRepo.createHomework(null, "Physics", "Lab 2", today.plusDays(3))
        studyRepo.pushHomeworkToToday(hwLinked.id)
        studyRepo.toggleHomeworkCompletion(hwLinked.id)

        val overview = progressRepo.observeProgressOverview(today).first()
        val taskCrusher = overview.achievements.first { it.category == AchievementCategory.TASK_CRUSHER }
        assertThat(taskCrusher.currentValue).isEqualTo(5)
    }

    @Test
    fun `CRUD edit mutations update TodayTask ProjectTask Book Chapters Homework and Exam cleanly`() = runTest {
        // Today task rename + linked ProjectTask rename sync
        val project = projectRepo.createProject("Roadmap", 0xFF5FA0FE)
        val pt = projectRepo.addProjectTask(project.id, "Draft spec", TaskKind.SIGNAL)
        val pushed = (projectRepo.pushProjectTaskToToday(pt.id) as AddTodayTaskResult.Added).task
        todayRepo.updateTaskTitle(pushed.id, "Final spec")
        assertThat(todayDao.getById(pushed.id)!!.title).isEqualTo("Final spec")
        assertThat(projectDao.getTaskById(pt.id)!!.title).isEqualTo("Final spec")

        projectRepo.updateProjectTask(pt.id, "Reviewed spec", TaskKind.NOISE)
        assertThat(projectDao.getTaskById(pt.id)!!.title).isEqualTo("Reviewed spec")
        assertThat(projectDao.getTaskById(pt.id)!!.kind).isEqualTo(TaskKind.NOISE.name)
        assertThat(todayDao.getById(pushed.id)!!.title).isEqualTo("Reviewed spec")

        // Book edit + Add/Delete Chapter
        val book = studyRepo.createBookWithChapters("Calculus", 0xFF9178E6, 2)
        val editedBook = studyRepo.updateBook(book.id, "Advanced Calculus", 0xFF75E3BE)!!
        assertThat(editedBook.title).isEqualTo("Advanced Calculus")
        assertThat(editedBook.colorHex).isEqualTo(0xFF75E3BE)

        val addedCh = studyRepo.addChapterToBook(book.id, "Vector Fields")!!
        assertThat(studyRepo.observeChapters(book.id).first()).hasSize(3)
        studyRepo.deleteChapter(addedCh.id)
        assertThat(studyRepo.observeChapters(book.id).first()).hasSize(2)

        // Homework edit
        val hw = studyRepo.createHomework(book.id, "Calc", "Set 1", today.plusDays(1))
        val editedHw = studyRepo.updateHomework(hw.id, book.id, "Advanced Calc", "Set 1 Revised", today.plusDays(5))!!
        assertThat(editedHw.title).isEqualTo("Set 1 Revised")
        assertThat(editedHw.dueDate).isEqualTo(today.plusDays(5))

        // Exam edit preserves existing progress on retained chapters
        val chapters = studyRepo.observeChapters(book.id).first()
        val exam = studyRepo.createExam(book.id, "Quiz 1", today.plusDays(4), listOf(chapters[0].id))
        studyRepo.toggleExamStage(exam.id, chapters[0].id, ExamStage.READ)
        val editedExam = studyRepo.updateExam(
            examId = exam.id,
            title = "Midterm 1",
            examDate = today.plusDays(10),
            chapterIds = listOf(chapters[0].id, chapters[1].id),
        )!!
        assertThat(editedExam.title).isEqualTo("Midterm 1")
        assertThat(studyDao.observeProgressForExam(exam.id).first()).hasSize(2)
        assertThat(studyDao.getExamChapterProgress(exam.id, chapters[0].id)!!.readDone).isTrue()
        assertThat(studyDao.getExamChapterProgress(exam.id, chapters[1].id)!!.readDone).isFalse()
    }

    @Test
    fun `LocalBackupManager exports and restores full offline workspace accurately`() = runTest {
        val book = studyRepo.createBookWithChapters("Algorithms", 0xFF5FA0FE, 2)
        val project = projectRepo.createProject("Launch", 0xFFFC7D5A)
        projectRepo.addProjectTask(project.id, "Core task", TaskKind.SIGNAL)
        val s1 = (todayRepo.addTask(today, "Ship v1.1", TaskKind.SIGNAL) as AddTodayTaskResult.Added).task
        todayRepo.toggleTaskCompletion(s1.id)
        studyRepo.logStudySession(StudyTargetType.BOOK, book.id, 30, StudyOutputTag.READING)

        val exportedJson = backupManager.exportBackupJson()
        val expectedXp = XpLedger.totalXp(xpDao.getAll().map { it.toDomain() })
        assertThat(expectedXp).isGreaterThan(0)

        // Wipe local tables completely and restore from JSON backup
        todayDao.clear()
        projectDao.clear()
        studyDao.clear()
        routineDao.clear()
        xpDao.clear()
        stateDao.clear()
        outboxDao.clear()

        val result = backupManager.importBackupJson(exportedJson, replaceExisting = true)
        assertThat(result).isInstanceOf(LocalBackupImportResult.Restored::class.java)
        assertThat(todayDao.getForDate(today.toString())).hasSize(1)
        assertThat(projectDao.getActiveProjects()).hasSize(1)
        assertThat(studyDao.getAllBooksIncludingDeleted()).hasSize(1)
        assertThat(XpLedger.totalXp(xpDao.getAll().map { it.toDomain() })).isEqualTo(expectedXp)

        // Corrupt JSON fails gracefully without crashing
        val invalid = backupManager.importBackupJson("{not valid json")
        assertThat(invalid).isInstanceOf(LocalBackupImportResult.InvalidBackup::class.java)
    }
}

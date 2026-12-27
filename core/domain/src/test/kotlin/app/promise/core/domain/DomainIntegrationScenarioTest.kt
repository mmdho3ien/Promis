package app.promise.core.domain

import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.achievement.AchievementEngine
import app.promise.core.domain.achievement.AchievementStats
import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.model.Exam
import app.promise.core.domain.model.ExamChapterProgress
import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.Project
import app.promise.core.domain.model.ProjectTask
import app.promise.core.domain.model.Routine
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineDayLog
import app.promise.core.domain.model.RoutineMode
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TaskOrigin
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.project.ProjectClearEvaluation
import app.promise.core.domain.project.ProjectEngine
import app.promise.core.domain.quest.ActiveWeeklyQuest
import app.promise.core.domain.quest.ChestOpenResult
import app.promise.core.domain.quest.ChestReward
import app.promise.core.domain.quest.QuestEngine
import app.promise.core.domain.quest.QuestTemplate
import app.promise.core.domain.quest.WeeklyQuestCycle
import app.promise.core.domain.quest.WeeklyQuestMetrics
import app.promise.core.domain.rank.RankLadder
import app.promise.core.domain.rank.RankTier
import app.promise.core.domain.rollover.DayClosureInput
import app.promise.core.domain.rollover.MainDayOutcome
import app.promise.core.domain.rollover.RolloverEngine
import app.promise.core.domain.signal.SignalCapDecision
import app.promise.core.domain.signal.SignalCapEngine
import app.promise.core.domain.streak.DailyActivitySnapshot
import app.promise.core.domain.streak.StreakEngine
import app.promise.core.domain.study.ExamEngine
import app.promise.core.domain.study.ExamReadinessPulse
import app.promise.core.domain.study.StudySessionEvaluation
import app.promise.core.domain.study.StudyTimerEngine
import app.promise.core.domain.time.DayClock
import app.promise.core.domain.time.SystemDayClock
import app.promise.core.domain.xp.XpEconomy
import app.promise.core.domain.xp.XpEvent
import app.promise.core.domain.xp.XpLedger
import app.promise.core.domain.xp.XpReference
import app.promise.core.domain.xp.XpSource
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/**
 * End-to-end cross-engine integration scenarios verifying that DayClock, SignalCapEngine,
 * XpLedger, StreakEngine, RolloverEngine, RankLadder, QuestEngine, AchievementEngine,
 * ExamEngine, StudyTimerEngine, and ProjectEngine work harmoniously with zero drift.
 */
class DomainIntegrationScenarioTest {
    private var seq = 0
    private fun nextId(): String = "int_${++seq}"

    @Test
    fun `Scenario 1 - Late night 02_30 AM study completes Super Streak triggers retroactive +50 percent and promotes Novice to Ember`() {
        val utc = ZoneId.of("UTC")
        // 02:30 AM on Dec 28 belongs to logical day Dec 27 (04:00 AM reset rule)
        val lateNightInstant = Instant.parse("2026-12-28T02:30:00Z")
        val clock: DayClock = SystemDayClock(clockZoneProvider = { utc }, instantProvider = { lateNightInstant })
        val logicalDay = clock.logicalDateAt()
        assertThat(logicalDay).isEqualTo(LocalDate.of(2026, 12, 27))

        var ledger = emptyList<XpEvent>()
        val s1 = TodayTask("s1", logicalDay, "Deep Work 1", TaskKind.SIGNAL, isCompleted = true)
        val s2 = TodayTask("s2", logicalDay, "Deep Work 2", TaskKind.SIGNAL, isCompleted = true)

        // Complete s1 + s2 earlier in the day
        ledger = ledger + XpLedger.planEarn(ledger, logicalDay, 1_000L, XpSource.SIGNAL_TASK, SignalCapEngine.xpReferenceFor(s1), 80, idGenerator = ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, logicalDay, 2_000L, XpSource.SIGNAL_TASK, SignalCapEngine.xpReferenceFor(s2), 80, idGenerator = ::nextId)
        val xpBeforeStudy = XpLedger.totalXp(ledger)
        assertThat(xpBeforeStudy).isEqualTo(160) // Novice

        // Finish 90-minute focus session at 02:30 AM
        val sessionEval = StudyTimerEngine.evaluateSessionMinutes(90) as StudySessionEvaluation.Loggable
        val streakEval = StreakEngine.evaluate(DailyActivitySnapshot.from(logicalDay, listOf(s1, s2), sessionEval.durationMinutes))
        assertThat(streakEval.tier).isEqualTo(DailyStreakTier.SUPER_STREAK)

        ledger = ledger + XpLedger.planEarn(
            existingEvents = ledger,
            logicalDate = logicalDay,
            timestampEpochMs = lateNightInstant.toEpochMilli(),
            source = XpSource.STUDY_TIMER,
            referenceId = XpReference.studySession("late_90m"),
            baseXp = sessionEval.baseXp,
            isSuperStreakActiveForDay = streakEval.isSuperStreakQualified,
            idGenerator = ::nextId,
        )

        // Base = 160 + 270 = 430 -> Super Streak +50% = +215 -> Total = 645 XP -> Rank-up Novice -> Ember!
        val totalXp = XpLedger.totalXp(ledger)
        assertThat(totalXp).isEqualTo(645)
        val rankUp = RankLadder.detectRankUp(xpBeforeStudy, totalXp)!!
        assertThat(rankUp.previousRank).isEqualTo(RankTier.NOVICE)
        assertThat(rankUp.newRank).isEqualTo(RankTier.EMBER)
    }

    @Test
    fun `Scenario 2 - Weekly Chest overflow at 3_3 Main Freezes grants 24h 2x Booster stacking to 2_5x with Super Streak`() {
        val sat = LocalDate.of(2026, 12, 26)
        val sunday = sat.plusDays(1)
        val nowMs = 1_700_000_000_000L

        val cycle = WeeklyQuestCycle(
            weekAnchorSaturday = sat,
            bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_SIGNAL_4),
            silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SIGNAL_8),
            gold = ActiveWeeklyQuest(QuestTemplate.GOLD_SIGNAL_12),
        )
        val evaluated = QuestEngine.evaluateProgress(cycle, WeeklyQuestMetrics(completedSignalTasks = 12))
        assertThat(evaluated.isChestUnlocked).isTrue()

        // Roll >= 0.60 while wallet is full 3/3 -> converts to 24-hour 2x XP Booster
        val fixedFreezeRoll = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextDouble(): Double = 0.75
        }
        val opened = QuestEngine.openRewardChest(
            cycle = evaluated.updatedCycle,
            currentMainFreezeWallet = 3,
            nowEpochMs = nowMs,
            random = fixedFreezeRoll,
        ) as ChestOpenResult.Opened
        val booster = (opened.reward as ChestReward.XpBooster2x).booster

        // Earn 2 Signal tasks + 90m study under BOTH 2x Booster + Super Streak -> exact 2.5x!
        var ledger = emptyList<XpEvent>()
        ledger = ledger + XpLedger.planEarn(ledger, sunday, nowMs + 1_000L, XpSource.SIGNAL_TASK, XpReference.manualTodayTask("s1"), 80, booster, false, ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, sunday, nowMs + 2_000L, XpSource.SIGNAL_TASK, XpReference.manualTodayTask("s2"), 80, booster, false, ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, sunday, nowMs + 3_000L, XpSource.STUDY_TIMER, XpReference.studySession("st1"), 270, booster, true, ::nextId)

        // Base = 430, Booster = +430, Super Streak = +215 -> Total = 1075 (430 * 2.5 = 1075 exact)
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(1_075)
    }

    @Test
    fun `Scenario 3 - 14 consecutive perfect routine + Super Streak days award milestones freezes and achievements`() {
        val start = LocalDate.of(2026, 12, 1)
        val r1 = Routine("r1", "Meditate", RoutineBucket.MORNING, RoutineMode.CHECK, 1, createdLogicalDate = start)
        val r2 = Routine("r2", "Hydrate", RoutineBucket.DAY, RoutineMode.COUNTER, 8, createdLogicalDate = start)

        val history = (0L until 14L).associate { i ->
            val d = start.plusDays(i)
            d to DayClosureInput(
                activity = DailyActivitySnapshot(d, 2, 2, 2, 2, 90),
                routineLogsById = mapOf(
                    "r1" to RoutineDayLog("r1", d, 1, 1),
                    "r2" to RoutineDayLog("r2", d, 8, 8),
                ),
            )
        }

        val rollover = RolloverEngine.settleUpTo(
            previousState = StreakState(lastActiveLogicalDate = start),
            routines = listOf(r1, r2),
            currentLogicalDate = start.plusDays(14),
            historyByDate = history,
        )

        // Main Freeze wallet: +2 on day 7, +2 on day 14 -> capped at 3
        assertThat(rollover.updatedStreakState.currentMainStreak).isEqualTo(14)
        assertThat(rollover.updatedStreakState.mainFreezeWallet).isEqualTo(3)
        // Routine Freeze wallet: +1 on day 7, +1 on day 14 -> 2
        assertThat(rollover.updatedStreakState.routineFreezeWallet).isEqualTo(2)
        // Both routines hit 14d milestone -> 2 x +100 XP = 200 XP
        assertThat(rollover.routineMilestonesAwarded).hasSize(2)
        assertThat(rollover.routineMilestonesAwarded.sumOf { it.xpAmount }).isEqualTo(200)

        val ach = AchievementEngine.evaluate(
            AchievementStats(
                totalSuperStreakDays = rollover.updatedStreakState.totalSuperStreakDays,
                longestMainStreakDays = rollover.updatedStreakState.longestMainStreak,
                totalPerfectRoutineDays = rollover.updatedStreakState.totalPerfectRoutineDays,
            ),
        )
        val levelsByCat = ach.allAchievements.associate { it.category to it.currentLevel }
        assertThat(levelsByCat[AchievementCategory.INFERNO]).isEqualTo(2)      // 14 >= 10
        assertThat(levelsByCat[AchievementCategory.UNSTOPPABLE]).isEqualTo(2)  // 14 >= 14
        assertThat(levelsByCat[AchievementCategory.IRON_HABIT]).isEqualTo(2)   // 14 >= 14
    }

    @Test
    fun `Scenario 4 - Full Exam mastery readiness progression grading and Ace Student unlock`() {
        val day = LocalDate.of(2026, 12, 10)
        val chapters = ExamEngine.generateDefaultChapters("book_phys", 2)
        val exam = Exam("ex_midterm", "book_phys", "Physics Midterm", examDate = day.plusDays(3))
        var progress = chapters.map { ExamChapterProgress(exam.id, it.id) }

        // 6 stages / 3 days = 2.0 stages/day -> DailyPace(2)
        val initialPulse = ExamEngine.calculateReadiness(exam, progress, day) as ExamReadinessPulse.DailyPace
        assertThat(initialPulse.stagesToday).isEqualTo(2)

        // Complete all 6 stages -> 6 * 40 = 240 XP
        var ledger = emptyList<XpEvent>()
        progress = progress.map { ch ->
            var updated = ch
            for (stage in ExamStage.entries) {
                updated = updated.withStage(stage, true)
                ledger = ledger + XpLedger.planEarn(
                    ledger, day, 1_000L, XpSource.EXAM_STAGE,
                    XpReference.examStage(exam.id, ch.chapterId, stage),
                    XpEconomy.EXAM_STAGE_XP, idGenerator = ::nextId,
                )
            }
            updated
        }
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(240)
        assertThat(ExamEngine.calculateReadiness(exam, progress, day)).isInstanceOf(ExamReadinessPulse.Ahead::class.java)

        // Exam date passes -> AwaitingScore
        val afterExamDay = exam.examDate.plusDays(1)
        assertThat(ExamEngine.calculateReadiness(exam, progress, afterExamDay))
            .isEqualTo(ExamReadinessPulse.AwaitingScore(daysPastExam = 1L))

        // Log score 19/20 -> +120 XP + Ace Student Lv1 (+50 XP)
        val closure = ExamEngine.logScoreAndArchive(exam, 19)
        assertThat(closure.countsTowardAceStudent).isTrue()
        ledger = ledger + XpLedger.planEarn(
            ledger, afterExamDay, 2_000L, XpSource.EXAM_SCORE_CLOSURE,
            XpReference.examScore(exam.id), closure.closureXp, idGenerator = ::nextId,
        )
        val ach = AchievementEngine.evaluate(AchievementStats(aceExamScoresCount = 1))
        assertThat(ach.totalNewXp).isEqualTo(50)
        assertThat(XpLedger.totalXp(ledger) + ach.totalNewXp).isEqualTo(410)
    }

    @Test
    fun `Scenario 5 - Bidirectional Project-Today sync prevents double XP and Project Clear fires strictly once`() {
        val today = LocalDate.of(2026, 12, 27)
        val project = Project("p_app", "Launch Promise", 0xFF9178E6)
        val pt1 = ProjectTask("pt1", project.id, "Build Core", TaskKind.SIGNAL, isCompleted = false, pushedToTodayDate = today)
        val pt2 = ProjectTask("pt2", project.id, "Ship APK", TaskKind.NOISE, isCompleted = false)
        val todayProxy = TodayTask("td_pt1", today, pt1.title, TaskKind.SIGNAL, TaskOrigin.PROJECT, sourceId = pt1.id, isCompleted = true)

        var ledger = emptyList<XpEvent>()
        // Complete via Today -> awards +80 using canonical project_task:pt1 reference
        ledger = ledger + XpLedger.planEarn(
            ledger, today, 1_000L, XpSource.SIGNAL_TASK, SignalCapEngine.xpReferenceFor(todayProxy),
            XpEconomy.SIGNAL_TASK_XP, idGenerator = ::nextId,
        )
        // Attempting to award again from Project Detail screen is blocked by identical referenceId!
        val dup = XpLedger.planEarn(
            ledger, today, 1_500L, XpSource.SIGNAL_TASK, XpReference.projectTask(pt1.id),
            XpEconomy.SIGNAL_TASK_XP, idGenerator = ::nextId,
        )
        assertThat(dup).isEmpty()

        // Complete pt2 (+15 XP) -> triggers Project Clear Bonus (+150 XP)
        ledger = ledger + XpLedger.planEarn(
            ledger, today, 2_000L, XpSource.NOISE_TASK, XpReference.projectTask(pt2.id),
            XpEconomy.NOISE_TASK_XP, idGenerator = ::nextId,
        )
        val clearEval = ProjectEngine.evaluateClearBonus(
            project,
            listOf(pt1.copy(isCompleted = true), pt2.copy(isCompleted = true)),
        ) as ProjectClearEvaluation.AwardClearBonus
        ledger = ledger + XpLedger.planEarn(
            ledger, today, 2_500L, XpSource.PROJECT_CLEAR_BONUS, XpReference.projectClear(project.id),
            clearEval.bonusXp, idGenerator = ::nextId,
        )
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(245) // 80 + 15 + 150
    }

    @Test
    fun `Scenario 6 - 3 of 3 Signal cap full delete completed Signal revoke XP then add replacement Signal`() {
        val today = LocalDate.of(2026, 12, 27)
        val s1 = TodayTask("s1", today, "S1", TaskKind.SIGNAL, isCompleted = true)
        val s2 = TodayTask("s2", today, "S2", TaskKind.SIGNAL, isCompleted = true)
        val s3 = TodayTask("s3", today, "S3", TaskKind.SIGNAL, isCompleted = true)
        var tasks = listOf(s1, s2, s3)
        var ledger = emptyList<XpEvent>()
        tasks.forEachIndexed { idx, t ->
            ledger = ledger + XpLedger.planEarn(ledger, today, idx * 1_000L, XpSource.SIGNAL_TASK, SignalCapEngine.xpReferenceFor(t), 80, idGenerator = ::nextId)
        }

        // 4th Signal blocked even though all 3 are completed!
        assertThat(SignalCapEngine.canAddTask(tasks, today, TaskKind.SIGNAL))
            .isEqualTo(SignalCapDecision.SlotsFull(3, 3))

        // Delete s3 -> frees slot AND revokes its 80 XP
        val deletePlan = SignalCapEngine.planDeleteTask(tasks, "s3", ledger, 10_000L, { false }, ::nextId)!!
        tasks = deletePlan.remainingTasksForDay
        ledger = ledger + deletePlan.ledgerEventsToAppend
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(160)
        assertThat(SignalCapEngine.canAddTask(tasks, today, TaskKind.SIGNAL)).isEqualTo(SignalCapDecision.Allowed)

        // Add replacement s4 and complete it -> back to 3/3 slots and 240 XP
        val s4 = TodayTask("s4", today, "Replacement Signal", TaskKind.SIGNAL, isCompleted = true)
        tasks = tasks + s4
        ledger = ledger + XpLedger.planEarn(ledger, today, 11_000L, XpSource.SIGNAL_TASK, SignalCapEngine.xpReferenceFor(s4), 80, idGenerator = ::nextId)
        assertThat(SignalCapEngine.occupiedSignalSlots(tasks, today)).isEqualTo(3)
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(240)
    }

    @Test
    fun `Scenario 7 - Missed day consumes Main Freeze and moves unfinished tasks while honoring Signal cap`() {
        val yesterday = LocalDate.of(2026, 12, 26)
        val today = LocalDate.of(2026, 12, 27)
        val unfinishedSignals = listOf(
            TodayTask("u1", yesterday, "Carryover 1", TaskKind.SIGNAL, isCompleted = false),
            TodayTask("u2", yesterday, "Carryover 2", TaskKind.SIGNAL, isCompleted = false),
        )

        val rollover = RolloverEngine.settleUpTo(
            previousState = StreakState(currentMainStreak = 9, longestMainStreak = 9, mainFreezeWallet = 1, lastActiveLogicalDate = yesterday),
            routines = emptyList(),
            currentLogicalDate = today,
            historyByDate = mapOf(
                yesterday to DayClosureInput(
                    activity = DailyActivitySnapshot.empty(yesterday),
                    unfinishedTodayTasks = unfinishedSignals,
                ),
            ),
        )
        assertThat(rollover.processedDays.single().mainOutcome).isEqualTo(MainDayOutcome.FROZEN)
        assertThat(rollover.updatedStreakState.currentMainStreak).isEqualTo(9)
        assertThat(rollover.updatedStreakState.mainFreezeWallet).isEqualTo(0)
        assertThat(rollover.yesterdayUnfinishedTasks).hasSize(2)

        // Today already has 2 Signals -> moving 2 carryover Signals allows 1 and blocks 1
        val existingToday = listOf(
            TodayTask("t1", today, "New 1", TaskKind.SIGNAL),
            TodayTask("t2", today, "New 2", TaskKind.SIGNAL),
        )
        val movePlan = RolloverEngine.planMoveTasksToToday(rollover.yesterdayUnfinishedTasks, existingToday, today)
        assertThat(movePlan.movedTasks).hasSize(1)
        assertThat(movePlan.blockedSignalTasks).hasSize(1)
    }

    @Test
    fun `Scenario 8 - Domain model invariants reject invalid negative or out-of-bounds states`() {
        val today = LocalDate.of(2026, 12, 27)
        assertThrows(IllegalArgumentException::class.java) { StreakState(mainFreezeWallet = 4) }
        assertThrows(IllegalArgumentException::class.java) { StreakState(routineFreezeWallet = -1) }
        assertThrows(IllegalArgumentException::class.java) {
            Routine("r", "Bad Check", RoutineBucket.MORNING, RoutineMode.CHECK, targetCount = 2, createdLogicalDate = today)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Exam("e", "b", "Bad Score", today, score = 25)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DailyActivitySnapshot(today, totalTodayTasks = 2, completedTodayTasks = 3, totalSignalTasks = 1, completedSignalTasks = 1, loggedStudyMinutes = 10)
        }
    }
}

package app.promise.core.data.repository

import app.promise.core.data.local.LocalDatabaseResetter
import app.promise.core.data.local.TransactionRunner
import app.promise.core.data.local.dao.GamificationStateDao
import app.promise.core.data.local.dao.ProjectDao
import app.promise.core.data.local.dao.RoutineDao
import app.promise.core.data.local.dao.StudyDao
import app.promise.core.data.local.dao.SyncOutboxDao
import app.promise.core.data.local.dao.TodayTaskDao
import app.promise.core.data.local.dao.XpLedgerDao
import app.promise.core.data.local.entity.UserGamificationStateEntity
import app.promise.core.data.local.mapper.PromiseJson
import app.promise.core.data.local.mapper.toActiveBooster
import app.promise.core.data.local.mapper.toClaimedAchievements
import app.promise.core.data.local.mapper.toDomain
import app.promise.core.data.local.mapper.toEntity
import app.promise.core.data.local.mapper.toStreakState
import app.promise.core.data.sync.SyncCollections
import app.promise.core.data.sync.SyncCoordinator
import app.promise.core.data.time.TestModeClockController
import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.achievement.AchievementEngine
import app.promise.core.domain.achievement.AchievementLevelUp
import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineMode
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.model.StudyOutputTag
import app.promise.core.domain.model.StudyTargetType
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TaskOrigin
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.model.XpBooster
import app.promise.core.domain.quest.ChestReward
import app.promise.core.domain.rank.RankLadder
import app.promise.core.domain.rank.RankProgress
import app.promise.core.domain.rank.RankTier
import app.promise.core.domain.rollover.MainDayOutcome
import app.promise.core.domain.streak.DailyActivitySnapshot
import app.promise.core.domain.streak.StreakEngine
import app.promise.core.domain.time.DayClock
import app.promise.core.domain.xp.XpEconomy
import app.promise.core.domain.xp.XpEvent
import app.promise.core.domain.xp.XpEventType
import app.promise.core.domain.xp.XpLedger
import app.promise.core.domain.xp.XpSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.serialization.encodeToString
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class TestChestPreview {
    XP_BONUS,
    MAIN_FREEZE,
    XP_BOOSTER_2X,
}

data class TestModeSnapshot(
    val testModeEnabled: Boolean = false,
    val dayOffsetDays: Int = 0,
    val logicalDate: LocalDate = LocalDate.of(2026, 1, 1),
    val totalXp: Int = 0,
    val rankProgress: RankProgress = RankLadder.progressForXp(0),
    val streakState: StreakState = StreakState(),
    val todayStreakTier: DailyStreakTier = DailyStreakTier.NONE,
    val displayedMainStreak: Int = 0,
    val todayStudyMinutes: Int = 0,
    val activeBooster: XpBooster? = null,
    val completedQuestsCount: Int = 0,
    val weeklyChestOpened: Boolean = false,
)

/**
 * Interactive QA Lab controller behind Settings -> Test Mode.
 * Allows testing every Promise mechanic (04:00 AM rollover, streaks, freezes, 2x booster,
 * ranks, weekly quests, celebrations, seeded multi-screen demo data, and factory reset)
 * cleanly through real domain & repository paths.
 */
interface TestModeRepository {
    fun observeSnapshot(): Flow<TestModeSnapshot>

    suspend fun setTestModeEnabled(enabled: Boolean)
    suspend fun advanceDaysAndRollover(days: Int): String
    suspend fun jumpToNextSaturdayAndRollover(): String
    suspend fun resetClockToLive(): String

    suspend fun qualifyNormalStreakToday(): String
    suspend fun qualifySuperStreakToday(): String
    suspend fun setMainStreakDays(streakDays: Int): String
    suspend fun setFreezeWallets(mainFreezes: Int, routineFreezes: Int): String
    suspend fun toggle2xBooster(): String

    suspend fun grantTestXp(amount: Int): String
    suspend fun jumpToNextRank(): String
    suspend fun completeAllWeeklyQuests(): String

    fun previewRankUp(targetLevel: Int)
    fun previewAchievement(category: AchievementCategory, level: Int = 1)
    fun previewProjectCleared()
    fun previewWeeklyChest(variant: TestChestPreview)

    suspend fun seedFullDemoWorkspace(): String
    suspend fun wipeAllLocalData(): String
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class DefaultTestModeRepository @Inject constructor(
    private val dayClock: DayClock,
    private val clockController: TestModeClockController,
    private val transactionRunner: TransactionRunner,
    private val databaseResetter: LocalDatabaseResetter,
    private val todayTaskDao: TodayTaskDao,
    private val projectDao: ProjectDao,
    private val studyDao: StudyDao,
    private val routineDao: RoutineDao,
    private val xpLedgerDao: XpLedgerDao,
    private val gamificationStateDao: GamificationStateDao,
    private val syncOutboxDao: SyncOutboxDao,
    private val todayRepository: TodayRepository,
    private val studyRepository: StudyRepository,
    private val projectRepository: ProjectRepository,
    private val routineRepository: RoutineRepository,
    private val sideEffects: GamificationSideEffectProcessor,
    private val celebrationBus: CelebrationEventBus,
) : TestModeRepository {

    private val shortDateFmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)

    override fun observeSnapshot(): Flow<TestModeSnapshot> =
        combine(
            clockController.testModeEnabled,
            clockController.dayOffsetDays,
        ) { enabled, offset ->
            enabled to offset
        }.flatMapLatest { (enabled, offset) ->
            val logicalDate = dayClock.logicalDateAt()
            val dateStr = logicalDate.toString()
            val anchorStr = dayClock.questWeekAnchorForDate(logicalDate).toString()

            val coreMetrics = combine(
                todayTaskDao.observeForDate(dateStr),
                studyDao.observeStudyMinutesForDate(dateStr),
                xpLedgerDao.observeAll(),
                gamificationStateDao.observeState(),
                gamificationStateDao.observeWeeklyQuestCycle(anchorStr),
            ) { tasks, studyMin, xpEntities, stateEntity, questCycle ->
                val domainTasks = tasks.map { it.toDomain() }
                val snap = DailyActivitySnapshot.from(logicalDate, domainTasks, studyMin)
                val eval = StreakEngine.evaluate(snap)
                val streakState = stateEntity?.toStreakState() ?: StreakState()
                val totalXp = XpLedger.totalXp(xpEntities.map { it.toDomain() })
                val booster = stateEntity?.toActiveBooster()?.takeIf {
                    it.isActiveAt(dayClock.nowInstant().toEpochMilli())
                }
                val domainCycle = questCycle?.toDomain()
                val completedQuests = domainCycle?.allQuests?.count { it.isCompleted } ?: 0

                TestModeSnapshot(
                    testModeEnabled = enabled,
                    dayOffsetDays = offset,
                    logicalDate = logicalDate,
                    totalXp = totalXp,
                    rankProgress = RankLadder.progressForXp(totalXp),
                    streakState = streakState,
                    todayStreakTier = eval.tier,
                    displayedMainStreak = StreakEngine.displayedMainStreak(streakState.currentMainStreak, eval.tier),
                    todayStudyMinutes = studyMin,
                    activeBooster = booster,
                    completedQuestsCount = completedQuests,
                    weeklyChestOpened = domainCycle?.chestOpened ?: false,
                )
            }
            coreMetrics
        }

    override suspend fun setTestModeEnabled(enabled: Boolean) {
        val hadOffset = clockController.dayOffsetDays.value != 0
        clockController.setTestModeEnabled(enabled)
        if (!enabled && hadOffset) {
            realignLastActiveDateToCurrentClock()
        }
    }

    override suspend fun advanceDaysAndRollover(days: Int): String {
        require(days > 0) { "days must be positive" }
        val beforeDate = dayClock.logicalDateAt()
        val beforeNow = dayClock.nowInstant().toEpochMilli()

        // Ensure Day-0 account has an anchored lastActiveLogicalDate so rollover evaluates beforeDate!
        transactionRunner.runInTransaction {
            val state = gamificationStateDao.getState() ?: UserGamificationStateEntity()
            if (state.lastActiveLogicalDate == null) {
                val anchored = state.copy(
                    lastActiveLogicalDate = beforeDate.toString(),
                    updatedAtEpochMs = beforeNow,
                )
                gamificationStateDao.upsertState(anchored)
            }
        }

        clockController.shiftDays(days)
        val afterDate = dayClock.logicalDateAt()
        val rollover = todayRepository.runLazyRolloverIfNeeded()
        val offsetLabel = formatOffset(clockController.dayOffsetDays.value)
        val dateLabel = afterDate.format(shortDateFmt)

        val lastOutcome = rollover.processedDays.lastOrNull()?.mainOutcome
        val outcomeDetail = when {
            rollover.totalMainFreezesConsumed > 0 ->
                "Main Freeze used (${rollover.updatedStreakState.mainFreezeWallet}/3 left)"
            lastOutcome == MainDayOutcome.SUPER_STREAK ->
                "Super Streak closed · ${rollover.updatedStreakState.currentMainStreak}d"
            lastOutcome == MainDayOutcome.STREAK ->
                "Streak closed · ${rollover.updatedStreakState.currentMainStreak}d"
            lastOutcome == MainDayOutcome.BROKEN ->
                "Streak broken -> 0d"
            else ->
                "Streak ${rollover.updatedStreakState.currentMainStreak}d"
        }

        val unfinishedSuffix = if (rollover.yesterdayUnfinishedTasks.isNotEmpty()) {
            " · ${rollover.yesterdayUnfinishedTasks.size} unfinished"
        } else {
            ""
        }

        return "$dateLabel ($offsetLabel) · $outcomeDetail$unfinishedSuffix"
    }

    override suspend fun jumpToNextSaturdayAndRollover(): String {
        val current = dayClock.logicalDateAt()
        val nextSaturday = current.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
        val deltaDays = (nextSaturday.toEpochDay() - current.toEpochDay()).toInt().coerceAtLeast(1)
        val summary = advanceDaysAndRollover(deltaDays)
        return "New Quest Week · $summary"
    }

    override suspend fun resetClockToLive(): String {
        clockController.resetOffset()
        realignLastActiveDateToCurrentClock()
        val liveDate = dayClock.logicalDateAt().format(shortDateFmt)
        return "Clock restored to live ($liveDate)"
    }

    override suspend fun qualifyNormalStreakToday(): String {
        val today = dayClock.logicalDateAt()
        ensureAnchorInitialized(today)

        val existing = todayTaskDao.getForDate(today.toString()).map { it.toDomain() }
        val completedSignals = existing.count { it.kind == TaskKind.SIGNAL && it.isCompleted }
        if (completedSignals == 0) {
            val incompleteSignal = existing.firstOrNull { it.kind == TaskKind.SIGNAL && !it.isCompleted }
            if (incompleteSignal != null) {
                todayRepository.toggleTaskCompletion(incompleteSignal.id)
            } else {
                val added = todayRepository.addTask(
                    logicalDate = today,
                    title = "QA Signal · Ship core milestone",
                    kind = TaskKind.SIGNAL,
                )
                if (added is AddTodayTaskResult.Added) {
                    todayRepository.toggleTaskCompletion(added.task.id)
                }
            }
        }

        val currentStudy = studyDao.getStudyMinutesForDate(today.toString())
        val neededStudy = (30 - currentStudy).coerceAtLeast(0)
        if (neededStudy > 0) {
            val targetBookId = ensureQaBookId()
            studyRepository.logStudySession(
                targetType = StudyTargetType.BOOK,
                targetId = targetBookId,
                durationMinutes = neededStudy.coerceAtLeast(XpEconomy.STUDY_MIN_LOG_MINUTES),
                outputTag = StudyOutputTag.PRACTICE,
                note = "QA Lab normal streak session",
            )
        }

        return "Normal Streak active today (1+ Signal & 30m+ Study)"
    }

    override suspend fun qualifySuperStreakToday(): String {
        val today = dayClock.logicalDateAt()
        ensureAnchorInitialized(today)

        var existing = todayTaskDao.getForDate(today.toString()).map { it.toDomain() }
        var signals = existing.filter { it.kind == TaskKind.SIGNAL }

        // Ensure at least 2 Signal tasks exist today
        var index = signals.size + 1
        while (signals.size < 2) {
            val added = todayRepository.addTask(
                logicalDate = today,
                title = "QA Super Signal #$index",
                kind = TaskKind.SIGNAL,
            )
            if (added !is AddTodayTaskResult.Added) break
            index++
            existing = todayTaskDao.getForDate(today.toString()).map { it.toDomain() }
            signals = existing.filter { it.kind == TaskKind.SIGNAL }
        }

        // Complete every Signal task for today (Super Streak requires 100% of Signals, min 2)
        for (task in signals.filter { !it.isCompleted }) {
            todayRepository.toggleTaskCompletion(task.id)
        }

        val currentStudy = studyDao.getStudyMinutesForDate(today.toString())
        val neededStudy = (90 - currentStudy).coerceAtLeast(0)
        if (neededStudy > 0) {
            val targetBookId = ensureQaBookId()
            studyRepository.logStudySession(
                targetType = StudyTargetType.BOOK,
                targetId = targetBookId,
                durationMinutes = neededStudy.coerceAtLeast(XpEconomy.STUDY_MIN_LOG_MINUTES),
                outputTag = StudyOutputTag.PRACTICE,
                note = "QA Lab super streak deep session",
            )
        }

        return "Super Streak active (+50% daily XP & 90m+ Study)"
    }

    override suspend fun setMainStreakDays(streakDays: Int): String {
        val safeDays = streakDays.coerceAtLeast(0)
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()

        transactionRunner.runInTransaction {
            val existing = gamificationStateDao.getState() ?: UserGamificationStateEntity()
            val streak = existing.toStreakState()
            val updated = streak.copy(
                currentMainStreak = safeDays,
                longestMainStreak = maxOf(streak.longestMainStreak, safeDays),
                consecutiveFreezeFreeStreakDays = safeDays % StreakState.DAYS_PER_FREEZE_EARN,
                lastActiveLogicalDate = today,
            ).toEntity(
                booster = existing.toActiveBooster(),
                claimedAchievements = existing.toClaimedAchievements(),
                updatedAtEpochMs = now,
            )
            gamificationStateDao.upsertState(updated)
            sideEffects.commitEventsAndProcessSideEffects(
                previousLedger = xpLedgerDao.getAll().map { it.toDomain() },
                primaryEvents = emptyList(),
                logicalDate = today,
                nowEpochMs = now,
            )
        }

        return "Main Streak set to ${safeDays}d"
    }

    override suspend fun setFreezeWallets(mainFreezes: Int, routineFreezes: Int): String {
        val safeMain = mainFreezes.coerceIn(0, StreakState.MAX_MAIN_FREEZES)
        val safeRoutine = routineFreezes.coerceIn(0, StreakState.MAX_ROUTINE_FREEZES)
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()

        transactionRunner.runInTransaction {
            val existing = gamificationStateDao.getState() ?: UserGamificationStateEntity()
            val updated = existing.toStreakState().copy(
                mainFreezeWallet = safeMain,
                routineFreezeWallet = safeRoutine,
                lastActiveLogicalDate = existing.toStreakState().lastActiveLogicalDate ?: today,
            ).toEntity(
                booster = existing.toActiveBooster(),
                claimedAchievements = existing.toClaimedAchievements(),
                updatedAtEpochMs = now,
            )
            gamificationStateDao.upsertState(updated)
        }

        return "Freezes updated · Main $safeMain/3 · Routine $safeRoutine/3"
    }

    override suspend fun toggle2xBooster(): String {
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()
        var activated = false

        transactionRunner.runInTransaction {
            val existing = gamificationStateDao.getState() ?: UserGamificationStateEntity()
            val currentBooster = existing.toActiveBooster()?.takeIf { it.isActiveAt(now) }
            val nextBooster = if (currentBooster != null) {
                activated = false
                null
            } else {
                activated = true
                XpBooster(grantedAtEpochMs = now, expiresAtEpochMs = now + XpBooster.DURATION_MS)
            }
            val updated = existing.toStreakState().copy(
                lastActiveLogicalDate = existing.toStreakState().lastActiveLogicalDate ?: today,
            ).toEntity(
                booster = nextBooster,
                claimedAchievements = existing.toClaimedAchievements(),
                updatedAtEpochMs = now,
            )
            gamificationStateDao.upsertState(updated)
        }

        return if (activated) "2x XP Booster active for 24h" else "2x XP Booster cleared"
    }

    override suspend fun grantTestXp(amount: Int): String {
        require(amount > 0) { "amount must be positive" }
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()

        val feedback = transactionRunner.runInTransaction {
            val previousLedger = xpLedgerDao.getAll().map { it.toDomain() }
            val event = XpEvent(
                id = UUID.randomUUID().toString(),
                logicalDate = today,
                timestampEpochMs = now,
                type = XpEventType.BONUS,
                source = XpSource.WEEKLY_CHEST,
                referenceId = "qa_lab_xp:${UUID.randomUUID()}",
                baseXp = amount,
                boosterXp = 0,
                deltaXp = amount,
            )
            sideEffects.commitEventsAndProcessSideEffects(
                previousLedger = previousLedger,
                primaryEvents = listOf(event),
                logicalDate = today,
                nowEpochMs = now,
            )
        }

        val rankUp = feedback.rankUp
        return if (rankUp != null) {
            "+$amount XP · Promoted to ${rankUp.newRank.displayName}!"
        } else {
            "+$amount XP · Total ${feedback.newTotalXp} XP"
        }
    }

    override suspend fun jumpToNextRank(): String {
        val currentXp = XpLedger.totalXp(xpLedgerDao.getAll().map { it.toDomain() })
        val progress = RankLadder.progressForXp(currentXp)
        if (progress.isMaxRank) {
            previewRankUp(RankTier.APEX.level)
            return "Already Max Rank (Apex) · Showing Rank-Up preview"
        }
        val needed = progress.xpRemainingToNextRank.coerceAtLeast(1)
        return grantTestXp(needed)
    }

    override suspend fun completeAllWeeklyQuests(): String {
        val today = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()

        transactionRunner.runInTransaction {
            val cycleEntity = sideEffects.ensureCurrentWeeklyQuestCycle(today, now)
            val cycle = cycleEntity.toDomain()
            val completedCycle = cycle.copy(
                bronze = cycle.bronze.copy(
                    currentValue = cycle.bronze.template.primaryTarget,
                    isCompleted = true,
                    isRewardClaimed = true,
                ),
                silver = cycle.silver.copy(
                    currentValue = cycle.silver.template.primaryTarget,
                    isCompleted = true,
                    isRewardClaimed = true,
                ),
                gold = cycle.gold.copy(
                    currentValue = cycle.gold.template.primaryTarget,
                    secondaryCurrentValue = cycle.gold.template.secondaryTarget,
                    isCompleted = true,
                    isRewardClaimed = true,
                ),
                chestOpened = false,
            )
            val updatedEntity = completedCycle.toEntity(now)
            gamificationStateDao.upsertWeeklyQuestCycle(updatedEntity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    collection = SyncCollections.WEEKLY_QUEST_CYCLES,
                    documentId = updatedEntity.weekAnchorSaturday,
                    payloadJson = PromiseJson.instance.encodeToString(updatedEntity),
                    timestampEpochMs = now,
                ),
            )
        }

        return "All 3 Weekly Quests done · Open Weekly Chest in Progress!"
    }

    override fun previewRankUp(targetLevel: Int) {
        val clampedLevel = targetLevel.coerceIn(RankTier.EMBER.level, RankTier.APEX.level)
        val newRank = RankLadder.orderedTiers.first { it.level == clampedLevel }
        val prevRank = RankLadder.orderedTiers.firstOrNull { it.level == clampedLevel - 1 } ?: RankTier.NOVICE
        celebrationBus.enqueueRankUpPreview(
            previousRank = prevRank,
            newRank = newRank,
            totalXp = newRank.requiredXp,
        )
    }

    override fun previewAchievement(category: AchievementCategory, level: Int) {
        val clamped = level.coerceIn(1, AchievementEngine.MAX_LEVEL)
        celebrationBus.enqueueAchievementPreview(
            AchievementLevelUp(
                category = category,
                newLevel = clamped,
                xpReward = AchievementEngine.xpForLevel(clamped),
            ),
        )
    }

    override fun previewProjectCleared() {
        celebrationBus.enqueueProjectClearedPreview(XpEconomy.PROJECT_CLEAR_BONUS_XP)
    }

    override fun previewWeeklyChest(variant: TestChestPreview) {
        val now = dayClock.nowInstant().toEpochMilli()
        val reward = when (variant) {
            TestChestPreview.XP_BONUS -> ChestReward.XpBonus(XpEconomy.WEEKLY_CHEST_XP_BONUS)
            TestChestPreview.MAIN_FREEZE -> ChestReward.MainFreeze(newWalletBalance = 2)
            TestChestPreview.XP_BOOSTER_2X -> ChestReward.XpBooster2x(
                booster = XpBooster(grantedAtEpochMs = now, expiresAtEpochMs = now + XpBooster.DURATION_MS),
            )
        }
        celebrationBus.enqueueChestOpened(reward)
    }

    override suspend fun seedFullDemoWorkspace(): String {
        databaseResetter.clearAllLocalTables()
        celebrationBus.clearAll()
        clockController.resetOffset()

        val today = dayClock.logicalDateAt()
        val yesterday = today.minusDays(1)
        val now = dayClock.nowInstant().toEpochMilli()

        // 1. Seed base streak & freeze wallet (Day 6 streak -> 1 day away from earning a freeze!)
        transactionRunner.runInTransaction {
            val baseState = StreakState(
                currentMainStreak = 6,
                longestMainStreak = 9,
                consecutiveFreezeFreeStreakDays = 6,
                consecutiveFreezeFreeSuperStreakDays = 2,
                mainFreezeWallet = 2,
                routineFreezeWallet = 1,
                consecutivePerfectRoutineDays = 4,
                totalSuperStreakDays = 4,
                totalPerfectRoutineDays = 8,
                lastActiveLogicalDate = today,
            ).toEntity(
                booster = null,
                claimedAchievements = emptyMap(),
                updatedAtEpochMs = now,
            )
            gamificationStateDao.upsertState(baseState)
        }

        // 2. Seed an unfinished task from yesterday so the Yesterday Rollover Banner appears on Today!
        val yesterdayTask = TodayTask(
            id = UUID.randomUUID().toString(),
            logicalDate = yesterday,
            title = "Review yesterday's lecture notes",
            kind = TaskKind.SIGNAL,
            origin = TaskOrigin.MANUAL,
            sourceId = null,
            isCompleted = false,
            completedAtEpochMs = null,
        )
        todayTaskDao.upsert(yesterdayTask.toEntity(updatedAtEpochMs = now))

        // 3. Seed Today tasks (2 Signals: 1 done, 1 active; 2 Noise: 1 done, 1 active)
        val s1 = todayRepository.addTask(today, "Finish Algorithms chapter 3 summary", TaskKind.SIGNAL)
        if (s1 is AddTodayTaskResult.Added) todayRepository.toggleTaskCompletion(s1.task.id)
        todayRepository.addTask(today, "Solve 15 Calculus practice problems", TaskKind.SIGNAL)

        val n1 = todayRepository.addTask(today, "Reply to lab partner message", TaskKind.NOISE)
        if (n1 is AddTodayTaskResult.Added) todayRepository.toggleTaskCompletion(n1.task.id)
        todayRepository.addTask(today, "Clean desk & organize cables", TaskKind.NOISE)

        // 4. Seed Daily Routines across Morning / Day / Night
        val rMorning = routineRepository.createRoutine("Morning sunlight & stretch", RoutineBucket.MORNING, RoutineMode.CHECK)
        val rHydrate = routineRepository.createRoutine("Drink water", RoutineBucket.MORNING, RoutineMode.COUNTER, targetCount = 6)
        val rWalk = routineRepository.createRoutine("Afternoon walk", RoutineBucket.DAY, RoutineMode.CHECK)
        val rRead = routineRepository.createRoutine("Read 20 pages before bed", RoutineBucket.NIGHT, RoutineMode.CHECK)
        routineRepository.tapRoutine(rMorning.id, today)
        routineRepository.tapRoutine(rHydrate.id, today)
        routineRepository.tapRoutine(rHydrate.id, today)
        routineRepository.tapRoutine(rHydrate.id, today)
        // Give seeded routines realistic active streaks so flame badges appear
        val seededRoutines = routineDao.getActiveRoutines().map { entity ->
            val streak = when (entity.id) {
                rMorning.id -> 6
                rHydrate.id -> 4
                rWalk.id -> 3
                rRead.id -> 5
                else -> 2
            }
            entity.copy(currentStreak = streak, longestStreak = streak + 2, updatedAtEpochMs = now)
        }
        routineDao.upsertRoutines(seededRoutines)

        // 5. Seed Study Hub: 2 Books, 2 Homeworks, 1 Upcoming Exam, 1 Past Exam (Awaiting Score), 35m Session
        val calcBook = studyRepository.createBookWithChapters("Calculus II", 0xFF3E63F4L, 5)
        val physBook = studyRepository.createBookWithChapters("Physics Mechanics", 0xFF2ED997L, 4)
        val calcChapters = studyDao.getChaptersForBook(calcBook.id)
        val physChapters = studyDao.getChaptersForBook(physBook.id)

        studyRepository.createHomework(calcBook.id, calcBook.title, "Problem Set #4 — Integration", today.plusDays(2))
        val hw2 = studyRepository.createHomework(physBook.id, physBook.title, "Kinematics Lab Report", today.plusDays(1))
        studyRepository.toggleHomeworkCompletion(hw2.id)

        val upcomingExam = studyRepository.createExam(
            bookId = calcBook.id,
            title = "Calculus Midterm",
            examDate = today.plusDays(5),
            chapterIds = calcChapters.take(3).map { it.id },
        )
        // Complete a couple of stages on the upcoming exam
        calcChapters.firstOrNull()?.let { ch ->
            studyRepository.toggleExamStage(upcomingExam.id, ch.id, ExamStage.READ)
            studyRepository.toggleExamStage(upcomingExam.id, ch.id, ExamStage.PRACTICE)
        }

        // Past-date exam so user can immediately test the "Log Exam Score (0–20)" sheet!
        studyRepository.createExam(
            bookId = physBook.id,
            title = "Mechanics Quiz #2",
            examDate = today.minusDays(1),
            chapterIds = physChapters.take(2).map { it.id },
        )

        studyRepository.logStudySession(
            targetType = StudyTargetType.BOOK,
            targetId = calcBook.id,
            durationMinutes = 35,
            outputTag = StudyOutputTag.PRACTICE,
            note = "Seeded demo focus session",
        )

        // 6. Seed Projects Hub: 2 Projects (1 is 1 task away from triggering Project Clear Bonus!)
        val launchProject = projectRepository.createProject("Promise v1 Launch", 0xFF8B6EFFL, today.plusDays(6))
        val p1t1 = projectRepository.addProjectTask(launchProject.id, "Finalize icon stickers", TaskKind.SIGNAL)
        val p1t2 = projectRepository.addProjectTask(launchProject.id, "Verify zero Material 3 build", TaskKind.SIGNAL)
        projectRepository.addProjectTask(launchProject.id, "Tap me to trigger Project Clear (+150 XP)!", TaskKind.SIGNAL)
        projectRepository.toggleProjectTaskCompletion(p1t1.id)
        projectRepository.toggleProjectTaskCompletion(p1t2.id)

        val designProject = projectRepository.createProject("Personal Portfolio", 0xFF3FD0FFL, today.plusDays(14))
        val p2t1 = projectRepository.addProjectTask(designProject.id, "Draft hero typography", TaskKind.NOISE)
        projectRepository.addProjectTask(designProject.id, "Build interactive case study", TaskKind.SIGNAL)
        projectRepository.addProjectTask(designProject.id, "Configure custom domain", TaskKind.NOISE)
        projectRepository.toggleProjectTaskCompletion(p2t1.id)

        // Ensure weekly quests exist & have live progress reflected, and clear any celebrations fired during seeding
        sideEffects.ensureCurrentWeeklyQuestCycle(today, now)
        celebrationBus.clearAll()

        return "Demo workspace seeded across Today, Routines, Study, Projects & Progress!"
    }

    override suspend fun wipeAllLocalData(): String {
        databaseResetter.clearAllLocalTables()
        celebrationBus.clearAll()
        clockController.resetOffset()
        return "All local data wiped · Fresh Day-0 state"
    }

    private suspend fun ensureAnchorInitialized(today: LocalDate) {
        val now = dayClock.nowInstant().toEpochMilli()
        transactionRunner.runInTransaction {
            val state = gamificationStateDao.getState() ?: UserGamificationStateEntity()
            if (state.lastActiveLogicalDate == null) {
                gamificationStateDao.upsertState(
                    state.copy(lastActiveLogicalDate = today.toString(), updatedAtEpochMs = now),
                )
            }
        }
    }

    private suspend fun ensureQaBookId(): String {
        val existing = studyDao.getAllBooksIncludingDeleted().firstOrNull { !it.isDeleted }
        if (existing != null) return existing.id
        return studyRepository.createBookWithChapters("QA Study Sandbox", 0xFF3E63F4L, 2).id
    }

    private suspend fun realignLastActiveDateToCurrentClock() {
        val liveDate = dayClock.logicalDateAt()
        val now = dayClock.nowInstant().toEpochMilli()
        transactionRunner.runInTransaction {
            val state = gamificationStateDao.getState() ?: return@runInTransaction
            val stored = state.lastActiveLogicalDate?.let { LocalDate.parse(it) }
            if (stored != null && stored.isAfter(liveDate)) {
                gamificationStateDao.upsertState(
                    state.copy(
                        lastActiveLogicalDate = liveDate.toString(),
                        updatedAtEpochMs = now,
                    ),
                )
            }
        }
    }

    private fun formatOffset(offset: Int): String = when {
        offset > 0 -> "+${offset}d"
        offset < 0 -> "${offset}d"
        else -> "Live"
    }
}

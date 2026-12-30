package app.promise.core.data.repository

import app.promise.core.data.local.dao.GamificationStateDao
import app.promise.core.data.local.dao.ProjectDao
import app.promise.core.data.local.dao.RoutineDao
import app.promise.core.data.local.dao.StudyDao
import app.promise.core.data.local.dao.SyncOutboxDao
import app.promise.core.data.local.dao.TodayTaskDao
import app.promise.core.data.local.dao.XpLedgerDao
import app.promise.core.data.local.entity.UserGamificationStateEntity
import app.promise.core.data.local.entity.WeeklyQuestCycleEntity
import app.promise.core.data.local.mapper.PromiseJson
import app.promise.core.data.local.mapper.toActiveBooster
import app.promise.core.data.local.mapper.toClaimedAchievements
import app.promise.core.data.local.mapper.toDomain
import app.promise.core.data.local.mapper.toEntity
import app.promise.core.data.local.mapper.toStreakState
import app.promise.core.data.sync.SyncCollections
import app.promise.core.data.sync.SyncCoordinator
import app.promise.core.domain.achievement.AchievementEngine
import app.promise.core.domain.achievement.AchievementLevelUp
import app.promise.core.domain.achievement.AchievementStats
import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TaskOrigin
import app.promise.core.domain.quest.ActiveWeeklyQuest
import app.promise.core.domain.quest.QuestDrawContext
import app.promise.core.domain.quest.QuestEngine
import app.promise.core.domain.quest.WeeklyQuestMetrics
import app.promise.core.domain.rank.RankLadder
import app.promise.core.domain.rank.RankUpEvent
import app.promise.core.domain.routine.RoutineEngine
import app.promise.core.domain.streak.DailyActivitySnapshot
import app.promise.core.domain.streak.StreakEngine
import app.promise.core.domain.time.DayClock
import app.promise.core.domain.xp.XpEvent
import app.promise.core.domain.xp.XpLedger
import app.promise.core.domain.xp.XpReference
import app.promise.core.domain.xp.XpSource
import kotlinx.serialization.encodeToString
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * Deterministic feedback emitted by any mutating repository operation so feature screens
 * can trigger exact Celebration Overlays (Rank-Up, Achievement Level-Up, Project Clear,
 * Weekly Quest Completion) with zero gamification logic inside UI layers.
 */
data class GamificationFeedback(
    val xpDelta: Int = 0,
    val newTotalXp: Int = 0,
    val rankUp: RankUpEvent? = null,
    val newlyUnlockedAchievements: List<AchievementLevelUp> = emptyList(),
    val newlyCompletedQuests: List<ActiveWeeklyQuest> = emptyList(),
    val projectClearBonusAwarded: Boolean = false,
) {
    companion object {
        val EMPTY = GamificationFeedback()
    }
}

/**
 * Internal atomic processor executed inside a Room transaction after any state change:
 * - Appends primary [XpEvent]s to [XpLedgerDao] + [SyncOutboxDao].
 * - Evaluates Weekly Quests for the current Saturday cycle and awards quest XP cleanly once.
 * - Evaluates all 8 Achievements and awards newly crossed level payouts cleanly once.
 * - Detects Rank-Up across total ledger delta.
 */
@Singleton
class GamificationSideEffectProcessor @Inject constructor(
    private val dayClock: DayClock,
    private val todayTaskDao: TodayTaskDao,
    private val projectDao: ProjectDao,
    private val studyDao: StudyDao,
    private val routineDao: RoutineDao,
    private val xpLedgerDao: XpLedgerDao,
    private val gamificationStateDao: GamificationStateDao,
    private val syncOutboxDao: SyncOutboxDao,
    private val celebrationBus: CelebrationEventBus,
) {
    /**
     * Evaluates whether [logicalDate] currently qualifies for Super Streak based on Room state.
     */
    suspend fun isSuperStreakActiveFor(logicalDate: LocalDate): Boolean {
        val dateStr = logicalDate.toString()
        val tasks = todayTaskDao.getForDate(dateStr).map { it.toDomain() }
        val studyMinutes = studyDao.getStudyMinutesForDate(dateStr)
        val snap = DailyActivitySnapshot.from(logicalDate, tasks, studyMinutes)
        return StreakEngine.evaluate(snap).isSuperStreakQualified
    }

    /**
     * Builds the real-time workspace context so Weekly Quest draw & reroll avoid unreachable
     * targets (e.g., exam-stage quests without active exams, or 5-day quests with 2 days left).
     */
    suspend fun buildQuestDrawContext(logicalDate: LocalDate = dayClock.logicalDateAt()): QuestDrawContext {
        val anchor = dayClock.questWeekAnchorForDate(logicalDate)
        val weekEndInclusive = anchor.plusDays(6)
        val remainingDays = (weekEndInclusive.toEpochDay() - logicalDate.toEpochDay())
            .toInt()
            .coerceIn(0, 6) + 1
        val hasActiveExams = studyDao.getActiveAndArchivedExams().any { !it.isArchived }
        val hasActiveRoutines = routineDao.getActiveRoutines().isNotEmpty()
        val hasActiveProjects = projectDao.getActiveProjects().any { !it.clearBonusAwarded }
        return QuestDrawContext(
            hasActiveExams = hasActiveExams,
            hasActiveRoutines = hasActiveRoutines,
            remainingDaysInWeek = remainingDays,
            hasActiveProjects = hasActiveProjects,
        )
    }

    /**
     * Ensures the current Saturday WeeklyQuestCycle exists in Room (auto-drawing if a new
     * Saturday 04:00 AM cycle has begun) and returns its entity.
     */
    suspend fun ensureCurrentWeeklyQuestCycle(
        logicalDate: LocalDate = dayClock.logicalDateAt(),
        nowEpochMs: Long = dayClock.nowInstant().toEpochMilli(),
        random: Random = Random.Default,
    ): WeeklyQuestCycleEntity {
        val anchor = dayClock.questWeekAnchorForDate(logicalDate)
        val existing = gamificationStateDao.getWeeklyQuestCycle(anchor.toString())
        if (existing != null) return existing

        val drawContext = buildQuestDrawContext(logicalDate)
        val drawn = QuestEngine.drawWeeklyCycle(anchor, random, drawContext).toEntity(nowEpochMs)
        gamificationStateDao.upsertWeeklyQuestCycle(drawn)
        syncOutboxDao.enqueue(
            SyncCoordinator.outboxUpsert(
                collection = SyncCollections.WEEKLY_QUEST_CYCLES,
                documentId = drawn.weekAnchorSaturday,
                payloadJson = PromiseJson.instance.encodeToString(drawn),
                timestampEpochMs = nowEpochMs,
            ),
        )
        return drawn
    }

    /**
     * Persists [primaryEvents], reconciles Weekly Quests + Achievements atomically, and returns
     * complete [GamificationFeedback]. Must be invoked inside a Room transaction.
     */
    suspend fun commitEventsAndProcessSideEffects(
        previousLedger: List<XpEvent>,
        primaryEvents: List<XpEvent>,
        logicalDate: LocalDate,
        nowEpochMs: Long,
        projectClearBonusAwarded: Boolean = false,
    ): GamificationFeedback {
        val previousTotalXp = XpLedger.totalXp(previousLedger)
        var currentLedger = previousLedger

        if (primaryEvents.isNotEmpty()) {
            appendLedgerEvents(primaryEvents)
            currentLedger = currentLedger + primaryEvents
        }

        // 1. Evaluate Weekly Quests for current Saturday cycle
        val weekAnchor = dayClock.questWeekAnchorForDate(logicalDate)
        val cycleEntity = ensureCurrentWeeklyQuestCycle(logicalDate, nowEpochMs)
        val weeklyMetrics = computeWeeklyMetrics(weekAnchor, logicalDate)
        val questEval = QuestEngine.evaluateProgress(cycleEntity.toDomain(), weeklyMetrics)

        val questXpEvents = mutableListOf<XpEvent>()
        for (completedQuest in questEval.newlyCompletedQuests) {
            val events = XpLedger.planEarn(
                existingEvents = currentLedger,
                logicalDate = logicalDate,
                timestampEpochMs = nowEpochMs,
                source = XpSource.WEEKLY_QUEST,
                referenceId = XpReference.weeklyQuest(weekAnchor, completedQuest.tier.name),
                baseXp = completedQuest.rewardXp,
                activeBooster = null,
                isSuperStreakActiveForDay = false,
            )
            questXpEvents += events
            currentLedger = currentLedger + events
        }
        if (questXpEvents.isNotEmpty()) {
            appendLedgerEvents(questXpEvents)
        }

        val updatedCycleEntity = questEval.updatedCycle.toEntity(nowEpochMs)
        if (updatedCycleEntity.copy(updatedAtEpochMs = 0L) != cycleEntity.copy(updatedAtEpochMs = 0L)) {
            gamificationStateDao.upsertWeeklyQuestCycle(updatedCycleEntity)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    collection = SyncCollections.WEEKLY_QUEST_CYCLES,
                    documentId = updatedCycleEntity.weekAnchorSaturday,
                    payloadJson = PromiseJson.instance.encodeToString(updatedCycleEntity),
                    timestampEpochMs = nowEpochMs,
                ),
            )
        }

        // 2. Evaluate all 8 Achievements
        val stateEntity = gamificationStateDao.getState() ?: UserGamificationStateEntity()
        val stats = computeAchievementStats(stateEntity, logicalDate)
        val achEval = AchievementEngine.evaluate(
            stats = stats,
            claimedLevels = stateEntity.toClaimedAchievements(),
        )

        val achievementXpEvents = mutableListOf<XpEvent>()
        for (levelUp in achEval.newlyUnlockedLevels) {
            val events = XpLedger.planEarn(
                existingEvents = currentLedger,
                logicalDate = logicalDate,
                timestampEpochMs = nowEpochMs,
                source = XpSource.ACHIEVEMENT_LEVEL,
                referenceId = XpReference.achievementLevel(levelUp.category.name, levelUp.newLevel),
                baseXp = levelUp.xpReward,
                activeBooster = null,
                isSuperStreakActiveForDay = false,
            )
            achievementXpEvents += events
            currentLedger = currentLedger + events
        }
        if (achievementXpEvents.isNotEmpty()) {
            appendLedgerEvents(achievementXpEvents)
            val updatedState = stateEntity.toStreakState().toEntity(
                booster = stateEntity.toActiveBooster(),
                claimedAchievements = achEval.updatedClaimedLevels,
                updatedAtEpochMs = nowEpochMs,
            )
            gamificationStateDao.upsertState(updatedState)
            syncOutboxDao.enqueue(
                SyncCoordinator.outboxUpsert(
                    collection = SyncCollections.GAMIFICATION_STATE,
                    documentId = updatedState.id,
                    payloadJson = PromiseJson.instance.encodeToString(updatedState),
                    timestampEpochMs = nowEpochMs,
                ),
            )
        }

        val newTotalXp = XpLedger.totalXp(currentLedger)
        val rankUp = RankLadder.detectRankUp(previousTotalXp, newTotalXp)

        val feedback = GamificationFeedback(
            xpDelta = newTotalXp - previousTotalXp,
            newTotalXp = newTotalXp,
            rankUp = rankUp,
            newlyUnlockedAchievements = achEval.newlyUnlockedLevels,
            newlyCompletedQuests = questEval.newlyCompletedQuests,
            projectClearBonusAwarded = projectClearBonusAwarded,
        )
        celebrationBus.enqueueFromFeedback(feedback)
        return feedback
    }

    suspend fun appendLedgerEvents(events: List<XpEvent>) {
        if (events.isEmpty()) return
        val entities = events.map { it.toEntity() }
        xpLedgerDao.insertAll(entities)
        syncOutboxDao.enqueueAll(
            entities.map { entity ->
                SyncCoordinator.outboxUpsert(
                    collection = SyncCollections.XP_EVENTS,
                    documentId = entity.id,
                    payloadJson = PromiseJson.instance.encodeToString(entity),
                    timestampEpochMs = entity.timestampEpochMs,
                )
            },
        )
    }

    suspend fun computeWeeklyMetrics(
        weekAnchor: LocalDate,
        currentLogicalDate: LocalDate,
    ): WeeklyQuestMetrics {
        val weekEndExclusive = weekAnchor.plusDays(7)
        val startStr = weekAnchor.toString()
        val endStr = weekEndExclusive.toString()

        val weekSessions = studyDao.getSessionsInDateRange(startStr, endStr)
        val studyMinutes = weekSessions.sumOf { it.durationMinutes }

        val weekTasks = todayTaskDao.getInDateRange(startStr, endStr).map { it.toDomain() }
        val completedSignalTasks = weekTasks.count { it.kind == TaskKind.SIGNAL && it.isCompleted }

        // Count active exam stage XP earnings & cleared projects within this Saturday..Friday week
        val weekEvents = xpLedgerDao.getInDateRange(startStr, endStr)
            .map { it.toDomain() }

        val completedExamStages = weekEvents
            .filter { it.source == XpSource.EXAM_STAGE }
            .groupBy { it.referenceId }
            .count { (_, evs) -> evs.sumOf { it.baseXp } > 0 }

        val clearedProjects = weekEvents
            .filter { it.source == XpSource.PROJECT_CLEAR_BONUS }
            .groupBy { it.referenceId }
            .count { (_, evs) -> evs.sumOf { it.baseXp } > 0 }

        // Evaluate daily Streak / Super Streak & Perfect Routine days across weekAnchor..min(currentLogicalDate, weekEnd-1)
        val tasksByDate = weekTasks.groupBy { it.logicalDate }
        val minutesByDate = weekSessions.groupBy { LocalDate.parse(it.logicalDate) }
            .mapValues { (_, list) -> list.sumOf { it.durationMinutes } }
        val activeRoutines = routineDao.getActiveRoutines().map { it.toDomain() }
        val logsByDate = routineDao.getLogsInDateRange(startStr, endStr)
            .map { it.toDomain() }
            .groupBy { it.logicalDate }

        var streakDays = 0
        var superStreakDays = 0
        var perfectRoutineDays = 0

        var cursor = weekAnchor
        val lastDayInclusive = minOf(currentLogicalDate, weekEndExclusive.minusDays(1))
        while (!cursor.isAfter(lastDayInclusive)) {
            val snap = DailyActivitySnapshot.from(
                logicalDate = cursor,
                tasksForDay = tasksByDate[cursor].orEmpty(),
                loggedStudyMinutes = minutesByDate[cursor] ?: 0,
            )
            val tier = StreakEngine.evaluate(snap).tier
            if (tier != DailyStreakTier.NONE) streakDays += 1
            if (tier == DailyStreakTier.SUPER_STREAK) superStreakDays += 1

            val dayLogs = logsByDate[cursor].orEmpty().associateBy { it.routineId }
            if (RoutineEngine.isPerfectRoutineDay(activeRoutines, dayLogs, cursor)) {
                perfectRoutineDays += 1
            }
            cursor = cursor.plusDays(1)
        }

        return WeeklyQuestMetrics(
            studyMinutes = studyMinutes,
            completedSignalTasks = completedSignalTasks,
            completedExamStages = completedExamStages,
            streakDays = streakDays,
            superStreakDays = superStreakDays,
            perfectRoutineDays = perfectRoutineDays,
            clearedProjects = clearedProjects,
        )
    }

    suspend fun computeAchievementStats(
        stateEntity: UserGamificationStateEntity,
        currentLogicalDate: LocalDate,
    ): AchievementStats {
        val totalStudyMinutes = studyDao.getTotalStudyMinutes()
        val completedExamStages = studyDao.getAllActiveExamProgress().sumOf { it.toDomain().completedStagesCount }
        val aceScores = studyDao.getActiveAndArchivedExams().count { (it.score ?: 0) >= 18 }
        val completedToday = todayTaskDao.getAllCompleted()
        val linkedProjectTaskIds = completedToday
            .filter { it.origin == TaskOrigin.PROJECT.name }
            .mapNotNull { it.sourceId }
            .toSet()
        val linkedHomeworkIds = completedToday
            .filter { it.origin == TaskOrigin.HOMEWORK.name }
            .mapNotNull { it.sourceId }
            .toSet()
        val directCompletedProjectTasks = projectDao.getAllCompletedTasks()
            .count { it.id !in linkedProjectTaskIds }
        val directCompletedHomeworks = studyDao.getAllCompletedHomeworks()
            .count { it.id !in linkedHomeworkIds }
        val completedTasks = completedToday.size + directCompletedProjectTasks + directCompletedHomeworks
        val clearedProjects = projectDao.getActiveProjects().count { it.clearBonusAwarded }

        // Include live today qualification so achievements feel responsive immediately
        val todayTasks = todayTaskDao.getForDate(currentLogicalDate.toString()).map { it.toDomain() }
        val todayStudy = studyDao.getStudyMinutesForDate(currentLogicalDate.toString())
        val todayTier = StreakEngine.evaluate(
            DailyActivitySnapshot.from(currentLogicalDate, todayTasks, todayStudy),
        ).tier

        val liveLongestStreak = maxOf(
            stateEntity.longestMainStreak,
            StreakEngine.displayedMainStreak(stateEntity.currentMainStreak, todayTier),
        )
        val liveSuperDays = stateEntity.totalSuperStreakDays +
            if (todayTier == DailyStreakTier.SUPER_STREAK) 1 else 0

        val activeRoutines = routineDao.getActiveRoutines().map { it.toDomain() }
        val todayRoutineLogs = routineDao.getLogsForDate(currentLogicalDate.toString())
            .map { it.toDomain() }
            .associateBy { it.routineId }
        val livePerfectRoutineDays = stateEntity.totalPerfectRoutineDays +
            if (RoutineEngine.isPerfectRoutineDay(activeRoutines, todayRoutineLogs, currentLogicalDate)) 1 else 0

        return AchievementStats(
            totalStudyMinutes = totalStudyMinutes,
            completedExamStages = completedExamStages,
            aceExamScoresCount = aceScores,
            completedTasksCount = completedTasks,
            clearedProjectsCount = clearedProjects,
            totalSuperStreakDays = liveSuperDays,
            longestMainStreakDays = liveLongestStreak,
            totalPerfectRoutineDays = livePerfectRoutineDays,
        )
    }
}

package app.promise.core.domain.quest

import app.promise.core.domain.model.StreakState
import app.promise.core.domain.model.XpBooster
import app.promise.core.domain.xp.XpEconomy
import java.time.LocalDate
import kotlin.random.Random

enum class QuestTier(val rewardXp: Int) {
    BRONZE(XpEconomy.WEEKLY_QUEST_BRONZE_XP),
    SILVER(XpEconomy.WEEKLY_QUEST_SILVER_XP),
    GOLD(XpEconomy.WEEKLY_QUEST_GOLD_XP),
}

enum class QuestMetricKind {
    STUDY_MINUTES,
    SIGNAL_TASKS,
    EXAM_STAGES,
    STREAK_DAYS,
    SUPER_STREAK_DAYS,
    PERFECT_ROUTINE_DAYS,
    PROJECT_CLEAR_OR_EXAM_STAGES,
}

/**
 * Exact hidden tier pools (PRD §4.4 — Weekly Reset: Saturday 04:00 AM).
 */
enum class QuestTemplate(
    val tier: QuestTier,
    val title: String,
    val metricKind: QuestMetricKind,
    val primaryTarget: Int,
    val secondaryTarget: Int = 0,
) {
    // Bronze Pool (+100 XP)
    BRONZE_STUDY_120(QuestTier.BRONZE, "Log 120 min Study Timer", QuestMetricKind.STUDY_MINUTES, 120),
    BRONZE_SIGNAL_4(QuestTier.BRONZE, "Complete 4 Signal tasks", QuestMetricKind.SIGNAL_TASKS, 4),
    BRONZE_EXAM_STAGE_4(QuestTier.BRONZE, "Complete 4 Exam stages", QuestMetricKind.EXAM_STAGES, 4),
    BRONZE_STREAK_3(QuestTier.BRONZE, "Hit 3 Streak days", QuestMetricKind.STREAK_DAYS, 3),
    BRONZE_ROUTINE_2(QuestTier.BRONZE, "Complete 2 days of 100% Routines", QuestMetricKind.PERFECT_ROUTINE_DAYS, 2),

    // Silver Pool (+200 XP)
    SILVER_STUDY_300(QuestTier.SILVER, "Log 300 min Study Timer", QuestMetricKind.STUDY_MINUTES, 300),
    SILVER_SIGNAL_8(QuestTier.SILVER, "Complete 8 Signal tasks", QuestMetricKind.SIGNAL_TASKS, 8),
    SILVER_EXAM_STAGE_8(QuestTier.SILVER, "Complete 8 Exam stages", QuestMetricKind.EXAM_STAGES, 8),
    SILVER_SUPER_STREAK_3(QuestTier.SILVER, "Hit 3 Super Streak days", QuestMetricKind.SUPER_STREAK_DAYS, 3),
    SILVER_ROUTINE_4(QuestTier.SILVER, "Complete 4 days of 100% Routines", QuestMetricKind.PERFECT_ROUTINE_DAYS, 4),

    // Gold Pool (+350 XP)
    GOLD_STUDY_600(QuestTier.GOLD, "Log 600 min Study Timer", QuestMetricKind.STUDY_MINUTES, 600),
    GOLD_SIGNAL_12(QuestTier.GOLD, "Complete 12 Signal tasks", QuestMetricKind.SIGNAL_TASKS, 12),
    GOLD_PROJECT_OR_STAGES(
        tier = QuestTier.GOLD,
        title = "Clear 1 Project or 15 Exam stages",
        metricKind = QuestMetricKind.PROJECT_CLEAR_OR_EXAM_STAGES,
        primaryTarget = 1,
        secondaryTarget = 15,
    ),
    GOLD_SUPER_STREAK_5(QuestTier.GOLD, "Hit 5 Super Streak days", QuestMetricKind.SUPER_STREAK_DAYS, 5),
    GOLD_FULL_WEEK_STREAK_7(QuestTier.GOLD, "Maintain a full 7-day Streak", QuestMetricKind.STREAK_DAYS, 7),
}

data class WeeklyQuestMetrics(
    val studyMinutes: Int = 0,
    val completedSignalTasks: Int = 0,
    val completedExamStages: Int = 0,
    val streakDays: Int = 0,
    val superStreakDays: Int = 0,
    val perfectRoutineDays: Int = 0,
    val clearedProjects: Int = 0,
)

data class ActiveWeeklyQuest(
    val template: QuestTemplate,
    val currentValue: Int = 0,
    val secondaryCurrentValue: Int = 0,
    val isCompleted: Boolean = false,
    val isRewardClaimed: Boolean = false,
) {
    val tier: QuestTier get() = template.tier
    val rewardXp: Int get() = template.tier.rewardXp

    val progressFraction: Float
        get() = when (template.metricKind) {
            QuestMetricKind.PROJECT_CLEAR_OR_EXAM_STAGES -> {
                val p1 = (currentValue.toFloat() / template.primaryTarget.toFloat()).coerceIn(0f, 1f)
                val p2 = (secondaryCurrentValue.toFloat() / template.secondaryTarget.toFloat()).coerceIn(0f, 1f)
                maxOf(p1, p2)
            }

            else -> (currentValue.toFloat() / template.primaryTarget.toFloat()).coerceIn(0f, 1f)
        }
}

data class WeeklyQuestCycle(
    val weekAnchorSaturday: LocalDate,
    val bronze: ActiveWeeklyQuest,
    val silver: ActiveWeeklyQuest,
    val gold: ActiveWeeklyQuest,
    val rerollUsed: Boolean = false,
    val chestOpened: Boolean = false,
) {
    val allQuests: List<ActiveWeeklyQuest> get() = listOf(bronze, silver, gold)
    val allCompleted: Boolean get() = bronze.isCompleted && silver.isCompleted && gold.isCompleted
    val isChestUnlocked: Boolean get() = allCompleted && !chestOpened

    fun questFor(tier: QuestTier): ActiveWeeklyQuest = when (tier) {
        QuestTier.BRONZE -> bronze
        QuestTier.SILVER -> silver
        QuestTier.GOLD -> gold
    }

    fun withQuest(quest: ActiveWeeklyQuest): WeeklyQuestCycle = when (quest.tier) {
        QuestTier.BRONZE -> copy(bronze = quest)
        QuestTier.SILVER -> copy(silver = quest)
        QuestTier.GOLD -> copy(gold = quest)
    }
}

sealed interface QuestRerollResult {
    data class Rerolled(
        val updatedCycle: WeeklyQuestCycle,
        val previousTemplate: QuestTemplate,
        val newTemplate: QuestTemplate,
    ) : QuestRerollResult

    data object RerollAlreadyUsed : QuestRerollResult
    data object QuestAlreadyCompleted : QuestRerollResult
}

data class QuestEvaluationResult(
    val updatedCycle: WeeklyQuestCycle,
    val newlyCompletedQuests: List<ActiveWeeklyQuest>,
    val isChestUnlocked: Boolean,
)

sealed interface ChestReward {
    data class XpBonus(val xpAmount: Int = XpEconomy.WEEKLY_CHEST_XP_BONUS) : ChestReward
    data class MainFreeze(val freezesAdded: Int = 1, val newWalletBalance: Int) : ChestReward
    data class XpBooster2x(val booster: XpBooster) : ChestReward
}

sealed interface ChestOpenResult {
    data class Opened(
        val updatedCycle: WeeklyQuestCycle,
        val reward: ChestReward,
    ) : ChestOpenResult

    data object ChestLocked : ChestOpenResult
    data object AlreadyOpened : ChestOpenResult
}

/**
 * Optional workspace context used when drawing or rerolling weekly quests so users are never
 * dealt mathematically impossible quests (e.g. Exam quests with zero active exams, Routine quests
 * with zero active routines, or a full 7-day streak quest mid-week).
 */
data class QuestDrawContext(
    val hasActiveExams: Boolean = true,
    val hasActiveRoutines: Boolean = true,
    val remainingDaysInWeek: Int = 7,
    val hasActiveProjects: Boolean = true,
) {
    fun isEligible(template: QuestTemplate): Boolean = when (template) {
        QuestTemplate.BRONZE_EXAM_STAGE_4,
        QuestTemplate.SILVER_EXAM_STAGE_8,
        -> hasActiveExams

        QuestTemplate.BRONZE_ROUTINE_2 -> hasActiveRoutines && remainingDaysInWeek >= 2
        QuestTemplate.SILVER_ROUTINE_4 -> hasActiveRoutines && remainingDaysInWeek >= 4

        QuestTemplate.BRONZE_STREAK_3 -> remainingDaysInWeek >= 3
        QuestTemplate.SILVER_SUPER_STREAK_3 -> remainingDaysInWeek >= 3
        QuestTemplate.GOLD_SUPER_STREAK_5 -> remainingDaysInWeek >= 5
        QuestTemplate.GOLD_FULL_WEEK_STREAK_7 -> remainingDaysInWeek >= 7

        QuestTemplate.GOLD_PROJECT_OR_STAGES -> hasActiveProjects || hasActiveExams

        else -> true
    }

    companion object {
        val UNRESTRICTED = QuestDrawContext()
    }
}

/**
 * Weekly Quests, 1x Weekly Reroll, and Reward Chest engine (PRD v1.3 §4.4).
 *
 * - Resets every Saturday at 04:00 AM (anchor supplied by DayClock.questWeekAnchorAt).
 * - Reward Chest odds: 60% -> +500 XP, 40% -> +1 Main Freeze (if Main Freeze Wallet is 3/3,
 *   automatically converts to a 24-Hour 2x XP Booster).
 */
object QuestEngine {
    const val CHEST_XP_PROBABILITY: Double = 0.60

    fun poolFor(tier: QuestTier): List<QuestTemplate> =
        QuestTemplate.entries.filter { it.tier == tier }

    fun eligiblePoolFor(
        tier: QuestTier,
        context: QuestDrawContext = QuestDrawContext.UNRESTRICTED,
    ): List<QuestTemplate> {
        val full = poolFor(tier)
        val filtered = full.filter { context.isEligible(it) }
        return filtered.ifEmpty { full }
    }

    fun drawWeeklyCycle(
        weekAnchorSaturday: LocalDate,
        random: Random = Random.Default,
        context: QuestDrawContext = QuestDrawContext.UNRESTRICTED,
    ): WeeklyQuestCycle {
        val bronzePool = eligiblePoolFor(QuestTier.BRONZE, context)
        val silverPool = eligiblePoolFor(QuestTier.SILVER, context)
        val goldPool = eligiblePoolFor(QuestTier.GOLD, context)

        return WeeklyQuestCycle(
            weekAnchorSaturday = weekAnchorSaturday,
            bronze = ActiveWeeklyQuest(template = bronzePool[random.nextInt(bronzePool.size)]),
            silver = ActiveWeeklyQuest(template = silverPool[random.nextInt(silverPool.size)]),
            gold = ActiveWeeklyQuest(template = goldPool[random.nextInt(goldPool.size)]),
            rerollUsed = false,
            chestOpened = false,
        )
    }

    /**
     * Replaces one uncompleted quest with a guaranteed different quest from the same tier.
     * Strictly 1x free reroll per weekly cycle.
     */
    fun rerollQuest(
        cycle: WeeklyQuestCycle,
        tier: QuestTier,
        random: Random = Random.Default,
        context: QuestDrawContext = QuestDrawContext.UNRESTRICTED,
    ): QuestRerollResult {
        if (cycle.rerollUsed) return QuestRerollResult.RerollAlreadyUsed

        val current = cycle.questFor(tier)
        if (current.isCompleted || current.isRewardClaimed) {
            return QuestRerollResult.QuestAlreadyCompleted
        }

        val eligibleDifferent = eligiblePoolFor(tier, context).filter { it != current.template }
        val candidates = eligibleDifferent.ifEmpty {
            poolFor(tier).filter { it != current.template }
        }
        val chosen = candidates[random.nextInt(candidates.size)]
        val updated = cycle
            .withQuest(ActiveWeeklyQuest(template = chosen))
            .copy(rerollUsed = true)

        return QuestRerollResult.Rerolled(
            updatedCycle = updated,
            previousTemplate = current.template,
            newTemplate = chosen,
        )
    }

    /**
     * Updates quest progress against [metrics], keeping previously claimed quests completed so
     * quests are never paid out twice in the same week.
     */
    fun evaluateProgress(
        cycle: WeeklyQuestCycle,
        metrics: WeeklyQuestMetrics,
    ): QuestEvaluationResult {
        val newlyCompleted = mutableListOf<ActiveWeeklyQuest>()

        fun evalSingle(quest: ActiveWeeklyQuest): ActiveWeeklyQuest {
            val (primary, secondary, completedNow) = measure(quest.template, metrics)
            val finalCompleted = quest.isRewardClaimed || completedNow
            val updated = quest.copy(
                currentValue = primary,
                secondaryCurrentValue = secondary,
                isCompleted = finalCompleted,
                isRewardClaimed = quest.isRewardClaimed || completedNow,
            )
            if (!quest.isRewardClaimed && completedNow) {
                newlyCompleted += updated
            }
            return updated
        }

        val updatedCycle = cycle.copy(
            bronze = evalSingle(cycle.bronze),
            silver = evalSingle(cycle.silver),
            gold = evalSingle(cycle.gold),
        )

        return QuestEvaluationResult(
            updatedCycle = updatedCycle,
            newlyCompletedQuests = newlyCompleted,
            isChestUnlocked = updatedCycle.isChestUnlocked,
        )
    }

    /**
     * Opens the Weekly Reward Chest once all 3 quests are complete.
     *
     * Odds:
     * - roll < 0.60 -> +500 XP
     * - roll >= 0.60 -> +1 Main Freeze, or 24-Hour 2x XP Booster if Main Freeze Wallet is 3/3.
     */
    fun openRewardChest(
        cycle: WeeklyQuestCycle,
        currentMainFreezeWallet: Int,
        nowEpochMs: Long,
        random: Random = Random.Default,
    ): ChestOpenResult {
        if (cycle.chestOpened) return ChestOpenResult.AlreadyOpened
        if (!cycle.allCompleted) return ChestOpenResult.ChestLocked

        val roll = random.nextDouble()
        val reward: ChestReward = if (roll < CHEST_XP_PROBABILITY) {
            ChestReward.XpBonus(XpEconomy.WEEKLY_CHEST_XP_BONUS)
        } else if (currentMainFreezeWallet < StreakState.MAX_MAIN_FREEZES) {
            ChestReward.MainFreeze(
                freezesAdded = 1,
                newWalletBalance = currentMainFreezeWallet + 1,
            )
        } else {
            ChestReward.XpBooster2x(
                booster = XpBooster(
                    grantedAtEpochMs = nowEpochMs,
                    expiresAtEpochMs = nowEpochMs + XpBooster.DURATION_MS,
                ),
            )
        }

        return ChestOpenResult.Opened(
            updatedCycle = cycle.copy(chestOpened = true),
            reward = reward,
        )
    }

    private fun measure(template: QuestTemplate, metrics: WeeklyQuestMetrics): Triple<Int, Int, Boolean> =
        when (template.metricKind) {
            QuestMetricKind.STUDY_MINUTES -> {
                val v = metrics.studyMinutes.coerceAtLeast(0)
                Triple(v, 0, v >= template.primaryTarget)
            }

            QuestMetricKind.SIGNAL_TASKS -> {
                val v = metrics.completedSignalTasks.coerceAtLeast(0)
                Triple(v, 0, v >= template.primaryTarget)
            }

            QuestMetricKind.EXAM_STAGES -> {
                val v = metrics.completedExamStages.coerceAtLeast(0)
                Triple(v, 0, v >= template.primaryTarget)
            }

            QuestMetricKind.STREAK_DAYS -> {
                val v = metrics.streakDays.coerceAtLeast(0)
                Triple(v, 0, v >= template.primaryTarget)
            }

            QuestMetricKind.SUPER_STREAK_DAYS -> {
                val v = metrics.superStreakDays.coerceAtLeast(0)
                Triple(v, 0, v >= template.primaryTarget)
            }

            QuestMetricKind.PERFECT_ROUTINE_DAYS -> {
                val v = metrics.perfectRoutineDays.coerceAtLeast(0)
                Triple(v, 0, v >= template.primaryTarget)
            }

            QuestMetricKind.PROJECT_CLEAR_OR_EXAM_STAGES -> {
                val projects = metrics.clearedProjects.coerceAtLeast(0)
                val stages = metrics.completedExamStages.coerceAtLeast(0)
                Triple(
                    projects,
                    stages,
                    projects >= template.primaryTarget || stages >= template.secondaryTarget,
                )
            }
        }
}

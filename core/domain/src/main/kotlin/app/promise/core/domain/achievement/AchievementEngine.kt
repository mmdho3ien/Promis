package app.promise.core.domain.achievement

/**
 * 8 Achievement Categories (All Visible Day 1, Levels 1..8) — PRD v1.3 §4.5.
 */
enum class AchievementCategory(
    val displayName: String,
    val unitLabel: String,
    val thresholds: List<Int>,
) {
    DEEP_SCHOLAR(
        displayName = "Deep Scholar",
        unitLabel = "Study Hours",
        thresholds = listOf(5, 15, 35, 75, 150, 300, 600, 1_000),
    ),
    CHAPTER_MASTER(
        displayName = "Chapter Master",
        unitLabel = "Exam Stages",
        thresholds = listOf(10, 25, 60, 120, 250, 450, 750, 1_200),
    ),
    ACE_STUDENT(
        displayName = "Ace Student",
        unitLabel = "18–20 Scores",
        thresholds = listOf(1, 3, 6, 10, 15, 25, 40, 60),
    ),
    TASK_CRUSHER(
        displayName = "Task Crusher",
        unitLabel = "Completed Tasks",
        thresholds = listOf(10, 25, 60, 120, 250, 450, 750, 1_200),
    ),
    FINISHER(
        displayName = "Finisher",
        unitLabel = "Projects Cleared",
        thresholds = listOf(1, 3, 6, 10, 15, 25, 40, 60),
    ),
    INFERNO(
        displayName = "Inferno",
        unitLabel = "Super Streak Days",
        thresholds = listOf(3, 10, 25, 50, 100, 175, 275, 400),
    ),
    UNSTOPPABLE(
        displayName = "Unstoppable",
        unitLabel = "Longest Streak",
        thresholds = listOf(7, 14, 30, 60, 90, 150, 250, 365),
    ),
    IRON_HABIT(
        displayName = "Iron Habit",
        unitLabel = "100% Routine Days",
        thresholds = listOf(7, 14, 30, 60, 100, 180, 275, 365),
    ),
}

data class AchievementStats(
    val totalStudyMinutes: Int = 0,
    val completedExamStages: Int = 0,
    val aceExamScoresCount: Int = 0,
    val completedTasksCount: Int = 0,
    val clearedProjectsCount: Int = 0,
    val totalSuperStreakDays: Int = 0,
    val longestMainStreakDays: Int = 0,
    val totalPerfectRoutineDays: Int = 0,
) {
    val totalStudyHours: Int get() = (totalStudyMinutes.coerceAtLeast(0)) / 60

    fun metricFor(category: AchievementCategory): Int = when (category) {
        AchievementCategory.DEEP_SCHOLAR -> totalStudyHours
        AchievementCategory.CHAPTER_MASTER -> completedExamStages.coerceAtLeast(0)
        AchievementCategory.ACE_STUDENT -> aceExamScoresCount.coerceAtLeast(0)
        AchievementCategory.TASK_CRUSHER -> completedTasksCount.coerceAtLeast(0)
        AchievementCategory.FINISHER -> clearedProjectsCount.coerceAtLeast(0)
        AchievementCategory.INFERNO -> totalSuperStreakDays.coerceAtLeast(0)
        AchievementCategory.UNSTOPPABLE -> longestMainStreakDays.coerceAtLeast(0)
        AchievementCategory.IRON_HABIT -> totalPerfectRoutineDays.coerceAtLeast(0)
    }
}

data class AchievementLevelUp(
    val category: AchievementCategory,
    val newLevel: Int,
    val xpReward: Int,
)

data class AchievementProgress(
    val category: AchievementCategory,
    val currentLevel: Int,
    val maxLevel: Int,
    val currentValue: Int,
    val nextThreshold: Int?,
    val progressFraction: Float,
) {
    val isMaxed: Boolean get() = currentLevel >= maxLevel
}

data class AchievementEvaluationResult(
    val allAchievements: List<AchievementProgress>,
    val newlyUnlockedLevels: List<AchievementLevelUp>,
    val updatedClaimedLevels: Map<AchievementCategory, Int>,
) {
    val totalNewXp: Int get() = newlyUnlockedLevels.sumOf { it.xpReward }
}

/**
 * Evaluates all 8 achievements (Levels 1..8) with exact level payouts and anti-re-award guarantees.
 */
object AchievementEngine {
    const val MAX_LEVEL: Int = 8

    /**
     * Exact Lv1..Lv8 XP payouts (PRD v1.3 §4.5).
     */
    val LEVEL_XP_PAYOUTS: List<Int> = listOf(50, 100, 200, 350, 500, 750, 1_000, 1_500)

    fun xpForLevel(level: Int): Int {
        require(level in 1..MAX_LEVEL) { "Achievement level must be in 1..$MAX_LEVEL, got $level." }
        return LEVEL_XP_PAYOUTS[level - 1]
    }

    fun achievedLevelForValue(category: AchievementCategory, value: Int): Int =
        category.thresholds.count { value >= it }

    fun evaluate(
        stats: AchievementStats,
        claimedLevels: Map<AchievementCategory, Int> = emptyMap(),
    ): AchievementEvaluationResult {
        val progressList = mutableListOf<AchievementProgress>()
        val levelUps = mutableListOf<AchievementLevelUp>()
        val nextClaimed = claimedLevels.toMutableMap()

        for (category in AchievementCategory.entries) {
            val value = stats.metricFor(category)
            val achieved = achievedLevelForValue(category, value)
            val previouslyClaimed = (claimedLevels[category] ?: 0).coerceIn(0, MAX_LEVEL)
            val effectiveLevel = maxOf(achieved, previouslyClaimed)

            if (effectiveLevel > previouslyClaimed) {
                for (level in (previouslyClaimed + 1)..effectiveLevel) {
                    levelUps += AchievementLevelUp(
                        category = category,
                        newLevel = level,
                        xpReward = xpForLevel(level),
                    )
                }
                nextClaimed[category] = effectiveLevel
            }

            val nextThreshold = category.thresholds.getOrNull(effectiveLevel)
            val prevThreshold = if (effectiveLevel == 0) 0 else category.thresholds[effectiveLevel - 1]
            val fraction = if (nextThreshold == null) {
                1f
            } else {
                val span = (nextThreshold - prevThreshold).coerceAtLeast(1)
                ((value - prevThreshold).toFloat() / span.toFloat()).coerceIn(0f, 1f)
            }

            progressList += AchievementProgress(
                category = category,
                currentLevel = effectiveLevel,
                maxLevel = MAX_LEVEL,
                currentValue = value,
                nextThreshold = nextThreshold,
                progressFraction = fraction,
            )
        }

        return AchievementEvaluationResult(
            allAchievements = progressList,
            newlyUnlockedLevels = levelUps,
            updatedClaimedLevels = nextClaimed,
        )
    }
}

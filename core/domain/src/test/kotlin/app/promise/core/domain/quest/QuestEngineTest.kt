package app.promise.core.domain.quest

import app.promise.core.domain.model.XpBooster
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class QuestEngineTest {
    private val saturdayAnchor = LocalDate.of(2026, 12, 26)

    private fun fixedDoubleRandom(doubleValue: Double): Random = object : Random() {
        override fun nextBits(bitCount: Int): Int = 0
        override fun nextDouble(): Double = doubleValue
    }

    @Test
    fun `tier pools have exact PRD sizes and reward payouts`() {
        assertThat(QuestEngine.poolFor(QuestTier.BRONZE)).hasSize(5)
        assertThat(QuestEngine.poolFor(QuestTier.SILVER)).hasSize(5)
        assertThat(QuestEngine.poolFor(QuestTier.GOLD)).hasSize(5)
        assertThat(QuestTier.BRONZE.rewardXp).isEqualTo(100)
        assertThat(QuestTier.SILVER.rewardXp).isEqualTo(200)
        assertThat(QuestTier.GOLD.rewardXp).isEqualTo(350)
    }

    @Test
    fun `drawWeeklyCycle creates one quest per tier with fresh reroll and locked chest`() {
        val cycle = QuestEngine.drawWeeklyCycle(saturdayAnchor, Random(42))
        assertThat(cycle.weekAnchorSaturday).isEqualTo(saturdayAnchor)
        assertThat(cycle.bronze.tier).isEqualTo(QuestTier.BRONZE)
        assertThat(cycle.silver.tier).isEqualTo(QuestTier.SILVER)
        assertThat(cycle.gold.tier).isEqualTo(QuestTier.GOLD)
        assertThat(cycle.rerollUsed).isFalse()
        assertThat(cycle.chestOpened).isFalse()
        assertThat(cycle.isChestUnlocked).isFalse()
    }

    @Test
    fun `reroll replaces quest with guaranteed different template in same tier and consumes 1x weekly reroll`() {
        val cycle = QuestEngine.drawWeeklyCycle(saturdayAnchor, Random(7))
        val originalSilver = cycle.silver.template

        val res = QuestEngine.rerollQuest(cycle, QuestTier.SILVER, Random(13)) as QuestRerollResult.Rerolled
        assertThat(res.previousTemplate).isEqualTo(originalSilver)
        assertThat(res.newTemplate).isNotEqualTo(originalSilver)
        assertThat(res.newTemplate.tier).isEqualTo(QuestTier.SILVER)
        assertThat(res.updatedCycle.rerollUsed).isTrue()

        // Second reroll in the same cycle is blocked
        val second = QuestEngine.rerollQuest(res.updatedCycle, QuestTier.BRONZE, Random(99))
        assertThat(second).isEqualTo(QuestRerollResult.RerollAlreadyUsed)
    }

    @Test
    fun `rerolling an already completed quest is blocked to prevent reward farming`() {
        val cycle = WeeklyQuestCycle(
            weekAnchorSaturday = saturdayAnchor,
            bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_SIGNAL_4, currentValue = 4, isCompleted = true, isRewardClaimed = true),
            silver = ActiveWeeklyQuest(QuestTemplate.SILVER_STUDY_300),
            gold = ActiveWeeklyQuest(QuestTemplate.GOLD_STUDY_600),
        )
        val res = QuestEngine.rerollQuest(cycle, QuestTier.BRONZE, Random(1))
        assertThat(res).isEqualTo(QuestRerollResult.QuestAlreadyCompleted)
    }

    @Test
    fun `Gold OR quest completes via either 1 cleared Project OR 15 Exam stages`() {
        val baseCycle = WeeklyQuestCycle(
            weekAnchorSaturday = saturdayAnchor,
            bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_STREAK_3),
            silver = ActiveWeeklyQuest(QuestTemplate.SILVER_ROUTINE_4),
            gold = ActiveWeeklyQuest(QuestTemplate.GOLD_PROJECT_OR_STAGES),
        )

        val viaProject = QuestEngine.evaluateProgress(
            baseCycle,
            WeeklyQuestMetrics(clearedProjects = 1, completedExamStages = 2),
        )
        assertThat(viaProject.updatedCycle.gold.isCompleted).isTrue()
        assertThat(viaProject.updatedCycle.gold.progressFraction).isEqualTo(1f)

        val viaStages = QuestEngine.evaluateProgress(
            baseCycle,
            WeeklyQuestMetrics(clearedProjects = 0, completedExamStages = 15),
        )
        assertThat(viaStages.updatedCycle.gold.isCompleted).isTrue()

        val partial = QuestEngine.evaluateProgress(
            baseCycle,
            WeeklyQuestMetrics(clearedProjects = 0, completedExamStages = 9),
        )
        assertThat(partial.updatedCycle.gold.isCompleted).isFalse()
        assertThat(partial.updatedCycle.gold.progressFraction).isWithin(0.001f).of(0.6f)
    }

    @Test
    fun `evaluateProgress emits newly completed quests strictly once and unlocks chest when all 3 finish`() {
        val start = WeeklyQuestCycle(
            weekAnchorSaturday = saturdayAnchor,
            bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_STUDY_120),
            silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SIGNAL_8),
            gold = ActiveWeeklyQuest(QuestTemplate.GOLD_FULL_WEEK_STREAK_7),
        )

        val step1 = QuestEngine.evaluateProgress(
            start,
            WeeklyQuestMetrics(studyMinutes = 150, completedSignalTasks = 5, streakDays = 3),
        )
        assertThat(step1.newlyCompletedQuests.map { it.tier }).containsExactly(QuestTier.BRONZE)
        assertThat(step1.isChestUnlocked).isFalse()

        // Re-evaluating with same or higher metrics does NOT re-emit Bronze
        val step2 = QuestEngine.evaluateProgress(
            step1.updatedCycle,
            WeeklyQuestMetrics(studyMinutes = 200, completedSignalTasks = 8, streakDays = 7),
        )
        assertThat(step2.newlyCompletedQuests.map { it.tier })
            .containsExactly(QuestTier.SILVER, QuestTier.GOLD)
        assertThat(step2.isChestUnlocked).isTrue()
    }

    @Test
    fun `Reward Chest remains locked until all 3 quests complete`() {
        val incomplete = QuestEngine.drawWeeklyCycle(saturdayAnchor, Random(1))
        val res = QuestEngine.openRewardChest(incomplete, currentMainFreezeWallet = 0, nowEpochMs = 1_000L)
        assertThat(res).isEqualTo(ChestOpenResult.ChestLocked)
    }

    @Test
    fun `Reward Chest roll below 0_60 awards +500 XP`() {
        val completed = completedCycle()
        val opened = QuestEngine.openRewardChest(
            cycle = completed,
            currentMainFreezeWallet = 0,
            nowEpochMs = 10_000L,
            random = fixedDoubleRandom(0.59),
        ) as ChestOpenResult.Opened

        assertThat(opened.reward).isEqualTo(ChestReward.XpBonus(500))
        assertThat(opened.updatedCycle.chestOpened).isTrue()
        assertThat(opened.updatedCycle.isChestUnlocked).isFalse()
    }

    @Test
    fun `Reward Chest roll at or above 0_60 awards +1 Main Freeze when wallet below 3`() {
        val completed = completedCycle()
        val opened = QuestEngine.openRewardChest(
            cycle = completed,
            currentMainFreezeWallet = 2,
            nowEpochMs = 10_000L,
            random = fixedDoubleRandom(0.60),
        ) as ChestOpenResult.Opened

        assertThat(opened.reward).isEqualTo(ChestReward.MainFreeze(freezesAdded = 1, newWalletBalance = 3))
    }

    @Test
    fun `OVERFLOW PROTECTION - Reward Chest freeze converts to 24-Hour 2x XP Booster when wallet is 3 of 3`() {
        val completed = completedCycle()
        val now = 1_700_000_000_000L
        val opened = QuestEngine.openRewardChest(
            cycle = completed,
            currentMainFreezeWallet = 3,
            nowEpochMs = now,
            random = fixedDoubleRandom(0.85),
        ) as ChestOpenResult.Opened

        val boosterReward = opened.reward as ChestReward.XpBooster2x
        assertThat(boosterReward.booster).isEqualTo(
            XpBooster(grantedAtEpochMs = now, expiresAtEpochMs = now + XpBooster.DURATION_MS),
        )
    }

    @Test
    fun `Reward Chest cannot be opened twice in the same week`() {
        val completed = completedCycle()
        val first = QuestEngine.openRewardChest(
            completed,
            currentMainFreezeWallet = 0,
            nowEpochMs = 1_000L,
            random = fixedDoubleRandom(0.10),
        ) as ChestOpenResult.Opened

        val second = QuestEngine.openRewardChest(
            first.updatedCycle,
            currentMainFreezeWallet = 0,
            nowEpochMs = 2_000L,
            random = fixedDoubleRandom(0.10),
        )
        assertThat(second).isEqualTo(ChestOpenResult.AlreadyOpened)
    }

    @Test
    fun `context-aware drawWeeklyCycle excludes impossible exam, routine, and mid-week streak quests`() {
        val midWeekNoExamsNoRoutines = QuestDrawContext(
            hasActiveExams = false,
            hasActiveRoutines = false,
            remainingDaysInWeek = 3,
            hasActiveProjects = false,
        )
        repeat(40) { seed ->
            val cycle = QuestEngine.drawWeeklyCycle(
                weekAnchorSaturday = saturdayAnchor,
                random = Random(seed),
                context = midWeekNoExamsNoRoutines,
            )
            val templates = cycle.allQuests.map { it.template }
            assertThat(templates).doesNotContain(QuestTemplate.BRONZE_EXAM_STAGE_4)
            assertThat(templates).doesNotContain(QuestTemplate.SILVER_EXAM_STAGE_8)
            assertThat(templates).doesNotContain(QuestTemplate.BRONZE_ROUTINE_2)
            assertThat(templates).doesNotContain(QuestTemplate.SILVER_ROUTINE_4)
            assertThat(templates).doesNotContain(QuestTemplate.GOLD_FULL_WEEK_STREAK_7)
            assertThat(templates).doesNotContain(QuestTemplate.GOLD_SUPER_STREAK_5)
            assertThat(templates).doesNotContain(QuestTemplate.GOLD_PROJECT_OR_STAGES)
        }
    }

    @Test
    fun `context-aware rerollQuest respects workspace eligibility`() {
        val noExamsContext = QuestDrawContext(hasActiveExams = false, hasActiveRoutines = true, remainingDaysInWeek = 7)
        val cycle = WeeklyQuestCycle(
            weekAnchorSaturday = saturdayAnchor,
            bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_EXAM_STAGE_4),
            silver = ActiveWeeklyQuest(QuestTemplate.SILVER_STUDY_300),
            gold = ActiveWeeklyQuest(QuestTemplate.GOLD_STUDY_600),
        )
        repeat(20) { seed ->
            val res = QuestEngine.rerollQuest(cycle, QuestTier.BRONZE, Random(seed), noExamsContext) as QuestRerollResult.Rerolled
            assertThat(res.newTemplate).isNotEqualTo(QuestTemplate.BRONZE_EXAM_STAGE_4)
        }
    }

    private fun completedCycle() = WeeklyQuestCycle(
        weekAnchorSaturday = saturdayAnchor,
        bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_SIGNAL_4, 4, 0, isCompleted = true, isRewardClaimed = true),
        silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SIGNAL_8, 8, 0, isCompleted = true, isRewardClaimed = true),
        gold = ActiveWeeklyQuest(QuestTemplate.GOLD_SIGNAL_12, 12, 0, isCompleted = true, isRewardClaimed = true),
    )
}

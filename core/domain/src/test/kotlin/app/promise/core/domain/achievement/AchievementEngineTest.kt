package app.promise.core.domain.achievement

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class AchievementEngineTest {

    @Test
    fun `Day 1 empty stats expose all 8 achievements visible at level 0 with exact Lv1 thresholds`() {
        val result = AchievementEngine.evaluate(AchievementStats())
        assertThat(result.allAchievements).hasSize(8)
        assertThat(result.newlyUnlockedLevels).isEmpty()
        assertThat(result.totalNewXp).isEqualTo(0)

        val byCat = result.allAchievements.associateBy { it.category }
        assertThat(byCat.getValue(AchievementCategory.DEEP_SCHOLAR).nextThreshold).isEqualTo(5)
        assertThat(byCat.getValue(AchievementCategory.CHAPTER_MASTER).nextThreshold).isEqualTo(10)
        assertThat(byCat.getValue(AchievementCategory.ACE_STUDENT).nextThreshold).isEqualTo(1)
        assertThat(byCat.getValue(AchievementCategory.TASK_CRUSHER).nextThreshold).isEqualTo(10)
        assertThat(byCat.getValue(AchievementCategory.FINISHER).nextThreshold).isEqualTo(1)
        assertThat(byCat.getValue(AchievementCategory.INFERNO).nextThreshold).isEqualTo(3)
        assertThat(byCat.getValue(AchievementCategory.UNSTOPPABLE).nextThreshold).isEqualTo(7)
        assertThat(byCat.getValue(AchievementCategory.IRON_HABIT).nextThreshold).isEqualTo(7)
    }

    @Test
    fun `level XP payouts match exact Lv1 through Lv8 PRD table`() {
        val expected = listOf(50, 100, 200, 350, 500, 750, 1_000, 1_500)
        for (level in 1..8) {
            assertThat(AchievementEngine.xpForLevel(level)).isEqualTo(expected[level - 1])
        }
        assertThrows(IllegalArgumentException::class.java) { AchievementEngine.xpForLevel(0) }
        assertThrows(IllegalArgumentException::class.java) { AchievementEngine.xpForLevel(9) }
    }

    @Test
    fun `Deep Scholar uses floor whole hours from totalStudyMinutes`() {
        // 299 min = 4h 59m -> still level 0
        val before5h = AchievementEngine.evaluate(AchievementStats(totalStudyMinutes = 299))
        assertThat(before5h.newlyUnlockedLevels).isEmpty()

        // 300 min = 5h -> unlocks Lv1 (+50 XP)
        val at5h = AchievementEngine.evaluate(AchievementStats(totalStudyMinutes = 300))
        assertThat(at5h.newlyUnlockedLevels).containsExactly(
            AchievementLevelUp(AchievementCategory.DEEP_SCHOLAR, 1, 50),
        )
    }

    @Test
    fun `multi-level jump emits every crossed level and exact cumulative XP`() {
        // 40 study hours = 2400 min crosses Lv1 (5h: +50), Lv2 (15h: +100), Lv3 (35h: +200) -> +350 XP
        val res = AchievementEngine.evaluate(AchievementStats(totalStudyMinutes = 40 * 60))
        assertThat(res.newlyUnlockedLevels).containsExactly(
            AchievementLevelUp(AchievementCategory.DEEP_SCHOLAR, 1, 50),
            AchievementLevelUp(AchievementCategory.DEEP_SCHOLAR, 2, 100),
            AchievementLevelUp(AchievementCategory.DEEP_SCHOLAR, 3, 200),
        ).inOrder()
        assertThat(res.totalNewXp).isEqualTo(350)
        assertThat(res.updatedClaimedLevels[AchievementCategory.DEEP_SCHOLAR]).isEqualTo(3)
    }

    @Test
    fun `already claimed achievement levels are never re-awarded even if metric dips after undo`() {
        val first = AchievementEngine.evaluate(AchievementStats(completedTasksCount = 10))
        assertThat(first.totalNewXp).isEqualTo(50)

        // Task unchecked -> count drops to 9, claimed stays Lv1
        val afterUndo = AchievementEngine.evaluate(
            stats = AchievementStats(completedTasksCount = 9),
            claimedLevels = first.updatedClaimedLevels,
        )
        assertThat(afterUndo.newlyUnlockedLevels).isEmpty()
        assertThat(
            afterUndo.allAchievements.first { it.category == AchievementCategory.TASK_CRUSHER }.currentLevel,
        ).isEqualTo(1)

        // Task rechecked -> count back to 10 -> must NOT award Lv1 again!
        val afterRecheck = AchievementEngine.evaluate(
            stats = AchievementStats(completedTasksCount = 10),
            claimedLevels = afterUndo.updatedClaimedLevels,
        )
        assertThat(afterRecheck.newlyUnlockedLevels).isEmpty()
    }

    @Test
    fun `max level 8 across all 8 categories awards exact total and marks isMaxed`() {
        val maxed = AchievementEngine.evaluate(
            AchievementStats(
                totalStudyMinutes = 1_000 * 60,
                completedExamStages = 1_200,
                aceExamScoresCount = 60,
                completedTasksCount = 1_200,
                clearedProjectsCount = 60,
                totalSuperStreakDays = 400,
                longestMainStreakDays = 365,
                totalPerfectRoutineDays = 365,
            ),
        )

        assertThat(maxed.allAchievements.all { it.isMaxed && it.nextThreshold == null && it.progressFraction == 1f }).isTrue()
        // Sum of Lv1..Lv8 per category = 4450 XP; across 8 categories = 35,600 XP
        assertThat(maxed.totalNewXp).isEqualTo(4_450 * 8)
    }
}

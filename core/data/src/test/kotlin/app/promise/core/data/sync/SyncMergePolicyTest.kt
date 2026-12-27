package app.promise.core.data.sync

import app.promise.core.data.local.entity.ProjectEntity
import app.promise.core.data.local.entity.RoutineEntity
import app.promise.core.data.local.entity.TodayTaskEntity
import app.promise.core.data.local.entity.UserGamificationStateEntity
import app.promise.core.data.local.entity.WeeklyQuestCycleEntity
import app.promise.core.data.local.entity.XpEventEntity
import app.promise.core.data.local.mapper.formatClaimedAchievements
import app.promise.core.data.local.mapper.parseClaimedAchievements
import app.promise.core.data.local.mapper.parseMilestonesCsv
import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.quest.QuestTemplate
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SyncMergePolicyTest {

    @Test
    fun `LWW selects newer timestamp preserves tombstone and favors local on tie`() {
        val local = TodayTaskEntity("t1", "2026-12-27", "Local Title", "SIGNAL", "MANUAL", null, false, null, updatedAtEpochMs = 200L)
        val olderRemote = local.copy(title = "Old Remote", updatedAtEpochMs = 100L)
        val tieRemote = local.copy(title = "Tie Remote", updatedAtEpochMs = 200L)
        val newerTombstone = local.copy(isDeleted = true, updatedAtEpochMs = 300L)

        assertThat(SyncMergePolicy.mergeLww(local, olderRemote) { it.updatedAtEpochMs }).isEqualTo(local)
        assertThat(SyncMergePolicy.mergeLww(local, tieRemote) { it.updatedAtEpochMs }).isEqualTo(local)
        assertThat(SyncMergePolicy.mergeLww(local, newerTombstone) { it.updatedAtEpochMs }).isEqualTo(newerTombstone)
        assertThat(SyncMergePolicy.mergeLww(null, olderRemote) { it.updatedAtEpochMs }).isEqualTo(olderRemote)
    }

    @Test
    fun `XP ledger merge performs append-only union without dropping or duplicating events`() {
        val e1 = XpEventEntity("e1", "2026-12-27", 100L, "EARN", "SIGNAL_TASK", "today_task:1", 80, 0, 80)
        val e2 = XpEventEntity("e2", "2026-12-27", 200L, "EARN", "NOISE_TASK", "today_task:2", 15, 0, 15)
        val e3 = XpEventEntity("e3", "2026-12-27", 150L, "EARN", "HOMEWORK", "homework:1", 40, 0, 40)

        val merged = SyncMergePolicy.mergeXpEvents(
            local = listOf(e1, e2),
            remote = listOf(e1.copy(deltaXp = 999), e3), // duplicate ID e1 must NOT overwrite local immutable event!
        )

        assertThat(merged.map { it.id }).containsExactly("e1", "e3", "e2").inOrder()
        assertThat(merged.first { it.id == "e1" }.deltaXp).isEqualTo(80)
    }

    @Test
    fun `mergeProject keeps clearBonusAwarded true monotonically even if newer remote has false`() {
        val local = ProjectEntity("p1", "App", 0xFF9178E6, null, clearBonusAwarded = true, createdAtEpochMs = 1L, updatedAtEpochMs = 100L)
        val remote = ProjectEntity("p1", "App Renamed", 0xFF9178E6, null, clearBonusAwarded = false, createdAtEpochMs = 1L, updatedAtEpochMs = 500L)

        val merged = SyncMergePolicy.mergeProject(local, remote)
        assertThat(merged.name).isEqualTo("App Renamed") // newer remote title wins
        assertThat(merged.clearBonusAwarded).isTrue()    // anti-exploit one-time flag preserved!
    }

    @Test
    fun `mergeRoutine unions awardedMilestones and retains max longestStreak`() {
        val local = RoutineEntity("r1", "Read", "NIGHT", "CHECK", 1, 30, 35, "14,30", "2026-11-01", true, updatedAtEpochMs = 100L)
        val remote = RoutineEntity("r1", "Read 20m", "NIGHT", "CHECK", 1, 15, 20, "14,60", "2026-11-01", true, updatedAtEpochMs = 200L)

        val merged = SyncMergePolicy.mergeRoutine(local, remote)
        assertThat(merged.title).isEqualTo("Read 20m")
        assertThat(merged.longestStreak).isEqualTo(35)
        assertThat(parseMilestonesCsv(merged.awardedMilestonesCsv)).containsExactly(14, 30, 60)
    }

    @Test
    fun `mergeGamificationState keeps monotonic max achievement levels across devices`() {
        val local = UserGamificationStateEntity(
            currentMainStreak = 5,
            longestMainStreak = 22,
            totalSuperStreakDays = 10,
            claimedAchievementLevelsJson = formatClaimedAchievements(
                mapOf(AchievementCategory.DEEP_SCHOLAR to 3, AchievementCategory.FINISHER to 1),
            ),
            updatedAtEpochMs = 100L,
        )
        val remote = UserGamificationStateEntity(
            currentMainStreak = 6,
            longestMainStreak = 18,
            totalSuperStreakDays = 12,
            claimedAchievementLevelsJson = formatClaimedAchievements(
                mapOf(AchievementCategory.DEEP_SCHOLAR to 2, AchievementCategory.INFERNO to 4),
            ),
            updatedAtEpochMs = 200L,
        )

        val merged = SyncMergePolicy.mergeGamificationState(local, remote)
        assertThat(merged.currentMainStreak).isEqualTo(6)
        assertThat(merged.longestMainStreak).isEqualTo(22)
        assertThat(merged.totalSuperStreakDays).isEqualTo(12)
        assertThat(parseClaimedAchievements(merged.claimedAchievementLevelsJson)).containsExactly(
            AchievementCategory.DEEP_SCHOLAR, 3,
            AchievementCategory.FINISHER, 1,
            AchievementCategory.INFERNO, 4,
        )
    }

    @Test
    fun `mergeWeeklyQuestCycle preserves rerollUsed chestOpened and claim flags monotonically`() {
        val local = WeeklyQuestCycleEntity(
            weekAnchorSaturday = "2026-12-26",
            bronzeTemplate = QuestTemplate.BRONZE_SIGNAL_4.name,
            bronzeCompleted = true,
            bronzeRewardClaimed = true,
            silverTemplate = QuestTemplate.SILVER_SIGNAL_8.name,
            goldTemplate = QuestTemplate.GOLD_SIGNAL_12.name,
            rerollUsed = true,
            chestOpened = false,
            updatedAtEpochMs = 100L,
        )
        val remote = local.copy(
            bronzeCompleted = false,
            bronzeRewardClaimed = false,
            rerollUsed = false,
            chestOpened = true,
            updatedAtEpochMs = 200L,
        )

        val merged = SyncMergePolicy.mergeWeeklyQuestCycle(local, remote)
        assertThat(merged.bronzeCompleted).isTrue()
        assertThat(merged.bronzeRewardClaimed).isTrue()
        assertThat(merged.rerollUsed).isTrue()
        assertThat(merged.chestOpened).isTrue()
    }
}

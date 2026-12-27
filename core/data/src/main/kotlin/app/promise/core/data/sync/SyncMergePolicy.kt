package app.promise.core.data.sync

import app.promise.core.data.local.entity.ProjectEntity
import app.promise.core.data.local.entity.RoutineEntity
import app.promise.core.data.local.entity.UserGamificationStateEntity
import app.promise.core.data.local.entity.WeeklyQuestCycleEntity
import app.promise.core.data.local.entity.XpEventEntity
import app.promise.core.data.local.mapper.formatClaimedAchievements
import app.promise.core.data.local.mapper.formatMilestonesCsv
import app.promise.core.data.local.mapper.parseClaimedAchievements
import app.promise.core.data.local.mapper.parseMilestonesCsv
import app.promise.core.domain.achievement.AchievementCategory

/**
 * Deterministic multi-device / offline conflict resolution policy.
 *
 * Guarantees:
 * 1. Mutable entities use Last-Write-Wins (LWW) by `updatedAtEpochMs` (ties favor local to preserve
 *    just-committed user interactions).
 * 2. Append-only `XpEventEntity` uses set-union by immutable `id` — zero event loss, zero double count.
 * 3. Lifetime anti-exploit flags (`clearBonusAwarded`, `awardedMilestones`, `claimedAchievements`,
 *    `rerollUsed`, `chestOpened`, quest claim flags) merge MONOTONICALLY so offline sync across devices
 *    can NEVER allow re-claiming a one-time reward.
 */
object SyncMergePolicy {

    /**
     * Generic Last-Write-Wins selector (local wins ties).
     */
    fun <T> mergeLww(
        local: T?,
        remote: T,
        updatedAt: (T) -> Long,
    ): T {
        if (local == null) return remote
        return if (updatedAt(remote) > updatedAt(local)) remote else local
    }

    /**
     * Append-only union for immutable XP Ledger events.
     */
    fun mergeXpEvents(
        local: List<XpEventEntity>,
        remote: List<XpEventEntity>,
    ): List<XpEventEntity> {
        val byId = LinkedHashMap<String, XpEventEntity>(local.size + remote.size)
        for (event in local) byId[event.id] = event
        for (event in remote) byId.putIfAbsent(event.id, event)
        return byId.values.sortedBy { it.timestampEpochMs }
    }

    /**
     * LWW merge for Projects with monotonic one-time `clearBonusAwarded` guard.
     */
    fun mergeProject(local: ProjectEntity?, remote: ProjectEntity): ProjectEntity {
        if (local == null) return remote
        val winner = mergeLww(local, remote) { it.updatedAtEpochMs }
        return winner.copy(
            clearBonusAwarded = local.clearBonusAwarded || remote.clearBonusAwarded,
        )
    }

    /**
     * LWW merge for Routines with monotonic milestone union & max longestStreak.
     */
    fun mergeRoutine(local: RoutineEntity?, remote: RoutineEntity): RoutineEntity {
        if (local == null) return remote
        val winner = mergeLww(local, remote) { it.updatedAtEpochMs }
        val mergedMilestones = parseMilestonesCsv(local.awardedMilestonesCsv) +
            parseMilestonesCsv(remote.awardedMilestonesCsv)
        return winner.copy(
            longestStreak = maxOf(local.longestStreak, remote.longestStreak),
            awardedMilestonesCsv = formatMilestonesCsv(mergedMilestones),
        )
    }

    /**
     * LWW merge for singleton GamificationState with monotonic achievement levels & max longest streak.
     */
    fun mergeGamificationState(
        local: UserGamificationStateEntity?,
        remote: UserGamificationStateEntity,
    ): UserGamificationStateEntity {
        if (local == null) return remote
        val winner = mergeLww(local, remote) { it.updatedAtEpochMs }

        val localClaimed = parseClaimedAchievements(local.claimedAchievementLevelsJson)
        val remoteClaimed = parseClaimedAchievements(remote.claimedAchievementLevelsJson)
        val mergedClaimed = buildMap<AchievementCategory, Int> {
            for (cat in AchievementCategory.entries) {
                val lv = maxOf(localClaimed[cat] ?: 0, remoteClaimed[cat] ?: 0)
                if (lv > 0) put(cat, lv)
            }
        }

        return winner.copy(
            longestMainStreak = maxOf(local.longestMainStreak, remote.longestMainStreak),
            totalSuperStreakDays = maxOf(local.totalSuperStreakDays, remote.totalSuperStreakDays),
            totalPerfectRoutineDays = maxOf(local.totalPerfectRoutineDays, remote.totalPerfectRoutineDays),
            claimedAchievementLevelsJson = formatClaimedAchievements(mergedClaimed),
        )
    }

    /**
     * LWW merge for WeeklyQuestCycle with monotonic one-time flags (reroll, chest, reward claims).
     */
    fun mergeWeeklyQuestCycle(
        local: WeeklyQuestCycleEntity?,
        remote: WeeklyQuestCycleEntity,
    ): WeeklyQuestCycleEntity {
        if (local == null) return remote
        val winner = mergeLww(local, remote) { it.updatedAtEpochMs }
        return winner.copy(
            bronzeCompleted = winner.bronzeCompleted || local.bronzeRewardClaimed || remote.bronzeRewardClaimed,
            bronzeRewardClaimed = local.bronzeRewardClaimed || remote.bronzeRewardClaimed,
            silverCompleted = winner.silverCompleted || local.silverRewardClaimed || remote.silverRewardClaimed,
            silverRewardClaimed = local.silverRewardClaimed || remote.silverRewardClaimed,
            goldCompleted = winner.goldCompleted || local.goldRewardClaimed || remote.goldRewardClaimed,
            goldRewardClaimed = local.goldRewardClaimed || remote.goldRewardClaimed,
            rerollUsed = local.rerollUsed || remote.rerollUsed,
            chestOpened = local.chestOpened || remote.chestOpened,
        )
    }
}

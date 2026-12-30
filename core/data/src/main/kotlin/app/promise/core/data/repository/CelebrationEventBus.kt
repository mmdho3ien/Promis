package app.promise.core.data.repository

import app.promise.core.domain.achievement.AchievementLevelUp
import app.promise.core.domain.quest.ChestReward
import app.promise.core.domain.rank.RankTier
import app.promise.core.domain.xp.XpEconomy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

sealed interface PromiseCelebrationEvent {
    val id: Long

    data class RankUp(
        override val id: Long,
        val previousRank: RankTier,
        val newRank: RankTier,
        val totalXp: Int,
    ) : PromiseCelebrationEvent

    data class AchievementUnlocked(
        override val id: Long,
        val levelUp: AchievementLevelUp,
    ) : PromiseCelebrationEvent

    data class ProjectCleared(
        override val id: Long,
        val bonusXp: Int = XpEconomy.PROJECT_CLEAR_BONUS_XP,
    ) : PromiseCelebrationEvent

    data class WeeklyChestOpened(
        override val id: Long,
        val reward: ChestReward,
    ) : PromiseCelebrationEvent

    data class SuperStreakReached(
        override val id: Long,
        val streakDays: Int,
        val studyMinutes: Int,
    ) : PromiseCelebrationEvent

    data class RoutineMilestoneReached(
        override val id: Long,
        val routineTitle: String,
        val milestoneDays: Int,
        val xpReward: Int,
    ) : PromiseCelebrationEvent
}

/**
 * In-memory ordered FIFO queue of celebration overlays triggered by domain feedback
 * across any repository mutation (Today, Study, Projects, Routines, Progress).
 */
@Singleton
class CelebrationEventBus @Inject constructor() {
    private val seq = AtomicLong(0L)
    private val _queue = MutableStateFlow<List<PromiseCelebrationEvent>>(emptyList())
    val queue: StateFlow<List<PromiseCelebrationEvent>> = _queue.asStateFlow()

    fun enqueueFromFeedback(feedback: GamificationFeedback) {
        val rankUp = feedback.rankUp
        val toAdd = mutableListOf<PromiseCelebrationEvent>()
        if (rankUp != null) {
            toAdd += PromiseCelebrationEvent.RankUp(
                id = seq.incrementAndGet(),
                previousRank = rankUp.previousRank,
                newRank = rankUp.newRank,
                totalXp = feedback.newTotalXp,
            )
        }
        if (feedback.projectClearBonusAwarded) {
            toAdd += PromiseCelebrationEvent.ProjectCleared(
                id = seq.incrementAndGet(),
                bonusXp = XpEconomy.PROJECT_CLEAR_BONUS_XP,
            )
        }
        for (ach in feedback.newlyUnlockedAchievements) {
            toAdd += PromiseCelebrationEvent.AchievementUnlocked(
                id = seq.incrementAndGet(),
                levelUp = ach,
            )
        }
        if (toAdd.isNotEmpty()) {
            _queue.update { it + toAdd }
        }
    }

    fun enqueueChestOpened(reward: ChestReward) {
        val event = PromiseCelebrationEvent.WeeklyChestOpened(
            id = seq.incrementAndGet(),
            reward = reward,
        )
        _queue.update { it + event }
    }

    fun enqueueSuperStreak(streakDays: Int, studyMinutes: Int) {
        val event = PromiseCelebrationEvent.SuperStreakReached(
            id = seq.incrementAndGet(),
            streakDays = streakDays,
            studyMinutes = studyMinutes,
        )
        _queue.update { it + event }
    }

    fun enqueueRoutineMilestone(routineTitle: String, milestoneDays: Int, xpReward: Int) {
        val event = PromiseCelebrationEvent.RoutineMilestoneReached(
            id = seq.incrementAndGet(),
            routineTitle = routineTitle,
            milestoneDays = milestoneDays,
            xpReward = xpReward,
        )
        _queue.update { it + event }
    }

    fun enqueueRankUpPreview(previousRank: RankTier, newRank: RankTier, totalXp: Int) {
        val event = PromiseCelebrationEvent.RankUp(
            id = seq.incrementAndGet(),
            previousRank = previousRank,
            newRank = newRank,
            totalXp = totalXp,
        )
        _queue.update { it + event }
    }

    fun enqueueAchievementPreview(levelUp: AchievementLevelUp) {
        val event = PromiseCelebrationEvent.AchievementUnlocked(
            id = seq.incrementAndGet(),
            levelUp = levelUp,
        )
        _queue.update { it + event }
    }

    fun enqueueProjectClearedPreview(bonusXp: Int = XpEconomy.PROJECT_CLEAR_BONUS_XP) {
        val event = PromiseCelebrationEvent.ProjectCleared(
            id = seq.incrementAndGet(),
            bonusXp = bonusXp,
        )
        _queue.update { it + event }
    }

    fun dismissCurrent() {
        _queue.update { if (it.isEmpty()) it else it.drop(1) }
    }

    fun clearAll() {
        _queue.value = emptyList()
    }
}

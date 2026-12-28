package app.promise.feature.progress

import app.promise.core.data.repository.ProgressOverview
import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.achievement.AchievementProgress
import app.promise.core.domain.quest.ActiveWeeklyQuest
import app.promise.core.domain.quest.QuestTier
import java.time.LocalDate

enum class ProgressToastTone {
    XP_GAIN,
    INFO,
    WARNING,
}

data class ProgressToast(
    val id: Long,
    val message: String,
    val tone: ProgressToastTone,
)

sealed interface ProgressModal {
    data object None : ProgressModal
    data class ConfirmReroll(val quest: ActiveWeeklyQuest) : ProgressModal
    data class AchievementDetail(val progress: AchievementProgress) : ProgressModal
    data object RankLadderOverview : ProgressModal
    data object FreezeWalletsInfo : ProgressModal
}

data class ProgressUiState(
    val isLoading: Boolean = true,
    val logicalDate: LocalDate,
    val nowEpochMs: Long = 0L,
    val overview: ProgressOverview? = null,
    val activeModal: ProgressModal = ProgressModal.None,
    val toast: ProgressToast? = null,
) {
    val hasActiveOverlay: Boolean
        get() = activeModal != ProgressModal.None

    val activeBoosterRemainingLabel: String?
        get() {
            val booster = overview?.activeBooster ?: return null
            if (!booster.isActiveAt(nowEpochMs)) return null
            val remainingMs = (booster.expiresAtEpochMs - nowEpochMs).coerceAtLeast(0L)
            if (remainingMs <= 0L) return null
            val totalMinutes = remainingMs / 60_000L
            val hours = totalMinutes / 60L
            val mins = totalMinutes % 60L
            return when {
                totalMinutes < 1L -> "2x XP Booster · < 1m left"
                hours > 0L -> "2x XP Booster · ${hours}h ${mins}m left"
                else -> "2x XP Booster · ${mins}m left"
            }
        }

    val totalAchievementLevelsUnlocked: Int
        get() = overview?.achievements?.sumOf { it.currentLevel } ?: 0
}

sealed interface ProgressIntent {
    data object HandleBack : ProgressIntent
    data object DismissModal : ProgressIntent
    data object DismissToast : ProgressIntent
    data object RefreshDate : ProgressIntent

    data object OpenRankLadder : ProgressIntent
    data object OpenFreezeInfo : ProgressIntent

    data class OpenRerollQuest(val tier: QuestTier) : ProgressIntent
    data class ConfirmRerollQuest(val tier: QuestTier) : ProgressIntent
    data object OpenWeeklyChest : ProgressIntent

    data class OpenAchievementDetail(val category: AchievementCategory) : ProgressIntent
}

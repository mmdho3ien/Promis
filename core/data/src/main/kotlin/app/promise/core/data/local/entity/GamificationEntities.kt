package app.promise.core.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Append-only immutable XP Ledger row (PRD v1.3 §4.1).
 * Events are NEVER mutated or deleted; reversals are appended as REVOKE rows.
 */
@Serializable
@Entity(
    tableName = "xp_events",
    indices = [
        Index(value = ["logicalDate"]),
        Index(value = ["referenceId"]),
    ],
)
data class XpEventEntity(
    @PrimaryKey val id: String,
    val logicalDate: String, // ISO-8601 LocalDate
    val timestampEpochMs: Long,
    val type: String, // XpEventType.name
    val source: String, // XpSource.name
    val referenceId: String,
    val baseXp: Int,
    val boosterXp: Int = 0,
    val deltaXp: Int,
)

/**
 * Singleton row holding persisted StreakState, active XpBooster window, and claimed achievement levels.
 */
@Serializable
@Entity(tableName = "user_gamification_state")
data class UserGamificationStateEntity(
    @PrimaryKey val id: String = SINGLETON_ID,
    val currentMainStreak: Int = 0,
    val longestMainStreak: Int = 0,
    val consecutiveFreezeFreeStreakDays: Int = 0,
    val consecutiveFreezeFreeSuperStreakDays: Int = 0,
    val mainFreezeWallet: Int = 0,
    val routineFreezeWallet: Int = 0,
    val consecutivePerfectRoutineDays: Int = 0,
    val totalSuperStreakDays: Int = 0,
    val totalPerfectRoutineDays: Int = 0,
    val lastActiveLogicalDate: String? = null, // null for brand-new Day-0 account
    val boosterGrantedAtEpochMs: Long? = null,
    val boosterExpiresAtEpochMs: Long? = null,
    val claimedAchievementLevelsJson: String = "{}", // JSON map AchievementCategory.name -> Int
    val updatedAtEpochMs: Long = 0L,
) {
    companion object {
        const val SINGLETON_ID = "singleton"
    }
}

@Serializable
@Entity(tableName = "weekly_quest_cycles")
data class WeeklyQuestCycleEntity(
    @PrimaryKey val weekAnchorSaturday: String, // ISO-8601 LocalDate (Saturday 04:00 AM anchor)
    val bronzeTemplate: String,
    val bronzeCurrentValue: Int = 0,
    val bronzeSecondaryValue: Int = 0,
    val bronzeCompleted: Boolean = false,
    val bronzeRewardClaimed: Boolean = false,
    val silverTemplate: String,
    val silverCurrentValue: Int = 0,
    val silverSecondaryValue: Int = 0,
    val silverCompleted: Boolean = false,
    val silverRewardClaimed: Boolean = false,
    val goldTemplate: String,
    val goldCurrentValue: Int = 0,
    val goldSecondaryValue: Int = 0,
    val goldCompleted: Boolean = false,
    val goldRewardClaimed: Boolean = false,
    val rerollUsed: Boolean = false,
    val chestOpened: Boolean = false,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
@Entity(tableName = "user_preferences")
data class UserPreferencesEntity(
    @PrimaryKey val id: String = SINGLETON_ID,
    val hapticFeedbackEnabled: Boolean = true,
    val soundEffectsEnabled: Boolean = true,
    val lastSyncEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
) {
    companion object {
        const val SINGLETON_ID = "singleton"
    }
}

/**
 * Durable offline sync outbox queued atomically inside Room transactions and drained
 * asynchronously by WorkManager -> Cloud Firestore when online.
 */
@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(value = ["collectionName", "documentId"], unique = true),
        Index(value = ["createdAtEpochMs"]),
    ],
)
data class SyncOutboxEntity(
    @PrimaryKey val key: String, // "$collectionName/$documentId"
    val collectionName: String,
    val documentId: String,
    val operation: String, // UPSERT or DELETE
    val payloadJson: String,
    val createdAtEpochMs: Long,
    val attemptCount: Int = 0,
    val lastError: String? = null,
) {
    companion object {
        const val OP_UPSERT = "UPSERT"
        const val OP_DELETE = "DELETE"

        fun keyFor(collectionName: String, documentId: String): String =
            "$collectionName/$documentId"
    }
}

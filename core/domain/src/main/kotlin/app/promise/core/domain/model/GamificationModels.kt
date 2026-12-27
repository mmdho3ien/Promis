package app.promise.core.domain.model

import java.time.LocalDate

enum class DailyStreakTier {
    NONE,
    STREAK,
    SUPER_STREAK,
}

/**
 * Active 2x XP Booster window (awarded via Reward Chest overflow when Main Freeze Wallet is 3/3).
 * Stacks additively with Super Streak +50% (+1.0 booster + 0.5 super streak = 2.5x total).
 */
data class XpBooster(
    val grantedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
) {
    fun isActiveAt(epochMs: Long): Boolean = epochMs in grantedAtEpochMs until expiresAtEpochMs

    companion object {
        const val DURATION_HOURS: Long = 24L
        const val DURATION_MS: Long = DURATION_HOURS * 60L * 60L * 1_000L
    }
}

/**
 * Persisted streak and freeze wallet state across days.
 * [lastActiveLogicalDate] is null for a brand-new Day-0 account so it never suffers unfair Day-0 streak/freeze loss.
 */
data class StreakState(
    val currentMainStreak: Int = 0,
    val longestMainStreak: Int = 0,
    val consecutiveFreezeFreeStreakDays: Int = 0,
    val consecutiveFreezeFreeSuperStreakDays: Int = 0,
    val mainFreezeWallet: Int = 0,
    val routineFreezeWallet: Int = 0,
    val consecutivePerfectRoutineDays: Int = 0,
    val totalSuperStreakDays: Int = 0,
    val totalPerfectRoutineDays: Int = 0,
    val lastActiveLogicalDate: LocalDate? = null,
) {
    init {
        require(currentMainStreak >= 0) { "currentMainStreak cannot be negative." }
        require(longestMainStreak >= 0) { "longestMainStreak cannot be negative." }
        require(mainFreezeWallet in 0..MAX_MAIN_FREEZES) {
            "mainFreezeWallet must be in 0..$MAX_MAIN_FREEZES, got $mainFreezeWallet."
        }
        require(routineFreezeWallet in 0..MAX_ROUTINE_FREEZES) {
            "routineFreezeWallet must be in 0..$MAX_ROUTINE_FREEZES, got $routineFreezeWallet."
        }
    }

    companion object {
        const val MAX_MAIN_FREEZES = 3
        const val MAX_ROUTINE_FREEZES = 3
        const val DAYS_PER_FREEZE_EARN = 7
    }
}

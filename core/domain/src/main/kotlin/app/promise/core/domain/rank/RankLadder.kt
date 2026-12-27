package app.promise.core.domain.rank

/**
 * 10-Tier Linear Rank Ladder (PRD v1.3 §4.3).
 */
enum class RankTier(
    val level: Int,
    val displayName: String,
    val requiredXp: Int,
) {
    NOVICE(level = 1, displayName = "Novice", requiredXp = 0),
    EMBER(level = 2, displayName = "Ember", requiredXp = 500),
    IGNITER(level = 3, displayName = "Igniter", requiredXp = 1_500),
    STRIKER(level = 4, displayName = "Striker", requiredXp = 4_000),
    VANGUARD(level = 5, displayName = "Vanguard", requiredXp = 9_000),
    CATALYST(level = 6, displayName = "Catalyst", requiredXp = 18_000),
    ARCHITECT(level = 7, displayName = "Architect", requiredXp = 32_000),
    SOVEREIGN(level = 8, displayName = "Sovereign", requiredXp = 55_000),
    TITAN(level = 9, displayName = "Titan", requiredXp = 90_000),
    APEX(level = 10, displayName = "Apex", requiredXp = 140_000),
}

data class RankProgress(
    val currentRank: RankTier,
    val nextRank: RankTier?,
    val totalXp: Int,
    val xpIntoCurrentRank: Int,
    val xpSpanToNextRank: Int,
    val xpRemainingToNextRank: Int,
    val progressFraction: Float,
) {
    val isMaxRank: Boolean get() = nextRank == null
}

data class RankUpEvent(
    val previousRank: RankTier,
    val newRank: RankTier,
    val crossedTiers: List<RankTier>,
)

object RankLadder {
    val orderedTiers: List<RankTier> = RankTier.entries.sortedBy { it.requiredXp }

    fun rankForXp(totalXp: Int): RankTier {
        val safeXp = totalXp.coerceAtLeast(0)
        return orderedTiers.last { safeXp >= it.requiredXp }
    }

    fun nextRankAfter(rank: RankTier): RankTier? {
        val index = orderedTiers.indexOf(rank)
        return orderedTiers.getOrNull(index + 1)
    }

    fun progressForXp(totalXp: Int): RankProgress {
        val safeXp = totalXp.coerceAtLeast(0)
        val current = rankForXp(safeXp)
        val next = nextRankAfter(current)
        if (next == null) {
            return RankProgress(
                currentRank = current,
                nextRank = null,
                totalXp = safeXp,
                xpIntoCurrentRank = safeXp - current.requiredXp,
                xpSpanToNextRank = 0,
                xpRemainingToNextRank = 0,
                progressFraction = 1f,
            )
        }

        val intoRank = safeXp - current.requiredXp
        val span = next.requiredXp - current.requiredXp
        val remaining = (next.requiredXp - safeXp).coerceAtLeast(0)
        val fraction = (intoRank.toFloat() / span.toFloat()).coerceIn(0f, 1f)

        return RankProgress(
            currentRank = current,
            nextRank = next,
            totalXp = safeXp,
            xpIntoCurrentRank = intoRank,
            xpSpanToNextRank = span,
            xpRemainingToNextRank = remaining,
            progressFraction = fraction,
        )
    }

    /**
     * Detects a rank promotion between [previousXp] and [newXp] (including multi-rank jumps).
     * Returns null if rank is unchanged or dropped after an undo.
     */
    fun detectRankUp(previousXp: Int, newXp: Int): RankUpEvent? {
        val prev = rankForXp(previousXp)
        val next = rankForXp(newXp)
        if (next.level <= prev.level) return null

        val crossed = orderedTiers.filter { it.level in (prev.level + 1)..next.level }
        return RankUpEvent(
            previousRank = prev,
            newRank = next,
            crossedTiers = crossed,
        )
    }
}

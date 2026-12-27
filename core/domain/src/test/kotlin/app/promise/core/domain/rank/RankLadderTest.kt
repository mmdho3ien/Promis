package app.promise.core.domain.rank

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RankLadderTest {

    @Test
    fun `all 10 ranks match exact PRD XP thresholds`() {
        val expected = listOf(
            0 to RankTier.NOVICE,
            500 to RankTier.EMBER,
            1_500 to RankTier.IGNITER,
            4_000 to RankTier.STRIKER,
            9_000 to RankTier.VANGUARD,
            18_000 to RankTier.CATALYST,
            32_000 to RankTier.ARCHITECT,
            55_000 to RankTier.SOVEREIGN,
            90_000 to RankTier.TITAN,
            140_000 to RankTier.APEX,
        )

        assertThat(RankLadder.orderedTiers).hasSize(10)
        for ((xp, tier) in expected) {
            assertThat(RankLadder.rankForXp(xp)).isEqualTo(tier)
            if (xp > 0) {
                assertThat(RankLadder.rankForXp(xp - 1).level).isEqualTo(tier.level - 1)
            }
        }
    }

    @Test
    fun `negative XP safely clamps to Novice`() {
        assertThat(RankLadder.rankForXp(-250)).isEqualTo(RankTier.NOVICE)
        val progress = RankLadder.progressForXp(-10)
        assertThat(progress.totalXp).isEqualTo(0)
        assertThat(progress.currentRank).isEqualTo(RankTier.NOVICE)
        assertThat(progress.progressFraction).isEqualTo(0f)
    }

    @Test
    fun `progressForXp calculates exact fraction and remaining XP`() {
        val midNovice = RankLadder.progressForXp(250)
        assertThat(midNovice.currentRank).isEqualTo(RankTier.NOVICE)
        assertThat(midNovice.nextRank).isEqualTo(RankTier.EMBER)
        assertThat(midNovice.xpIntoCurrentRank).isEqualTo(250)
        assertThat(midNovice.xpSpanToNextRank).isEqualTo(500)
        assertThat(midNovice.xpRemainingToNextRank).isEqualTo(250)
        assertThat(midNovice.progressFraction).isWithin(0.0001f).of(0.5f)
        assertThat(midNovice.isMaxRank).isFalse()
    }

    @Test
    fun `Apex rank reports isMaxRank with full progress bar and overflow XP`() {
        val apex = RankLadder.progressForXp(155_000)
        assertThat(apex.currentRank).isEqualTo(RankTier.APEX)
        assertThat(apex.nextRank).isNull()
        assertThat(apex.isMaxRank).isTrue()
        assertThat(apex.xpIntoCurrentRank).isEqualTo(15_000)
        assertThat(apex.xpRemainingToNextRank).isEqualTo(0)
        assertThat(apex.progressFraction).isEqualTo(1f)
    }

    @Test
    fun `detectRankUp identifies single promotion multi-rank jump and ignores drops`() {
        assertThat(RankLadder.detectRankUp(100, 499)).isNull()
        assertThat(RankLadder.detectRankUp(600, 450)).isNull() // undo drop never triggers rank-up

        val single = RankLadder.detectRankUp(499, 500)!!
        assertThat(single.previousRank).isEqualTo(RankTier.NOVICE)
        assertThat(single.newRank).isEqualTo(RankTier.EMBER)
        assertThat(single.crossedTiers).containsExactly(RankTier.EMBER)

        val multi = RankLadder.detectRankUp(200, 4_200)!!
        assertThat(multi.previousRank).isEqualTo(RankTier.NOVICE)
        assertThat(multi.newRank).isEqualTo(RankTier.STRIKER)
        assertThat(multi.crossedTiers).containsExactly(
            RankTier.EMBER,
            RankTier.IGNITER,
            RankTier.STRIKER,
        ).inOrder()
    }
}

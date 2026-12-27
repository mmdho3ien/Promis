package app.promise.core.domain.xp

import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.XpBooster
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class XpLedgerTest {
    private val day1 = LocalDate.of(2026, 12, 27)
    private val day2 = LocalDate.of(2026, 12, 28)
    private var seq = 0
    private fun nextId(): String = "evt_${++seq}"

    // --- XpEconomy rate tests ---

    @Test
    fun `study session below 5 minutes returns null XP`() {
        assertThat(XpEconomy.studySessionBaseXp(0)).isNull()
        assertThat(XpEconomy.studySessionBaseXp(4)).isNull()
        assertThat(XpEconomy.studySessionBaseXp(-10)).isNull()
    }

    @Test
    fun `study session at or above 5 minutes awards 3 XP per minute`() {
        assertThat(XpEconomy.studySessionBaseXp(5)).isEqualTo(15)
        assertThat(XpEconomy.studySessionBaseXp(30)).isEqualTo(90)
        assertThat(XpEconomy.studySessionBaseXp(90)).isEqualTo(270)
    }

    @Test
    fun `task base XP matches locked rates`() {
        assertThat(XpEconomy.taskBaseXp(TaskKind.SIGNAL)).isEqualTo(80)
        assertThat(XpEconomy.taskBaseXp(TaskKind.NOISE)).isEqualTo(15)
    }

    @Test
    fun `exam score closure XP covers all three tiers and rejects out-of-range scores`() {
        assertThat(XpEconomy.examScoreClosureXp(20)).isEqualTo(120)
        assertThat(XpEconomy.examScoreClosureXp(18)).isEqualTo(120)
        assertThat(XpEconomy.examScoreClosureXp(17)).isEqualTo(75)
        assertThat(XpEconomy.examScoreClosureXp(14)).isEqualTo(75)
        assertThat(XpEconomy.examScoreClosureXp(13)).isEqualTo(30)
        assertThat(XpEconomy.examScoreClosureXp(1)).isEqualTo(30)

        assertThrows(IllegalArgumentException::class.java) { XpEconomy.examScoreClosureXp(0) }
        assertThrows(IllegalArgumentException::class.java) { XpEconomy.examScoreClosureXp(21) }
    }

    @Test
    fun `routine milestone XP matches locked 14d 30d 60d 100d payouts`() {
        assertThat(XpEconomy.routineMilestoneXp(14)).isEqualTo(100)
        assertThat(XpEconomy.routineMilestoneXp(30)).isEqualTo(250)
        assertThat(XpEconomy.routineMilestoneXp(60)).isEqualTo(500)
        assertThat(XpEconomy.routineMilestoneXp(100)).isEqualTo(1_000)
        assertThat(XpEconomy.routineMilestoneXp(7)).isNull()
        assertThat(XpEconomy.routineMilestoneXp(15)).isNull()
    }

    // --- Ledger core earn & strict undo tests ---

    @Test
    fun `earn appends immutable event and updates totalXp`() {
        val events = XpLedger.planEarn(
            existingEvents = emptyList(),
            logicalDate = day1,
            timestampEpochMs = 1_000L,
            source = XpSource.SIGNAL_TASK,
            referenceId = XpReference.manualTodayTask("t1"),
            baseXp = 80,
            idGenerator = ::nextId,
        )

        assertThat(events).hasSize(1)
        assertThat(XpLedger.totalXp(events)).isEqualTo(80)
        assertThat(XpLedger.isReferenceCurrentlyAwarded(events, XpReference.manualTodayTask("t1"))).isTrue()
    }

    @Test
    fun `duplicate earn for already awarded reference is a no-op`() {
        val ref = XpReference.projectTask("pt1")
        val ledger = XpLedger.planEarn(
            existingEvents = emptyList(),
            logicalDate = day1,
            timestampEpochMs = 1_000L,
            source = XpSource.SIGNAL_TASK,
            referenceId = ref,
            baseXp = 80,
            idGenerator = ::nextId,
        )

        // Attempt to double-award synced project task from Projects screen after Today completion
        val dup = XpLedger.planEarn(
            existingEvents = ledger,
            logicalDate = day1,
            timestampEpochMs = 2_000L,
            source = XpSource.SIGNAL_TASK,
            referenceId = ref,
            baseXp = 80,
            idGenerator = ::nextId,
        )

        assertThat(dup).isEmpty()
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(80)
    }

    @Test
    fun `strict undo toggle cycle prevents infinite XP exploit`() {
        val ref = XpReference.examStage("ex1", "ch1", ExamStage.READ)
        var ledger = emptyList<XpEvent>()

        repeat(5) { idx ->
            ledger = ledger + XpLedger.planEarn(
                existingEvents = ledger,
                logicalDate = day1,
                timestampEpochMs = (idx * 2 + 1).toLong(),
                source = XpSource.EXAM_STAGE,
                referenceId = ref,
                baseXp = XpEconomy.EXAM_STAGE_XP,
                idGenerator = ::nextId,
            )
            assertThat(XpLedger.totalXp(ledger)).isEqualTo(40)

            ledger = ledger + XpLedger.planRevoke(
                existingEvents = ledger,
                referenceId = ref,
                timestampEpochMs = (idx * 2 + 2).toLong(),
                isSuperStreakActiveAfterRevoke = false,
                idGenerator = ::nextId,
            )
            assertThat(XpLedger.totalXp(ledger)).isEqualTo(0)
        }
    }

    @Test
    fun `revoking an unawarded or already revoked reference is a no-op`() {
        val ref = XpReference.homework("hw1")
        assertThat(
            XpLedger.planRevoke(emptyList(), ref, 1_000L, false, ::nextId),
        ).isEmpty()

        var ledger = XpLedger.planEarn(emptyList(), day1, 1_000L, XpSource.HOMEWORK, ref, 40, idGenerator = ::nextId)
        ledger = ledger + XpLedger.planRevoke(ledger, ref, 2_000L, false, ::nextId)

        val secondRevoke = XpLedger.planRevoke(ledger, ref, 3_000L, false, ::nextId)
        assertThat(secondRevoke).isEmpty()
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(0)
    }

    @Test
    fun `one-time bonuses cannot be re-earned even if somehow revoked`() {
        val projectRef = XpReference.projectClear("p1")
        var ledger = XpLedger.planEarn(
            existingEvents = emptyList(),
            logicalDate = day1,
            timestampEpochMs = 1_000L,
            source = XpSource.PROJECT_CLEAR_BONUS,
            referenceId = projectRef,
            baseXp = XpEconomy.PROJECT_CLEAR_BONUS_XP,
            idGenerator = ::nextId,
        )
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(150)

        // Even if revoked, one-time lifetime bonus cannot fire a second time
        ledger = ledger + XpLedger.planRevoke(ledger, projectRef, 2_000L, false, ::nextId)
        val retry = XpLedger.planEarn(
            existingEvents = ledger,
            logicalDate = day1,
            timestampEpochMs = 3_000L,
            source = XpSource.PROJECT_CLEAR_BONUS,
            referenceId = projectRef,
            baseXp = XpEconomy.PROJECT_CLEAR_BONUS_XP,
            idGenerator = ::nextId,
        )
        assertThat(retry).isEmpty()
    }

    // --- 2x Booster tests ---

    @Test
    fun `2x booster doubles multipliable XP but leaves meta rewards at 1x`() {
        val booster = XpBooster(grantedAtEpochMs = 1_000L, expiresAtEpochMs = 1_000L + XpBooster.DURATION_MS)
        var ledger = emptyList<XpEvent>()

        ledger = ledger + XpLedger.planEarn(
            existingEvents = ledger,
            logicalDate = day1,
            timestampEpochMs = 5_000L,
            source = XpSource.SIGNAL_TASK,
            referenceId = XpReference.manualTodayTask("s1"),
            baseXp = 80,
            activeBooster = booster,
            idGenerator = ::nextId,
        )
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(160)

        // Weekly chest +500 XP is non-multipliable -> strictly +500, not +1000
        ledger = ledger + XpLedger.planEarn(
            existingEvents = ledger,
            logicalDate = day1,
            timestampEpochMs = 6_000L,
            source = XpSource.WEEKLY_CHEST,
            referenceId = XpReference.weeklyChest(day1),
            baseXp = 500,
            activeBooster = booster,
            idGenerator = ::nextId,
        )
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(660)
    }

    @Test
    fun `2x booster window is inclusive at start and exclusive at expiry`() {
        val start = 10_000L
        val end = start + XpBooster.DURATION_MS
        val booster = XpBooster(grantedAtEpochMs = start, expiresAtEpochMs = end)

        assertThat(booster.isActiveAt(start - 1L)).isFalse()
        assertThat(booster.isActiveAt(start)).isTrue()
        assertThat(booster.isActiveAt(end - 1L)).isTrue()
        assertThat(booster.isActiveAt(end)).isFalse()
    }

    @Test
    fun `revoking an item AFTER 2x booster expires still deducts full 2x earned payout`() {
        val booster = XpBooster(grantedAtEpochMs = 1_000L, expiresAtEpochMs = 5_000L)
        val ref = XpReference.manualTodayTask("s1")

        var ledger = XpLedger.planEarn(
            existingEvents = emptyList(),
            logicalDate = day1,
            timestampEpochMs = 2_000L,
            source = XpSource.SIGNAL_TASK,
            referenceId = ref,
            baseXp = 80,
            activeBooster = booster,
            idGenerator = ::nextId,
        )
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(160)

        // Booster expired at 5_000L; user unchecks at 9_000L -> full 160 must be clawed back!
        ledger = ledger + XpLedger.planRevoke(
            existingEvents = ledger,
            referenceId = ref,
            timestampEpochMs = 9_000L,
            isSuperStreakActiveAfterRevoke = false,
            idGenerator = ::nextId,
        )
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(0)
    }

    // --- Retroactive Super Streak +50% & Additive 2.5x Stacking ---

    @Test
    fun `retroactive Super Streak bonus awards +50 percent on all earlier base XP of the logical day`() {
        var ledger = emptyList<XpEvent>()

        // Morning: Signal 1 (+80) + 30m study (+90) -> no Super Streak yet
        ledger = ledger + XpLedger.planEarn(
            ledger, day1, 1_000L, XpSource.SIGNAL_TASK, XpReference.manualTodayTask("s1"), 80,
            isSuperStreakActiveForDay = false, idGenerator = ::nextId,
        )
        ledger = ledger + XpLedger.planEarn(
            ledger, day1, 2_000L, XpSource.STUDY_TIMER, XpReference.studySession("st1"), 90,
            isSuperStreakActiveForDay = false, idGenerator = ::nextId,
        )
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(170)

        // Afternoon: Signal 2 (+80) + 60m study (+180) -> Super Streak triggers!
        ledger = ledger + XpLedger.planEarn(
            ledger, day1, 3_000L, XpSource.SIGNAL_TASK, XpReference.manualTodayTask("s2"), 80,
            isSuperStreakActiveForDay = false, idGenerator = ::nextId,
        )
        ledger = ledger + XpLedger.planEarn(
            ledger, day1, 4_000L, XpSource.STUDY_TIMER, XpReference.studySession("st2"), 180,
            isSuperStreakActiveForDay = true, idGenerator = ::nextId,
        )

        // Base XP for day1 = 80 + 90 + 80 + 180 = 430 -> +50% = +215 -> Total = 645
        assertThat(XpLedger.dailyMultipliableBaseXp(ledger, day1)).isEqualTo(430)
        assertThat(XpLedger.recordedSuperStreakBonus(ledger, day1)).isEqualTo(215)
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(645)

        // Evening: Homework (+40) while Super Streak stays active -> adds +40 base + +20 super bonus = +60
        ledger = ledger + XpLedger.planEarn(
            ledger, day1, 5_000L, XpSource.HOMEWORK, XpReference.homework("hw1"), 40,
            isSuperStreakActiveForDay = true, idGenerator = ::nextId,
        )
        assertThat(XpLedger.recordedSuperStreakBonus(ledger, day1)).isEqualTo(235)
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(705)
    }

    @Test
    fun `Super Streak +50 percent stacks additively with 2x Booster for exact 2_5x total`() {
        val booster = XpBooster(grantedAtEpochMs = 0L, expiresAtEpochMs = XpBooster.DURATION_MS)
        val events = XpLedger.planEarn(
            existingEvents = emptyList(),
            logicalDate = day1,
            timestampEpochMs = 1_000L,
            source = XpSource.SIGNAL_TASK,
            referenceId = XpReference.manualTodayTask("s1"),
            baseXp = 80,
            activeBooster = booster,
            isSuperStreakActiveForDay = true,
            idGenerator = ::nextId,
        )

        // 80 base + 80 booster (2x) + 40 super streak (+50% of base) = 200 (exact 2.5x)
        assertThat(XpLedger.totalXp(events)).isEqualTo(200)
        assertThat(XpLedger.recordedSuperStreakBonus(events, day1)).isEqualTo(40)
    }

    @Test
    fun `losing Super Streak on undo revokes both item XP and full retroactive day bonus`() {
        var ledger = emptyList<XpEvent>()
        val s1 = XpReference.manualTodayTask("s1")
        val s2 = XpReference.manualTodayTask("s2")

        ledger = ledger + XpLedger.planEarn(ledger, day1, 1_000L, XpSource.SIGNAL_TASK, s1, 80, isSuperStreakActiveForDay = false, idGenerator = ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, day1, 2_000L, XpSource.STUDY_TIMER, XpReference.studySession("st1"), 270, isSuperStreakActiveForDay = false, idGenerator = ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, day1, 3_000L, XpSource.SIGNAL_TASK, s2, 80, isSuperStreakActiveForDay = true, idGenerator = ::nextId)
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(645) // 430 base + 215 super bonus

        // Uncheck/delete s2 -> Super Streak lost!
        ledger = ledger + XpLedger.planRevoke(ledger, s2, 4_000L, isSuperStreakActiveAfterRevoke = false, idGenerator = ::nextId)

        // Remaining must be strictly s1 (80) + study (270) = 350, super bonus = 0
        assertThat(XpLedger.recordedSuperStreakBonus(ledger, day1)).isEqualTo(0)
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(350)
    }

    @Test
    fun `revoking 3rd Signal while Super Streak remains active claws back exact 1_5x of removed task`() {
        var ledger = emptyList<XpEvent>()
        val s3 = XpReference.manualTodayTask("s3")

        ledger = ledger + XpLedger.planEarn(ledger, day1, 1_000L, XpSource.SIGNAL_TASK, XpReference.manualTodayTask("s1"), 80, isSuperStreakActiveForDay = false, idGenerator = ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, day1, 2_000L, XpSource.SIGNAL_TASK, XpReference.manualTodayTask("s2"), 80, isSuperStreakActiveForDay = false, idGenerator = ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, day1, 3_000L, XpSource.STUDY_TIMER, XpReference.studySession("st1"), 270, isSuperStreakActiveForDay = true, idGenerator = ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, day1, 4_000L, XpSource.SIGNAL_TASK, s3, 80, isSuperStreakActiveForDay = true, idGenerator = ::nextId)
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(765) // 510 * 1.5

        // Delete s3; 2/2 Signals + 90m study remain -> Super Streak stays active
        ledger = ledger + XpLedger.planRevoke(ledger, s3, 5_000L, isSuperStreakActiveAfterRevoke = true, idGenerator = ::nextId)

        // Exact clawback: -80 base - 40 super = -120 -> 765 - 120 = 645
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(645)
        assertThat(XpLedger.recordedSuperStreakBonus(ledger, day1)).isEqualTo(215)
    }

    @Test
    fun `odd base XP Super Streak reconciliation is order independent across multiple Noise tasks`() {
        var ledger = emptyList<XpEvent>()
        // Noise 1 (+15) under Super Streak -> +8 super bonus (half-up of 15) -> 23
        ledger = ledger + XpLedger.planEarn(ledger, day1, 1_000L, XpSource.NOISE_TASK, XpReference.manualTodayTask("n1"), 15, isSuperStreakActiveForDay = true, idGenerator = ::nextId)
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(23)

        // Noise 2 (+15) -> total day base = 30 -> target super bonus = 15 (diff = +7, not +8!) -> total 45 exact
        ledger = ledger + XpLedger.planEarn(ledger, day1, 2_000L, XpSource.NOISE_TASK, XpReference.manualTodayTask("n2"), 15, isSuperStreakActiveForDay = true, idGenerator = ::nextId)
        assertThat(XpLedger.recordedSuperStreakBonus(ledger, day1)).isEqualTo(15)
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(45)
    }

    @Test
    fun `cross-day revoke reconciles original earned day without disturbing current day XP`() {
        val ref = XpReference.projectTask("pt_cross")
        var ledger = emptyList<XpEvent>()

        // Day 1: earned pt_cross (+80) on a Super Streak day -> 120 XP on day1
        ledger = ledger + XpLedger.planEarn(ledger, day1, 1_000L, XpSource.SIGNAL_TASK, ref, 80, isSuperStreakActiveForDay = true, idGenerator = ::nextId)
        // Day 2: earned Homework (+40) on non-super day2
        ledger = ledger + XpLedger.planEarn(ledger, day2, 100_000L, XpSource.HOMEWORK, XpReference.homework("hw2"), 40, isSuperStreakActiveForDay = false, idGenerator = ::nextId)

        // On Day 2, user unchecks pt_cross from Project Detail view
        ledger = ledger + XpLedger.planRevoke(ledger, ref, 105_000L, isSuperStreakActiveAfterRevoke = true, idGenerator = ::nextId)

        assertThat(XpLedger.totalXpForDay(ledger, day1)).isEqualTo(0)
        assertThat(XpLedger.totalXpForDay(ledger, day2)).isEqualTo(40)
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(40)
    }

    @Test
    fun `totalXp never drops below zero`() {
        val badRevokeOnly = listOf(
            XpEvent(
                id = "neg",
                logicalDate = day1,
                timestampEpochMs = 1L,
                type = XpEventType.REVOKE,
                source = XpSource.SIGNAL_TASK,
                referenceId = "orphan",
                baseXp = -80,
                deltaXp = -80,
            ),
        )
        assertThat(XpLedger.totalXp(badRevokeOnly)).isEqualTo(0)
    }
}

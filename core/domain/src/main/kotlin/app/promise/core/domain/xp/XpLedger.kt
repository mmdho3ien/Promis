package app.promise.core.domain.xp

import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.XpBooster
import java.time.LocalDate
import java.util.UUID

enum class XpEventType {
    EARN,
    REVOKE,
    BONUS,
}

/**
 * Classifies every XP ledger source.
 * [isMultipliable]: true for daily action XP that scales with 2x Booster (+100%) and Super Streak (+50%).
 * [isOneTimePerReference]: true for lifetime one-shot awards (e.g., Project Clear Bonus, Achievements)
 *   that must never be re-earned for the same referenceId.
 */
enum class XpSource(
    val isMultipliable: Boolean,
    val isOneTimePerReference: Boolean,
) {
    STUDY_TIMER(isMultipliable = true, isOneTimePerReference = true),
    SIGNAL_TASK(isMultipliable = true, isOneTimePerReference = false),
    NOISE_TASK(isMultipliable = true, isOneTimePerReference = false),
    EXAM_STAGE(isMultipliable = true, isOneTimePerReference = false),
    HOMEWORK(isMultipliable = true, isOneTimePerReference = false),
    EXAM_SCORE_CLOSURE(isMultipliable = true, isOneTimePerReference = true),
    PROJECT_CLEAR_BONUS(isMultipliable = true, isOneTimePerReference = true),
    ROUTINE_MILESTONE(isMultipliable = true, isOneTimePerReference = true),
    SUPER_STREAK_DAILY_BONUS(isMultipliable = false, isOneTimePerReference = false),
    WEEKLY_QUEST(isMultipliable = false, isOneTimePerReference = true),
    WEEKLY_CHEST(isMultipliable = false, isOneTimePerReference = true),
    ACHIEVEMENT_LEVEL(isMultipliable = false, isOneTimePerReference = true),
}

/**
 * Immutable event-sourced XP ledger entry (PRD v1.3 §4.1).
 *
 * [logicalDate] is the accounting logical date (04:00 AM boundary) to which this XP belongs.
 * [baseXp] is the unmultiplied base amount (+B on EARN, -B on REVOKE, 0 on pure BONUS adjustments).
 * [boosterXp] is the additive 2x booster contribution (+B when 2x booster was active on EARN, -B on REVOKE).
 * [deltaXp] is the exact signed net XP change applied to total XP.
 */
data class XpEvent(
    val id: String,
    val logicalDate: LocalDate,
    val timestampEpochMs: Long,
    val type: XpEventType,
    val source: XpSource,
    val referenceId: String,
    val baseXp: Int,
    val boosterXp: Int = 0,
    val deltaXp: Int,
)

/**
 * Canonical reference IDs so bidirectionally synced items (Today <-> Project/Homework/Exam)
 * share a single ledger identity and can never double-award XP.
 */
object XpReference {
    fun manualTodayTask(taskId: String): String = "today_task:$taskId"
    fun projectTask(projectTaskId: String): String = "project_task:$projectTaskId"
    fun homework(homeworkId: String): String = "homework:$homeworkId"
    fun examStage(examId: String, chapterId: String, stage: ExamStage): String =
        "exam_stage:$examId:$chapterId:${stage.name}"

    fun studySession(sessionId: String): String = "study_session:$sessionId"
    fun examScore(examId: String): String = "exam_score:$examId"
    fun projectClear(projectId: String): String = "project_clear:$projectId"
    fun routineMilestone(routineId: String, milestoneDays: Int): String =
        "routine_milestone:$routineId:$milestoneDays"

    fun superStreakDay(logicalDate: LocalDate): String = "super_streak:$logicalDate"
    fun weeklyQuest(weekAnchor: LocalDate, tierName: String): String =
        "weekly_quest:$weekAnchor:$tierName"

    fun weeklyChest(weekAnchor: LocalDate): String = "weekly_chest:$weekAnchor"
    fun achievementLevel(categoryName: String, level: Int): String =
        "achievement:$categoryName:$level"
}

/**
 * Deterministic, pure Event-Sourced XP Ledger engine (PRD v1.3 §4.1 & §4.2).
 *
 * Guarantees:
 * 1. Total XP is always derived by summing immutable ledger events (floored at 0).
 * 2. Additive stacking: Normal = 1.0x, Super Streak = 1.5x, 2x Booster = 2.0x, Both = 2.5x.
 * 3. Retroactive Super Streak +50% reconciles cleanly across the entire logical day and
 *    automatically claws back exact bonus XP if an item is unchecked/deleted or Super Streak is lost.
 * 4. Strict Undo & Delete revocation deducts the exact earned payout (including any booster that was
 *    active when earned, even if the booster has since expired).
 * 5. Idempotency: active references cannot be double-awarded; one-time references can never re-fire.
 */
object XpLedger {

    fun totalXp(events: List<XpEvent>): Int =
        events.sumOf { it.deltaXp }.coerceAtLeast(0)

    fun totalXpForDay(events: List<XpEvent>, logicalDate: LocalDate): Int =
        events.asSequence()
            .filter { it.logicalDate == logicalDate }
            .sumOf { it.deltaXp }
            .coerceAtLeast(0)

    fun dailyMultipliableBaseXp(events: List<XpEvent>, logicalDate: LocalDate): Int =
        events.asSequence()
            .filter { it.logicalDate == logicalDate && it.source.isMultipliable }
            .sumOf { it.baseXp }
            .coerceAtLeast(0)

    fun recordedSuperStreakBonus(events: List<XpEvent>, logicalDate: LocalDate): Int =
        events.asSequence()
            .filter {
                it.logicalDate == logicalDate && it.source == XpSource.SUPER_STREAK_DAILY_BONUS
            }
            .sumOf { it.deltaXp }

    /**
     * True if [referenceId] currently holds an active positive net XP balance in the ledger.
     */
    fun isReferenceCurrentlyAwarded(events: List<XpEvent>, referenceId: String): Boolean =
        netDeltaForReference(events, referenceId) > 0

    /**
     * True if [referenceId] has EVER been earned/awarded in ledger history (even if later revoked).
     */
    fun hasReferenceEverBeenAwarded(events: List<XpEvent>, referenceId: String): Boolean =
        events.any { it.referenceId == referenceId && (it.type == XpEventType.EARN || it.type == XpEventType.BONUS) }

    fun netDeltaForReference(events: List<XpEvent>, referenceId: String): Int =
        events.asSequence()
            .filter { it.referenceId == referenceId }
            .sumOf { it.deltaXp }

    fun netBaseForReference(events: List<XpEvent>, referenceId: String): Int =
        events.asSequence()
            .filter { it.referenceId == referenceId }
            .sumOf { it.baseXp }

    fun netBoosterForReference(events: List<XpEvent>, referenceId: String): Int =
        events.asSequence()
            .filter { it.referenceId == referenceId }
            .sumOf { it.boosterXp }

    /**
     * Computes new ledger events to append when earning [baseXp] for [referenceId] on [logicalDate].
     * Also reconciles [logicalDate]'s retroactive Super Streak +50% bonus in the same return batch.
     *
     * Returns an empty list if [baseXp] <= 0, if the reference is already actively awarded,
     * or if the source is one-time and has ever been awarded before.
     */
    fun planEarn(
        existingEvents: List<XpEvent>,
        logicalDate: LocalDate,
        timestampEpochMs: Long,
        source: XpSource,
        referenceId: String,
        baseXp: Int,
        activeBooster: XpBooster? = null,
        isSuperStreakActiveForDay: Boolean = false,
        idGenerator: () -> String = { UUID.randomUUID().toString() },
    ): List<XpEvent> {
        if (baseXp <= 0) return emptyList()
        if (source == XpSource.SUPER_STREAK_DAILY_BONUS) return emptyList()
        if (isReferenceCurrentlyAwarded(existingEvents, referenceId)) return emptyList()
        if (source.isOneTimePerReference && hasReferenceEverBeenAwarded(existingEvents, referenceId)) {
            return emptyList()
        }

        val boosterApplied = source.isMultipliable && (activeBooster?.isActiveAt(timestampEpochMs) == true)
        val boosterXp = if (boosterApplied) baseXp else 0
        val eventType = if (source.isMultipliable) XpEventType.EARN else XpEventType.BONUS

        val earnEvent = XpEvent(
            id = idGenerator(),
            logicalDate = logicalDate,
            timestampEpochMs = timestampEpochMs,
            type = eventType,
            source = source,
            referenceId = referenceId,
            baseXp = if (source.isMultipliable) baseXp else 0,
            boosterXp = boosterXp,
            deltaXp = baseXp + boosterXp,
        )

        val updated = existingEvents + earnEvent
        val superReconcile = planSuperStreakReconciliation(
            existingEvents = updated,
            logicalDate = logicalDate,
            timestampEpochMs = timestampEpochMs,
            isSuperStreakActiveForDay = isSuperStreakActiveForDay,
            idGenerator = idGenerator,
        )

        return if (superReconcile != null) listOf(earnEvent, superReconcile) else listOf(earnEvent)
    }

    /**
     * Computes exact reversal ledger events when unchecking or deleting a completed item.
     *
     * Deducts the exact net [baseXp] + [boosterXp] currently credited to [referenceId] on its
     * original accounting date, and immediately reconciles that day's Super Streak +50% bonus.
     */
    fun planRevoke(
        existingEvents: List<XpEvent>,
        referenceId: String,
        timestampEpochMs: Long,
        isSuperStreakActiveAfterRevoke: Boolean,
        idGenerator: () -> String = { UUID.randomUUID().toString() },
    ): List<XpEvent> {
        val matching = existingEvents.filter { it.referenceId == referenceId }
        if (matching.isEmpty()) return emptyList()

        val netDelta = matching.sumOf { it.deltaXp }
        if (netDelta <= 0) return emptyList()

        val netBase = matching.sumOf { it.baseXp }
        val netBooster = matching.sumOf { it.boosterXp }
        val lastEarn = matching.lastOrNull { it.type == XpEventType.EARN || it.type == XpEventType.BONUS }
            ?: return emptyList()

        val revokeEvent = XpEvent(
            id = idGenerator(),
            logicalDate = lastEarn.logicalDate,
            timestampEpochMs = timestampEpochMs,
            type = XpEventType.REVOKE,
            source = lastEarn.source,
            referenceId = referenceId,
            baseXp = -netBase,
            boosterXp = -netBooster,
            deltaXp = -netDelta,
        )

        val updated = existingEvents + revokeEvent
        val superReconcile = planSuperStreakReconciliation(
            existingEvents = updated,
            logicalDate = lastEarn.logicalDate,
            timestampEpochMs = timestampEpochMs,
            isSuperStreakActiveForDay = isSuperStreakActiveAfterRevoke,
            idGenerator = idGenerator,
        )

        return if (superReconcile != null) listOf(revokeEvent, superReconcile) else listOf(revokeEvent)
    }

    /**
     * Reconciles the retroactive Super Streak +50% daily bonus for [logicalDate].
     *
     * - When Super Streak activates mid-day, returns a positive BONUS event equal to +50% of all
     *   multipliable base XP earned on [logicalDate] so far.
     * - When additional base XP is earned later on a Super Streak day, returns the incremental +50%.
     * - When Super Streak is lost (e.g., Signal task unchecked/deleted), returns a negative REVOKE
     *   event clawing back the exact Super Streak bonus for [logicalDate].
     */
    fun planSuperStreakReconciliation(
        existingEvents: List<XpEvent>,
        logicalDate: LocalDate,
        timestampEpochMs: Long,
        isSuperStreakActiveForDay: Boolean,
        idGenerator: () -> String = { UUID.randomUUID().toString() },
    ): XpEvent? {
        val dayBase = dailyMultipliableBaseXp(existingEvents, logicalDate)
        val targetBonus = if (isSuperStreakActiveForDay) {
            XpEconomy.superStreakBonusForBaseXp(dayBase)
        } else {
            0
        }
        val recordedBonus = recordedSuperStreakBonus(existingEvents, logicalDate)
        val diff = targetBonus - recordedBonus
        if (diff == 0) return null

        return XpEvent(
            id = idGenerator(),
            logicalDate = logicalDate,
            timestampEpochMs = timestampEpochMs,
            type = if (diff > 0) XpEventType.BONUS else XpEventType.REVOKE,
            source = XpSource.SUPER_STREAK_DAILY_BONUS,
            referenceId = XpReference.superStreakDay(logicalDate),
            baseXp = 0,
            boosterXp = 0,
            deltaXp = diff,
        )
    }
}

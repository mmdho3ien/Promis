package app.promise.core.domain.signal

import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TaskOrigin
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.model.XpBooster
import app.promise.core.domain.streak.DailyActivitySnapshot
import app.promise.core.domain.streak.StreakEngine
import app.promise.core.domain.xp.XpEconomy
import app.promise.core.domain.xp.XpEvent
import app.promise.core.domain.xp.XpLedger
import app.promise.core.domain.xp.XpReference
import app.promise.core.domain.xp.XpSource
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class SignalCapEngineTest {
    private val today = LocalDate.of(2026, 12, 27)
    private val yesterday = today.minusDays(1)
    private var seq = 0
    private fun nextId(): String = "sig_evt_${++seq}"

    private fun signalTask(
        id: String,
        completed: Boolean = false,
        date: LocalDate = today,
        origin: TaskOrigin = TaskOrigin.MANUAL,
        sourceId: String? = null,
    ) = TodayTask(
        id = id,
        logicalDate = date,
        title = "Signal $id",
        kind = TaskKind.SIGNAL,
        origin = origin,
        sourceId = sourceId,
        isCompleted = completed,
    )

    private fun noiseTask(id: String, completed: Boolean = false, date: LocalDate = today) = TodayTask(
        id = id,
        logicalDate = date,
        title = "Noise $id",
        kind = TaskKind.NOISE,
        isCompleted = completed,
    )

    @Test
    fun `empty day allows adding Signal and reports 3 remaining slots`() {
        assertThat(SignalCapEngine.occupiedSignalSlots(emptyList(), today)).isEqualTo(0)
        assertThat(SignalCapEngine.remainingSignalSlots(emptyList(), today)).isEqualTo(3)
        assertThat(SignalCapEngine.canAddTask(emptyList(), today, TaskKind.SIGNAL))
            .isEqualTo(SignalCapDecision.Allowed)
    }

    @Test
    fun `three incomplete Signals block a 4th Signal while Noise remains unlimited`() {
        val tasks = listOf(signalTask("1"), signalTask("2"), signalTask("3"))
        assertThat(SignalCapEngine.canAddTask(tasks, today, TaskKind.SIGNAL))
            .isEqualTo(SignalCapDecision.SlotsFull(occupiedSlots = 3, maxSlots = 3))
        assertThat(SignalCapEngine.canAddTask(tasks, today, TaskKind.NOISE))
            .isEqualTo(SignalCapDecision.Allowed)
    }

    @Test
    fun `LOCKED v1_3 RULE - completed Signal tasks STILL occupy daily slots and block a 4th Signal`() {
        val allCompletedSignals = listOf(
            signalTask("1", completed = true),
            signalTask("2", completed = true),
            signalTask("3", completed = true),
        )
        assertThat(SignalCapEngine.occupiedSignalSlots(allCompletedSignals, today)).isEqualTo(3)
        assertThat(SignalCapEngine.remainingSignalSlots(allCompletedSignals, today)).isEqualTo(0)
        assertThat(SignalCapEngine.canAddTask(allCompletedSignals, today, TaskKind.SIGNAL))
            .isEqualTo(SignalCapDecision.SlotsFull(occupiedSlots = 3, maxSlots = 3))
    }

    @Test
    fun `mix of completed and incomplete Signal tasks counts toward the 3 slot total`() {
        val mixed = listOf(
            signalTask("1", completed = true),
            signalTask("2", completed = false),
            signalTask("3", completed = true),
            noiseTask("n1", completed = true),
            noiseTask("n2", completed = false),
        )
        assertThat(SignalCapEngine.occupiedSignalSlots(mixed, today)).isEqualTo(3)
        assertThat(SignalCapEngine.canAddTask(mixed, today, TaskKind.SIGNAL))
            .isInstanceOf(SignalCapDecision.SlotsFull::class.java)
    }

    @Test
    fun `Signal tasks from previous logical days do not consume today slots`() {
        val tasks = listOf(
            signalTask("y1", completed = true, date = yesterday),
            signalTask("y2", completed = true, date = yesterday),
            signalTask("y3", completed = true, date = yesterday),
            signalTask("t1", completed = false, date = today),
        )
        assertThat(SignalCapEngine.occupiedSignalSlots(tasks, today)).isEqualTo(1)
        assertThat(SignalCapEngine.remainingSignalSlots(tasks, today)).isEqualTo(2)
        assertThat(SignalCapEngine.canAddTask(tasks, today, TaskKind.SIGNAL))
            .isEqualTo(SignalCapDecision.Allowed)
    }

    @Test
    fun `deleting an incomplete Signal frees a slot with zero XP revoked`() {
        val tasks = listOf(signalTask("1"), signalTask("2"), signalTask("3"))
        val plan = SignalCapEngine.planDeleteTask(
            tasksForDay = tasks,
            taskId = "3",
            existingLedger = emptyList(),
            timestampEpochMs = 1_000L,
            isSuperStreakAfterDelete = { false },
            idGenerator = ::nextId,
        )

        assertThat(plan).isNotNull()
        assertThat(plan!!.freedSignalSlot).isTrue()
        assertThat(plan.ledgerEventsToAppend).isEmpty()
        assertThat(SignalCapEngine.occupiedSignalSlots(plan.remainingTasksForDay, today)).isEqualTo(2)
        assertThat(SignalCapEngine.canAddTask(plan.remainingTasksForDay, today, TaskKind.SIGNAL))
            .isEqualTo(SignalCapDecision.Allowed)
    }

    @Test
    fun `LOCKED v1_3 RULE - deleting a completed Signal frees its slot AND revokes its earned XP`() {
        val t1 = signalTask("1", completed = true)
        val t2 = signalTask("2", completed = true)
        val t3 = signalTask("3", completed = true)
        val tasks = listOf(t1, t2, t3)

        var ledger = emptyList<XpEvent>()
        tasks.forEachIndexed { idx, task ->
            ledger = ledger + XpLedger.planEarn(
                existingEvents = ledger,
                logicalDate = today,
                timestampEpochMs = (idx + 1) * 1_000L,
                source = XpSource.SIGNAL_TASK,
                referenceId = SignalCapEngine.xpReferenceFor(task),
                baseXp = XpEconomy.SIGNAL_TASK_XP,
                idGenerator = ::nextId,
            )
        }
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(240)

        val plan = SignalCapEngine.planDeleteTask(
            tasksForDay = tasks,
            taskId = "3",
            existingLedger = ledger,
            timestampEpochMs = 10_000L,
            isSuperStreakAfterDelete = { false },
            idGenerator = ::nextId,
        )!!

        val updatedLedger = ledger + plan.ledgerEventsToAppend
        assertThat(plan.freedSignalSlot).isTrue()
        assertThat(SignalCapEngine.remainingSignalSlots(plan.remainingTasksForDay, today)).isEqualTo(1)
        assertThat(XpLedger.totalXp(updatedLedger)).isEqualTo(160) // 80 XP revoked cleanly
    }

    @Test
    fun `deleting completed Signal with 2x booster + Super Streak claws back full 200 XP if Super Streak stays`() {
        val booster = XpBooster(0L, XpBooster.DURATION_MS)
        val t1 = signalTask("1", completed = true)
        val t2 = signalTask("2", completed = true)
        val t3 = signalTask("3", completed = true)
        val tasks = listOf(t1, t2, t3)

        var ledger = emptyList<XpEvent>()
        // 90m study (270 base + 270 booster) + 3 Signals (240 base + 240 booster) = 510 base + 510 booster + 255 super = 1275
        ledger = ledger + XpLedger.planEarn(ledger, today, 1_000L, XpSource.STUDY_TIMER, XpReference.studySession("st"), 270, booster, false, ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, today, 2_000L, XpSource.SIGNAL_TASK, SignalCapEngine.xpReferenceFor(t1), 80, booster, false, ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, today, 3_000L, XpSource.SIGNAL_TASK, SignalCapEngine.xpReferenceFor(t2), 80, booster, false, ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, today, 4_000L, XpSource.SIGNAL_TASK, SignalCapEngine.xpReferenceFor(t3), 80, booster, true, ::nextId)
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(1_275)

        val plan = SignalCapEngine.planDeleteTask(
            tasksForDay = tasks,
            taskId = "3",
            existingLedger = ledger,
            timestampEpochMs = 5_000L,
            isSuperStreakAfterDelete = { remaining ->
                StreakEngine.evaluate(DailyActivitySnapshot.from(today, remaining, 90)).tier == DailyStreakTier.SUPER_STREAK
            },
            idGenerator = ::nextId,
        )!!

        val updatedLedger = ledger + plan.ledgerEventsToAppend
        // Clawed back 80 base + 80 booster + 40 super = 200 XP -> 1075 exact (430 * 2.5 = 1075)
        assertThat(XpLedger.totalXp(updatedLedger)).isEqualTo(1_075)
    }

    @Test
    fun `deleting completed 2nd Signal drops Super Streak and revokes full day retroactive bonus`() {
        val t1 = signalTask("1", completed = true)
        val t2 = signalTask("2", completed = true)
        val tasks = listOf(t1, t2)

        var ledger = emptyList<XpEvent>()
        ledger = ledger + XpLedger.planEarn(ledger, today, 1_000L, XpSource.STUDY_TIMER, XpReference.studySession("st"), 270, isSuperStreakActiveForDay = false, idGenerator = ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, today, 2_000L, XpSource.SIGNAL_TASK, SignalCapEngine.xpReferenceFor(t1), 80, isSuperStreakActiveForDay = false, idGenerator = ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, today, 3_000L, XpSource.SIGNAL_TASK, SignalCapEngine.xpReferenceFor(t2), 80, isSuperStreakActiveForDay = true, idGenerator = ::nextId)
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(645)

        val plan = SignalCapEngine.planDeleteTask(
            tasksForDay = tasks,
            taskId = "2",
            existingLedger = ledger,
            timestampEpochMs = 4_000L,
            isSuperStreakAfterDelete = { remaining ->
                StreakEngine.evaluate(DailyActivitySnapshot.from(today, remaining, 90)).isSuperStreakQualified
            },
            idGenerator = ::nextId,
        )!!

        val updated = ledger + plan.ledgerEventsToAppend
        assertThat(XpLedger.totalXp(updated)).isEqualTo(350) // 270 study + 80 t1
        assertThat(XpLedger.recordedSuperStreakBonus(updated, today)).isEqualTo(0)
    }

    @Test
    fun `deleting an INCOMPLETE 3rd Signal when 2 are completed + 90m study activates Super Streak bonus`() {
        val t1 = signalTask("1", completed = true)
        val t2 = signalTask("2", completed = true)
        val t3 = signalTask("3", completed = false)
        val tasks = listOf(t1, t2, t3)

        var ledger = emptyList<XpEvent>()
        ledger = ledger + XpLedger.planEarn(ledger, today, 1_000L, XpSource.STUDY_TIMER, XpReference.studySession("st"), 270, isSuperStreakActiveForDay = false, idGenerator = ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, today, 2_000L, XpSource.SIGNAL_TASK, SignalCapEngine.xpReferenceFor(t1), 80, isSuperStreakActiveForDay = false, idGenerator = ::nextId)
        ledger = ledger + XpLedger.planEarn(ledger, today, 3_000L, XpSource.SIGNAL_TASK, SignalCapEngine.xpReferenceFor(t2), 80, isSuperStreakActiveForDay = false, idGenerator = ::nextId)
        assertThat(XpLedger.totalXp(ledger)).isEqualTo(430) // Not Super Streak because 2/3 Signals

        val plan = SignalCapEngine.planDeleteTask(
            tasksForDay = tasks,
            taskId = "3",
            existingLedger = ledger,
            timestampEpochMs = 4_000L,
            isSuperStreakAfterDelete = { remaining ->
                StreakEngine.evaluate(DailyActivitySnapshot.from(today, remaining, 90)).isSuperStreakQualified
            },
            idGenerator = ::nextId,
        )!!

        val updated = ledger + plan.ledgerEventsToAppend
        assertThat(XpLedger.recordedSuperStreakBonus(updated, today)).isEqualTo(215)
        assertThat(XpLedger.totalXp(updated)).isEqualTo(645)
    }

    @Test
    fun `converting Noise to Signal respects 3 slot cap`() {
        val full = listOf(signalTask("1", true), signalTask("2", true), signalTask("3", false), noiseTask("n1"))
        val blocked = SignalCapEngine.planConvertKind(
            tasksForDay = full,
            taskId = "n1",
            targetKind = TaskKind.SIGNAL,
            existingLedger = emptyList(),
            timestampEpochMs = 1_000L,
            isSuperStreakAfterConvert = { false },
            idGenerator = ::nextId,
        )
        assertThat(blocked).isEqualTo(ConvertTaskKindResult.BlockedBySignalCap(3, 3))
    }

    @Test
    fun `converting completed Signal to Noise frees slot and adjusts XP from 80 down to 15`() {
        val s1 = signalTask("1", completed = true)
        val tasks = listOf(s1, signalTask("2"), signalTask("3"))
        val ledger = XpLedger.planEarn(
            emptyList(), today, 1_000L, XpSource.SIGNAL_TASK, SignalCapEngine.xpReferenceFor(s1), 80,
            idGenerator = ::nextId,
        )

        val res = SignalCapEngine.planConvertKind(
            tasksForDay = tasks,
            taskId = "1",
            targetKind = TaskKind.NOISE,
            existingLedger = ledger,
            timestampEpochMs = 2_000L,
            isSuperStreakAfterConvert = { false },
            idGenerator = ::nextId,
        ) as ConvertTaskKindResult.Converted

        val updatedLedger = ledger + res.ledgerEventsToAppend
        assertThat(res.updatedTask.kind).isEqualTo(TaskKind.NOISE)
        assertThat(SignalCapEngine.occupiedSignalSlots(res.updatedTasksForDay, today)).isEqualTo(2)
        assertThat(XpLedger.totalXp(updatedLedger)).isEqualTo(15)
    }

    @Test
    fun `converting completed Noise to Signal with free slot adjusts XP from 15 up to 80`() {
        val n1 = noiseTask("n1", completed = true)
        val tasks = listOf(n1)
        val ledger = XpLedger.planEarn(
            emptyList(), today, 1_000L, XpSource.NOISE_TASK, SignalCapEngine.xpReferenceFor(n1), 15,
            idGenerator = ::nextId,
        )

        val res = SignalCapEngine.planConvertKind(
            tasksForDay = tasks,
            taskId = "n1",
            targetKind = TaskKind.SIGNAL,
            existingLedger = ledger,
            timestampEpochMs = 2_000L,
            isSuperStreakAfterConvert = { false },
            idGenerator = ::nextId,
        ) as ConvertTaskKindResult.Converted

        val updatedLedger = ledger + res.ledgerEventsToAppend
        assertThat(XpLedger.totalXp(updatedLedger)).isEqualTo(80)
        assertThat(SignalCapEngine.occupiedSignalSlots(res.updatedTasksForDay, today)).isEqualTo(1)
    }

    @Test
    fun `xpReferenceFor resolves canonical synced references across origins`() {
        val projectToday = signalTask("td1", origin = TaskOrigin.PROJECT, sourceId = "pt_42")
        val hwToday = TodayTask("td2", today, "HW", TaskKind.NOISE, TaskOrigin.HOMEWORK, sourceId = "hw_7")
        val examToday = TodayTask("td3", today, "Exam", TaskKind.NOISE, TaskOrigin.EXAM_STAGE, sourceId = "exam_stage:e1:c1:READ")

        assertThat(SignalCapEngine.xpReferenceFor(projectToday)).isEqualTo(XpReference.projectTask("pt_42"))
        assertThat(SignalCapEngine.xpReferenceFor(hwToday)).isEqualTo(XpReference.homework("hw_7"))
        assertThat(SignalCapEngine.xpReferenceFor(examToday)).isEqualTo("exam_stage:e1:c1:READ")
    }
}

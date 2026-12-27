package app.promise.core.domain.study

import app.promise.core.domain.model.Exam
import app.promise.core.domain.model.ExamChapterProgress
import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.Project
import app.promise.core.domain.model.ProjectTask
import app.promise.core.domain.model.Routine
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineDayLog
import app.promise.core.domain.model.RoutineMode
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.project.ProjectClearEvaluation
import app.promise.core.domain.project.ProjectEngine
import app.promise.core.domain.routine.RoutineEngine
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class StudyAndProjectEngineTest {
    private val today = LocalDate.of(2026, 12, 27)

    // --- ExamEngine: Book chapters & 3-stage progress ---

    @Test
    fun `generateDefaultChapters creates Chapter 1 through N and rejects non-positive counts`() {
        val chapters = ExamEngine.generateDefaultChapters("book_calc", 4)
        assertThat(chapters.map { it.title }).containsExactly(
            "Chapter 1",
            "Chapter 2",
            "Chapter 3",
            "Chapter 4",
        ).inOrder()
        assertThat(chapters.map { it.index }).containsExactly(1, 2, 3, 4).inOrder()

        assertThrows(IllegalArgumentException::class.java) {
            ExamEngine.generateDefaultChapters("book_calc", 0)
        }
    }

    @Test
    fun `ExamChapterProgress tracks 3 stages cleanly`() {
        val initial = ExamChapterProgress("ex1", "ch1")
        assertThat(initial.completedStagesCount).isEqualTo(0)
        assertThat(initial.remainingStagesCount).isEqualTo(3)

        val readDone = initial.withStage(ExamStage.READ, true)
        assertThat(readDone.isStageDone(ExamStage.READ)).isTrue()
        assertThat(readDone.completedStagesCount).isEqualTo(1)
        assertThat(readDone.remainingStagesCount).isEqualTo(2)
    }

    // --- ExamEngine: Readiness Pulse ---

    @Test
    fun `readiness pulse returns Ahead when all stages are complete or pace is at most 1 stage per day`() {
        val exam = Exam("ex1", "b1", "Calculus", examDate = today.plusDays(6))
        val chapters = listOf(
            ExamChapterProgress("ex1", "c1"),
            ExamChapterProgress("ex1", "c2"),
        ) // 6 remaining stages / 6 days = 1.0 stage/day -> Ahead

        val pulse = ExamEngine.calculateReadiness(exam, chapters, today) as ExamReadinessPulse.Ahead
        assertThat(pulse.remainingStages).isEqualTo(6)
        assertThat(pulse.stagesPerDay).isWithin(0.001).of(1.0)

        val allMastered = listOf(ExamChapterProgress("ex1", "c1", readDone = true, practiceDone = true, reviewDone = true))
        val masteredPulse = ExamEngine.calculateReadiness(exam.copy(examDate = today), allMastered, today)
        assertThat(masteredPulse).isInstanceOf(ExamReadinessPulse.Ahead::class.java)
    }

    @Test
    fun `readiness pulse returns DailyPace with ceil stagesToday between 1 and 3 stages per day`() {
        val exam = Exam("ex1", "b1", "Physics", examDate = today.plusDays(4))
        val chapters = listOf(
            ExamChapterProgress("ex1", "c1"),
            ExamChapterProgress("ex1", "c2"),
            ExamChapterProgress("ex1", "c3"),
        ) // 9 remaining stages / 4 days = 2.25 -> DailyPace(stagesToday = 3)

        val pulse = ExamEngine.calculateReadiness(exam, chapters, today) as ExamReadinessPulse.DailyPace
        assertThat(pulse.stagesToday).isEqualTo(3)
        assertThat(pulse.daysLeft).isEqualTo(4L)
    }

    @Test
    fun `readiness pulse returns CramRisk when pace exceeds 3 stages per day or exam is today with remaining work`() {
        val exam = Exam("ex1", "b1", "Biology", examDate = today.plusDays(2))
        val chapters = (1..3).map { ExamChapterProgress("ex1", "c$it") } // 9 / 2 = 4.5 -> CramRisk

        val cram = ExamEngine.calculateReadiness(exam, chapters, today) as ExamReadinessPulse.CramRisk
        assertThat(cram.stagesToday).isEqualTo(5)

        val examToday = ExamEngine.calculateReadiness(
            exam.copy(examDate = today),
            listOf(ExamChapterProgress("ex1", "c1", readDone = true)),
            today,
        ) as ExamReadinessPulse.CramRisk
        assertThat(examToday.stagesToday).isEqualTo(2)
        assertThat(examToday.daysLeft).isEqualTo(0L)
    }

    @Test
    fun `exam transitions to AwaitingScore once currentLogicalDate exceeds examDate`() {
        val pastExam = Exam("ex1", "b1", "Chemistry", examDate = today.minusDays(2))
        val pulse = ExamEngine.calculateReadiness(pastExam, emptyList(), today)
        assertThat(pulse).isEqualTo(ExamReadinessPulse.AwaitingScore(daysPastExam = 2L))
    }

    @Test
    fun `logScoreAndArchive awards tiered closure XP flags Ace Student and prevents double grading`() {
        val exam = Exam("ex1", "b1", "Calculus", examDate = today.minusDays(1))

        val high = ExamEngine.logScoreAndArchive(exam, 19)
        assertThat(high.closureXp).isEqualTo(120)
        assertThat(high.countsTowardAceStudent).isTrue()
        assertThat(high.archivedExam.isArchived).isTrue()
        assertThat(ExamEngine.calculateReadiness(high.archivedExam, emptyList(), today))
            .isEqualTo(ExamReadinessPulse.Archived(score = 19))

        val mid = ExamEngine.logScoreAndArchive(exam, 15)
        assertThat(mid.closureXp).isEqualTo(75)
        assertThat(mid.countsTowardAceStudent).isFalse()

        val low = ExamEngine.logScoreAndArchive(exam, 10)
        assertThat(low.closureXp).isEqualTo(30)
        assertThat(low.countsTowardAceStudent).isFalse()

        assertThrows(IllegalArgumentException::class.java) {
            ExamEngine.logScoreAndArchive(high.archivedExam, 20)
        }
    }

    // --- StudyTimerEngine ---

    @Test
    fun `StudyTimerEngine enforces 5 minute minimum floor and 3 XP per minute payout`() {
        assertThat(StudyTimerEngine.evaluateSessionSeconds(299L))
            .isEqualTo(StudySessionEvaluation.BelowMinimum(durationMinutes = 4, minimumRequiredMinutes = 5))
        assertThat(StudyTimerEngine.evaluateSessionSeconds(300L))
            .isEqualTo(StudySessionEvaluation.Loggable(durationMinutes = 5, baseXp = 15))
        assertThat(StudyTimerEngine.evaluateSessionMinutes(45))
            .isEqualTo(StudySessionEvaluation.Loggable(durationMinutes = 45, baseXp = 135))
    }

    // --- ProjectEngine ---

    @Test
    fun `Project Clear Bonus +150 XP fires once on final task and NEVER re-triggers after adding new tasks`() {
        val project = Project("p1", "Ship Promise", 0xFF9178E6)
        val t1 = ProjectTask("pt1", "p1", "Design", TaskKind.SIGNAL, isCompleted = true)
        val t2 = ProjectTask("pt2", "p1", "Domain", TaskKind.SIGNAL, isCompleted = false)

        // Empty project -> Incomplete
        assertThat(ProjectEngine.evaluateClearBonus(project, emptyList()))
            .isEqualTo(ProjectClearEvaluation.Incomplete(0, 0))

        // 1/2 -> Incomplete
        assertThat(ProjectEngine.evaluateClearBonus(project, listOf(t1, t2)))
            .isEqualTo(ProjectClearEvaluation.Incomplete(1, 2))
        assertThat(ProjectEngine.completionFraction(project, listOf(t1, t2))).isWithin(0.001f).of(0.5f)

        // 2/2 -> Awards +150 XP and flips clearBonusAwarded = true
        val cleared = ProjectEngine.evaluateClearBonus(project, listOf(t1, t2.copy(isCompleted = true)))
            as ProjectClearEvaluation.AwardClearBonus
        assertThat(cleared.bonusXp).isEqualTo(150)
        assertThat(cleared.updatedProject.clearBonusAwarded).isTrue()

        // Anti-exploit: adding a 3rd task and completing it must NOT re-trigger +150 XP
        val t3Done = ProjectTask("pt3", "p1", "Extra", TaskKind.NOISE, isCompleted = true)
        val retry = ProjectEngine.evaluateClearBonus(
            cleared.updatedProject,
            listOf(t1, t2.copy(isCompleted = true), t3Done),
        )
        assertThat(retry).isInstanceOf(ProjectClearEvaluation.AlreadyAwarded::class.java)
    }

    // --- RoutineEngine ---

    @Test
    fun `RoutineEngine handles CHECK toggle COUNTER clamp and live displayedStreak`() {
        val check = Routine("r1", "Read", RoutineBucket.NIGHT, RoutineMode.CHECK, 1, currentStreak = 13, createdLogicalDate = today)
        val afterOn = RoutineEngine.tapRoutine(check, null, today)
        assertThat(afterOn.isCompleted).isTrue()
        assertThat(RoutineEngine.displayedStreak(check, afterOn)).isEqualTo(14)
        assertThat(RoutineEngine.newlyReachedMilestones(check, 14, today).single().xpAmount).isEqualTo(100)

        val afterOff = RoutineEngine.tapRoutine(check, afterOn, today)
        assertThat(afterOff.isCompleted).isFalse()
        assertThat(RoutineEngine.displayedStreak(check, afterOff)).isEqualTo(13)

        val counter = Routine("r2", "Water", RoutineBucket.DAY, RoutineMode.COUNTER, 3, createdLogicalDate = today)
        var log: RoutineDayLog? = null
        repeat(5) { log = RoutineEngine.tapRoutine(counter, log, today) }
        assertThat(log!!.currentCount).isEqualTo(3) // clamped at targetCount
        assertThat(log!!.isCompleted).isTrue()

        val dec = RoutineEngine.decrementCounter(counter, log, today)
        assertThat(dec.currentCount).isEqualTo(2)
        assertThat(dec.isCompleted).isFalse()
    }
}

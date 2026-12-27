package app.promise.core.data.local.mapper

import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.model.Book
import app.promise.core.domain.model.Chapter
import app.promise.core.domain.model.Exam
import app.promise.core.domain.model.ExamChapterProgress
import app.promise.core.domain.model.Homework
import app.promise.core.domain.model.Project
import app.promise.core.domain.model.ProjectTask
import app.promise.core.domain.model.Routine
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineDayLog
import app.promise.core.domain.model.RoutineMode
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.model.StudyOutputTag
import app.promise.core.domain.model.StudySession
import app.promise.core.domain.model.StudyTargetType
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TaskOrigin
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.model.XpBooster
import app.promise.core.domain.quest.ActiveWeeklyQuest
import app.promise.core.domain.quest.QuestTemplate
import app.promise.core.domain.quest.WeeklyQuestCycle
import app.promise.core.domain.xp.XpEvent
import app.promise.core.domain.xp.XpEventType
import app.promise.core.domain.xp.XpSource
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class EntityMappersTest {
    private val date = LocalDate.of(2026, 12, 27)
    private val now = 1_700_000_000_000L

    @Test
    fun `TodayTask Project and ProjectTask round-trip losslessly`() {
        val todayTask = TodayTask("t1", date, "Ship Data Layer", TaskKind.SIGNAL, TaskOrigin.PROJECT, "pt1", true, now)
        assertThat(todayTask.toEntity(now).toDomain()).isEqualTo(todayTask)

        val project = Project("p1", "Promise", 0xFF9178E6, date.plusDays(14), clearBonusAwarded = true, createdAtEpochMs = now)
        assertThat(project.toEntity(now).toDomain()).isEqualTo(project)

        val projectTask = ProjectTask("pt1", "p1", "Room DB", TaskKind.SIGNAL, true, date)
        assertThat(projectTask.toEntity(now).toDomain()).isEqualTo(projectTask)
    }

    @Test
    fun `Book Chapter Homework Exam ExamChapterProgress and StudySession round-trip losslessly`() {
        val book = Book("b1", "Calculus", 0xFF52D187, 12)
        assertThat(book.toEntity(now).toDomain()).isEqualTo(book)

        val chapter = Chapter("c1", "b1", 3, "Integrals")
        assertThat(chapter.toEntity(now).toDomain()).isEqualTo(chapter)

        val hw = Homework("h1", "b1", "Math", "Problem Set 4", date.plusDays(2), isCompleted = true)
        assertThat(hw.toEntity(now).toDomain()).isEqualTo(hw)

        val exam = Exam("e1", "b1", "Final", date.plusDays(7), score = 19, isArchived = true)
        assertThat(exam.toEntity(now).toDomain()).isEqualTo(exam)

        val prog = ExamChapterProgress("e1", "c1", readDone = true, practiceDone = true, reviewDone = false)
        assertThat(prog.toEntity(now).toDomain()).isEqualTo(prog)
        assertThat(prog.toEntity(now).documentId()).isEqualTo("e1__c1")

        val session = StudySession("s1", date, StudyTargetType.EXAM_CHAPTER, "c1", 45, StudyOutputTag.PRACTICE, "Solved 12 problems", now)
        assertThat(session.toEntity(now).toDomain()).isEqualTo(session)
    }

    @Test
    fun `Routine and RoutineDayLog round-trip including awardedMilestones CSV`() {
        val routine = Routine(
            id = "r1",
            title = "Water",
            bucket = RoutineBucket.DAY,
            mode = RoutineMode.COUNTER,
            targetCount = 8,
            currentStreak = 31,
            longestStreak = 40,
            awardedMilestones = setOf(14, 30),
            createdLogicalDate = date.minusDays(45),
            isActive = true,
        )
        val entity = routine.toEntity(now)
        assertThat(entity.awardedMilestonesCsv).isEqualTo("14,30")
        assertThat(entity.toDomain()).isEqualTo(routine)

        val log = RoutineDayLog("r1", date, 6, 8)
        assertThat(log.toEntity(now).toDomain()).isEqualTo(log)
        assertThat(log.toEntity(now).documentId()).isEqualTo("r1__2026-12-27")
    }

    @Test
    fun `XpEvent StreakState XpBooster claimedAchievements and WeeklyQuestCycle round-trip`() {
        val xpEvent = XpEvent("e1", date, now, XpEventType.EARN, XpSource.SIGNAL_TASK, "today_task:t1", 80, 80, 160)
        assertThat(xpEvent.toEntity().toDomain()).isEqualTo(xpEvent)

        val streak = StreakState(
            currentMainStreak = 12,
            longestMainStreak = 21,
            consecutiveFreezeFreeStreakDays = 5,
            consecutiveFreezeFreeSuperStreakDays = 3,
            mainFreezeWallet = 2,
            routineFreezeWallet = 1,
            consecutivePerfectRoutineDays = 4,
            totalSuperStreakDays = 9,
            totalPerfectRoutineDays = 18,
            lastActiveLogicalDate = date,
        )
        val booster = XpBooster(now, now + XpBooster.DURATION_MS)
        val claimed = mapOf(AchievementCategory.DEEP_SCHOLAR to 3, AchievementCategory.INFERNO to 2)
        val stateEntity = streak.toEntity(booster, claimed, now)
        assertThat(stateEntity.toStreakState()).isEqualTo(streak)
        assertThat(stateEntity.toActiveBooster()).isEqualTo(booster)
        assertThat(stateEntity.toClaimedAchievements()).isEqualTo(claimed)

        val cycle = WeeklyQuestCycle(
            weekAnchorSaturday = LocalDate.of(2026, 12, 26),
            bronze = ActiveWeeklyQuest(QuestTemplate.BRONZE_STUDY_120, 120, 0, true, true),
            silver = ActiveWeeklyQuest(QuestTemplate.SILVER_SIGNAL_8, 5, 0, false, false),
            gold = ActiveWeeklyQuest(QuestTemplate.GOLD_PROJECT_OR_STAGES, 1, 7, true, true),
            rerollUsed = true,
            chestOpened = false,
        )
        assertThat(cycle.toEntity(now).toDomain()).isEqualTo(cycle)
    }

    @Test
    fun `parseClaimedAchievements tolerates malformed or unknown keys safely`() {
        assertThat(parseClaimedAchievements("")).isEmpty()
        assertThat(parseClaimedAchievements("not-json")).isEmpty()
        assertThat(parseClaimedAchievements("""{"DEEP_SCHOLAR":4,"UNKNOWN_FUTURE_CAT":2}"""))
            .containsExactly(AchievementCategory.DEEP_SCHOLAR, 4)
    }
}

package app.promise.core.data.local.mapper

import app.promise.core.data.local.entity.BookEntity
import app.promise.core.data.local.entity.ChapterEntity
import app.promise.core.data.local.entity.ExamChapterProgressEntity
import app.promise.core.data.local.entity.ExamEntity
import app.promise.core.data.local.entity.HomeworkEntity
import app.promise.core.data.local.entity.ProjectEntity
import app.promise.core.data.local.entity.ProjectTaskEntity
import app.promise.core.data.local.entity.RoutineDayLogEntity
import app.promise.core.data.local.entity.RoutineEntity
import app.promise.core.data.local.entity.StudySessionEntity
import app.promise.core.data.local.entity.TodayTaskEntity
import app.promise.core.data.local.entity.UserGamificationStateEntity
import app.promise.core.data.local.entity.UserPreferencesEntity
import app.promise.core.data.local.entity.WeeklyQuestCycleEntity
import app.promise.core.data.local.entity.XpEventEntity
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

object PromiseJson {
    val instance: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
}

data class UserPreferences(
    val hapticFeedbackEnabled: Boolean = true,
    val soundEffectsEnabled: Boolean = true,
    val lastSyncEpochMs: Long = 0L,
)

// --- Today & Projects ---

fun TodayTaskEntity.toDomain(): TodayTask = TodayTask(
    id = id,
    logicalDate = LocalDate.parse(logicalDate),
    title = title,
    kind = TaskKind.valueOf(kind),
    origin = TaskOrigin.valueOf(origin),
    sourceId = sourceId,
    isCompleted = isCompleted,
    completedAtEpochMs = completedAtEpochMs,
)

fun TodayTask.toEntity(updatedAtEpochMs: Long, isDeleted: Boolean = false): TodayTaskEntity =
    TodayTaskEntity(
        id = id,
        logicalDate = logicalDate.toString(),
        title = title,
        kind = kind.name,
        origin = origin.name,
        sourceId = sourceId,
        isCompleted = isCompleted,
        completedAtEpochMs = completedAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        isDeleted = isDeleted,
    )

fun ProjectEntity.toDomain(): Project = Project(
    id = id,
    name = name,
    colorHex = colorHex,
    deadlineDate = deadlineDate?.let(LocalDate::parse),
    clearBonusAwarded = clearBonusAwarded,
    createdAtEpochMs = createdAtEpochMs,
)

fun Project.toEntity(updatedAtEpochMs: Long, isDeleted: Boolean = false): ProjectEntity =
    ProjectEntity(
        id = id,
        name = name,
        colorHex = colorHex,
        deadlineDate = deadlineDate?.toString(),
        clearBonusAwarded = clearBonusAwarded,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        isDeleted = isDeleted,
    )

fun ProjectTaskEntity.toDomain(): ProjectTask = ProjectTask(
    id = id,
    projectId = projectId,
    title = title,
    kind = TaskKind.valueOf(kind),
    isCompleted = isCompleted,
    pushedToTodayDate = pushedToTodayDate?.let(LocalDate::parse),
)

fun ProjectTask.toEntity(updatedAtEpochMs: Long, isDeleted: Boolean = false): ProjectTaskEntity =
    ProjectTaskEntity(
        id = id,
        projectId = projectId,
        title = title,
        kind = kind.name,
        isCompleted = isCompleted,
        pushedToTodayDate = pushedToTodayDate?.toString(),
        updatedAtEpochMs = updatedAtEpochMs,
        isDeleted = isDeleted,
    )

// --- Study ---

fun BookEntity.toDomain(): Book = Book(
    id = id,
    title = title,
    colorHex = colorHex,
    chapterCount = chapterCount,
)

fun Book.toEntity(updatedAtEpochMs: Long, isDeleted: Boolean = false): BookEntity = BookEntity(
    id = id,
    title = title,
    colorHex = colorHex,
    chapterCount = chapterCount,
    updatedAtEpochMs = updatedAtEpochMs,
    isDeleted = isDeleted,
)

fun ChapterEntity.toDomain(): Chapter = Chapter(
    id = id,
    bookId = bookId,
    index = chapterIndex,
    title = title,
)

fun Chapter.toEntity(updatedAtEpochMs: Long, isDeleted: Boolean = false): ChapterEntity =
    ChapterEntity(
        id = id,
        bookId = bookId,
        chapterIndex = index,
        title = title,
        updatedAtEpochMs = updatedAtEpochMs,
        isDeleted = isDeleted,
    )

fun HomeworkEntity.toDomain(): Homework = Homework(
    id = id,
    bookId = bookId,
    subjectName = subjectName,
    title = title,
    dueDate = dueDate?.let(LocalDate::parse),
    isCompleted = isCompleted,
)

fun Homework.toEntity(updatedAtEpochMs: Long, isDeleted: Boolean = false): HomeworkEntity =
    HomeworkEntity(
        id = id,
        bookId = bookId,
        subjectName = subjectName,
        title = title,
        dueDate = dueDate?.toString(),
        isCompleted = isCompleted,
        updatedAtEpochMs = updatedAtEpochMs,
        isDeleted = isDeleted,
    )

fun ExamEntity.toDomain(): Exam = Exam(
    id = id,
    bookId = bookId,
    title = title,
    examDate = LocalDate.parse(examDate),
    score = score,
    isArchived = isArchived,
)

fun Exam.toEntity(updatedAtEpochMs: Long, isDeleted: Boolean = false): ExamEntity = ExamEntity(
    id = id,
    bookId = bookId,
    title = title,
    examDate = examDate.toString(),
    score = score,
    isArchived = isArchived,
    updatedAtEpochMs = updatedAtEpochMs,
    isDeleted = isDeleted,
)

fun ExamChapterProgressEntity.toDomain(): ExamChapterProgress = ExamChapterProgress(
    examId = examId,
    chapterId = chapterId,
    readDone = readDone,
    practiceDone = practiceDone,
    reviewDone = reviewDone,
)

fun ExamChapterProgress.toEntity(
    updatedAtEpochMs: Long,
    isDeleted: Boolean = false,
): ExamChapterProgressEntity = ExamChapterProgressEntity(
    examId = examId,
    chapterId = chapterId,
    readDone = readDone,
    practiceDone = practiceDone,
    reviewDone = reviewDone,
    updatedAtEpochMs = updatedAtEpochMs,
    isDeleted = isDeleted,
)

fun StudySessionEntity.toDomain(): StudySession = StudySession(
    id = id,
    logicalDate = LocalDate.parse(logicalDate),
    targetType = StudyTargetType.valueOf(targetType),
    targetId = targetId,
    durationMinutes = durationMinutes,
    outputTag = StudyOutputTag.valueOf(outputTag),
    note = note,
    completedAtEpochMs = completedAtEpochMs,
)

fun StudySession.toEntity(updatedAtEpochMs: Long, isDeleted: Boolean = false): StudySessionEntity =
    StudySessionEntity(
        id = id,
        logicalDate = logicalDate.toString(),
        targetType = targetType.name,
        targetId = targetId,
        durationMinutes = durationMinutes,
        outputTag = outputTag.name,
        note = note,
        completedAtEpochMs = completedAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        isDeleted = isDeleted,
    )

// --- Routines ---

fun parseMilestonesCsv(csv: String): Set<Int> =
    csv.split(',')
        .asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { it.toIntOrNull() }
        .toSet()

fun formatMilestonesCsv(milestones: Set<Int>): String =
    milestones.sorted().joinToString(",")

fun RoutineEntity.toDomain(): Routine = Routine(
    id = id,
    title = title,
    bucket = RoutineBucket.valueOf(bucket),
    mode = RoutineMode.valueOf(mode),
    targetCount = targetCount,
    currentStreak = currentStreak,
    longestStreak = longestStreak,
    awardedMilestones = parseMilestonesCsv(awardedMilestonesCsv),
    createdLogicalDate = LocalDate.parse(createdLogicalDate),
    isActive = isActive,
)

fun Routine.toEntity(updatedAtEpochMs: Long, isDeleted: Boolean = false): RoutineEntity =
    RoutineEntity(
        id = id,
        title = title,
        bucket = bucket.name,
        mode = mode.name,
        targetCount = targetCount,
        currentStreak = currentStreak,
        longestStreak = longestStreak,
        awardedMilestonesCsv = formatMilestonesCsv(awardedMilestones),
        createdLogicalDate = createdLogicalDate.toString(),
        isActive = isActive,
        updatedAtEpochMs = updatedAtEpochMs,
        isDeleted = isDeleted,
    )

fun RoutineDayLogEntity.toDomain(): RoutineDayLog = RoutineDayLog(
    routineId = routineId,
    logicalDate = LocalDate.parse(logicalDate),
    currentCount = currentCount,
    targetCount = targetCount,
)

fun RoutineDayLog.toEntity(updatedAtEpochMs: Long): RoutineDayLogEntity = RoutineDayLogEntity(
    routineId = routineId,
    logicalDate = logicalDate.toString(),
    currentCount = currentCount,
    targetCount = targetCount,
    updatedAtEpochMs = updatedAtEpochMs,
)

// --- Gamification & Preferences ---

fun XpEventEntity.toDomain(): XpEvent = XpEvent(
    id = id,
    logicalDate = LocalDate.parse(logicalDate),
    timestampEpochMs = timestampEpochMs,
    type = XpEventType.valueOf(type),
    source = XpSource.valueOf(source),
    referenceId = referenceId,
    baseXp = baseXp,
    boosterXp = boosterXp,
    deltaXp = deltaXp,
)

fun XpEvent.toEntity(): XpEventEntity = XpEventEntity(
    id = id,
    logicalDate = logicalDate.toString(),
    timestampEpochMs = timestampEpochMs,
    type = type.name,
    source = source.name,
    referenceId = referenceId,
    baseXp = baseXp,
    boosterXp = boosterXp,
    deltaXp = deltaXp,
)

fun parseClaimedAchievements(json: String): Map<AchievementCategory, Int> {
    if (json.isBlank()) return emptyMap()
    val raw = runCatching {
        PromiseJson.instance.decodeFromString<Map<String, Int>>(json)
    }.getOrDefault(emptyMap())
    return buildMap {
        for ((k, v) in raw) {
            runCatching { AchievementCategory.valueOf(k) }.getOrNull()?.let { cat ->
                put(cat, v)
            }
        }
    }
}

fun formatClaimedAchievements(map: Map<AchievementCategory, Int>): String =
    PromiseJson.instance.encodeToString(map.mapKeys { it.key.name })

fun UserGamificationStateEntity.toStreakState(): StreakState = StreakState(
    currentMainStreak = currentMainStreak,
    longestMainStreak = longestMainStreak,
    consecutiveFreezeFreeStreakDays = consecutiveFreezeFreeStreakDays,
    consecutiveFreezeFreeSuperStreakDays = consecutiveFreezeFreeSuperStreakDays,
    mainFreezeWallet = mainFreezeWallet,
    routineFreezeWallet = routineFreezeWallet,
    consecutivePerfectRoutineDays = consecutivePerfectRoutineDays,
    totalSuperStreakDays = totalSuperStreakDays,
    totalPerfectRoutineDays = totalPerfectRoutineDays,
    lastActiveLogicalDate = lastActiveLogicalDate?.let(LocalDate::parse),
)

fun UserGamificationStateEntity.toActiveBooster(): XpBooster? {
    val start = boosterGrantedAtEpochMs ?: return null
    val end = boosterExpiresAtEpochMs ?: return null
    return XpBooster(grantedAtEpochMs = start, expiresAtEpochMs = end)
}

fun UserGamificationStateEntity.toClaimedAchievements(): Map<AchievementCategory, Int> =
    parseClaimedAchievements(claimedAchievementLevelsJson)

fun StreakState.toEntity(
    booster: XpBooster?,
    claimedAchievements: Map<AchievementCategory, Int>,
    updatedAtEpochMs: Long,
): UserGamificationStateEntity = UserGamificationStateEntity(
    id = UserGamificationStateEntity.SINGLETON_ID,
    currentMainStreak = currentMainStreak,
    longestMainStreak = longestMainStreak,
    consecutiveFreezeFreeStreakDays = consecutiveFreezeFreeStreakDays,
    consecutiveFreezeFreeSuperStreakDays = consecutiveFreezeFreeSuperStreakDays,
    mainFreezeWallet = mainFreezeWallet,
    routineFreezeWallet = routineFreezeWallet,
    consecutivePerfectRoutineDays = consecutivePerfectRoutineDays,
    totalSuperStreakDays = totalSuperStreakDays,
    totalPerfectRoutineDays = totalPerfectRoutineDays,
    lastActiveLogicalDate = lastActiveLogicalDate?.toString(),
    boosterGrantedAtEpochMs = booster?.grantedAtEpochMs,
    boosterExpiresAtEpochMs = booster?.expiresAtEpochMs,
    claimedAchievementLevelsJson = formatClaimedAchievements(claimedAchievements),
    updatedAtEpochMs = updatedAtEpochMs,
)

fun WeeklyQuestCycleEntity.toDomain(): WeeklyQuestCycle = WeeklyQuestCycle(
    weekAnchorSaturday = LocalDate.parse(weekAnchorSaturday),
    bronze = ActiveWeeklyQuest(
        template = QuestTemplate.valueOf(bronzeTemplate),
        currentValue = bronzeCurrentValue,
        secondaryCurrentValue = bronzeSecondaryValue,
        isCompleted = bronzeCompleted,
        isRewardClaimed = bronzeRewardClaimed,
    ),
    silver = ActiveWeeklyQuest(
        template = QuestTemplate.valueOf(silverTemplate),
        currentValue = silverCurrentValue,
        secondaryCurrentValue = silverSecondaryValue,
        isCompleted = silverCompleted,
        isRewardClaimed = silverRewardClaimed,
    ),
    gold = ActiveWeeklyQuest(
        template = QuestTemplate.valueOf(goldTemplate),
        currentValue = goldCurrentValue,
        secondaryCurrentValue = goldSecondaryValue,
        isCompleted = goldCompleted,
        isRewardClaimed = goldRewardClaimed,
    ),
    rerollUsed = rerollUsed,
    chestOpened = chestOpened,
)

fun WeeklyQuestCycle.toEntity(updatedAtEpochMs: Long): WeeklyQuestCycleEntity =
    WeeklyQuestCycleEntity(
        weekAnchorSaturday = weekAnchorSaturday.toString(),
        bronzeTemplate = bronze.template.name,
        bronzeCurrentValue = bronze.currentValue,
        bronzeSecondaryValue = bronze.secondaryCurrentValue,
        bronzeCompleted = bronze.isCompleted,
        bronzeRewardClaimed = bronze.isRewardClaimed,
        silverTemplate = silver.template.name,
        silverCurrentValue = silver.currentValue,
        silverSecondaryValue = silver.secondaryCurrentValue,
        silverCompleted = silver.isCompleted,
        silverRewardClaimed = silver.isRewardClaimed,
        goldTemplate = gold.template.name,
        goldCurrentValue = gold.currentValue,
        goldSecondaryValue = gold.secondaryCurrentValue,
        goldCompleted = gold.isCompleted,
        goldRewardClaimed = gold.isRewardClaimed,
        rerollUsed = rerollUsed,
        chestOpened = chestOpened,
        updatedAtEpochMs = updatedAtEpochMs,
    )

fun UserPreferencesEntity.toDomain(): UserPreferences = UserPreferences(
    hapticFeedbackEnabled = hapticFeedbackEnabled,
    soundEffectsEnabled = soundEffectsEnabled,
    lastSyncEpochMs = lastSyncEpochMs,
)

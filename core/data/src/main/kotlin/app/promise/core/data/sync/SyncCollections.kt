package app.promise.core.data.sync

/**
 * Firestore subcollection names strictly nested under `/users/{userId}/{collection}/{docId}`
 * matching [firestore.rules].
 */
object SyncCollections {
    const val USERS_ROOT = "users"

    const val TODAY_TASKS = "today_tasks"
    const val PROJECTS = "projects"
    const val PROJECT_TASKS = "project_tasks"
    const val BOOKS = "books"
    const val CHAPTERS = "chapters"
    const val HOMEWORKS = "homeworks"
    const val EXAMS = "exams"
    const val EXAM_CHAPTER_PROGRESS = "exam_chapter_progress"
    const val STUDY_SESSIONS = "study_sessions"
    const val ROUTINES = "routines"
    const val ROUTINE_DAY_LOGS = "routine_day_logs"
    const val XP_EVENTS = "xp_events"
    const val GAMIFICATION_STATE = "gamification_state"
    const val WEEKLY_QUEST_CYCLES = "weekly_quest_cycles"
    const val USER_PREFERENCES = "user_preferences"

    val ALL_COLLECTIONS: List<String> = listOf(
        TODAY_TASKS,
        PROJECTS,
        PROJECT_TASKS,
        BOOKS,
        CHAPTERS,
        HOMEWORKS,
        EXAMS,
        EXAM_CHAPTER_PROGRESS,
        STUDY_SESSIONS,
        ROUTINES,
        ROUTINE_DAY_LOGS,
        XP_EVENTS,
        GAMIFICATION_STATE,
        WEEKLY_QUEST_CYCLES,
        USER_PREFERENCES,
    )
}

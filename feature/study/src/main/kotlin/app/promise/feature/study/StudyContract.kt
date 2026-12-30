package app.promise.feature.study

import app.promise.core.data.repository.ExamWithReadiness
import app.promise.core.domain.model.Book
import app.promise.core.domain.model.Chapter
import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.Homework
import app.promise.core.domain.model.StudyOutputTag
import app.promise.core.domain.model.StudySession
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TimerMode
import app.promise.core.domain.study.ExamReadinessPulse
import app.promise.feature.study.timer.FocusTarget
import app.promise.feature.study.timer.FocusTimerState
import java.time.LocalDate

/**
 * Solid Tactile Night book tile palette (DESIGN.md: Mint Soft, XP Blue, Streak Orange, Sun, Rose, Bubblegum).
 */
val STUDY_BOOK_PALETTE: List<Long> = listOf(
    0xFF75E3BE, // mintSoft
    0xFF5FA0FE, // xpBlue
    0xFFFC7D5A, // streakOrange
    0xFFF3B440, // sun
    0xFFFF6A6B, // rose
    0xFFFFBAE6, // bubblegum
)

enum class StudyToastTone {
    XP_GAIN,
    RANK_UP,
    REVOKED,
    WARNING,
    INFO,
}

data class StudyToast(
    val id: Long,
    val message: String,
    val tone: StudyToastTone,
)

sealed interface StudySubView {
    data object Hub : StudySubView
    data class ExamDetail(val examId: String) : StudySubView
    data class ExamScoreLogger(val examId: String, val selectedScore: Int = 17) : StudySubView
    data object FocusTimer : StudySubView
}

sealed interface StudyModal {
    data object None : StudyModal

    data object BooksManager : StudyModal

    data object StudyLog : StudyModal

    data object ArchivedExams : StudyModal

    data class CreateBook(
        val title: String = "",
        val colorHex: Long = STUDY_BOOK_PALETTE.first(),
        val chapterCount: Int = 10,
        val validationError: String? = null,
        val autoSelectForTimer: Boolean = false,
        val fromBooksManager: Boolean = false,
    ) : StudyModal

    data class BookDetail(
        val bookId: String,
        val editingChapterId: String? = null,
        val editingChapterTitle: String = "",
        val fromBooksManager: Boolean = false,
        val isEditingBook: Boolean = false,
        val editBookTitle: String = "",
        val editBookColorHex: Long = STUDY_BOOK_PALETTE.first(),
        val showAddChapter: Boolean = false,
        val newChapterTitle: String = "",
    ) : StudyModal

    data class CreateHomework(
        val editingHomeworkId: String? = null,
        val title: String = "",
        val subjectName: String = "",
        val selectedBookId: String? = null,
        val dueInDays: Int? = 2,
        val customDueDate: LocalDate? = null,
        val showDatePicker: Boolean = false,
        val validationError: String? = null,
    ) : StudyModal {
        val isEditing: Boolean get() = editingHomeworkId != null
    }

    data class HomeworkActions(
        val homework: Homework,
    ) : StudyModal

    data class CreateExam(
        val editingExamId: String? = null,
        val title: String = "",
        val selectedBookId: String? = null,
        val selectedChapterIds: Set<String> = emptySet(),
        val daysFromToday: Int = 7,
        val customExamDate: LocalDate? = null,
        val showDatePicker: Boolean = false,
        val validationError: String? = null,
    ) : StudyModal {
        val isEditing: Boolean get() = editingExamId != null
    }

    data class PushExamStageToToday(
        val examId: String,
        val chapterId: String,
        val chapterTitle: String,
        val selectedStage: ExamStage = ExamStage.READ,
        val selectedKind: TaskKind = TaskKind.SIGNAL,
    ) : StudyModal

    data object FocusTargetPicker : StudyModal

    data class PomodoroSettings(
        val workMinutes: Int = FocusTimerState.DEFAULT_WORK_MINUTES,
        val breakMinutes: Int = FocusTimerState.DEFAULT_BREAK_MINUTES,
    ) : StudyModal

    data class SessionLog(
        val durationMinutes: Int,
        val baseXp: Int,
        val selectedTag: StudyOutputTag,
        val note: String = "",
    ) : StudyModal
}

data class StudyUiState(
    val isLoading: Boolean = true,
    val logicalDate: LocalDate = LocalDate.of(2026, 1, 1),
    val todayStudyMinutes: Int = 0,
    val recentSessions: List<StudySession> = emptyList(),
    val books: List<Book> = emptyList(),
    val chaptersByBookId: Map<String, List<Chapter>> = emptyMap(),
    val homeworks: List<Homework> = emptyList(),
    val upcomingExams: List<ExamWithReadiness> = emptyList(),
    val awaitingScoreExams: List<ExamWithReadiness> = emptyList(),
    val archivedExams: List<ExamWithReadiness> = emptyList(),
    val timerState: FocusTimerState = FocusTimerState(),
    val nowElapsedMs: Long = 0L,
    val subView: StudySubView = StudySubView.Hub,
    val activeModal: StudyModal = StudyModal.None,
    val toast: StudyToast? = null,
) {
    val hasActiveOverlay: Boolean
        get() = activeModal != StudyModal.None || subView != StudySubView.Hub

    val allExamsById: Map<String, ExamWithReadiness>
        get() = (upcomingExams + awaitingScoreExams + archivedExams).associateBy { it.exam.id }

    fun bookById(bookId: String?): Book? = books.firstOrNull { it.id == bookId }

    fun chapterById(chapterId: String): Chapter? =
        chaptersByBookId.values.asSequence().flatten().firstOrNull { it.id == chapterId }
}

sealed interface StudyIntent {
    // Navigation & overlays
    data object HandleBack : StudyIntent
    data object DismissModal : StudyIntent
    data object DismissToast : StudyIntent
    data object ReturnToHub : StudyIntent
    data object RefreshDate : StudyIntent
    data object OpenStudyLog : StudyIntent
    data object OpenArchivedExams : StudyIntent

    // Books & Chapters
    data object OpenBooksManager : StudyIntent
    data class OpenCreateBook(val autoSelectForTimer: Boolean = false) : StudyIntent
    data class UpdateBookDraftTitle(val value: String) : StudyIntent
    data class SelectBookDraftColor(val colorHex: Long) : StudyIntent
    data class SelectBookDraftChapterCount(val count: Int) : StudyIntent
    data object SubmitCreateBook : StudyIntent
    data class OpenBookDetail(val bookId: String) : StudyIntent
    data class StartEditBook(val book: Book) : StudyIntent
    data class UpdateEditBookTitle(val value: String) : StudyIntent
    data class SelectEditBookColor(val colorHex: Long) : StudyIntent
    data object SubmitEditBook : StudyIntent
    data object CancelEditBook : StudyIntent
    data object ToggleAddChapterForm : StudyIntent
    data class UpdateNewChapterTitle(val value: String) : StudyIntent
    data object SubmitAddChapter : StudyIntent
    data class StartEditChapter(val chapter: Chapter) : StudyIntent
    data class UpdateChapterDraftTitle(val value: String) : StudyIntent
    data object SubmitRenameChapter : StudyIntent
    data class DeleteChapter(val chapterId: String) : StudyIntent
    data object CancelEditChapter : StudyIntent
    data class DeleteBook(val bookId: String) : StudyIntent

    // Homework
    data object OpenCreateHomework : StudyIntent
    data class OpenEditHomework(val homework: Homework) : StudyIntent
    data class UpdateHomeworkDraftTitle(val value: String) : StudyIntent
    data class UpdateHomeworkDraftSubject(val value: String) : StudyIntent
    data class SelectHomeworkDraftBook(val bookId: String?) : StudyIntent
    data class SelectHomeworkDraftDueInDays(val days: Int?) : StudyIntent
    data class SelectHomeworkCustomDate(val date: LocalDate) : StudyIntent
    data class ToggleHomeworkDatePicker(val show: Boolean) : StudyIntent
    data object SubmitCreateHomework : StudyIntent
    data class ToggleHomework(val homeworkId: String) : StudyIntent
    data class OpenHomeworkActions(val homework: Homework) : StudyIntent
    data class PushHomeworkToToday(val homeworkId: String, val kind: TaskKind = TaskKind.NOISE) : StudyIntent
    data class DeleteHomework(val homeworkId: String) : StudyIntent

    // Exams & 3-Stage Mastery
    data object OpenCreateExam : StudyIntent
    data class OpenEditExam(val examWithReadiness: ExamWithReadiness) : StudyIntent
    data class UpdateExamDraftTitle(val value: String) : StudyIntent
    data class SelectExamDraftBook(val bookId: String) : StudyIntent
    data class ToggleExamDraftChapter(val chapterId: String) : StudyIntent
    data object SelectAllExamDraftChapters : StudyIntent
    data class SelectExamDraftDaysUntil(val days: Int) : StudyIntent
    data class SelectExamCustomDate(val date: LocalDate) : StudyIntent
    data class ToggleExamDatePicker(val show: Boolean) : StudyIntent
    data object SubmitCreateExam : StudyIntent
    data class OpenExamDetail(val examId: String) : StudyIntent
    data class StartFocusOnExam(val examWithReadiness: ExamWithReadiness) : StudyIntent
    data class ToggleExamStage(val examId: String, val chapterId: String, val stage: ExamStage) : StudyIntent
    data class OpenPushExamStage(val examId: String, val chapterId: String, val chapterTitle: String) : StudyIntent
    data class SelectPushStage(val stage: ExamStage) : StudyIntent
    data class SelectPushStageKind(val kind: TaskKind) : StudyIntent
    data object ConfirmPushExamStageToToday : StudyIntent
    data class OpenExamScoreLogger(val examId: String) : StudyIntent
    data class SelectExamScore(val score: Int) : StudyIntent
    data object SubmitExamScore : StudyIntent
    data class DeleteExam(val examId: String) : StudyIntent

    // Focus Timer
    data object OpenFocusTimer : StudyIntent
    data class FocusOnTarget(val target: FocusTarget) : StudyIntent
    data object OpenFocusTargetPicker : StudyIntent
    data class SelectFocusTarget(val target: FocusTarget) : StudyIntent
    data class SelectTimerMode(val mode: TimerMode) : StudyIntent
    data object OpenPomodoroSettings : StudyIntent
    data class SelectPomodoroWorkMinutes(val minutes: Int) : StudyIntent
    data class SelectPomodoroBreakMinutes(val minutes: Int) : StudyIntent
    data object ConfirmPomodoroSettings : StudyIntent
    data object StartFocusTimer : StudyIntent
    data object PauseFocusTimer : StudyIntent
    data object ResumeFocusTimer : StudyIntent
    data object FinishFocusTimer : StudyIntent
    data object KeepFocusing : StudyIntent
    data object DiscardFocusSession : StudyIntent
    data class SelectSessionLogTag(val tag: StudyOutputTag) : StudyIntent
    data class UpdateSessionLogNote(val note: String) : StudyIntent
    data class SubmitSessionLog(val startBreakAfter: Boolean = false) : StudyIntent
}

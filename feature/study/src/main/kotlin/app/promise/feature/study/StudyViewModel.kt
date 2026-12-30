package app.promise.feature.study

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.promise.core.data.repository.AddTodayTaskResult
import app.promise.core.data.repository.GamificationFeedback
import app.promise.core.data.repository.LogStudySessionResult
import app.promise.core.data.repository.StudyRepository
import app.promise.core.domain.model.StudyOutputTag
import app.promise.core.domain.model.StudyTargetType
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TimerMode
import app.promise.core.domain.study.ExamReadinessPulse
import app.promise.core.domain.study.StudySessionEvaluation
import app.promise.core.domain.time.DayClock
import app.promise.feature.study.timer.FocusTarget
import app.promise.feature.study.timer.FocusTimerController
import app.promise.feature.study.timer.FocusTimerPhase
import app.promise.feature.study.timer.FocusTimerServiceBridge
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

private data class LocalStudyInteractionState(
    val subView: StudySubView = StudySubView.Hub,
    val activeModal: StudyModal = StudyModal.None,
    val toast: StudyToast? = null,
)

private data class StudyDataBundle(
    val books: List<app.promise.core.domain.model.Book>,
    val chapters: List<app.promise.core.domain.model.Chapter>,
    val homeworks: List<app.promise.core.domain.model.Homework>,
    val exams: List<app.promise.core.data.repository.ExamWithReadiness>,
    val todaySessions: List<app.promise.core.domain.model.StudySession>,
    val recentSessions: List<app.promise.core.domain.model.StudySession>,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StudyViewModel @Inject constructor(
    private val studyRepository: StudyRepository,
    private val dayClock: DayClock,
    private val timerController: FocusTimerController,
    private val serviceBridge: FocusTimerServiceBridge,
) : ViewModel() {

    private val logicalDateFlow = MutableStateFlow(dayClock.logicalDateAt())
    private val localState = MutableStateFlow(LocalStudyInteractionState())
    private val nowElapsedFlow = MutableStateFlow(timerController.currentElapsedMs())
    private var toastSeq = 0L
    private var uiTickerJob: Job? = null

    private val dataBundleFlow: StateFlow<StudyDataBundle?> = logicalDateFlow
        .flatMapLatest { date ->
            val coreFlow = combine(
                studyRepository.observeBooks(),
                studyRepository.observeAllChapters(),
                studyRepository.observeHomeworks(),
                studyRepository.observeExamsWithReadiness(date),
                studyRepository.observeStudySessionsForDate(date),
            ) { books, chapters, homeworks, exams, todaySessions ->
                StudyDataBundle(books, chapters, homeworks, exams, todaySessions, todaySessions)
            }
            combine(
                coreFlow,
                studyRepository.observeStudySessionsInRange(date.minusDays(6), date.plusDays(1)),
            ) { bundle, rangeSessions ->
                bundle.copy(
                    recentSessions = if (rangeSessions.isNotEmpty()) rangeSessions else bundle.todaySessions,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val uiState: StateFlow<StudyUiState> = combine(
        logicalDateFlow,
        dataBundleFlow,
        timerController.state,
        nowElapsedFlow,
        localState,
    ) { date, bundle, timerState, nowElapsed, local ->
        if (bundle == null) {
            StudyUiState(
                isLoading = true,
                logicalDate = date,
                timerState = timerState,
                nowElapsedMs = nowElapsed,
                subView = local.subView,
                activeModal = local.activeModal,
                toast = local.toast,
            )
        } else {
            val chaptersByBook = bundle.chapters.groupBy { it.bookId }
                .mapValues { (_, list) -> list.sortedBy { it.index } }
            val upcoming = bundle.exams.filter {
                !it.exam.isArchived && it.readiness !is ExamReadinessPulse.AwaitingScore
            }
            val awaiting = bundle.exams.filter {
                !it.exam.isArchived && it.readiness is ExamReadinessPulse.AwaitingScore
            }
            val archived = bundle.exams.filter { it.exam.isArchived }

            val syncedModal = when (val m = local.activeModal) {
                is StudyModal.HomeworkActions -> {
                    val fresh = bundle.homeworks.firstOrNull { it.id == m.homework.id }
                    if (fresh != null) StudyModal.HomeworkActions(fresh) else StudyModal.None
                }

                is StudyModal.BookDetail -> {
                    if (bundle.books.any { it.id == m.bookId }) m else StudyModal.None
                }

                else -> m
            }

            val syncedSubView = when (val sv = local.subView) {
                is StudySubView.ExamDetail -> {
                    if (bundle.exams.any { it.exam.id == sv.examId }) sv else StudySubView.Hub
                }

                is StudySubView.ExamScoreLogger -> {
                    if (bundle.exams.any { it.exam.id == sv.examId }) sv else StudySubView.Hub
                }

                else -> sv
            }

            StudyUiState(
                isLoading = false,
                logicalDate = date,
                todayStudyMinutes = bundle.todaySessions.sumOf { it.durationMinutes },
                recentSessions = bundle.recentSessions,
                books = bundle.books,
                chaptersByBookId = chaptersByBook,
                homeworks = bundle.homeworks,
                upcomingExams = upcoming,
                awaitingScoreExams = awaiting,
                archivedExams = archived,
                timerState = timerState,
                nowElapsedMs = nowElapsed,
                subView = syncedSubView,
                activeModal = syncedModal,
                toast = local.toast,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StudyUiState(
            isLoading = true,
            logicalDate = dayClock.logicalDateAt(),
            timerState = timerController.state.value,
            nowElapsedMs = timerController.currentElapsedMs(),
        ),
    )

    init {
        viewModelScope.launch {
            timerController.state.collect { timerState ->
                nowElapsedFlow.value = timerController.currentElapsedMs()
                if (timerState.isTicking) {
                    ensureUiTickerRunning()
                } else {
                    stopUiTicker()
                }

                // Auto-present 5-second log modal if Pomodoro reaches completion while viewing FocusTimer
                if (timerState.phase == FocusTimerPhase.AWAITING_LOG &&
                    localState.value.subView == StudySubView.FocusTimer &&
                    localState.value.activeModal !is StudyModal.SessionLog
                ) {
                    openSessionLogModal(timerState.completedFocusMinutes(timerController.currentElapsedMs()))
                }
            }
        }
    }

    fun onIntent(intent: StudyIntent) {
        when (intent) {
            StudyIntent.HandleBack -> handleBack()
            StudyIntent.DismissModal -> localState.update { it.copy(activeModal = StudyModal.None) }
            StudyIntent.DismissToast -> localState.update { it.copy(toast = null) }
            StudyIntent.ReturnToHub -> localState.update {
                it.copy(subView = StudySubView.Hub, activeModal = StudyModal.None)
            }
            StudyIntent.RefreshDate -> {
                val latest = dayClock.logicalDateAt()
                if (logicalDateFlow.value != latest) {
                    logicalDateFlow.value = latest
                }
            }
            StudyIntent.OpenStudyLog -> localState.update { it.copy(activeModal = StudyModal.StudyLog) }
            StudyIntent.OpenArchivedExams -> localState.update { it.copy(activeModal = StudyModal.ArchivedExams) }

            // Books & Chapters
            StudyIntent.OpenBooksManager -> localState.update {
                it.copy(subView = StudySubView.Hub, activeModal = StudyModal.BooksManager)
            }
            is StudyIntent.OpenCreateBook -> localState.update {
                val returnToManager = it.activeModal == StudyModal.BooksManager && !intent.autoSelectForTimer
                it.copy(
                    activeModal = StudyModal.CreateBook(
                        autoSelectForTimer = intent.autoSelectForTimer,
                        fromBooksManager = returnToManager,
                    ),
                )
            }
            is StudyIntent.UpdateBookDraftTitle -> updateModal<StudyModal.CreateBook> {
                it.copy(title = intent.value, validationError = null)
            }
            is StudyIntent.SelectBookDraftColor -> updateModal<StudyModal.CreateBook> {
                it.copy(colorHex = intent.colorHex)
            }
            is StudyIntent.SelectBookDraftChapterCount -> updateModal<StudyModal.CreateBook> {
                it.copy(chapterCount = intent.count.coerceIn(1, 40))
            }
            StudyIntent.SubmitCreateBook -> submitCreateBook()
            is StudyIntent.OpenBookDetail -> localState.update {
                it.copy(
                    activeModal = StudyModal.BookDetail(
                        bookId = intent.bookId,
                        fromBooksManager = it.activeModal == StudyModal.BooksManager,
                    ),
                )
            }
            is StudyIntent.StartEditBook -> updateModal<StudyModal.BookDetail> {
                it.copy(
                    isEditingBook = true,
                    editBookTitle = intent.book.title,
                    editBookColorHex = intent.book.colorHex,
                )
            }
            is StudyIntent.UpdateEditBookTitle -> updateModal<StudyModal.BookDetail> {
                it.copy(editBookTitle = intent.value)
            }
            is StudyIntent.SelectEditBookColor -> updateModal<StudyModal.BookDetail> {
                it.copy(editBookColorHex = intent.colorHex)
            }
            StudyIntent.SubmitEditBook -> submitEditBook()
            StudyIntent.CancelEditBook -> updateModal<StudyModal.BookDetail> {
                it.copy(isEditingBook = false)
            }
            StudyIntent.ToggleAddChapterForm -> updateModal<StudyModal.BookDetail> {
                it.copy(showAddChapter = !it.showAddChapter, newChapterTitle = "")
            }
            is StudyIntent.UpdateNewChapterTitle -> updateModal<StudyModal.BookDetail> {
                it.copy(newChapterTitle = intent.value)
            }
            StudyIntent.SubmitAddChapter -> submitAddChapter()
            is StudyIntent.StartEditChapter -> updateModal<StudyModal.BookDetail> {
                it.copy(editingChapterId = intent.chapter.id, editingChapterTitle = intent.chapter.title)
            }
            is StudyIntent.UpdateChapterDraftTitle -> updateModal<StudyModal.BookDetail> {
                it.copy(editingChapterTitle = intent.value)
            }
            StudyIntent.SubmitRenameChapter -> submitRenameChapter()
            is StudyIntent.DeleteChapter -> deleteChapter(intent.chapterId)
            StudyIntent.CancelEditChapter -> updateModal<StudyModal.BookDetail> {
                it.copy(editingChapterId = null, editingChapterTitle = "")
            }
            is StudyIntent.DeleteBook -> deleteBook(intent.bookId)

            // Homework
            StudyIntent.OpenCreateHomework -> localState.update {
                it.copy(activeModal = StudyModal.CreateHomework())
            }
            is StudyIntent.OpenEditHomework -> localState.update {
                val hw = intent.homework
                it.copy(
                    activeModal = StudyModal.CreateHomework(
                        editingHomeworkId = hw.id,
                        title = hw.title,
                        subjectName = hw.subjectName,
                        selectedBookId = hw.bookId,
                        dueInDays = null,
                        customDueDate = hw.dueDate,
                    ),
                )
            }
            is StudyIntent.UpdateHomeworkDraftTitle -> updateModal<StudyModal.CreateHomework> {
                it.copy(title = intent.value, validationError = null)
            }
            is StudyIntent.UpdateHomeworkDraftSubject -> updateModal<StudyModal.CreateHomework> {
                it.copy(subjectName = intent.value, validationError = null)
            }
            is StudyIntent.SelectHomeworkDraftBook -> updateModal<StudyModal.CreateHomework> { modal ->
                val bookTitle = dataBundleFlow.value?.books?.firstOrNull { it.id == intent.bookId }?.title
                modal.copy(
                    selectedBookId = intent.bookId,
                    subjectName = if (modal.subjectName.isBlank() && bookTitle != null) bookTitle else modal.subjectName,
                )
            }
            is StudyIntent.SelectHomeworkDraftDueInDays -> updateModal<StudyModal.CreateHomework> {
                it.copy(dueInDays = intent.days, customDueDate = null, showDatePicker = false)
            }
            is StudyIntent.SelectHomeworkCustomDate -> updateModal<StudyModal.CreateHomework> {
                it.copy(customDueDate = intent.date, dueInDays = null, showDatePicker = false)
            }
            is StudyIntent.ToggleHomeworkDatePicker -> updateModal<StudyModal.CreateHomework> {
                it.copy(showDatePicker = intent.show)
            }
            StudyIntent.SubmitCreateHomework -> submitCreateHomework()
            is StudyIntent.ToggleHomework -> toggleHomework(intent.homeworkId)
            is StudyIntent.OpenHomeworkActions -> localState.update {
                it.copy(activeModal = StudyModal.HomeworkActions(intent.homework))
            }
            is StudyIntent.PushHomeworkToToday -> pushHomeworkToToday(intent.homeworkId, intent.kind)
            is StudyIntent.DeleteHomework -> deleteHomework(intent.homeworkId)

            // Exams
            StudyIntent.OpenCreateExam -> openCreateExam()
            is StudyIntent.OpenEditExam -> {
                val examItem = intent.examWithReadiness
                val today = logicalDateFlow.value
                val delta = (examItem.exam.examDate.toEpochDay() - today.toEpochDay()).toInt().coerceIn(0, 90)
                localState.update {
                    it.copy(
                        activeModal = StudyModal.CreateExam(
                            editingExamId = examItem.exam.id,
                            title = examItem.exam.title,
                            selectedBookId = examItem.exam.bookId,
                            selectedChapterIds = examItem.chaptersProgress.map { c -> c.chapterId }.toSet(),
                            daysFromToday = delta,
                            customExamDate = examItem.exam.examDate,
                        ),
                    )
                }
            }
            is StudyIntent.UpdateExamDraftTitle -> updateModal<StudyModal.CreateExam> {
                it.copy(title = intent.value, validationError = null)
            }
            is StudyIntent.SelectExamDraftBook -> selectExamDraftBook(intent.bookId)
            is StudyIntent.ToggleExamDraftChapter -> updateModal<StudyModal.CreateExam> { modal ->
                val next = if (intent.chapterId in modal.selectedChapterIds) {
                    modal.selectedChapterIds - intent.chapterId
                } else {
                    modal.selectedChapterIds + intent.chapterId
                }
                modal.copy(selectedChapterIds = next, validationError = null)
            }
            StudyIntent.SelectAllExamDraftChapters -> updateModal<StudyModal.CreateExam> { modal ->
                val allIds = dataBundleFlow.value?.chapters
                    ?.filter { it.bookId == modal.selectedBookId }
                    ?.map { it.id }
                    ?.toSet()
                    .orEmpty()
                modal.copy(selectedChapterIds = allIds, validationError = null)
            }
            is StudyIntent.SelectExamDraftDaysUntil -> updateModal<StudyModal.CreateExam> {
                it.copy(daysFromToday = intent.days.coerceIn(0, 90), customExamDate = null, showDatePicker = false)
            }
            is StudyIntent.SelectExamCustomDate -> updateModal<StudyModal.CreateExam> {
                it.copy(customExamDate = intent.date, showDatePicker = false)
            }
            is StudyIntent.ToggleExamDatePicker -> updateModal<StudyModal.CreateExam> {
                it.copy(showDatePicker = intent.show)
            }
            StudyIntent.SubmitCreateExam -> submitCreateExam()
            is StudyIntent.OpenExamDetail -> localState.update {
                it.copy(subView = StudySubView.ExamDetail(intent.examId), activeModal = StudyModal.None)
            }
            is StudyIntent.StartFocusOnExam -> startFocusOnExam(intent.examWithReadiness)
            is StudyIntent.ToggleExamStage -> toggleExamStage(intent.examId, intent.chapterId, intent.stage)
            is StudyIntent.OpenPushExamStage -> localState.update {
                it.copy(
                    activeModal = StudyModal.PushExamStageToToday(
                        examId = intent.examId,
                        chapterId = intent.chapterId,
                        chapterTitle = intent.chapterTitle,
                    ),
                )
            }
            is StudyIntent.SelectPushStage -> updateModal<StudyModal.PushExamStageToToday> {
                it.copy(selectedStage = intent.stage)
            }
            is StudyIntent.SelectPushStageKind -> updateModal<StudyModal.PushExamStageToToday> {
                it.copy(selectedKind = intent.kind)
            }
            StudyIntent.ConfirmPushExamStageToToday -> confirmPushExamStageToToday()
            is StudyIntent.OpenExamScoreLogger -> localState.update {
                it.copy(subView = StudySubView.ExamScoreLogger(examId = intent.examId, selectedScore = 17))
            }
            is StudyIntent.SelectExamScore -> localState.update { state ->
                val sv = state.subView
                if (sv is StudySubView.ExamScoreLogger) {
                    state.copy(subView = sv.copy(selectedScore = intent.score.coerceIn(1, 20)))
                } else {
                    state
                }
            }
            StudyIntent.SubmitExamScore -> submitExamScore()
            is StudyIntent.DeleteExam -> deleteExam(intent.examId)

            // Focus Timer
            StudyIntent.OpenFocusTimer -> openFocusTimer()
            is StudyIntent.FocusOnTarget -> {
                if (!timerController.state.value.isActiveSession) {
                    timerController.selectTarget(intent.target)
                }
                localState.update {
                    it.copy(subView = StudySubView.FocusTimer, activeModal = StudyModal.None)
                }
            }
            StudyIntent.OpenFocusTargetPicker -> localState.update {
                it.copy(activeModal = StudyModal.FocusTargetPicker)
            }
            is StudyIntent.SelectFocusTarget -> {
                timerController.selectTarget(intent.target)
                localState.update { it.copy(activeModal = StudyModal.None) }
            }
            is StudyIntent.SelectTimerMode -> timerController.selectMode(intent.mode)
            StudyIntent.OpenPomodoroSettings -> {
                val ts = timerController.state.value
                localState.update {
                    it.copy(
                        activeModal = StudyModal.PomodoroSettings(
                            workMinutes = ts.pomodoroWorkMinutes,
                            breakMinutes = ts.pomodoroBreakMinutes,
                        ),
                    )
                }
            }
            is StudyIntent.SelectPomodoroWorkMinutes -> updateModal<StudyModal.PomodoroSettings> {
                it.copy(workMinutes = intent.minutes.coerceIn(5, 120))
            }
            is StudyIntent.SelectPomodoroBreakMinutes -> updateModal<StudyModal.PomodoroSettings> {
                it.copy(breakMinutes = intent.minutes.coerceIn(1, 30))
            }
            StudyIntent.ConfirmPomodoroSettings -> {
                val modal = localState.value.activeModal as? StudyModal.PomodoroSettings ?: return
                timerController.setPomodoroDurations(modal.workMinutes, modal.breakMinutes)
                localState.update { it.copy(activeModal = StudyModal.None) }
            }
            StudyIntent.StartFocusTimer -> startFocusTimer()
            StudyIntent.PauseFocusTimer -> {
                timerController.pause()
                nowElapsedFlow.value = timerController.currentElapsedMs()
            }
            StudyIntent.ResumeFocusTimer -> {
                timerController.resume()
                nowElapsedFlow.value = timerController.currentElapsedMs()
                serviceBridge.startForegroundTimer()
            }
            StudyIntent.FinishFocusTimer -> finishFocusTimer()
            StudyIntent.KeepFocusing -> {
                timerController.dismissBelowMinimumWarning()
                timerController.resume()
                nowElapsedFlow.value = timerController.currentElapsedMs()
                serviceBridge.startForegroundTimer()
            }
            StudyIntent.DiscardFocusSession -> {
                timerController.resetAfterLogOrDiscard()
                serviceBridge.stopForegroundTimer()
                localState.update { it.copy(activeModal = StudyModal.None) }
                emitToast("Session discarded", StudyToastTone.INFO)
            }
            is StudyIntent.SelectSessionLogTag -> updateModal<StudyModal.SessionLog> {
                it.copy(selectedTag = intent.tag)
            }
            is StudyIntent.UpdateSessionLogNote -> updateModal<StudyModal.SessionLog> {
                it.copy(note = intent.note)
            }
            is StudyIntent.SubmitSessionLog -> submitSessionLog(intent.startBreakAfter)
        }
    }

    private fun handleBack() {
        localState.update { state ->
            val modal = state.activeModal
            when {
                modal is StudyModal.CreateBook && modal.fromBooksManager -> {
                    state.copy(activeModal = StudyModal.BooksManager)
                }
                modal is StudyModal.BookDetail && modal.fromBooksManager -> {
                    state.copy(activeModal = StudyModal.BooksManager)
                }
                modal != StudyModal.None -> state.copy(activeModal = StudyModal.None)
                state.subView is StudySubView.ExamScoreLogger -> {
                    state.copy(subView = StudySubView.ExamDetail(state.subView.examId))
                }
                state.subView != StudySubView.Hub -> state.copy(subView = StudySubView.Hub)
                else -> state
            }
        }
    }

    private fun submitCreateBook() {
        val modal = localState.value.activeModal as? StudyModal.CreateBook ?: return
        val title = modal.title.trim()
        if (title.isEmpty()) {
            updateModal<StudyModal.CreateBook> { it.copy(validationError = "Enter a book title") }
            return
        }
        viewModelScope.launch {
            val book = studyRepository.createBookWithChapters(
                title = title,
                colorHex = modal.colorHex,
                chapterCount = modal.chapterCount,
            )
            if (modal.autoSelectForTimer) {
                timerController.selectTarget(
                    FocusTarget(
                        type = StudyTargetType.BOOK,
                        id = book.id,
                        label = book.title,
                        defaultOutputTag = StudyOutputTag.READING,
                    ),
                )
            }
            localState.update {
                it.copy(
                    activeModal = if (modal.fromBooksManager) StudyModal.BooksManager else StudyModal.None,
                )
            }
            emitToast("Created ${book.title} (${book.chapterCount} ch)", StudyToastTone.INFO)
        }
    }

    private fun submitEditBook() {
        val modal = localState.value.activeModal as? StudyModal.BookDetail ?: return
        val trimmed = modal.editBookTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            studyRepository.updateBook(modal.bookId, trimmed, modal.editBookColorHex)
            updateModal<StudyModal.BookDetail> { it.copy(isEditingBook = false) }
            emitToast("Book updated", StudyToastTone.INFO)
        }
    }

    private fun submitAddChapter() {
        val modal = localState.value.activeModal as? StudyModal.BookDetail ?: return
        val trimmed = modal.newChapterTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            studyRepository.addChapterToBook(modal.bookId, trimmed)
            updateModal<StudyModal.BookDetail> {
                it.copy(showAddChapter = false, newChapterTitle = "")
            }
            emitToast("Chapter added", StudyToastTone.INFO)
        }
    }

    private fun submitRenameChapter() {
        val modal = localState.value.activeModal as? StudyModal.BookDetail ?: return
        val chId = modal.editingChapterId ?: return
        val trimmed = modal.editingChapterTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            studyRepository.renameChapter(chId, trimmed)
            updateModal<StudyModal.BookDetail> {
                it.copy(editingChapterId = null, editingChapterTitle = "")
            }
        }
    }

    private fun deleteChapter(chapterId: String) {
        viewModelScope.launch {
            studyRepository.deleteChapter(chapterId)
            updateModal<StudyModal.BookDetail> {
                it.copy(editingChapterId = null, editingChapterTitle = "")
            }
            emitToast("Chapter deleted", StudyToastTone.INFO)
        }
    }

    private fun deleteBook(bookId: String) {
        val returnToManager = (localState.value.activeModal as? StudyModal.BookDetail)?.fromBooksManager == true
        viewModelScope.launch {
            studyRepository.deleteBook(bookId)
            timerController.clearTargetIfMatches(bookId)
            localState.update {
                it.copy(
                    activeModal = if (returnToManager) StudyModal.BooksManager else StudyModal.None,
                )
            }
            emitToast("Book deleted", StudyToastTone.INFO)
        }
    }

    private fun submitCreateHomework() {
        val modal = localState.value.activeModal as? StudyModal.CreateHomework ?: return
        val title = modal.title.trim()
        if (title.isEmpty()) {
            updateModal<StudyModal.CreateHomework> { it.copy(validationError = "Enter a homework title") }
            return
        }
        val linkedBookTitle = dataBundleFlow.value?.books?.firstOrNull { it.id == modal.selectedBookId }?.title
        val subject = modal.subjectName.trim().ifEmpty { linkedBookTitle ?: "General" }
        val dueDate = modal.customDueDate ?: modal.dueInDays?.let { logicalDateFlow.value.plusDays(it.toLong()) }
        viewModelScope.launch {
            val editingId = modal.editingHomeworkId
            if (editingId != null) {
                studyRepository.updateHomework(
                    homeworkId = editingId,
                    bookId = modal.selectedBookId,
                    subjectName = subject,
                    title = title,
                    dueDate = dueDate,
                )
                localState.update { it.copy(activeModal = StudyModal.None) }
                emitToast("Homework updated", StudyToastTone.INFO)
            } else {
                studyRepository.createHomework(
                    bookId = modal.selectedBookId,
                    subjectName = subject,
                    title = title,
                    dueDate = dueDate,
                )
                localState.update { it.copy(activeModal = StudyModal.None) }
                emitToast("Homework added", StudyToastTone.INFO)
            }
        }
    }

    private fun toggleHomework(homeworkId: String) {
        viewModelScope.launch {
            val feedback = studyRepository.toggleHomeworkCompletion(homeworkId)
            emitFeedbackToast(feedback)
        }
    }

    private fun pushHomeworkToToday(homeworkId: String, kind: TaskKind) {
        viewModelScope.launch {
            when (studyRepository.pushHomeworkToToday(homeworkId, kind)) {
                is AddTodayTaskResult.Added -> {
                    localState.update { it.copy(activeModal = StudyModal.None) }
                    emitToast("Added to Today", StudyToastTone.INFO)
                }

                is AddTodayTaskResult.SignalSlotsFull -> {
                    emitToast(
                        "Signal slots full (3/3) — push as Noise or free a slot on Today",
                        StudyToastTone.WARNING,
                    )
                }
            }
        }
    }

    private fun deleteHomework(homeworkId: String) {
        viewModelScope.launch {
            val feedback = studyRepository.deleteHomework(homeworkId)
            localState.update { it.copy(activeModal = StudyModal.None) }
            if (feedback.xpDelta < 0) {
                emitToast("${feedback.xpDelta} XP revoked", StudyToastTone.REVOKED)
            } else {
                emitToast("Homework deleted", StudyToastTone.INFO)
            }
        }
    }

    private fun openCreateExam() {
        val books = dataBundleFlow.value?.books.orEmpty()
        if (books.isEmpty()) {
            localState.update { it.copy(activeModal = StudyModal.CreateBook(autoSelectForTimer = false)) }
            emitToast("Create a book first to link your exam", StudyToastTone.INFO)
            return
        }
        val firstBook = books.first()
        val firstBookChapterIds = dataBundleFlow.value?.chapters
            ?.filter { it.bookId == firstBook.id }
            ?.map { it.id }
            ?.toSet()
            .orEmpty()
        localState.update {
            it.copy(
                activeModal = StudyModal.CreateExam(
                    selectedBookId = firstBook.id,
                    selectedChapterIds = firstBookChapterIds,
                ),
            )
        }
    }

    private fun selectExamDraftBook(bookId: String) {
        val chapterIds = dataBundleFlow.value?.chapters
            ?.filter { it.bookId == bookId }
            ?.map { it.id }
            ?.toSet()
            .orEmpty()
        updateModal<StudyModal.CreateExam> {
            it.copy(selectedBookId = bookId, selectedChapterIds = chapterIds, validationError = null)
        }
    }

    private fun submitCreateExam() {
        val modal = localState.value.activeModal as? StudyModal.CreateExam ?: return
        val title = modal.title.trim()
        val bookId = modal.selectedBookId
        if (title.isEmpty()) {
            updateModal<StudyModal.CreateExam> { it.copy(validationError = "Enter an exam title") }
            return
        }
        if (bookId == null) {
            updateModal<StudyModal.CreateExam> { it.copy(validationError = "Pick a linked book") }
            return
        }
        if (modal.selectedChapterIds.isEmpty()) {
            updateModal<StudyModal.CreateExam> { it.copy(validationError = "Select at least 1 chapter") }
            return
        }
        val examDate = modal.customExamDate ?: logicalDateFlow.value.plusDays(modal.daysFromToday.toLong())
        viewModelScope.launch {
            val editingId = modal.editingExamId
            if (editingId != null) {
                studyRepository.updateExam(
                    examId = editingId,
                    title = title,
                    examDate = examDate,
                    chapterIds = modal.selectedChapterIds.toList(),
                )
                localState.update { it.copy(activeModal = StudyModal.None) }
                emitToast("Exam updated", StudyToastTone.INFO)
            } else {
                val exam = studyRepository.createExam(
                    bookId = bookId,
                    title = title,
                    examDate = examDate,
                    chapterIds = modal.selectedChapterIds.toList(),
                )
                localState.update {
                    it.copy(
                        activeModal = StudyModal.None,
                        subView = StudySubView.ExamDetail(exam.id),
                    )
                }
                emitToast("Exam created", StudyToastTone.INFO)
            }
        }
    }

    private fun startFocusOnExam(examWithReadiness: app.promise.core.data.repository.ExamWithReadiness) {
        if (!timerController.state.value.isActiveSession) {
            val bundle = dataBundleFlow.value
            val firstIncomplete = examWithReadiness.chaptersProgress.firstOrNull { it.completedStagesCount < 3 }
                ?: examWithReadiness.chaptersProgress.firstOrNull()
            val target = if (firstIncomplete != null) {
                val chTitle = bundle?.chapters?.firstOrNull { it.id == firstIncomplete.chapterId }?.title ?: "Chapter"
                FocusTarget(
                    type = StudyTargetType.EXAM_CHAPTER,
                    id = firstIncomplete.chapterId,
                    label = "${examWithReadiness.exam.title} · $chTitle",
                    defaultOutputTag = StudyOutputTag.PRACTICE,
                )
            } else {
                val book = bundle?.books?.firstOrNull { it.id == examWithReadiness.exam.bookId }
                FocusTarget(
                    type = StudyTargetType.BOOK,
                    id = book?.id ?: examWithReadiness.exam.bookId,
                    label = book?.title ?: examWithReadiness.exam.title,
                    defaultOutputTag = StudyOutputTag.PRACTICE,
                )
            }
            timerController.selectTarget(target)
        }
        localState.update {
            it.copy(subView = StudySubView.FocusTimer, activeModal = StudyModal.None)
        }
    }

    private fun toggleExamStage(
        examId: String,
        chapterId: String,
        stage: app.promise.core.domain.model.ExamStage,
    ) {
        viewModelScope.launch {
            val feedback = studyRepository.toggleExamStage(examId, chapterId, stage)
            emitFeedbackToast(feedback)
        }
    }

    private fun confirmPushExamStageToToday() {
        val modal = localState.value.activeModal as? StudyModal.PushExamStageToToday ?: return
        viewModelScope.launch {
            when (
                studyRepository.pushExamStageToToday(
                    examId = modal.examId,
                    chapterId = modal.chapterId,
                    stage = modal.selectedStage,
                    kind = modal.selectedKind,
                )
            ) {
                is AddTodayTaskResult.Added -> {
                    localState.update { it.copy(activeModal = StudyModal.None) }
                    emitToast("Stage added to Today", StudyToastTone.INFO)
                }

                is AddTodayTaskResult.SignalSlotsFull -> {
                    emitToast(
                        "Signal slots full (3/3) — push as Noise or free a slot on Today",
                        StudyToastTone.WARNING,
                    )
                }
            }
        }
    }

    private fun submitExamScore() {
        val sv = localState.value.subView as? StudySubView.ExamScoreLogger ?: return
        viewModelScope.launch {
            val feedback = studyRepository.logExamScore(sv.examId, sv.selectedScore)
            localState.update { it.copy(subView = StudySubView.Hub, activeModal = StudyModal.None) }
            val rankUp = feedback.rankUp
            when {
                rankUp != null -> emitToast(
                    "Rank Up · ${rankUp.newRank.displayName} (+${feedback.xpDelta} XP)",
                    StudyToastTone.RANK_UP,
                )

                feedback.xpDelta > 0 -> emitToast(
                    "+${feedback.xpDelta} XP · Exam archived",
                    StudyToastTone.XP_GAIN,
                )

                else -> emitToast("Exam archived", StudyToastTone.INFO)
            }
        }
    }

    private fun deleteExam(examId: String) {
        viewModelScope.launch {
            studyRepository.deleteExam(examId)
            localState.update { it.copy(subView = StudySubView.Hub, activeModal = StudyModal.None) }
            emitToast("Exam deleted", StudyToastTone.INFO)
        }
    }

    private fun openFocusTimer() {
        val ts = timerController.state.value
        val books = dataBundleFlow.value?.books.orEmpty()
        if (ts.target == null && books.isNotEmpty()) {
            val firstBook = books.first()
            timerController.selectTarget(
                FocusTarget(
                    type = StudyTargetType.BOOK,
                    id = firstBook.id,
                    label = firstBook.title,
                    defaultOutputTag = StudyOutputTag.READING,
                ),
            )
        }
        localState.update { it.copy(subView = StudySubView.FocusTimer, activeModal = StudyModal.None) }
        if (timerController.state.value.phase == FocusTimerPhase.AWAITING_LOG) {
            openSessionLogModal(timerController.state.value.completedFocusMinutes(timerController.currentElapsedMs()))
        }
    }

    private fun startFocusTimer() {
        val currentTarget = timerController.state.value.target
        if (currentTarget == null) {
            val books = dataBundleFlow.value?.books.orEmpty()
            val homeworks = dataBundleFlow.value?.homeworks.orEmpty()
            if (books.isEmpty() && homeworks.isEmpty()) {
                localState.update { it.copy(activeModal = StudyModal.CreateBook(autoSelectForTimer = true)) }
            } else {
                localState.update { it.copy(activeModal = StudyModal.FocusTargetPicker) }
            }
            return
        }
        val started = timerController.startFocus()
        if (started) {
            nowElapsedFlow.value = timerController.currentElapsedMs()
            serviceBridge.startForegroundTimer()
        }
    }

    private fun finishFocusTimer() {
        when (val evaluation = timerController.requestFinishAndLog()) {
            is StudySessionEvaluation.Loggable -> {
                nowElapsedFlow.value = timerController.currentElapsedMs()
                serviceBridge.stopForegroundTimer()
                openSessionLogModal(evaluation.durationMinutes)
            }

            is StudySessionEvaluation.BelowMinimum -> {
                nowElapsedFlow.value = timerController.currentElapsedMs()
                emitToast(
                    "Need at least ${evaluation.minimumRequiredMinutes} min to earn XP",
                    StudyToastTone.WARNING,
                )
            }
        }
    }

    private fun openSessionLogModal(durationMinutes: Int) {
        val safeMinutes = durationMinutes.coerceAtLeast(1)
        val defaultTag = timerController.state.value.target?.defaultOutputTag ?: StudyOutputTag.READING
        val baseXp = safeMinutes * app.promise.core.domain.xp.XpEconomy.STUDY_XP_PER_MINUTE
        localState.update {
            it.copy(
                activeModal = StudyModal.SessionLog(
                    durationMinutes = safeMinutes,
                    baseXp = baseXp,
                    selectedTag = defaultTag,
                ),
            )
        }
    }

    private fun submitSessionLog(startBreakAfter: Boolean) {
        val modal = localState.value.activeModal as? StudyModal.SessionLog ?: return
        val target = timerController.state.value.target ?: return
        viewModelScope.launch {
            when (
                val res = studyRepository.logStudySession(
                    targetType = target.type,
                    targetId = target.id,
                    durationMinutes = modal.durationMinutes,
                    outputTag = modal.selectedTag,
                    note = modal.note,
                )
            ) {
                is LogStudySessionResult.Logged -> {
                    if (startBreakAfter && timerController.state.value.mode == TimerMode.POMODORO) {
                        timerController.startBreakAfterLog()
                        nowElapsedFlow.value = timerController.currentElapsedMs()
                        serviceBridge.startForegroundTimer()
                    } else {
                        timerController.resetAfterLogOrDiscard()
                        serviceBridge.stopForegroundTimer()
                    }
                    localState.update { it.copy(activeModal = StudyModal.None) }
                    emitFeedbackToast(res.feedback)
                }

                is LogStudySessionResult.BelowMinimumDuration -> {
                    emitToast(
                        "Minimum ${res.minimumRequiredMinutes} min required to log",
                        StudyToastTone.WARNING,
                    )
                }
            }
        }
    }

    private fun ensureUiTickerRunning() {
        if (uiTickerJob?.isActive == true) return
        uiTickerJob = viewModelScope.launch {
            while (isActive) {
                timerController.tick()
                nowElapsedFlow.value = timerController.currentElapsedMs()
                if (!timerController.state.value.isTicking) break
                delay(1_000L)
            }
        }
    }

    private fun stopUiTicker() {
        uiTickerJob?.cancel()
        uiTickerJob = null
    }

    private inline fun <reified M : StudyModal> updateModal(transform: (M) -> M) {
        localState.update { state ->
            val current = state.activeModal
            if (current is M) state.copy(activeModal = transform(current)) else state
        }
    }

    private fun emitFeedbackToast(feedback: GamificationFeedback) {
        val rankUp = feedback.rankUp
        when {
            rankUp != null -> emitToast(
                "Rank Up · ${rankUp.newRank.displayName} (+${feedback.xpDelta} XP)",
                StudyToastTone.RANK_UP,
            )

            feedback.xpDelta > 0 -> emitToast("+${feedback.xpDelta} XP", StudyToastTone.XP_GAIN)
            feedback.xpDelta < 0 -> emitToast("${feedback.xpDelta} XP revoked", StudyToastTone.REVOKED)
        }
    }

    private fun emitToast(message: String, tone: StudyToastTone) {
        val id = ++toastSeq
        localState.update { it.copy(toast = StudyToast(id = id, message = message, tone = tone)) }
    }
}

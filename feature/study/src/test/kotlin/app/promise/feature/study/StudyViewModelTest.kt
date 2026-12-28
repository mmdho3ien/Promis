package app.promise.feature.study

import app.promise.core.data.repository.AddTodayTaskResult
import app.promise.core.data.repository.ExamWithReadiness
import app.promise.core.data.repository.GamificationFeedback
import app.promise.core.data.repository.LogStudySessionResult
import app.promise.core.data.repository.StudyRepository
import app.promise.core.domain.model.Book
import app.promise.core.domain.model.Chapter
import app.promise.core.domain.model.Exam
import app.promise.core.domain.model.ExamChapterProgress
import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.Homework
import app.promise.core.domain.model.StudyOutputTag
import app.promise.core.domain.model.StudySession
import app.promise.core.domain.model.StudyTargetType
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.study.ExamEngine
import app.promise.core.domain.study.ExamReadinessPulse
import app.promise.core.domain.study.StudyTimerEngine
import app.promise.core.domain.time.DayClock
import app.promise.core.domain.xp.XpEconomy
import app.promise.feature.study.timer.FocusTimerController
import app.promise.feature.study.timer.FocusTimerPhase
import app.promise.feature.study.timer.FocusTimerServiceBridge
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class StudyViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val today = LocalDate.of(2026, 12, 27)
    private var fakeElapsedMs = 0L
    private lateinit var fakeRepo: FakeStudyRepository
    private lateinit var clock: DayClock
    private lateinit var timerController: FocusTimerController
    private lateinit var fakeServiceBridge: FakeFocusTimerServiceBridge

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeElapsedMs = 0L
        clock = object : DayClock {
            override fun nowInstant(): Instant = Instant.parse("2026-12-27T10:00:00Z")
            override fun zoneId(): ZoneId = ZoneId.of("UTC")
        }
        fakeRepo = FakeStudyRepository(today)
        timerController = FocusTimerController(elapsedRealtimeProvider = { fakeElapsedMs })
        fakeServiceBridge = FakeFocusTimerServiceBridge()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.createStartedVm(): StudyViewModel {
        val vm = StudyViewModel(fakeRepo, clock, timerController, fakeServiceBridge)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return vm
    }

    @Test
    fun `initial load renders clean Day-1 empty Study Hub`() = runTest {
        val vm = createStartedVm()
        val state = vm.uiState.value

        assertThat(state.isLoading).isFalse()
        assertThat(state.books).isEmpty()
        assertThat(state.homeworks).isEmpty()
        assertThat(state.upcomingExams).isEmpty()
        assertThat(state.awaitingScoreExams).isEmpty()
        assertThat(state.subView).isEqualTo(StudySubView.Hub)
    }

    @Test
    fun `creating book auto-generates chapters supports rename and delete`() = runTest {
        val vm = createStartedVm()

        vm.onIntent(StudyIntent.OpenCreateBook(autoSelectForTimer = false))
        vm.onIntent(StudyIntent.UpdateBookDraftTitle("Cell Biology"))
        vm.onIntent(StudyIntent.SelectBookDraftChapterCount(4))
        vm.onIntent(StudyIntent.SubmitCreateBook)
        advanceUntilIdle()

        val book = vm.uiState.value.books.single()
        assertThat(book.title).isEqualTo("Cell Biology")
        val chapters = vm.uiState.value.chaptersByBookId[book.id].orEmpty()
        assertThat(chapters.map { it.title }).containsExactly("Chapter 1", "Chapter 2", "Chapter 3", "Chapter 4").inOrder()

        // Rename Chapter 1
        vm.onIntent(StudyIntent.OpenBookDetail(book.id))
        vm.onIntent(StudyIntent.StartEditChapter(chapters.first()))
        vm.onIntent(StudyIntent.UpdateChapterDraftTitle("Mitosis"))
        vm.onIntent(StudyIntent.SubmitRenameChapter)
        advanceUntilIdle()
        assertThat(vm.uiState.value.chaptersByBookId[book.id]!!.first().title).isEqualTo("Mitosis")

        // Delete Book
        vm.onIntent(StudyIntent.DeleteBook(book.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.books).isEmpty()
        assertThat(vm.uiState.value.activeModal).isEqualTo(StudyModal.None)
    }

    @Test
    fun `homework create toggle +40 XP push to Today and delete revoking XP`() = runTest {
        val vm = createStartedVm()

        vm.onIntent(StudyIntent.OpenCreateHomework)
        vm.onIntent(StudyIntent.UpdateHomeworkDraftTitle("Problem Set 5"))
        vm.onIntent(StudyIntent.UpdateHomeworkDraftSubject("Linear Algebra"))
        vm.onIntent(StudyIntent.SubmitCreateHomework)
        advanceUntilIdle()

        val hw = vm.uiState.value.homeworks.single()
        vm.onIntent(StudyIntent.ToggleHomework(hw.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.homeworks.single().isCompleted).isTrue()
        assertThat(vm.uiState.value.toast?.message).isEqualTo("+40 XP")

        vm.onIntent(StudyIntent.PushHomeworkToToday(hw.id, TaskKind.NOISE))
        advanceUntilIdle()
        assertThat(fakeRepo.pushedTodayCount).isEqualTo(1)

        vm.onIntent(StudyIntent.DeleteHomework(hw.id))
        advanceUntilIdle()
        assertThat(vm.uiState.value.homeworks).isEmpty()
        assertThat(vm.uiState.value.toast?.tone).isEqualTo(StudyToastTone.REVOKED)
        assertThat(vm.uiState.value.toast?.message).contains("-40 XP")
    }

    @Test
    fun `exam creation 3-stage mastery toggle and SignalSlotsFull warning on push`() = runTest {
        val book = fakeRepo.createBookWithChapters("Physics", 0xFF5FA0FE, 2)
        val vm = createStartedVm()

        vm.onIntent(StudyIntent.OpenCreateExam)
        vm.onIntent(StudyIntent.UpdateExamDraftTitle("Physics Midterm"))
        vm.onIntent(StudyIntent.SelectExamDraftDaysUntil(5))
        vm.onIntent(StudyIntent.SubmitCreateExam)
        advanceUntilIdle()

        val examItem = vm.uiState.value.upcomingExams.single()
        assertThat(vm.uiState.value.subView).isEqualTo(StudySubView.ExamDetail(examItem.exam.id))
        val chId = examItem.chaptersProgress.first().chapterId

        // Toggle Read stage -> +40 XP
        vm.onIntent(StudyIntent.ToggleExamStage(examItem.exam.id, chId, ExamStage.READ))
        advanceUntilIdle()
        val updated = vm.uiState.value.allExamsById[examItem.exam.id]!!
        assertThat(updated.chaptersProgress.first { it.chapterId == chId }.readDone).isTrue()
        assertThat(vm.uiState.value.toast?.message).isEqualTo("+40 XP")

        // Simulate Today Signal slots full (3/3) -> shows WARNING toast
        fakeRepo.simulateSignalSlotsFull = true
        vm.onIntent(StudyIntent.OpenPushExamStage(examItem.exam.id, chId, "Chapter 1"))
        vm.onIntent(StudyIntent.ConfirmPushExamStageToToday)
        advanceUntilIdle()
        assertThat(vm.uiState.value.toast?.tone).isEqualTo(StudyToastTone.WARNING)
        assertThat(vm.uiState.value.toast?.message).contains("3/3")
    }

    @Test
    fun `past exam awaiting score archives via score logger wheel at 19_20 with +120 XP`() = runTest {
        val book = fakeRepo.createBookWithChapters("Calculus", 0xFF75E3BE, 1)
        val ch = fakeRepo.chapters.value.first()
        val pastExam = fakeRepo.createExam(book.id, "Calculus II", today.minusDays(1), listOf(ch.id))
        val vm = createStartedVm()

        assertThat(vm.uiState.value.awaitingScoreExams.map { it.exam.id }).containsExactly(pastExam.id)

        vm.onIntent(StudyIntent.OpenExamScoreLogger(pastExam.id))
        vm.onIntent(StudyIntent.SelectExamScore(19))
        vm.onIntent(StudyIntent.SubmitExamScore)
        advanceUntilIdle()

        assertThat(vm.uiState.value.subView).isEqualTo(StudySubView.Hub)
        assertThat(vm.uiState.value.awaitingScoreExams).isEmpty()
        assertThat(vm.uiState.value.archivedExams.single().exam.score).isEqualTo(19)
        assertThat(vm.uiState.value.toast?.message).contains("+120 XP")
    }

    @Test
    fun `end-to-end focus timer with 0 books quick-creates book runs 25m and logs +75 XP`() = runTest {
        val vm = createStartedVm()

        // Open Focus Timer with 0 books -> tap Start opens quick-create Book modal
        vm.onIntent(StudyIntent.OpenFocusTimer)
        vm.onIntent(StudyIntent.StartFocusTimer)
        advanceUntilIdle()

        val createModal = vm.uiState.value.activeModal as StudyModal.CreateBook
        assertThat(createModal.autoSelectForTimer).isTrue()

        vm.onIntent(StudyIntent.UpdateBookDraftTitle("Algorithms"))
        vm.onIntent(StudyIntent.SubmitCreateBook)
        advanceUntilIdle()
        assertThat(vm.uiState.value.timerState.target?.label).isEqualTo("Algorithms")

        // Start 25m Pomodoro -> foreground service bridge invoked
        vm.onIntent(StudyIntent.StartFocusTimer)
        runCurrent()
        assertThat(fakeServiceBridge.startCalls).isEqualTo(1)
        assertThat(vm.uiState.value.timerState.phase).isEqualTo(FocusTimerPhase.RUNNING)

        // Advance monotonic clock by 25 minutes -> finish -> 5-second log modal opens with +75 XP
        fakeElapsedMs += 25L * 60_000L
        vm.onIntent(StudyIntent.FinishFocusTimer)
        advanceUntilIdle()

        val logModal = vm.uiState.value.activeModal as StudyModal.SessionLog
        assertThat(logModal.durationMinutes).isEqualTo(25)
        assertThat(logModal.baseXp).isEqualTo(75)

        vm.onIntent(StudyIntent.SelectSessionLogTag(StudyOutputTag.PRACTICE))
        vm.onIntent(StudyIntent.UpdateSessionLogNote("Solved graph traversal"))
        vm.onIntent(StudyIntent.SubmitSessionLog(startBreakAfter = false))
        advanceUntilIdle()

        assertThat(vm.uiState.value.todayStudyMinutes).isEqualTo(25)
        assertThat(vm.uiState.value.timerState.phase).isEqualTo(FocusTimerPhase.IDLE)
        assertThat(fakeServiceBridge.stopCalls).isGreaterThan(0)
        assertThat(vm.uiState.value.toast?.message).isEqualTo("+75 XP")
    }
}

private class FakeFocusTimerServiceBridge : FocusTimerServiceBridge {
    var startCalls = 0
    var stopCalls = 0
    override fun startForegroundTimer() { startCalls++ }
    override fun stopForegroundTimer() { stopCalls++ }
}

private class FakeStudyRepository(private val today: LocalDate) : StudyRepository {
    val books = MutableStateFlow<List<Book>>(emptyList())
    val chapters = MutableStateFlow<List<Chapter>>(emptyList())
    val homeworks = MutableStateFlow<List<Homework>>(emptyList())
    val exams = MutableStateFlow<List<Exam>>(emptyList())
    val progress = MutableStateFlow<List<ExamChapterProgress>>(emptyList())
    val sessions = MutableStateFlow<List<StudySession>>(emptyList())

    var simulateSignalSlotsFull = false
    var pushedTodayCount = 0
    private var seq = 0

    override fun observeBooks(): Flow<List<Book>> = books
    override fun observeAllChapters(): Flow<List<Chapter>> = chapters
    override fun observeChapters(bookId: String): Flow<List<Chapter>> =
        chapters.map { list -> list.filter { it.bookId == bookId } }
    override fun observeHomeworks(): Flow<List<Homework>> = homeworks
    override fun observeExamsWithReadiness(currentLogicalDate: LocalDate): Flow<List<ExamWithReadiness>> =
        combine(exams, progress) { examList, progList ->
            val byExam = progList.groupBy { it.examId }
            examList.map { e ->
                val chs = byExam[e.id].orEmpty()
                ExamWithReadiness(e, chs, ExamEngine.calculateReadiness(e, chs, currentLogicalDate))
            }
        }
    override fun observeStudySessionsForDate(logicalDate: LocalDate): Flow<List<StudySession>> =
        sessions.map { list -> list.filter { it.logicalDate == logicalDate } }

    override suspend fun createBookWithChapters(title: String, colorHex: Long, chapterCount: Int): Book {
        val book = Book("b_${++seq}", title.trim(), colorHex, chapterCount)
        books.value = books.value + book
        chapters.value = chapters.value + ExamEngine.generateDefaultChapters(book.id, chapterCount)
        return book
    }

    override suspend fun renameChapter(chapterId: String, newTitle: String) {
        chapters.value = chapters.value.map { if (it.id == chapterId) it.copy(title = newTitle.trim()) else it }
    }

    override suspend fun deleteBook(bookId: String) {
        books.value = books.value.filterNot { it.id == bookId }
    }

    override suspend fun createHomework(bookId: String?, subjectName: String, title: String, dueDate: LocalDate?): Homework {
        val hw = Homework("hw_${++seq}", bookId, subjectName, title, dueDate, false)
        homeworks.value = homeworks.value + hw
        return hw
    }

    override suspend fun toggleHomeworkCompletion(homeworkId: String): GamificationFeedback {
        val current = homeworks.value.firstOrNull { it.id == homeworkId } ?: return GamificationFeedback.EMPTY
        val toggled = current.copy(isCompleted = !current.isCompleted)
        homeworks.value = homeworks.value.map { if (it.id == homeworkId) toggled else it }
        val delta = if (toggled.isCompleted) XpEconomy.HOMEWORK_XP else -XpEconomy.HOMEWORK_XP
        return GamificationFeedback(xpDelta = delta, newTotalXp = delta.coerceAtLeast(0))
    }

    override suspend fun deleteHomework(homeworkId: String): GamificationFeedback {
        val current = homeworks.value.firstOrNull { it.id == homeworkId } ?: return GamificationFeedback.EMPTY
        homeworks.value = homeworks.value.filterNot { it.id == homeworkId }
        return if (current.isCompleted) GamificationFeedback(xpDelta = -XpEconomy.HOMEWORK_XP, newTotalXp = 0)
        else GamificationFeedback.EMPTY
    }

    override suspend fun pushHomeworkToToday(homeworkId: String, kind: TaskKind): AddTodayTaskResult {
        if (kind == TaskKind.SIGNAL && simulateSignalSlotsFull) {
            return AddTodayTaskResult.SignalSlotsFull(3, 3)
        }
        pushedTodayCount++
        return AddTodayTaskResult.Added(TodayTask("td_${++seq}", today, "HW", kind))
    }

    override suspend fun createExam(bookId: String, title: String, examDate: LocalDate, chapterIds: List<String>): Exam {
        val exam = Exam("ex_${++seq}", bookId, title.trim(), examDate)
        exams.value = exams.value + exam
        progress.value = progress.value + chapterIds.map { ExamChapterProgress(exam.id, it) }
        return exam
    }

    override suspend fun toggleExamStage(examId: String, chapterId: String, stage: ExamStage): GamificationFeedback {
        val current = progress.value.firstOrNull { it.examId == examId && it.chapterId == chapterId }
            ?: return GamificationFeedback.EMPTY
        val nowDone = !current.isStageDone(stage)
        progress.value = progress.value.map {
            if (it.examId == examId && it.chapterId == chapterId) it.withStage(stage, nowDone) else it
        }
        val delta = if (nowDone) XpEconomy.EXAM_STAGE_XP else -XpEconomy.EXAM_STAGE_XP
        return GamificationFeedback(xpDelta = delta, newTotalXp = delta.coerceAtLeast(0))
    }

    override suspend fun pushExamStageToToday(examId: String, chapterId: String, stage: ExamStage, kind: TaskKind): AddTodayTaskResult {
        if (kind == TaskKind.SIGNAL && simulateSignalSlotsFull) {
            return AddTodayTaskResult.SignalSlotsFull(3, 3)
        }
        pushedTodayCount++
        return AddTodayTaskResult.Added(TodayTask("td_${++seq}", today, "Stage", kind))
    }

    override suspend fun logExamScore(examId: String, score: Int): GamificationFeedback {
        val exam = exams.value.firstOrNull { it.id == examId } ?: return GamificationFeedback.EMPTY
        val closure = ExamEngine.logScoreAndArchive(exam, score)
        exams.value = exams.value.map { if (it.id == examId) closure.archivedExam else it }
        return GamificationFeedback(xpDelta = closure.closureXp, newTotalXp = closure.closureXp)
    }

    override suspend fun deleteExam(examId: String) {
        exams.value = exams.value.filterNot { it.id == examId }
    }

    override suspend fun logStudySession(
        targetType: StudyTargetType,
        targetId: String,
        durationMinutes: Int,
        outputTag: StudyOutputTag,
        note: String?,
    ): LogStudySessionResult {
        val eval = StudyTimerEngine.evaluateSessionMinutes(durationMinutes)
        if (eval is app.promise.core.domain.study.StudySessionEvaluation.BelowMinimum) {
            return LogStudySessionResult.BelowMinimumDuration(eval.durationMinutes, eval.minimumRequiredMinutes)
        }
        val loggable = eval as app.promise.core.domain.study.StudySessionEvaluation.Loggable
        val s = StudySession("ss_${++seq}", today, targetType, targetId, loggable.durationMinutes, outputTag, note, 1L)
        sessions.value = sessions.value + s
        return LogStudySessionResult.Logged(s, GamificationFeedback(xpDelta = loggable.baseXp, newTotalXp = loggable.baseXp))
    }
}

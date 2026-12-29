package app.promise.feature.study

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.component.PromiseBookTile
import app.promise.core.designsystem.component.PromiseBottomScrollFade
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseDestructiveButton
import app.promise.core.designsystem.component.PromiseDrumWheelPicker
import app.promise.core.designsystem.component.PromiseInfoRow
import app.promise.core.designsystem.component.PromiseOptionPill
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseSegmentedPair
import app.promise.core.designsystem.component.PromiseSheetHeader
import app.promise.core.designsystem.component.PromiseSheetModal
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.PromiseTextField
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.PromiseLayout
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.model.Book
import app.promise.core.domain.model.Chapter
import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.Homework
import app.promise.core.domain.model.StudyOutputTag
import app.promise.core.domain.model.StudyTargetType
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TimerMode
import app.promise.core.domain.xp.XpEconomy
import app.promise.feature.study.timer.FocusTarget
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val SHORT_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

@Composable
internal fun StudyModalHost(
    state: StudyUiState,
    onIntent: (StudyIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val modal = state.activeModal
    var lastModal by remember { mutableStateOf<StudyModal>(StudyModal.None) }
    val shown = if (modal != StudyModal.None) modal else lastModal
    SideEffect {
        if (modal != StudyModal.None) lastModal = modal
    }

    PromiseSheetModal(
        visible = modal != StudyModal.None,
        onDismiss = { onIntent(StudyIntent.DismissModal) },
        modifier = modifier,
    ) {
        when (val active = shown) {
            StudyModal.None -> Unit
            StudyModal.BooksManager -> BooksManagerSheetContent(
                books = state.books,
                onIntent = onIntent,
            )
            is StudyModal.CreateBook -> CreateBookSheetContent(modal = active, onIntent = onIntent)
            is StudyModal.BookDetail -> {
                val book = state.bookById(active.bookId)
                if (book != null) {
                    BookDetailSheetContent(
                        book = book,
                        chapters = state.chaptersByBookId[book.id].orEmpty(),
                        modal = active,
                        onIntent = onIntent,
                    )
                }
            }

            is StudyModal.CreateHomework -> CreateHomeworkSheetContent(
                modal = active,
                books = state.books,
                logicalDate = state.logicalDate,
                onIntent = onIntent,
            )

            is StudyModal.HomeworkActions -> HomeworkActionsSheetContent(
                homework = active.homework,
                onIntent = onIntent,
            )

            is StudyModal.CreateExam -> CreateExamSheetContent(
                modal = active,
                state = state,
                onIntent = onIntent,
            )

            is StudyModal.PushExamStageToToday -> PushExamStageSheetContent(
                modal = active,
                onIntent = onIntent,
            )

            StudyModal.FocusTargetPicker -> FocusTargetPickerSheetContent(
                state = state,
                onIntent = onIntent,
            )

            is StudyModal.PomodoroSettings -> PomodoroSettingsSheetContent(
                modal = active,
                onIntent = onIntent,
            )

            is StudyModal.SessionLog -> SessionLogSheetContent(
                modal = active,
                timerMode = state.timerState.mode,
                targetLabel = state.timerState.target?.label ?: "Study Session",
                onIntent = onIntent,
            )
        }
    }
}

@Composable
private fun ColumnScope.BooksManagerSheetContent(
    books: List<Book>,
    onIntent: (StudyIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val scrollState = rememberScrollState()

    PromiseSheetHeader(
        title = if (books.isEmpty()) "Books" else "Books (${books.size})",
        onClose = { onIntent(StudyIntent.DismissModal) },
    )
    Spacer(Modifier.height(14.dp))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap),
        ) {
            if (books.isEmpty()) {
                PromiseBookTile(
                    title = "Add your first book",
                    subtitle = "Auto-creates chapters",
                    fillColor = colors.mintSoft,
                    onClick = { onIntent(StudyIntent.OpenCreateBook(autoSelectForTimer = false)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(88.dp),
                )
            } else {
                books.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap),
                    ) {
                        pair.forEach { book ->
                            PromiseBookTile(
                                title = book.title,
                                subtitle = "${book.chapterCount} ${if (book.chapterCount == 1) "chapter" else "chapters"}",
                                fillColor = Color(book.colorHex),
                                onClick = { onIntent(StudyIntent.OpenBookDetail(book.id)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        PromiseBottomScrollFade(
            visible = scrollState.canScrollForward,
            fadeColor = colors.drawerPanel,
            height = 36.dp,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    Spacer(Modifier.height(14.dp))
    PromisePrimaryButton(
        text = "Add Book",
        onClick = { onIntent(StudyIntent.OpenCreateBook(autoSelectForTimer = false)) },
        trailingIcon = {
            PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.inkNight, size = 20.dp)
        },
    )
}

@Composable
private fun ColumnScope.CreateBookSheetContent(
    modal: StudyModal.CreateBook,
    onIntent: (StudyIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val chapterValues = remember { (1..40).toList() }

    PromiseSheetHeader(
        title = if (modal.autoSelectForTimer) "Quick-Create Book" else "New Book",
        onClose = { onIntent(StudyIntent.DismissModal) },
        leadingIcon = if (modal.fromBooksManager) {
            {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .semantics { contentDescription = "Back to books" }
                        .clickable(role = Role.Button) { onIntent(StudyIntent.OpenBooksManager) },
                    contentAlignment = Alignment.Center,
                ) {
                    PromiseMinimalIcon(icon = MinimalIcon.Back, tint = colors.paper, size = 21.dp)
                }
            }
        } else {
            null
        },
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(10.dp))

        PromiseTextField(
            value = modal.title,
            onValueChange = { onIntent(StudyIntent.UpdateBookDraftTitle(it)) },
            placeholder = "e.g. Cell Biology, Linear Algebra",
            isError = modal.validationError != null,
            onImeAction = { onIntent(StudyIntent.SubmitCreateBook) },
        )
        if (modal.validationError != null) {
            Spacer(Modifier.height(6.dp))
            PromiseText(text = modal.validationError, style = type.meta, color = colors.rose)
        }

        Spacer(Modifier.height(16.dp))
        PromiseText(text = "Color tile", style = type.sectionLabel, color = colors.textSecondary)
        Spacer(Modifier.height(8.dp))
        // 6 swatches in 48dp touch containers using SpaceBetween so 360dp viewports never clip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            STUDY_BOOK_PALETTE.forEach { hex ->
                val selected = hex == modal.colorHex
                Box(
                    modifier = Modifier
                        .size(PromiseLayout.minTouch)
                        .clickable(role = Role.Button) { onIntent(StudyIntent.SelectBookDraftColor(hex)) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .then(
                                if (selected) {
                                    Modifier.border(2.5.dp, colors.paper, CircleShape)
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(hex)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                PromiseMinimalIcon(icon = MinimalIcon.Check, tint = colors.inkNight, size = 17.dp)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PromiseText(text = "Chapters", style = type.sectionLabel, color = colors.textSecondary)
            PromiseText(
                text = "Auto-creates Chapter 1..${modal.chapterCount}",
                style = type.meta,
                color = colors.violet,
            )
        }
        Spacer(Modifier.height(8.dp))
        PromiseDrumWheelPicker(
            values = chapterValues,
            selectedValue = modal.chapterCount.coerceIn(1, 40),
            onValueSelected = { onIntent(StudyIntent.SelectBookDraftChapterCount(it)) },
            visibleSideCount = 1,
            itemHeight = 60.dp,
        )

        Spacer(Modifier.height(16.dp))
    }

    PromisePrimaryButton(
        text = "Create Book",
        onClick = { onIntent(StudyIntent.SubmitCreateBook) },
    )
}

@Composable
private fun ColumnScope.BookDetailSheetContent(
    book: Book,
    chapters: List<Chapter>,
    modal: StudyModal.BookDetail,
    onIntent: (StudyIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    var confirmDeleteArmed by remember(book.id) { mutableStateOf(false) }

    LaunchedEffect(confirmDeleteArmed) {
        if (confirmDeleteArmed) {
            delay(4_000L)
            confirmDeleteArmed = false
        }
    }

    val scrollState = rememberScrollState()

    PromiseSheetHeader(
        title = book.title,
        onClose = { onIntent(StudyIntent.DismissModal) },
        leadingIcon = if (modal.fromBooksManager) {
            {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .semantics { contentDescription = "Back to books" }
                        .clickable(role = Role.Button) { onIntent(StudyIntent.OpenBooksManager) },
                    contentAlignment = Alignment.Center,
                ) {
                    PromiseMinimalIcon(icon = MinimalIcon.Back, tint = colors.paper, size = 21.dp)
                }
            }
        } else {
            null
        },
    )
    PromiseText(
        text = "${chapters.size} ${if (chapters.size == 1) "chapter" else "chapters"}",
        style = type.body,
        color = colors.textSecondary,
    )
    Spacer(Modifier.height(14.dp))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            chapters.forEach { chapter ->
                val isEditing = modal.editingChapterId == chapter.id
                if (isEditing) {
                    PromiseOutlinedCard(contentPadding = PaddingValues(14.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PromiseTextField(
                                value = modal.editingChapterTitle,
                                onValueChange = { onIntent(StudyIntent.UpdateChapterDraftTitle(it)) },
                                placeholder = "Chapter title",
                                onImeAction = { onIntent(StudyIntent.SubmitRenameChapter) },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PromiseSecondaryButton(
                                    text = "Save",
                                    onClick = { onIntent(StudyIntent.SubmitRenameChapter) },
                                )
                                PromiseSecondaryButton(
                                    text = "Cancel",
                                    onClick = { onIntent(StudyIntent.CancelEditChapter) },
                                )
                            }
                        }
                    }
                } else {
                    PromiseInfoRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 56.dp)
                            .clickable(role = Role.Button) { onIntent(StudyIntent.StartEditChapter(chapter)) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PromiseText(
                                text = chapter.index.toString(),
                                style = type.stat,
                                color = colors.textSecondary,
                            )
                            PromiseText(
                                text = chapter.title,
                                style = type.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            PromiseMinimalIcon(icon = MinimalIcon.Pencil, tint = colors.textSecondary, size = 18.dp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        PromiseBottomScrollFade(
            visible = scrollState.canScrollForward,
            fadeColor = colors.drawerPanel,
            height = 36.dp,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    Spacer(Modifier.height(16.dp))
    PromisePrimaryButton(
        text = "Start Focus on Book",
        onClick = {
            onIntent(
                StudyIntent.FocusOnTarget(
                    FocusTarget(
                        type = StudyTargetType.BOOK,
                        id = book.id,
                        label = book.title,
                        defaultOutputTag = StudyOutputTag.READING,
                    ),
                ),
            )
        },
        trailingIcon = { PromiseFlatBoltIcon(color = colors.xpBlue, size = 20.dp) },
    )
    Spacer(Modifier.height(14.dp))
    PromiseDestructiveButton(
        text = if (confirmDeleteArmed) "Tap again to delete" else "Delete Book",
        onClick = {
            if (confirmDeleteArmed) {
                confirmDeleteArmed = false
                onIntent(StudyIntent.DeleteBook(book.id))
            } else {
                confirmDeleteArmed = true
            }
        },
    )
}

@Composable
private fun ColumnScope.CreateHomeworkSheetContent(
    modal: StudyModal.CreateHomework,
    books: List<Book>,
    logicalDate: LocalDate,
    onIntent: (StudyIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val dueOptions: List<Pair<String, Int?>> = listOf(
        "Today" to 0,
        "Tomorrow" to 1,
        "+3d" to 3,
        "+7d" to 7,
        "None" to null,
    )

    PromiseSheetHeader(title = "New Homework", onClose = { onIntent(StudyIntent.DismissModal) })

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(14.dp))

        PromiseTextField(
            value = modal.title,
            onValueChange = { onIntent(StudyIntent.UpdateHomeworkDraftTitle(it)) },
            placeholder = "e.g. Problem Set 5",
            isError = modal.validationError != null,
            onImeAction = { onIntent(StudyIntent.SubmitCreateHomework) },
        )
        if (modal.validationError != null) {
            Spacer(Modifier.height(6.dp))
            PromiseText(text = modal.validationError, style = type.meta, color = colors.rose)
        }

        if (books.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            PromiseText(text = "Link to book (optional)", style = type.sectionLabel, color = colors.textSecondary)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                books.forEach { book ->
                    val selected = modal.selectedBookId == book.id
                    PromiseOptionPill(
                        label = book.title,
                        selected = selected,
                        onClick = {
                            onIntent(StudyIntent.SelectHomeworkDraftBook(if (selected) null else book.id))
                        },
                    )
                }
            }
        }

        // Only ask for manual Subject when no Book is selected
        if (modal.selectedBookId == null) {
            Spacer(Modifier.height(12.dp))
            PromiseTextField(
                value = modal.subjectName,
                onValueChange = { onIntent(StudyIntent.UpdateHomeworkDraftSubject(it)) },
                placeholder = "Subject (optional)",
                onImeAction = { onIntent(StudyIntent.SubmitCreateHomework) },
            )
        }

        Spacer(Modifier.height(14.dp))
        val dueLabel = modal.dueInDays?.let { logicalDate.plusDays(it.toLong()).format(SHORT_DATE_FORMAT) } ?: "No deadline"
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PromiseText(text = "Due date", style = type.sectionLabel, color = colors.textSecondary)
            PromiseText(text = dueLabel, style = type.meta, color = colors.violet)
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            dueOptions.forEach { (label, days) ->
                PromiseOptionPill(
                    label = label,
                    selected = modal.dueInDays == days,
                    onClick = { onIntent(StudyIntent.SelectHomeworkDraftDueInDays(days)) },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    PromisePrimaryButton(
        text = "Add Homework",
        onClick = { onIntent(StudyIntent.SubmitCreateHomework) },
    )
}

@Composable
private fun HomeworkActionsSheetContent(
    homework: Homework,
    onIntent: (StudyIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    var confirmDeleteArmed by remember(homework.id) { mutableStateOf(false) }

    LaunchedEffect(confirmDeleteArmed) {
        if (confirmDeleteArmed) {
            delay(4_000L)
            confirmDeleteArmed = false
        }
    }

    PromiseSheetHeader(title = homework.title, onClose = { onIntent(StudyIntent.DismissModal) })
    PromiseText(
        text = buildString {
            append(homework.subjectName)
            homework.dueDate?.let { append(" · Due ${it.format(SHORT_DATE_FORMAT)}") }
            if (homework.isCompleted) append(" · Completed")
        },
        style = type.body,
        color = colors.textSecondary,
    )
    Spacer(Modifier.height(16.dp))

    PromiseOutlinedCard(
        onClick = {
            onIntent(StudyIntent.ToggleHomework(homework.id))
            onIntent(StudyIntent.DismissModal)
        },
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseText(
                text = if (homework.isCompleted) {
                    "Undo completion (-${XpEconomy.HOMEWORK_XP} XP)"
                } else {
                    "Mark complete (+${XpEconomy.HOMEWORK_XP} XP)"
                },
                style = type.title,
                modifier = Modifier.weight(1f),
            )
            PromiseCompletionRing(checked = homework.isCompleted)
        }
    }
    Spacer(Modifier.height(PromiseLayout.cardGap))

    PromiseOutlinedCard(
        onClick = { onIntent(StudyIntent.PushHomeworkToToday(homework.id, TaskKind.NOISE)) },
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.violet, size = 22.dp)
            PromiseText(text = "+ Today (Noise)", style = type.title, modifier = Modifier.weight(1f))
        }
    }
    Spacer(Modifier.height(PromiseLayout.cardGap))

    PromiseOutlinedCard(
        onClick = { onIntent(StudyIntent.PushHomeworkToToday(homework.id, TaskKind.SIGNAL)) },
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseStickerIcon(icon = StickerIcon.Bolt, accentColor = colors.streakOrange, size = 24.dp)
            PromiseText(text = "+ Today (Signal)", style = type.title, modifier = Modifier.weight(1f))
        }
    }
    Spacer(Modifier.height(PromiseLayout.cardGap))

    PromiseOutlinedCard(
        onClick = {
            onIntent(
                StudyIntent.FocusOnTarget(
                    FocusTarget(
                        type = StudyTargetType.HOMEWORK,
                        id = homework.id,
                        label = homework.title,
                        defaultOutputTag = StudyOutputTag.HOMEWORK,
                    ),
                ),
            )
        },
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseStickerIcon(icon = StickerIcon.Clock, accentColor = colors.xpBlue, size = 24.dp)
            PromiseText(text = "Focus on this homework", style = type.title, modifier = Modifier.weight(1f))
        }
    }

    Spacer(Modifier.height(16.dp))
    PromiseDestructiveButton(
        text = if (confirmDeleteArmed) "Tap again to delete" else "Delete Homework",
        onClick = {
            if (confirmDeleteArmed) {
                confirmDeleteArmed = false
                onIntent(StudyIntent.DeleteHomework(homework.id))
            } else {
                confirmDeleteArmed = true
            }
        },
    )
}

/**
 * Clean 2-step exam wizard (eliminating nested vertical scroll):
 * Step 1: Select linked Book & Chapters.
 * Step 2: Enter Exam title & pick exam date.
 */
@Composable
private fun ColumnScope.CreateExamSheetContent(
    modal: StudyModal.CreateExam,
    state: StudyUiState,
    onIntent: (StudyIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val dayValues = remember { (0..90).toList() }
    val selectedBookChapters = state.chaptersByBookId[modal.selectedBookId].orEmpty()
    val resolvedDate = state.logicalDate.plusDays(modal.daysFromToday.toLong())
    var step by remember { mutableIntStateOf(1) }

    PromiseSheetHeader(
        title = if (step == 1) "New Exam · 1/2" else "New Exam · 2/2",
        onClose = { onIntent(StudyIntent.DismissModal) },
    )

    if (step == 1) {
        Spacer(Modifier.height(14.dp))
        PromiseText(text = "Linked book", style = type.sectionLabel, color = colors.textSecondary)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.books.forEach { book ->
                PromiseOptionPill(
                    label = book.title,
                    selected = modal.selectedBookId == book.id,
                    onClick = { onIntent(StudyIntent.SelectExamDraftBook(book.id)) },
                )
            }
        }

        if (selectedBookChapters.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PromiseText(
                    text = "Chapters (${modal.selectedChapterIds.size}/${selectedBookChapters.size})",
                    style = type.sectionLabel,
                    color = colors.textSecondary,
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = PromiseLayout.minTouch)
                        .clickable(role = Role.Button) { onIntent(StudyIntent.SelectAllExamDraftChapters) },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    PromiseText(
                        text = "Select all",
                        style = type.meta,
                        color = colors.violet,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                selectedBookChapters.forEach { ch ->
                    val checked = ch.id in modal.selectedChapterIds
                    PromiseOutlinedCard(
                        onClick = { onIntent(StudyIntent.ToggleExamDraftChapter(ch.id)) },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PromiseText(
                                text = ch.title,
                                style = type.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            PromiseCompletionRing(checked = checked)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        PromisePrimaryButton(
            text = "Next · Exam Date",
            enabled = modal.selectedBookId != null && modal.selectedChapterIds.isNotEmpty(),
            onClick = { step = 2 },
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(14.dp))
            PromiseTextField(
                value = modal.title,
                onValueChange = { onIntent(StudyIntent.UpdateExamDraftTitle(it)) },
                placeholder = "e.g. Cell Biology Midterm",
                isError = modal.validationError != null,
                onImeAction = { onIntent(StudyIntent.SubmitCreateExam) },
            )
            if (modal.validationError != null) {
                Spacer(Modifier.height(6.dp))
                PromiseText(text = modal.validationError, style = type.meta, color = colors.rose)
            }

            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PromiseText(text = "Days until exam", style = type.sectionLabel, color = colors.textSecondary)
                PromiseText(
                    text = if (modal.daysFromToday == 0) "Today (${resolvedDate.format(SHORT_DATE_FORMAT)})"
                    else resolvedDate.format(SHORT_DATE_FORMAT),
                    style = type.meta,
                    color = colors.violet,
                )
            }
            Spacer(Modifier.height(8.dp))
            PromiseDrumWheelPicker(
                values = dayValues,
                selectedValue = modal.daysFromToday.coerceIn(0, 90),
                onValueSelected = { onIntent(StudyIntent.SelectExamDraftDaysUntil(it)) },
                visibleSideCount = 1,
                itemHeight = 60.dp,
                valueFormatter = { if (it == 0) "0d" else "${it}d" },
            )
            Spacer(Modifier.height(16.dp))
        }

        PromisePrimaryButton(
            text = "Create Exam",
            onClick = { onIntent(StudyIntent.SubmitCreateExam) },
        )
        Spacer(Modifier.height(8.dp))
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            PromiseSecondaryButton(
                text = "Back to Chapters",
                onClick = { step = 1 },
            )
        }
    }
}

@Composable
private fun PushExamStageSheetContent(
    modal: StudyModal.PushExamStageToToday,
    onIntent: (StudyIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography

    PromiseSheetHeader(
        title = "Add to Today",
        onClose = { onIntent(StudyIntent.DismissModal) },
    )
    PromiseText(text = modal.chapterTitle, style = type.body, color = colors.textSecondary)
    Spacer(Modifier.height(14.dp))

    PromiseText(text = "Stage", style = type.sectionLabel, color = colors.textSecondary)
    Spacer(Modifier.height(6.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ExamStage.entries.forEach { stage ->
            val label = stage.name.lowercase().replaceFirstChar { it.uppercase() }
            PromiseOptionPill(
                label = label,
                selected = modal.selectedStage == stage,
                onClick = { onIntent(StudyIntent.SelectPushStage(stage)) },
                modifier = Modifier.weight(1f),
            )
        }
    }

    Spacer(Modifier.height(14.dp))
    PromiseText(text = "Today slot type", style = type.sectionLabel, color = colors.textSecondary)
    Spacer(Modifier.height(8.dp))
    PromiseSegmentedPair(
        leftLabel = "Signal",
        rightLabel = "Noise",
        isLeftSelected = modal.selectedKind == TaskKind.SIGNAL,
        onSelectLeft = { onIntent(StudyIntent.SelectPushStageKind(TaskKind.SIGNAL)) },
        onSelectRight = { onIntent(StudyIntent.SelectPushStageKind(TaskKind.NOISE)) },
        leftLeading = {
            PromiseStickerIcon(icon = StickerIcon.Bolt, accentColor = colors.streakOrange, size = 20.dp)
        },
    )

    Spacer(Modifier.height(18.dp))
    PromisePrimaryButton(
        text = "Push to Today",
        onClick = { onIntent(StudyIntent.ConfirmPushExamStageToToday) },
    )
}

@Composable
private fun ColumnScope.FocusTargetPickerSheetContent(
    state: StudyUiState,
    onIntent: (StudyIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val scrollState = rememberScrollState()
    val currentId = state.timerState.target?.id
    val pendingHomeworks = state.homeworks.filter { !it.isCompleted }

    PromiseSheetHeader(title = "Study Target", onClose = { onIntent(StudyIntent.DismissModal) })
    Spacer(Modifier.height(12.dp))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.books.isNotEmpty()) {
                PromiseText(text = "Books", style = type.sectionLabel, color = colors.textSecondary)
                state.books.forEach { book ->
                    TargetOptionCard(
                        icon = StickerIcon.Book,
                        iconColor = Color(book.colorHex),
                        title = book.title,
                        subtitle = "${book.chapterCount} chapters",
                        selected = currentId == book.id,
                        onClick = {
                            onIntent(
                                StudyIntent.SelectFocusTarget(
                                    FocusTarget(StudyTargetType.BOOK, book.id, book.title, StudyOutputTag.READING),
                                ),
                            )
                        },
                    )
                }
            }

            if (pendingHomeworks.isNotEmpty()) {
                PromiseText(text = "Homework", style = type.sectionLabel, color = colors.textSecondary)
                pendingHomeworks.forEach { hw ->
                    TargetOptionCard(
                        icon = StickerIcon.Doc,
                        iconColor = colors.bubblegum,
                        title = hw.title,
                        subtitle = hw.subjectName,
                        selected = currentId == hw.id,
                        onClick = {
                            onIntent(
                                StudyIntent.SelectFocusTarget(
                                    FocusTarget(StudyTargetType.HOMEWORK, hw.id, hw.title, StudyOutputTag.HOMEWORK),
                                ),
                            )
                        },
                    )
                }
            }

            if (state.upcomingExams.isNotEmpty()) {
                PromiseText(text = "Exam Chapters", style = type.sectionLabel, color = colors.textSecondary)
                state.upcomingExams.forEach { examItem ->
                    examItem.chaptersProgress.forEach { chProg ->
                        val chTitle = state.chapterById(chProg.chapterId)?.title ?: "Chapter"
                        TargetOptionCard(
                            icon = StickerIcon.Cap,
                            iconColor = colors.mint,
                            title = chTitle,
                            subtitle = "${examItem.exam.title} · ${chProg.completedStagesCount}/3 stages",
                            selected = currentId == chProg.chapterId,
                            onClick = {
                                onIntent(
                                    StudyIntent.SelectFocusTarget(
                                        FocusTarget(
                                            type = StudyTargetType.EXAM_CHAPTER,
                                            id = chProg.chapterId,
                                            label = "${examItem.exam.title} · $chTitle",
                                            defaultOutputTag = StudyOutputTag.PRACTICE,
                                        ),
                                    ),
                                )
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        PromiseBottomScrollFade(
            visible = scrollState.canScrollForward,
            fadeColor = colors.drawerPanel,
            height = 36.dp,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    Spacer(Modifier.height(14.dp))
    PromisePrimaryButton(
        text = "Quick-Create Book",
        onClick = { onIntent(StudyIntent.OpenCreateBook(autoSelectForTimer = true)) },
        trailingIcon = {
            PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.inkNight, size = 20.dp)
        },
    )
}

@Composable
private fun TargetOptionCard(
    icon: StickerIcon,
    iconColor: Color,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    PromiseOutlinedCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PromiseStickerIcon(icon = icon, accentColor = iconColor, size = 26.dp)
            Column(modifier = Modifier.weight(1f)) {
                PromiseText(
                    text = title,
                    style = PromiseTheme.typography.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PromiseText(
                    text = subtitle,
                    style = PromiseTheme.typography.meta,
                    color = PromiseTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PromiseCompletionRing(checked = selected)
        }
    }
}

@Composable
private fun PomodoroSettingsSheetContent(
    modal: StudyModal.PomodoroSettings,
    onIntent: (StudyIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val workValues = remember { (5..120 step 5).toList() }
    val breakValues = remember { (1..30).toList() }

    PromiseSheetHeader(title = "Pomodoro durations", onClose = { onIntent(StudyIntent.DismissModal) })
    Spacer(Modifier.height(10.dp))

    // Side-by-side wheels with 120dp highlight boxes keep sheet compact & ergonomic
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PromiseText(text = "Focus", style = type.sectionLabel, color = colors.violet)
            Spacer(Modifier.height(6.dp))
            PromiseDrumWheelPicker(
                values = workValues,
                selectedValue = modal.workMinutes.coerceIn(5, 120),
                onValueSelected = { onIntent(StudyIntent.SelectPomodoroWorkMinutes(it)) },
                visibleSideCount = 1,
                highlightWidth = 120.dp,
                itemHeight = 60.dp,
                valueFormatter = { "${it}m" },
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PromiseText(text = "Break", style = type.sectionLabel, color = colors.mint)
            Spacer(Modifier.height(6.dp))
            PromiseDrumWheelPicker(
                values = breakValues,
                selectedValue = modal.breakMinutes.coerceIn(1, 30),
                onValueSelected = { onIntent(StudyIntent.SelectPomodoroBreakMinutes(it)) },
                visibleSideCount = 1,
                highlightWidth = 120.dp,
                itemHeight = 60.dp,
                valueFormatter = { "${it}m" },
            )
        }
    }

    Spacer(Modifier.height(16.dp))
    PromisePrimaryButton(
        text = "Save (${modal.workMinutes} / ${modal.breakMinutes}m)",
        onClick = { onIntent(StudyIntent.ConfirmPomodoroSettings) },
    )
}

@Composable
private fun SessionLogSheetContent(
    modal: StudyModal.SessionLog,
    timerMode: TimerMode,
    targetLabel: String,
    onIntent: (StudyIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography

    PromiseSheetHeader(
        title = "Log Focus Session",
        onClose = { onIntent(StudyIntent.DismissModal) },
    )
    Spacer(Modifier.height(6.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PromiseStickerIcon(icon = StickerIcon.Bolt, accentColor = colors.xpBlue, size = 38.dp)
        Column(modifier = Modifier.weight(1f)) {
            PromiseText(
                text = "+${modal.baseXp} XP",
                style = type.display,
                color = colors.xpBlue,
            )
            PromiseText(
                text = "${modal.durationMinutes} min · $targetLabel",
                style = type.body,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    Spacer(Modifier.height(16.dp))
    PromiseText(text = "Output tag", style = type.sectionLabel, color = colors.textSecondary)
    Spacer(Modifier.height(6.dp))

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StudyOutputTag.entries.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { tag ->
                    val label = tag.name.lowercase().replaceFirstChar { it.uppercase() }
                    PromiseOptionPill(
                        label = label,
                        selected = modal.selectedTag == tag,
                        onClick = { onIntent(StudyIntent.SelectSessionLogTag(tag)) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    PromiseTextField(
        value = modal.note,
        onValueChange = { onIntent(StudyIntent.UpdateSessionLogNote(it)) },
        placeholder = "Quick 1-line note (optional)",
        onImeAction = { onIntent(StudyIntent.SubmitSessionLog(startBreakAfter = false)) },
    )

    Spacer(Modifier.height(16.dp))
    PromisePrimaryButton(
        text = "Save Session (+${modal.baseXp} XP)",
        onClick = { onIntent(StudyIntent.SubmitSessionLog(startBreakAfter = false)) },
    )
    if (timerMode == TimerMode.POMODORO) {
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            PromiseSecondaryButton(
                text = "Save & Start Break",
                onClick = { onIntent(StudyIntent.SubmitSessionLog(startBreakAfter = true)) },
            )
        }
    }
}

package app.promise.feature.study

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.core.data.repository.ExamWithReadiness
import app.promise.core.designsystem.component.PromiseBottomScrollFade
import app.promise.core.designsystem.component.PromiseChip
import app.promise.core.designsystem.component.PromiseCompactPrimaryButton
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseFeedbackPill
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseSectionHeader
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.PromiseToastHost
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.sound.PromiseSoundCue
import app.promise.core.designsystem.theme.PromiseLayout
import app.promise.core.designsystem.theme.PromiseLedge
import app.promise.core.designsystem.theme.PromiseShapes
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.model.Homework
import app.promise.core.domain.study.ExamReadinessPulse
import app.promise.feature.study.timer.FocusTimerPhase
import app.promise.feature.study.timer.formatTimerSeconds
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val HOMEWORK_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

@Composable
fun StudyRoute(
    openFocusTimerRequestId: Int = 0,
    openBooksRequestId: Int = 0,
    onFocusTimerVisibilityChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: StudyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.subView) {
        onFocusTimerVisibilityChanged(state.subView == StudySubView.FocusTimer)
    }

    DisposableEffect(Unit) {
        onDispose { onFocusTimerVisibilityChanged(false) }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.onIntent(StudyIntent.RefreshDate)
        onPauseOrDispose {}
    }

    // Allow Today's Focus button and Drawer quick action to open Focus Timer seamlessly
    LaunchedEffect(openFocusTimerRequestId) {
        if (openFocusTimerRequestId > 0) {
            viewModel.onIntent(StudyIntent.OpenFocusTimer)
        }
    }

    // Allow Drawer "Books" option to open Books bottom sheet seamlessly
    LaunchedEffect(openBooksRequestId) {
        if (openBooksRequestId > 0) {
            viewModel.onIntent(StudyIntent.OpenBooksManager)
        }
    }

    // PRD v1.3 §5: Back closes active modal first, then returns from ExamDetail/Score/Timer to Study Hub
    BackHandler(enabled = state.activeModal != StudyModal.None || state.subView != StudySubView.Hub) {
        viewModel.onIntent(StudyIntent.HandleBack)
    }

    LaunchedEffect(state.toast?.id) {
        if (state.toast != null) {
            delay(2_400L)
            viewModel.onIntent(StudyIntent.DismissToast)
        }
    }

    StudyScreen(
        state = state,
        onIntent = viewModel::onIntent,
        modifier = modifier,
    )
}

@Composable
fun StudyScreen(
    state: StudyUiState,
    onIntent: (StudyIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors

    Box(modifier = modifier.fillMaxSize()) {
        when (val sub = state.subView) {
            StudySubView.Hub -> StudyHubContent(state = state, onIntent = onIntent)

            is StudySubView.ExamDetail -> {
                val examItem = state.allExamsById[sub.examId]
                if (examItem != null) {
                    ExamDetailScreen(
                        examWithReadiness = examItem,
                        state = state,
                        onIntent = onIntent,
                    )
                } else {
                    StudyHubContent(state = state, onIntent = onIntent)
                }
            }

            is StudySubView.ExamScoreLogger -> {
                val examItem = state.allExamsById[sub.examId]
                if (examItem != null) {
                    ExamScoreLoggerScreen(
                        examWithReadiness = examItem,
                        selectedScore = sub.selectedScore,
                        onIntent = onIntent,
                    )
                } else {
                    StudyHubContent(state = state, onIntent = onIntent)
                }
            }

            StudySubView.FocusTimer -> FocusTimerScreen(state = state, onIntent = onIntent)
        }

        // Transient XP / Rank-Up / Warning Pill
        PromiseToastHost(
            toast = state.toast,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 84.dp),
        ) { toast ->
            val accent = when (toast.tone) {
                StudyToastTone.XP_GAIN -> colors.xpBlue
                StudyToastTone.RANK_UP -> colors.sun
                StudyToastTone.REVOKED -> colors.rose
                StudyToastTone.WARNING -> colors.streakOrange
                StudyToastTone.INFO -> colors.paper
            }
            PromiseFeedbackPill(
                text = toast.message,
                accentColor = accent,
                leadingIcon = when (toast.tone) {
                    StudyToastTone.XP_GAIN, StudyToastTone.REVOKED -> {
                        { PromiseFlatBoltIcon(color = accent, size = 18.dp) }
                    }

                    StudyToastTone.RANK_UP -> {
                        { PromiseStickerIcon(StickerIcon.Crown, colors.sun, size = 20.dp) }
                    }

                    StudyToastTone.WARNING -> {
                        { PromiseStickerIcon(StickerIcon.Flame, colors.streakOrange, size = 18.dp) }
                    }

                    StudyToastTone.INFO -> null
                },
            )
        }

        StudyModalHost(state = state, onIntent = onIntent)
    }
}

@Composable
private fun StudyHubContent(
    state: StudyUiState,
    onIntent: (StudyIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val timer = state.timerState
    val scrollState = rememberScrollState()
    var showCompletedHomeworks by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header: Display title on left, calm Slate Raised Books manager button on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(PromiseLayout.topBarHeight)
                .padding(horizontal = PromiseLayout.screenMargin),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PromiseText(text = "Study", style = type.display)
            PromiseCompactPrimaryButton(
                text = if (state.books.isEmpty()) "Books" else "Books (${state.books.size})",
                onClick = { onIntent(StudyIntent.OpenBooksManager) },
                leadingIcon = {
                    PromiseMinimalIcon(
                        icon = MinimalIcon.Book,
                        tint = colors.paper,
                        size = 15.dp,
                    )
                },
            )
        }

        if (state.isLoading) {
            StudyLoadingSkeleton(modifier = Modifier.weight(1f))
        } else {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = PromiseLayout.maxContentWidth)
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = PromiseLayout.screenMargin, vertical = 8.dp),
                ) {
                    // Priority callout banners: Active Focus Timer first, then at most 1 Awaiting Score card
                    val hasActiveTimer = timer.isActiveSession
                    val firstAwaiting = state.awaitingScoreExams.firstOrNull()
                    val extraAwaitingCount = (state.awaitingScoreExams.size - 1).coerceAtLeast(0)

                    if (hasActiveTimer) {
                        val isDone = timer.phase == FocusTimerPhase.AWAITING_LOG
                        val label = when {
                            isDone -> "Session complete"
                            timer.isInBreak -> "Break · ${formatTimerSeconds(timer.displayedSeconds(state.nowElapsedMs))}"
                            else -> "Focusing · ${formatTimerSeconds(timer.displayedSeconds(state.nowElapsedMs))}"
                        }
                        PromisePromoCard(
                            onClick = { onIntent(StudyIntent.OpenFocusTimer) },
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                PromiseStickerIcon(
                                    icon = StickerIcon.Clock,
                                    accentColor = if (isDone) colors.sun else colors.xpBlue,
                                    size = 38.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    PromiseText(text = label, style = type.title, maxLines = 1)
                                    PromiseText(
                                        text = timer.target?.label ?: "Focus Session",
                                        style = type.body,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                PromiseSecondaryButton(
                                    text = if (isDone) "Log" else "Open",
                                    onClick = { onIntent(StudyIntent.OpenFocusTimer) },
                                )
                            }
                        }
                    }

                    if (firstAwaiting != null) {
                        if (hasActiveTimer) Spacer(Modifier.height(PromiseLayout.cardGap))
                        PromisePromoCard(
                            onClick = { onIntent(StudyIntent.OpenExamScoreLogger(firstAwaiting.exam.id)) },
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                PromiseStickerIcon(
                                    icon = StickerIcon.Cap,
                                    accentColor = colors.violetIcon,
                                    size = 38.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    PromiseText(
                                        text = firstAwaiting.exam.title,
                                        style = type.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    PromiseText(
                                        text = if (extraAwaitingCount > 0) {
                                            "Log score (1–20) · +$extraAwaitingCount more"
                                        } else {
                                            "Log final score (1–20)"
                                        },
                                        style = type.body,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                PromiseSecondaryButton(
                                    text = "Grade",
                                    onClick = { onIntent(StudyIntent.OpenExamScoreLogger(firstAwaiting.exam.id)) },
                                )
                            }
                        }
                    }

                    if (hasActiveTimer || firstAwaiting != null) {
                        Spacer(Modifier.height(PromiseLayout.sectionGap))
                    } else {
                        Spacer(Modifier.height(6.dp))
                    }

                    // Interactive History Chips: Study Log (notes & sessions) + Archived Exams (1–20 scores)
                    if (state.recentSessions.isNotEmpty() || state.archivedExams.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (state.recentSessions.isNotEmpty()) {
                                val logLabel = if (state.todayStudyMinutes > 0) {
                                    "Today ${state.todayStudyMinutes}m · Log"
                                } else {
                                    "Study Log (${state.recentSessions.size})"
                                }
                                PromiseChip(
                                    label = logLabel,
                                    onClick = { onIntent(StudyIntent.OpenStudyLog) },
                                    leadingIcon = {
                                        PromiseStickerIcon(StickerIcon.Clock, colors.xpBlue, size = 20.dp)
                                    },
                                    trailingIcon = {
                                        PromiseMinimalIcon(MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 15.dp)
                                    },
                                )
                            }
                            if (state.archivedExams.isNotEmpty()) {
                                val avgScore = state.archivedExams.mapNotNull { it.exam.score }
                                    .takeIf { it.isNotEmpty() }
                                    ?.average()
                                val archiveLabel = if (avgScore != null) {
                                    "Archived (${state.archivedExams.size}) · ${"%.1f".format(avgScore)}/20"
                                } else {
                                    "Archived (${state.archivedExams.size})"
                                }
                                PromiseChip(
                                    label = archiveLabel,
                                    onClick = { onIntent(StudyIntent.OpenArchivedExams) },
                                    leadingIcon = {
                                        PromiseStickerIcon(StickerIcon.Cap, colors.mint, size = 20.dp)
                                    },
                                    trailingIcon = {
                                        PromiseMinimalIcon(MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 15.dp)
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(PromiseLayout.sectionGap))
                    }

                    // Exams
                    PromiseSectionHeader(
                        title = "Exams",
                        countLabel = state.upcomingExams.size.takeIf { it > 0 }?.toString(),
                        actionLabel = "+ Exam",
                        onActionClick = { onIntent(StudyIntent.OpenCreateExam) },
                    )
                    Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))

                    if (state.upcomingExams.isEmpty()) {
                        PromiseOutlinedCard(onClick = { onIntent(StudyIntent.OpenCreateExam) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                PromiseStickerIcon(icon = StickerIcon.Cap, accentColor = colors.mint, size = 30.dp)
                                PromiseText(
                                    text = "No upcoming exams",
                                    style = type.title,
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                                PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.textSecondary, size = 20.dp)
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
                            state.upcomingExams.forEach { examItem ->
                                UpcomingExamCard(
                                    examWithReadiness = examItem,
                                    onClick = { onIntent(StudyIntent.OpenExamDetail(examItem.exam.id)) },
                                )
                            }
                        }
                    }

                    // Homework
                    Spacer(Modifier.height(PromiseLayout.sectionGap))
                    val pendingHomeworks = state.homeworks.filter { !it.isCompleted }
                    val completedHomeworks = state.homeworks.filter { it.isCompleted }
                    PromiseSectionHeader(
                        title = "Homework",
                        countLabel = pendingHomeworks.size.takeIf { it > 0 }?.toString(),
                        actionLabel = "+ Add",
                        onActionClick = { onIntent(StudyIntent.OpenCreateHomework) },
                    )
                    Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))

                    if (state.homeworks.isEmpty()) {
                        PromiseOutlinedCard(onClick = { onIntent(StudyIntent.OpenCreateHomework) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                PromiseStickerIcon(icon = StickerIcon.Doc, accentColor = colors.bubblegum, size = 30.dp)
                                PromiseText(
                                    text = "No homework",
                                    style = type.title,
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                                PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.textSecondary, size = 20.dp)
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
                            pendingHomeworks.forEach { hw ->
                                HomeworkCard(
                                    homework = hw,
                                    logicalDate = state.logicalDate,
                                    onToggle = { onIntent(StudyIntent.ToggleHomework(hw.id)) },
                                    onOpenActions = { onIntent(StudyIntent.OpenHomeworkActions(hw)) },
                                )
                            }

                            if (completedHomeworks.isNotEmpty()) {
                                val effectiveExpanded = showCompletedHomeworks || pendingHomeworks.isEmpty()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = if (pendingHomeworks.isNotEmpty()) 6.dp else 0.dp)
                                        .clickable(role = Role.Button) {
                                            showCompletedHomeworks = !effectiveExpanded
                                        }
                                        .padding(horizontal = 4.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    PromiseText(
                                        text = "Completed (${completedHomeworks.size})",
                                        style = type.sectionLabel,
                                        color = colors.textSecondary,
                                    )
                                    PromiseText(
                                        text = if (effectiveExpanded) "Hide" else "Show",
                                        style = type.meta,
                                        color = colors.violet,
                                    )
                                }

                                if (effectiveExpanded) {
                                    completedHomeworks.forEach { hw ->
                                        HomeworkCard(
                                            homework = hw,
                                            logicalDate = state.logicalDate,
                                            onToggle = { onIntent(StudyIntent.ToggleHomework(hw.id)) },
                                            onOpenActions = { onIntent(StudyIntent.OpenHomeworkActions(hw)) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                }

                PromiseBottomScrollFade(
                    visible = scrollState.canScrollForward,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            // Primary Focus Timer launcher at bottom of Study Hub
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PromiseLayout.screenMargin, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                val ctaLabel = when {
                    timer.phase == FocusTimerPhase.AWAITING_LOG -> "Log Focus Session"
                    timer.isActiveSession -> "Open Timer · ${formatTimerSeconds(timer.displayedSeconds(state.nowElapsedMs))}"
                    else -> "Start Focus"
                }
                PromisePrimaryButton(
                    text = ctaLabel,
                    onClick = { onIntent(StudyIntent.OpenFocusTimer) },
                    trailingIcon = { PromiseFlatBoltIcon(color = colors.xpBlue, size = 20.dp) },
                    modifier = Modifier.widthIn(max = PromiseLayout.maxContentWidth),
                )
            }
        }
    }
}

@Composable
private fun UpcomingExamCard(
    examWithReadiness: ExamWithReadiness,
    onClick: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val readiness = examWithReadiness.readiness
    val totalStages = examWithReadiness.chaptersProgress.size * 3
    val completedStages = examWithReadiness.chaptersProgress.sumOf { it.completedStagesCount }
    val progress = if (totalStages > 0) completedStages.toFloat() / totalStages.toFloat() else 0f

    val barColor = when (readiness) {
        is ExamReadinessPulse.CramRisk -> colors.rose
        is ExamReadinessPulse.Ahead -> colors.xpBlue
        else -> colors.mint
    }

    PromiseOutlinedCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseStickerIcon(icon = StickerIcon.Cap, accentColor = colors.mint, size = 32.dp)
            Column(modifier = Modifier.weight(1f)) {
                PromiseText(
                    text = examWithReadiness.exam.title,
                    style = type.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PromiseText(
                    text = formatReadinessSubtitle(readiness),
                    style = type.body,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                PromiseProgressBar(progress = progress, fillColor = barColor, height = 6.dp)
            }
            PromiseMinimalIcon(icon = MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 20.dp)
        }
    }
}

@Composable
private fun HomeworkCard(
    homework: Homework,
    logicalDate: LocalDate,
    onToggle: () -> Unit,
    onOpenActions: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val soundEnabled = PromiseTheme.soundEffectsEnabled
    val soundPlayer = PromiseTheme.soundPlayer
    val done = homework.isCompleted
    val isOverdue = !done && homework.dueDate != null && homework.dueDate!!.isBefore(logicalDate)

    PromiseOutlinedCard(
        onClick = onOpenActions,
        onLongClick = onOpenActions,
        contentPadding = PaddingValues(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseStickerIcon(
                icon = StickerIcon.Doc,
                accentColor = if (done) colors.textTertiary else colors.bubblegum,
                size = 30.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                PromiseText(
                    text = homework.title,
                    style = type.title,
                    color = if (done) colors.textTertiary else colors.paper,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PromiseText(
                    text = buildString {
                        append(homework.subjectName)
                        homework.dueDate?.let { due ->
                            if (isOverdue) {
                                append(" · Overdue (${due.format(HOMEWORK_DATE_FORMAT)})")
                            } else {
                                append(" · Due ${due.format(HOMEWORK_DATE_FORMAT)}")
                            }
                        }
                    },
                    style = type.body,
                    color = when {
                        done -> colors.textTertiary
                        isOverdue -> colors.rose
                        else -> colors.textSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(PromiseLayout.minTouch)
                    .semantics {
                        contentDescription = if (done) {
                            "Mark ${homework.title} incomplete"
                        } else {
                            "Complete ${homework.title}"
                        }
                    }
                    .clickable(role = Role.Checkbox) {
                        if (!done && soundEnabled) {
                            soundPlayer.play(PromiseSoundCue.TASK_COMPLETE)
                        }
                        onToggle()
                    },
                contentAlignment = Alignment.Center,
            ) {
                PromiseCompletionRing(checked = done)
            }
        }
    }
}

@Composable
private fun StudyLoadingSkeleton(modifier: Modifier = Modifier) {
    val colors = PromiseTheme.colors
    Column(
        modifier = modifier.padding(horizontal = PromiseLayout.screenMargin, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(PromiseShapes.card)
                .background(colors.inkNight)
                .border(PromiseLedge.stroke, colors.slateRaised, PromiseShapes.card),
        )
        repeat(3) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .clip(PromiseShapes.card)
                    .background(colors.inkNight)
                    .border(PromiseLedge.stroke, colors.slateRaised, PromiseShapes.card),
            )
        }
    }
}

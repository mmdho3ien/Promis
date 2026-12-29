package app.promise.feature.study

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.core.data.repository.ExamWithReadiness
import app.promise.core.designsystem.component.PromiseBottomScrollFade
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

    Column(modifier = Modifier.fillMaxSize()) {
        // Header: Display title on left, white tactile Books manager button on right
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
                        tint = colors.inkNight,
                        size = 15.dp,
                    )
                },
            )
        }

        if (state.isLoading) {
            StudyLoadingSkeleton(modifier = Modifier.weight(1f))
        } else {
            Box(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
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

                    if (state.archivedExams.isNotEmpty() || state.todayStudyMinutes > 0) {
                        Spacer(Modifier.height(10.dp))
                        val metaLine = buildList {
                            if (state.todayStudyMinutes > 0) add("Today ${state.todayStudyMinutes}m")
                            if (state.archivedExams.isNotEmpty()) {
                                add("${state.archivedExams.size} archived")
                            }
                        }.joinToString(" · ")
                        PromiseText(
                            text = metaLine,
                            style = type.meta,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }

                    // Homework
                    Spacer(Modifier.height(PromiseLayout.sectionGap))
                    val pendingHwCount = state.homeworks.count { !it.isCompleted }
                    PromiseSectionHeader(
                        title = "Homework",
                        countLabel = pendingHwCount.takeIf { it > 0 }?.toString(),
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
                            state.homeworks.forEach { hw ->
                                HomeworkCard(
                                    homework = hw,
                                    onToggle = { onIntent(StudyIntent.ToggleHomework(hw.id)) },
                                    onLongPress = { onIntent(StudyIntent.OpenHomeworkActions(hw)) },
                                )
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
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val soundEnabled = PromiseTheme.soundEffectsEnabled
    val soundPlayer = PromiseTheme.soundPlayer
    val done = homework.isCompleted

    PromiseOutlinedCard(
        onClick = {
            if (!done && soundEnabled) {
                soundPlayer.play(PromiseSoundCue.TASK_COMPLETE)
            }
            onToggle()
        },
        onLongClick = onLongPress,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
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
                        homework.dueDate?.let { append(" · Due ${it.format(HOMEWORK_DATE_FORMAT)}") }
                    },
                    style = type.body,
                    color = if (done) colors.textTertiary else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PromiseCompletionRing(checked = done)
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

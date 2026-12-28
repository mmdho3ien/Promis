package app.promise.feature.study

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.core.data.repository.ExamWithReadiness
import app.promise.core.designsystem.component.PromiseBookTile
import app.promise.core.designsystem.component.PromiseChip
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseFeedbackPill
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.sound.PromiseSoundCue
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.model.Homework
import app.promise.core.domain.model.TimerMode
import app.promise.core.domain.study.ExamReadinessPulse
import app.promise.core.domain.xp.XpEconomy
import app.promise.feature.study.timer.FocusTimerPhase
import app.promise.feature.study.timer.formatTimerSeconds
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter

private val HOMEWORK_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

@Composable
fun StudyRoute(
    openFocusTimerRequestId: Int = 0,
    modifier: Modifier = Modifier,
    viewModel: StudyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleResumeEffect(Unit) {
        viewModel.onIntent(StudyIntent.RefreshDate)
        onPauseOrDispose {}
    }

    LaunchedEffect(openFocusTimerRequestId) {
        if (openFocusTimerRequestId > 0) {
            viewModel.onIntent(StudyIntent.OpenFocusTimer)
        }
    }

    BackHandler(enabled = state.hasActiveOverlay) {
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
        when (val sv = state.subView) {
            StudySubView.Hub -> StudyHubContent(state = state, onIntent = onIntent)

            is StudySubView.ExamDetail -> {
                val examItem = state.allExamsById[sv.examId]
                if (examItem != null) {
                    ExamDetailScreen(examWithReadiness = examItem, state = state, onIntent = onIntent)
                } else {
                    StudyHubContent(state = state, onIntent = onIntent)
                }
            }

            is StudySubView.ExamScoreLogger -> {
                val examItem = state.allExamsById[sv.examId]
                if (examItem != null) {
                    ExamScoreLoggerScreen(
                        examWithReadiness = examItem,
                        selectedScore = sv.selectedScore,
                        onIntent = onIntent,
                    )
                } else {
                    StudyHubContent(state = state, onIntent = onIntent)
                }
            }

            StudySubView.FocusTimer -> FocusTimerScreen(state = state, onIntent = onIntent)
        }

        // Transient XP / Rank-Up / Warning Pill
        AnimatedVisibility(
            visible = state.toast != null,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(150)),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 80.dp),
        ) {
            state.toast?.let { toast ->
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
    val timerChipLabel = if (timer.isActiveSession) {
        formatTimerSeconds(timer.displayedSeconds(state.nowElapsedMs))
    } else if (timer.mode == TimerMode.POMODORO) {
        "${timer.pomodoroWorkMinutes}:00"
    } else {
        "Timer"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PromiseText(text = "Study", style = type.display)
            PromiseChip(
                label = timerChipLabel,
                onClick = { onIntent(StudyIntent.OpenFocusTimer) },
                leadingIcon = {
                    PromiseStickerIcon(
                        icon = StickerIcon.Clock,
                        accentColor = if (timer.isTicking) colors.streakOrange else colors.xpBlue,
                        size = 22.dp,
                    )
                },
            )
        }

        if (state.isLoading) {
            StudyLoadingSkeleton(modifier = Modifier.weight(1f))
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                // Top callout banner: Awaiting Score takes priority (Style Board 02 · Study)
                if (state.awaitingScoreExams.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.awaitingScoreExams.forEach { awaiting ->
                            PromisePromoCard(contentPadding = PaddingValues(16.dp)) {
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
                                            text = awaiting.exam.title,
                                            style = type.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        PromiseText(
                                            text = "Log your 1–20 score",
                                            style = type.body,
                                            color = colors.textSecondary,
                                        )
                                    }
                                    PromiseSecondaryButton(
                                        text = "Grade",
                                        onClick = { onIntent(StudyIntent.OpenExamScoreLogger(awaiting.exam.id)) },
                                    )
                                }
                            }
                        }
                    }
                } else if (timer.isActiveSession) {
                    val isDone = timer.phase == FocusTimerPhase.AWAITING_LOG
                    val label = if (isDone) {
                        "Session complete · Log XP"
                    } else if (timer.isInBreak) {
                        "Break · ${formatTimerSeconds(timer.displayedSeconds(state.nowElapsedMs))}"
                    } else {
                        "Focusing · ${formatTimerSeconds(timer.displayedSeconds(state.nowElapsedMs))}"
                    }
                    PromisePromoCard(contentPadding = PaddingValues(16.dp)) {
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
                                    text = timer.target?.label ?: "Study Session",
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
                } else if (state.books.isEmpty()) {
                    PromisePromoCard(contentPadding = PaddingValues(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            PromiseStickerIcon(icon = StickerIcon.Cap, accentColor = colors.violetIcon, size = 38.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                PromiseText(text = "Focus Timer Ready", style = type.title)
                                PromiseText(
                                    text = "Add your first book to track sessions",
                                    style = type.body,
                                    color = colors.textSecondary,
                                )
                            }
                            PromiseSecondaryButton(
                                text = "Start",
                                onClick = { onIntent(StudyIntent.OpenFocusTimer) },
                            )
                        }
                    }
                }

                // Upcoming Exams
                Spacer(Modifier.height(24.dp))
                StudySectionRow(
                    title = "Upcoming Exams",
                    trailing = "+ New",
                    onTrailingClick = { onIntent(StudyIntent.OpenCreateExam) },
                )
                Spacer(Modifier.height(10.dp))

                if (state.upcomingExams.isEmpty()) {
                    PromiseOutlinedCard(onClick = { onIntent(StudyIntent.OpenCreateExam) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            PromiseStickerIcon(icon = StickerIcon.Flask, accentColor = colors.mint, size = 32.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                PromiseText(text = "Create your first 3-stage exam", style = type.title)
                                PromiseText(
                                    text = "Read · Practice · Review mastery",
                                    style = type.body,
                                    color = colors.textSecondary,
                                )
                                Spacer(Modifier.height(8.dp))
                                PromiseProgressBar(progress = 0f, fillColor = colors.mint, height = 6.dp)
                            }
                            PromiseMinimalIcon(icon = MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 20.dp)
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.upcomingExams.forEach { examItem ->
                            UpcomingExamCard(
                                examWithReadiness = examItem,
                                onClick = { onIntent(StudyIntent.OpenExamDetail(examItem.exam.id)) },
                            )
                        }
                    }
                }

                if (state.archivedExams.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    PromiseText(
                        text = "${state.archivedExams.size} archived ${if (state.archivedExams.size == 1) "exam" else "exams"} · Today studied ${state.todayStudyMinutes}m",
                        style = type.meta,
                        color = colors.textTertiary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                // Homework
                Spacer(Modifier.height(26.dp))
                StudySectionRow(
                    title = "Homework",
                    trailing = "+ Add",
                    onTrailingClick = { onIntent(StudyIntent.OpenCreateHomework) },
                )
                Spacer(Modifier.height(10.dp))

                if (state.homeworks.isEmpty()) {
                    PromiseOutlinedCard(onClick = { onIntent(StudyIntent.OpenCreateHomework) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            PromiseStickerIcon(icon = StickerIcon.Doc, accentColor = colors.bubblegum, size = 30.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                PromiseText(text = "No homework queued", style = type.title)
                                PromiseText(
                                    text = "Quick-add assignments (+${XpEconomy.HOMEWORK_XP} XP)",
                                    style = type.body,
                                    color = colors.textSecondary,
                                )
                            }
                            PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.violet, size = 22.dp)
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.homeworks.forEach { hw ->
                            HomeworkCard(
                                homework = hw,
                                onToggle = { onIntent(StudyIntent.ToggleHomework(hw.id)) },
                                onLongPress = { onIntent(StudyIntent.OpenHomeworkActions(hw)) },
                            )
                        }
                    }
                }

                // Books (Solid Color-Block 2-column grid matching Style Board 02 · Study)
                Spacer(Modifier.height(26.dp))
                StudySectionRow(
                    title = "Books",
                    trailing = if (state.books.isEmpty()) "+ Add" else "${state.books.size} ${if (state.books.size == 1) "book" else "books"} · + Add",
                    onTrailingClick = { onIntent(StudyIntent.OpenCreateBook(autoSelectForTimer = false)) },
                )
                Spacer(Modifier.height(10.dp))

                if (state.books.isEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PromiseBookTile(
                            title = "+ Add Book",
                            subtitle = "Auto chapters",
                            fillColor = colors.mintSoft,
                            onClick = { onIntent(StudyIntent.OpenCreateBook(autoSelectForTimer = false)) },
                            modifier = Modifier.weight(1f),
                        )
                        PromiseBookTile(
                            title = "+ Homework",
                            subtitle = "${XpEconomy.HOMEWORK_XP} XP flat",
                            fillColor = colors.xpBlue,
                            onClick = { onIntent(StudyIntent.OpenCreateHomework) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.books.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                pair.forEach { book ->
                                    PromiseBookTile(
                                        title = book.title,
                                        subtitle = "${book.chapterCount} chapters",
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
                }

                Spacer(Modifier.height(18.dp))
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
    val sticker = if (readiness is ExamReadinessPulse.Ahead) StickerIcon.Math else StickerIcon.Flask

    PromiseOutlinedCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseStickerIcon(icon = sticker, accentColor = barColor, size = 32.dp)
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
                        append(" · +${XpEconomy.HOMEWORK_XP} XP")
                    },
                    style = type.body,
                    color = if (done) colors.iconInactive else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PromiseCompletionRing(checked = done)
        }
    }
}

@Composable
private fun StudySectionRow(
    title: String,
    trailing: String,
    onTrailingClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        PromiseText(
            text = title,
            style = PromiseTheme.typography.sectionLabel,
            color = PromiseTheme.colors.textSecondary,
        )
        PromiseText(
            text = trailing,
            style = PromiseTheme.typography.meta,
            color = PromiseTheme.colors.violet,
            modifier = Modifier.clickable(onClick = onTrailingClick),
        )
    }
}

@Composable
private fun StudyLoadingSkeleton(modifier: Modifier = Modifier) {
    val slate = PromiseTheme.colors.slateRaised
    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(slate.copy(alpha = 0.55f)),
        )
        repeat(3) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(slate.copy(alpha = 0.35f)),
            )
        }
    }
}

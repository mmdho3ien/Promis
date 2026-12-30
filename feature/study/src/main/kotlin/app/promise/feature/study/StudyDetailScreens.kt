package app.promise.feature.study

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.promise.core.data.repository.ExamWithReadiness
import app.promise.core.designsystem.component.PromiseBottomScrollFade
import app.promise.core.designsystem.component.PromiseDrumWheelPicker
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseSectionHeader
import app.promise.core.designsystem.component.PromiseSheetHeader
import app.promise.core.designsystem.component.PromiseSheetModal
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.PromiseTopBar
import app.promise.core.designsystem.component.TactileLedgeBox
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.sound.PromiseSoundCue
import app.promise.core.designsystem.theme.PromiseLayout
import app.promise.core.designsystem.theme.PromiseLedge
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.designsystem.theme.solidBlockLedge
import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.StudyOutputTag
import app.promise.core.domain.model.StudyTargetType
import app.promise.core.domain.study.ExamReadinessPulse
import app.promise.core.domain.xp.XpEconomy
import app.promise.feature.study.timer.FocusTarget
import kotlinx.coroutines.delay

private data class ChapterActionTarget(
    val chapterId: String,
    val chapterTitle: String,
)

@Composable
internal fun ExamDetailScreen(
    examWithReadiness: ExamWithReadiness,
    state: StudyUiState,
    onIntent: (StudyIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val soundEnabled = PromiseTheme.soundEffectsEnabled
    val soundPlayer = PromiseTheme.soundPlayer
    val scrollState = rememberScrollState()
    val exam = examWithReadiness.exam
    val readiness = examWithReadiness.readiness
    val chaptersProgress = examWithReadiness.chaptersProgress

    val totalStages = chaptersProgress.size * 3
    val completedStages = chaptersProgress.sumOf { it.completedStagesCount }
    val masteryFraction = if (totalStages > 0) completedStages.toFloat() / totalStages.toFloat() else 0f

    val pulseSubtitle = formatReadinessSubtitle(readiness)
    val pulseColor = when (readiness) {
        is ExamReadinessPulse.CramRisk -> colors.rose
        is ExamReadinessPulse.AwaitingScore -> colors.sun
        is ExamReadinessPulse.DailyPace -> colors.mint
        is ExamReadinessPulse.Ahead -> colors.xpBlue
        is ExamReadinessPulse.Archived -> colors.mint
    }
    val linkedBook = state.bookById(exam.bookId)

    var confirmDeleteArmed by remember(exam.id) { mutableStateOf(false) }
    var activeChapterAction by remember { mutableStateOf<ChapterActionTarget?>(null) }

    LaunchedEffect(confirmDeleteArmed) {
        if (confirmDeleteArmed) {
            delay(4_000L)
            confirmDeleteArmed = false
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            PromiseTopBar(
                title = exam.title,
                onBack = { onIntent(StudyIntent.ReturnToHub) },
                trailingSlot = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!exam.isArchived && !confirmDeleteArmed) {
                            Box(
                                modifier = Modifier
                                    .size(PromiseLayout.minTouch)
                                    .semantics { contentDescription = "Edit exam" }
                                    .clickable(role = Role.Button) {
                                        onIntent(StudyIntent.OpenEditExam(examWithReadiness))
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                PromiseMinimalIcon(icon = MinimalIcon.Pencil, tint = colors.paper, size = 20.dp)
                            }
                        }
                        if (confirmDeleteArmed) {
                            TactileLedgeBox(
                                fillColor = colors.rose,
                                ledgeColor = colors.rose.solidBlockLedge(),
                                cornerRadius = 999.dp,
                                ledgeHeight = PromiseLedge.compact,
                                onClick = {
                                    confirmDeleteArmed = false
                                    onIntent(StudyIntent.DeleteExam(exam.id))
                                },
                                contentAlignment = Alignment.Center,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                PromiseText(
                                    text = "Delete?",
                                    style = type.meta,
                                    color = colors.inkNight,
                                    maxLines = 1,
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(PromiseLayout.minTouch)
                                    .semantics { contentDescription = "Delete exam" }
                                    .clickable(role = Role.Button) { confirmDeleteArmed = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                PromiseMinimalIcon(icon = MinimalIcon.Trash, tint = colors.textSecondary, size = 21.dp)
                            }
                        }
                    }
                },
            )

            Box(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = PromiseLayout.screenMargin, vertical = 8.dp),
                ) {
                    PromisePromoCard(contentPadding = PaddingValues(20.dp)) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                PromiseStickerIcon(
                                    icon = StickerIcon.Cap,
                                    accentColor = if (exam.isArchived) colors.mint else colors.violetIcon,
                                    size = 42.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    PromiseText(
                                        text = if (exam.isArchived) {
                                            "Score ${exam.score ?: 0}/20 · $completedStages/$totalStages stages"
                                        } else {
                                            "$completedStages / $totalStages stages"
                                        },
                                        style = type.headline,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    PromiseText(
                                        text = buildString {
                                            linkedBook?.let { append("${it.title} · ") }
                                            append(pulseSubtitle)
                                        },
                                        style = type.body,
                                        color = colors.textSecondary,
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            PromiseProgressBar(
                                progress = masteryFraction,
                                fillColor = pulseColor,
                                trackColor = colors.inkNight,
                                height = 10.dp,
                            )
                        }
                    }

                    Spacer(Modifier.height(PromiseLayout.sectionGap))
                    PromiseSectionHeader(
                        title = "Chapters",
                        countLabel = "${chaptersProgress.size}",
                    )
                    Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))

                // Clean 2-row chapter card (P0-7): Title + x/3 on top; 3 tactile 44dp stage pills below;
                // tapping the title opens Focus / + Today actions without crowding 360dp layouts.
                Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
                    chaptersProgress.forEach { chProg ->
                        val chTitle = state.chapterById(chProg.chapterId)?.title ?: "Chapter"
                        PromiseOutlinedCard(contentPadding = PaddingValues(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (!exam.isArchived) {
                                                Modifier.clickable(role = Role.Button) {
                                                    activeChapterAction = ChapterActionTarget(
                                                        chapterId = chProg.chapterId,
                                                        chapterTitle = chTitle,
                                                    )
                                                }
                                            } else {
                                                Modifier
                                            },
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    PromiseText(
                                        text = chTitle,
                                        style = type.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    PromiseText(
                                        text = "${chProg.completedStagesCount}/3",
                                        style = type.meta,
                                        color = if (chProg.completedStagesCount == 3) colors.mint else colors.textSecondary,
                                    )
                                    if (!exam.isArchived) {
                                        PromiseMinimalIcon(
                                            icon = MinimalIcon.ChevronRight,
                                            tint = colors.textSecondary,
                                            size = 18.dp,
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ExamStage.entries.forEach { stage ->
                                        val done = chProg.isStageDone(stage)
                                        val label = stage.name.lowercase().replaceFirstChar { it.uppercase() }
                                        TactileLedgeBox(
                                            fillColor = if (done) colors.violet else colors.slateRaised,
                                            ledgeColor = if (done) colors.violet.solidBlockLedge() else colors.slateLedge,
                                            cornerRadius = 999.dp,
                                            ledgeHeight = PromiseLedge.compact,
                                            enabled = !exam.isArchived,
                                            onClick = {
                                                if (!done && soundEnabled) {
                                                    soundPlayer.play(PromiseSoundCue.TASK_COMPLETE)
                                                }
                                                onIntent(StudyIntent.ToggleExamStage(exam.id, chProg.chapterId, stage))
                                            },
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp),
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                if (done) {
                                                    PromiseMinimalIcon(
                                                        icon = MinimalIcon.Check,
                                                        tint = colors.inkNight,
                                                        size = 14.dp,
                                                    )
                                                }
                                                PromiseText(
                                                    text = label,
                                                    style = type.meta,
                                                    color = if (done) colors.inkNight else colors.paper,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PromiseLayout.screenMargin, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    exam.isArchived -> {
                        PromiseSecondaryButton(
                            text = "Back to Study",
                            onClick = { onIntent(StudyIntent.ReturnToHub) },
                        )
                    }

                    readiness is ExamReadinessPulse.AwaitingScore -> {
                        PromisePrimaryButton(
                            text = "Log Final Score (1–20)",
                            onClick = { onIntent(StudyIntent.OpenExamScoreLogger(exam.id)) },
                        )
                    }

                    else -> {
                        PromisePrimaryButton(
                            text = "Start Study Focus",
                            onClick = { onIntent(StudyIntent.StartFocusOnExam(examWithReadiness)) },
                            trailingIcon = { PromiseFlatBoltIcon(color = colors.xpBlue, size = 21.dp) },
                        )
                    }
                }
            }
        }

        // Chapter quick-actions sheet (Focus Timer & + Today)
        var lastAction by remember { mutableStateOf<ChapterActionTarget?>(null) }
        val shownAction = activeChapterAction ?: lastAction
        if (activeChapterAction != null) {
            lastAction = activeChapterAction
        }

        PromiseSheetModal(
            visible = activeChapterAction != null,
            onDismiss = { activeChapterAction = null },
        ) {
            shownAction?.let { target ->
                PromiseSheetHeader(
                    title = target.chapterTitle,
                    onClose = { activeChapterAction = null },
                )
                PromiseText(
                    text = exam.title,
                    style = type.body,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(16.dp))
                PromiseOutlinedCard(
                    onClick = {
                        activeChapterAction = null
                        onIntent(
                            StudyIntent.FocusOnTarget(
                                FocusTarget(
                                    type = StudyTargetType.EXAM_CHAPTER,
                                    id = target.chapterId,
                                    label = "${exam.title} · ${target.chapterTitle}",
                                    defaultOutputTag = StudyOutputTag.PRACTICE,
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
                        PromiseStickerIcon(icon = StickerIcon.Clock, accentColor = colors.xpBlue, size = 26.dp)
                        PromiseText(
                            text = "Start Focus on chapter",
                            style = type.title,
                            modifier = Modifier.weight(1f),
                        )
                        PromiseMinimalIcon(icon = MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 20.dp)
                    }
                }
                Spacer(Modifier.height(PromiseLayout.cardGap))
                PromiseOutlinedCard(
                    onClick = {
                        activeChapterAction = null
                        onIntent(StudyIntent.OpenPushExamStage(exam.id, target.chapterId, target.chapterTitle))
                    },
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.violet, size = 24.dp)
                        PromiseText(
                            text = "Push a stage to Today",
                            style = type.title,
                            modifier = Modifier.weight(1f),
                        )
                        PromiseMinimalIcon(icon = MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 20.dp)
                    }
                }
            }
        }
    }
}

/**
 * 1:1 implementation of Style Board `06 · Exam Score Wheel` (zero mascot).
 */
@Composable
internal fun ExamScoreLoggerScreen(
    examWithReadiness: ExamWithReadiness,
    selectedScore: Int,
    onIntent: (StudyIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val scores = remember { (1..20).toList() }
    val tierText = when {
        selectedScore >= XpEconomy.EXAM_SCORE_HIGH_MIN -> "18–20 · High Bonus (+${XpEconomy.EXAM_SCORE_HIGH_XP} XP)"
        selectedScore >= XpEconomy.EXAM_SCORE_MID_MIN -> "14–17 · Medium Bonus (+${XpEconomy.EXAM_SCORE_MID_XP} XP)"
        else -> "1–13 · Closure Bonus (+${XpEconomy.EXAM_SCORE_LOW_XP} XP)"
    }
    val tierColor = when {
        selectedScore >= XpEconomy.EXAM_SCORE_HIGH_MIN -> colors.sun
        selectedScore >= XpEconomy.EXAM_SCORE_MID_MIN -> colors.mintSoft
        else -> colors.textSecondary
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PromiseTopBar(
            title = "Log Score",
            onBack = { onIntent(StudyIntent.HandleBack) },
            trailingSlot = {
                Box(
                    modifier = Modifier
                        .size(PromiseLayout.minTouch)
                        .semantics { contentDescription = "Close" }
                        .clickable(role = Role.Button) { onIntent(StudyIntent.ReturnToHub) },
                    contentAlignment = Alignment.Center,
                ) {
                    PromiseMinimalIcon(icon = MinimalIcon.Close, size = 22.dp)
                }
            },
        )

        Spacer(Modifier.height(22.dp))
        PromiseStickerIcon(icon = StickerIcon.Cap, accentColor = colors.mint, size = 54.dp)
        Spacer(Modifier.height(14.dp))
        PromiseText(
            text = "How did ${examWithReadiness.exam.title} go?",
            style = type.display.copy(textAlign = TextAlign.Center),
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(6.dp))
        PromiseText(
            text = "Final score out of 20",
            style = type.body,
            color = colors.textSecondary,
        )

        Spacer(Modifier.weight(1f))
        PromiseDrumWheelPicker(
            values = scores,
            selectedValue = selectedScore,
            onValueSelected = { onIntent(StudyIntent.SelectExamScore(it)) },
            visibleSideCount = 2,
            itemHeight = 62.dp,
        )
        Spacer(Modifier.weight(1f))

        PromiseText(
            text = tierText,
            style = type.meta,
            color = tierColor,
        )

        Spacer(Modifier.height(18.dp))
        Column(modifier = Modifier.padding(horizontal = PromiseLayout.screenMargin, vertical = 14.dp)) {
            PromisePrimaryButton(
                text = "Save Score · $selectedScore",
                onClick = { onIntent(StudyIntent.SubmitExamScore) },
            )
        }
    }
}

internal fun formatReadinessSubtitle(readiness: ExamReadinessPulse): String = when (readiness) {
    is ExamReadinessPulse.Archived -> "Archived · Score ${readiness.score}/20"
    is ExamReadinessPulse.AwaitingScore -> "Awaiting score · ${readiness.daysPastExam}d past"
    is ExamReadinessPulse.Ahead -> "${readiness.daysLeft}d left · Ahead"
    is ExamReadinessPulse.DailyPace -> "${readiness.daysLeft}d left · ${readiness.stagesToday} stages today"
    is ExamReadinessPulse.CramRisk -> {
        if (readiness.daysLeft == 0L) "Exam today · Cram Risk (${readiness.stagesToday} left)"
        else "${readiness.daysLeft}d left · Cram Risk (${readiness.stagesToday}/day)"
    }
}

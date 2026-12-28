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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.promise.core.data.repository.ExamWithReadiness
import app.promise.core.designsystem.component.PromiseDrumWheelPicker
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.TactileLedgeBox
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.sound.PromiseSoundCue
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.model.ExamStage
import app.promise.core.domain.model.StudyOutputTag
import app.promise.core.domain.model.StudyTargetType
import app.promise.core.domain.study.ExamReadinessPulse
import app.promise.core.domain.xp.XpEconomy
import app.promise.feature.study.timer.FocusTarget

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

    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .align(Alignment.CenterStart)
                    .semantics { contentDescription = "Back" }
                    .clickable { onIntent(StudyIntent.ReturnToHub) },
                contentAlignment = Alignment.Center,
            ) {
                PromiseMinimalIcon(icon = MinimalIcon.Back, size = 24.dp)
            }
            PromiseText(
                text = exam.title,
                style = type.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 56.dp),
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .align(Alignment.CenterEnd)
                    .semantics { contentDescription = "Delete exam" }
                    .clickable { onIntent(StudyIntent.DeleteExam(exam.id)) },
                contentAlignment = Alignment.Center,
            ) {
                PromiseMinimalIcon(icon = MinimalIcon.Trash, tint = colors.textSecondary, size = 21.dp)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            PromisePromoCard(contentPadding = PaddingValues(20.dp)) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        PromiseStickerIcon(
                            icon = if (readiness is ExamReadinessPulse.AwaitingScore) StickerIcon.Cap else StickerIcon.Flask,
                            accentColor = if (readiness is ExamReadinessPulse.AwaitingScore) colors.violetIcon else colors.mint,
                            size = 40.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            PromiseText(
                                text = "$completedStages / $totalStages stages",
                                style = type.headline,
                            )
                            Spacer(Modifier.height(2.dp))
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
                        trackColor = colors.violetDeepTrack,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            PromiseText(
                text = "Chapters · 3-Stage Mastery",
                style = type.sectionLabel,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                chaptersProgress.forEach { chProg ->
                    val chTitle = state.chapterById(chProg.chapterId)?.title ?: "Chapter"
                    PromiseOutlinedCard(contentPadding = PaddingValues(16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    PromiseText(
                                        text = chTitle,
                                        style = type.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    PromiseText(
                                        text = "${chProg.completedStagesCount}/3 complete · +${XpEconomy.EXAM_STAGE_XP} XP / stage",
                                        style = type.meta,
                                        color = colors.textSecondary,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!exam.isArchived) {
                                        PromiseSecondaryButton(
                                            text = "+ Today",
                                            onClick = {
                                                onIntent(StudyIntent.OpenPushExamStage(exam.id, chProg.chapterId, chTitle))
                                            },
                                        )
                                        PromiseSecondaryButton(
                                            text = "Focus",
                                            onClick = {
                                                onIntent(
                                                    StudyIntent.FocusOnTarget(
                                                        FocusTarget(
                                                            type = StudyTargetType.EXAM_CHAPTER,
                                                            id = chProg.chapterId,
                                                            label = "${exam.title} · $chTitle",
                                                            defaultOutputTag = StudyOutputTag.PRACTICE,
                                                        ),
                                                    ),
                                                )
                                            },
                                        )
                                    }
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
                                        ledgeColor = if (done) colors.violetDeep else colors.slateLedge,
                                        cornerRadius = 999.dp,
                                        ledgeHeight = 3.5.dp,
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
                                            .height(40.dp),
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
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
            when {
                exam.isArchived -> {
                    PromisePrimaryButton(
                        text = "Archived · Score ${exam.score ?: 0}/20",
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
                        onClick = { onIntent(StudyIntent.OpenFocusTimer) },
                        trailingIcon = { PromiseFlatBoltIcon(color = colors.xpBlue, size = 21.dp) },
                    )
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
    val totalStages = examWithReadiness.chaptersProgress.size * 3
    val doneStages = examWithReadiness.chaptersProgress.sumOf { it.completedStagesCount }
    val progress = if (totalStages > 0) doneStages.toFloat() / totalStages.toFloat() else 1f

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clickable { onIntent(StudyIntent.HandleBack) },
                contentAlignment = Alignment.Center,
            ) {
                PromiseMinimalIcon(icon = MinimalIcon.Back, size = 24.dp)
            }
            PromiseProgressBar(
                progress = progress.coerceAtLeast(0.15f),
                fillColor = colors.violet,
                height = 14.dp,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clickable { onIntent(StudyIntent.ReturnToHub) },
                contentAlignment = Alignment.Center,
            ) {
                PromiseMinimalIcon(icon = MinimalIcon.Close, size = 24.dp)
            }
        }

        Spacer(Modifier.height(22.dp))
        PromiseStickerIcon(icon = StickerIcon.Book, accentColor = colors.mint, size = 54.dp)
        Spacer(Modifier.height(14.dp))
        PromiseText(
            text = "How did ${examWithReadiness.exam.title} go?",
            style = type.display.copy(textAlign = TextAlign.Center),
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(6.dp))
        PromiseText(
            text = "Scroll to log your final score out of 20",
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

        PromiseSecondaryButton(
            text = tierText,
            onClick = {},
        )

        Spacer(Modifier.height(18.dp))
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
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

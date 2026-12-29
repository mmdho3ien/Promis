package app.promise.feature.study

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.promise.core.designsystem.component.PromiseChip
import app.promise.core.designsystem.component.PromiseInfoRow
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseSegmentedPair
import app.promise.core.designsystem.component.PromiseSheetHeader
import app.promise.core.designsystem.component.PromiseSheetModal
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.PromiseTopBar
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.PromiseLayout
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.model.TimerMode
import app.promise.core.domain.xp.XpEconomy
import app.promise.feature.study.timer.FocusTimerPhase
import app.promise.feature.study.timer.formatTimerSeconds
import kotlin.math.roundToInt

/**
 * Distraction-free Study Focus Timer (Pomodoro & Stopwatch) backed by StudyFocusTimerService.
 * Features a 60-tick radial dial, hides the bottom navigation bar while open, and keeps
 * below-minimum session warnings in a root sheet modal so small screens never overflow.
 */
@Composable
internal fun FocusTimerScreen(
    state: StudyUiState,
    onIntent: (StudyIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val context = LocalContext.current
    val timer = state.timerState
    val now = state.nowElapsedMs

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        // Never block timer even if user declines notifications
        onIntent(StudyIntent.StartFocusTimer)
    }

    val startWithNotificationPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onIntent(StudyIntent.StartFocusTimer)
        }
    }

    val displayedSeconds = timer.displayedSeconds(now)
    val completedMinutes = timer.completedFocusMinutes(now)
    val progress = timer.progressFraction(now)
    val estimatedXp = completedMinutes * XpEconomy.STUDY_XP_PER_MINUTE
    val isIdle = timer.phase == FocusTimerPhase.IDLE
    val hasAnyTargets = state.books.isNotEmpty() || state.homeworks.isNotEmpty() || state.upcomingExams.isNotEmpty()

    var lastWarnMinutes by remember { mutableStateOf<Int?>(null) }
    val shownWarnMinutes = timer.belowMinimumWarningMinutes ?: lastWarnMinutes
    SideEffect {
        if (timer.belowMinimumWarningMinutes != null) {
            lastWarnMinutes = timer.belowMinimumWarningMinutes
        }
    }

    val statusSubtitle = when (timer.phase) {
        FocusTimerPhase.IDLE -> if (timer.isBreakCompleted) {
            "Break complete · Ready"
        } else {
            "+${XpEconomy.STUDY_XP_PER_MINUTE} XP/m · Min ${XpEconomy.STUDY_MIN_LOG_MINUTES}m"
        }

        FocusTimerPhase.RUNNING, FocusTimerPhase.PAUSED, FocusTimerPhase.AWAITING_LOG -> {
            val prefix = if (timer.phase == FocusTimerPhase.PAUSED) "Paused · " else ""
            if (completedMinutes >= XpEconomy.STUDY_MIN_LOG_MINUTES) {
                "${prefix}+${estimatedXp} XP ready"
            } else {
                val left = XpEconomy.STUDY_MIN_LOG_MINUTES - completedMinutes
                "${prefix}${left}m to unlock XP"
            }
        }

        FocusTimerPhase.BREAK_RUNNING -> "Recharge"
        FocusTimerPhase.BREAK_PAUSED -> "Break paused"
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header: Back minimizes cleanly keeping foreground service alive
        PromiseTopBar(
            title = if (timer.isInBreak) "Break" else "Focus Timer",
            onBack = { onIntent(StudyIntent.ReturnToHub) },
            trailingSlot = if (isIdle && timer.mode == TimerMode.POMODORO) {
                {
                    PromiseChip(
                        label = "${timer.pomodoroWorkMinutes}/${timer.pomodoroBreakMinutes}m",
                        onClick = { onIntent(StudyIntent.OpenPomodoroSettings) },
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .semantics { contentDescription = "Timer settings" },
                        leadingIcon = {
                            PromiseStickerIcon(StickerIcon.Clock, colors.xpBlue, size = 22.dp)
                        },
                    )
                }
            } else {
                null
            },
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val isCompactHeight = maxHeight < 520.dp
            val dialSize = if (isCompactHeight) 208.dp else 248.dp
            val timerStyle = if (isCompactHeight) {
                type.timer.copy(fontSize = 52.sp, lineHeight = 56.sp)
            } else {
                type.timer
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = PromiseLayout.screenMargin),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(10.dp))

                if (isIdle) {
                    PromiseSegmentedPair(
                        leftLabel = "Pomodoro",
                        rightLabel = "Stopwatch",
                        isLeftSelected = timer.mode == TimerMode.POMODORO,
                        onSelectLeft = { onIntent(StudyIntent.SelectTimerMode(TimerMode.POMODORO)) },
                        onSelectRight = { onIntent(StudyIntent.SelectTimerMode(TimerMode.STOPWATCH)) },
                    )
                    Spacer(Modifier.height(14.dp))
                }

                // Linked Target Card (with 1-tap Quick-Create Book fallback when empty)
                val target = timer.target
                if (target == null && !hasAnyTargets) {
                    PromiseOutlinedCard(
                        onClick = { onIntent(StudyIntent.OpenCreateBook(autoSelectForTimer = true)) },
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PromiseStickerIcon(StickerIcon.Book, colors.mintSoft, size = 28.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                PromiseText(text = "+ Quick-Create Book", style = type.title)
                                PromiseText(
                                    text = "Link your first book to track XP sessions",
                                    style = type.body,
                                    color = colors.textSecondary,
                                )
                            }
                            PromiseMinimalIcon(MinimalIcon.Plus, tint = colors.violet, size = 20.dp)
                        }
                    }
                } else if (isIdle) {
                    PromiseOutlinedCard(
                        onClick = { onIntent(StudyIntent.OpenFocusTargetPicker) },
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PromiseStickerIcon(StickerIcon.Book, colors.mint, size = 28.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                PromiseText(
                                    text = target?.label ?: "Select study target",
                                    style = type.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                PromiseText(
                                    text = "Tap to link Book, Homework, or Exam Chapter",
                                    style = type.meta,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            PromiseMinimalIcon(MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 20.dp)
                        }
                    }
                } else {
                    PromiseInfoRow(
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PromiseStickerIcon(StickerIcon.Book, colors.mint, size = 28.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                PromiseText(
                                    text = target?.label ?: "Free Focus",
                                    style = type.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                PromiseText(
                                    text = "Screen lock & app switching never pause this timer",
                                    style = type.meta,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f, fill = true))
                Spacer(Modifier.height(16.dp))

                // Iconic 60-Tick Radial Focus Dial
                FocusTimerTickDial(
                    progress = progress,
                    dialSize = dialSize,
                    activeTickColor = if (timer.isInBreak) colors.mint else colors.xpBlue,
                    inactiveTickColor = colors.slateRaised,
                    timeText = formatTimerSeconds(displayedSeconds),
                    timeStyle = timerStyle,
                    timeColor = when {
                        timer.isPaused -> colors.textSecondary
                        timer.isInBreak -> colors.mintSoft
                        else -> colors.paper
                    },
                    statusText = statusSubtitle,
                    statusColor = if (completedMinutes >= XpEconomy.STUDY_MIN_LOG_MINUTES && !timer.isInBreak) {
                        colors.xpBlue
                    } else {
                        colors.textSecondary
                    },
                )

                Spacer(Modifier.height(16.dp))
                Spacer(Modifier.weight(1f, fill = true))
            }
        }

        // Bottom Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PromiseLayout.screenMargin, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (timer.phase) {
                FocusTimerPhase.IDLE -> {
                    PromisePrimaryButton(
                        text = "Start Focus",
                        onClick = startWithNotificationPermission,
                        trailingIcon = { PromiseFlatBoltIcon(color = colors.xpBlue, size = 21.dp) },
                    )
                }

                FocusTimerPhase.RUNNING -> {
                    PromisePrimaryButton(
                        text = "Pause",
                        onClick = { onIntent(StudyIntent.PauseFocusTimer) },
                    )
                    PromiseSecondaryButton(
                        text = "Finish & Log",
                        onClick = { onIntent(StudyIntent.FinishFocusTimer) },
                    )
                }

                FocusTimerPhase.PAUSED -> {
                    PromisePrimaryButton(
                        text = "Resume",
                        onClick = { onIntent(StudyIntent.ResumeFocusTimer) },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    ) {
                        PromiseSecondaryButton(
                            text = "Finish & Log",
                            onClick = { onIntent(StudyIntent.FinishFocusTimer) },
                        )
                        PromiseSecondaryButton(
                            text = "Discard",
                            onClick = { onIntent(StudyIntent.DiscardFocusSession) },
                        )
                    }
                }

                FocusTimerPhase.AWAITING_LOG -> {
                    PromisePrimaryButton(
                        text = "Log Session (+$estimatedXp XP)",
                        onClick = { onIntent(StudyIntent.FinishFocusTimer) },
                    )
                }

                FocusTimerPhase.BREAK_RUNNING -> {
                    PromisePrimaryButton(
                        text = "Pause Break",
                        onClick = { onIntent(StudyIntent.PauseFocusTimer) },
                    )
                    PromiseSecondaryButton(
                        text = "End Break",
                        onClick = { onIntent(StudyIntent.DiscardFocusSession) },
                    )
                }

                FocusTimerPhase.BREAK_PAUSED -> {
                    PromisePrimaryButton(
                        text = "Resume Break",
                        onClick = { onIntent(StudyIntent.ResumeFocusTimer) },
                    )
                    PromiseSecondaryButton(
                        text = "End Break",
                        onClick = { onIntent(StudyIntent.DiscardFocusSession) },
                    )
                }
            }
        }
    }

    // Below-minimum session warning rendered in root PromiseSheetModal so compact viewports never overflow
    PromiseSheetModal(
        visible = timer.belowMinimumWarningMinutes != null,
        onDismiss = { onIntent(StudyIntent.KeepFocusing) },
    ) {
        val warnMin = shownWarnMinutes ?: 0
        PromiseSheetHeader(
            title = "Under ${XpEconomy.STUDY_MIN_LOG_MINUTES} minutes",
            onClose = { onIntent(StudyIntent.KeepFocusing) },
            leadingIcon = {
                PromiseStickerIcon(
                    icon = StickerIcon.Clock,
                    accentColor = colors.xpBlue,
                    size = 26.dp,
                )
            },
        )
        Spacer(Modifier.height(10.dp))
        PromiseText(
            text = "Only $warnMin min elapsed. Sessions shorter than ${XpEconomy.STUDY_MIN_LOG_MINUTES} min cannot earn XP.",
            style = type.body,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(20.dp))
        PromisePrimaryButton(
            text = "Keep Focusing",
            onClick = { onIntent(StudyIntent.KeepFocusing) },
        )
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            PromiseSecondaryButton(
                text = "Discard Session",
                onClick = { onIntent(StudyIntent.DiscardFocusSession) },
            )
        }
    }
}

@Composable
private fun FocusTimerTickDial(
    progress: Float,
    dialSize: Dp,
    activeTickColor: Color,
    inactiveTickColor: Color,
    timeText: String,
    timeStyle: androidx.compose.ui.text.TextStyle,
    timeColor: Color,
    statusText: String,
    statusColor: Color,
    modifier: Modifier = Modifier,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val litTicks = (clamped * 60f).roundToInt().coerceIn(0, 60)

    Box(
        modifier = modifier
            .size(dialSize)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val tickWidth = 3.dp.toPx()
            val tickLength = 12.dp.toPx()
            val corner = CornerRadius(tickWidth / 2f, tickWidth / 2f)
            val topInset = 2.dp.toPx()
            val topLeftX = (size.width - tickWidth) / 2f

            for (i in 0 until 60) {
                rotate(degrees = i * 6f, pivot = center) {
                    drawRoundRect(
                        color = if (i < litTicks) activeTickColor else inactiveTickColor,
                        topLeft = Offset(topLeftX, topInset),
                        size = Size(tickWidth, tickLength),
                        cornerRadius = corner,
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PromiseText(
                text = timeText,
                style = timeStyle.copy(textAlign = TextAlign.Center),
                color = timeColor,
                maxLines = 1,
            )
            PromiseText(
                text = statusText,
                style = PromiseTheme.typography.meta.copy(textAlign = TextAlign.Center),
                color = statusColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

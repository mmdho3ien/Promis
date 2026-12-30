package app.promise.feature.study

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseSheetHeader
import app.promise.core.designsystem.component.PromiseSheetModal
import app.promise.core.designsystem.component.PromiseText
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
import app.promise.core.domain.model.TimerMode
import app.promise.core.domain.xp.XpEconomy
import app.promise.feature.study.timer.FocusTimerPhase
import app.promise.feature.study.timer.formatTimerSeconds
import kotlin.math.roundToInt

/**
 * Distraction-free Study Focus Timer (Pomodoro & Stopwatch) backed by StudyFocusTimerService.
 * Features an enlarged 60-tick radial dial with major 5-minute ticks, streamlined top-bar mode
 * toggle + settings gear, compact centered target/duration controls, and balanced bottom actions.
 */
@Composable
internal fun FocusTimerScreen(
    state: StudyUiState,
    onIntent: (StudyIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val soundEnabled = PromiseTheme.soundEffectsEnabled
    val soundPlayer = PromiseTheme.soundPlayer
    val context = LocalContext.current
    val timer = state.timerState
    val now = state.nowElapsedMs

    var prevPhase by remember { mutableStateOf(timer.phase) }
    LaunchedEffect(timer.phase, timer.isBreakCompleted) {
        val completedFocus = prevPhase == FocusTimerPhase.RUNNING && timer.phase == FocusTimerPhase.AWAITING_LOG
        val completedBreak = prevPhase == FocusTimerPhase.BREAK_RUNNING && timer.isBreakCompleted
        if ((completedFocus || completedBreak) && soundEnabled) {
            soundPlayer.play(PromiseSoundCue.TIMER_COMPLETE)
        }
        prevPhase = timer.phase
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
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
        FocusTimerPhase.IDLE -> when {
            timer.isBreakCompleted -> "Break complete"
            timer.mode == TimerMode.POMODORO -> "${timer.pomodoroWorkMinutes}m focus · ${timer.pomodoroBreakMinutes}m break"
            else -> "Open stopwatch"
        }

        FocusTimerPhase.RUNNING, FocusTimerPhase.PAUSED, FocusTimerPhase.AWAITING_LOG -> {
            val prefix = if (timer.phase == FocusTimerPhase.PAUSED) "Paused · " else ""
            if (completedMinutes >= XpEconomy.STUDY_MIN_LOG_MINUTES) {
                "${prefix}+${estimatedXp} XP"
            } else {
                val left = XpEconomy.STUDY_MIN_LOG_MINUTES - completedMinutes
                "${prefix}${left}m to XP"
            }
        }

        FocusTimerPhase.BREAK_RUNNING -> "Break"
        FocusTimerPhase.BREAK_PAUSED -> "Break paused"
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Streamlined Top Bar: Back | Centered Mode Switch (idle) or Phase Label | Settings Gear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(PromiseLayout.topBarHeight)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(PromiseLayout.minTouch)
                    .clip(CircleShape)
                    .semantics { contentDescription = "Back" }
                    .clickable(role = Role.Button) { onIntent(StudyIntent.ReturnToHub) },
                contentAlignment = Alignment.Center,
            ) {
                PromiseMinimalIcon(icon = MinimalIcon.Back, size = 24.dp)
            }

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (isIdle) {
                    CompactTimerModeSwitch(
                        mode = timer.mode,
                        onSelectMode = { onIntent(StudyIntent.SelectTimerMode(it)) },
                    )
                } else {
                    PromiseText(
                        text = when {
                            timer.isInBreak -> "Break"
                            timer.isPaused -> "Paused"
                            else -> "Focus"
                        },
                        style = type.title,
                    )
                }
            }

            if (isIdle && timer.mode == TimerMode.POMODORO) {
                Box(
                    modifier = Modifier
                        .size(PromiseLayout.minTouch)
                        .clip(CircleShape)
                        .semantics { contentDescription = "Timer settings" }
                        .clickable(role = Role.Button) { onIntent(StudyIntent.OpenPomodoroSettings) },
                    contentAlignment = Alignment.Center,
                ) {
                    PromiseMinimalIcon(
                        icon = MinimalIcon.Gear,
                        tint = colors.paper,
                        size = 23.dp,
                    )
                }
            } else {
                Spacer(Modifier.size(PromiseLayout.minTouch))
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val isCompactHeight = maxHeight < 540.dp
            val dialSize = if (isCompactHeight) 244.dp else 296.dp
            val timerStyle = if (isCompactHeight) {
                type.timer.copy(fontSize = 60.sp, lineHeight = 62.sp)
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

                // Sleek Centered Target + Duration Pill Row
                val target = timer.target
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val targetLabel = when {
                        target != null -> target.label
                        !hasAnyTargets -> "+ Add Book"
                        else -> "Select Target"
                    }
                    if (isIdle) {
                        TactileLedgeBox(
                            fillColor = colors.slateRaised,
                            ledgeColor = colors.slateLedge,
                            cornerRadius = 999.dp,
                            ledgeHeight = PromiseLedge.compact,
                            onClick = {
                                if (target == null && !hasAnyTargets) {
                                    onIntent(StudyIntent.OpenCreateBook(autoSelectForTimer = true))
                                } else {
                                    onIntent(StudyIntent.OpenFocusTargetPicker)
                                }
                            },
                            contentAlignment = Alignment.Center,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                            modifier = Modifier.weight(1f, fill = false),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PromiseStickerIcon(StickerIcon.Book, colors.mint, size = 20.dp)
                                PromiseText(
                                    text = targetLabel,
                                    style = type.meta,
                                    color = colors.paper,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                PromiseMinimalIcon(
                                    icon = MinimalIcon.ChevronRight,
                                    tint = colors.textSecondary,
                                    size = 16.dp,
                                )
                            }
                        }

                        if (timer.mode == TimerMode.POMODORO) {
                            TactileLedgeBox(
                                fillColor = colors.slateRaised,
                                ledgeColor = colors.slateLedge,
                                cornerRadius = 999.dp,
                                ledgeHeight = PromiseLedge.compact,
                                onClick = { onIntent(StudyIntent.OpenPomodoroSettings) },
                                contentAlignment = Alignment.Center,
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    PromiseMinimalIcon(
                                        icon = MinimalIcon.Timer,
                                        tint = colors.xpBlue,
                                        size = 16.dp,
                                    )
                                    PromiseText(
                                        text = "${timer.pomodoroWorkMinutes}/${timer.pomodoroBreakMinutes}m",
                                        style = type.meta,
                                        color = colors.paper,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.drawerPanel)
                                .border(1.dp, colors.slateRaised, CircleShape)
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PromiseStickerIcon(StickerIcon.Book, colors.mint, size = 20.dp)
                                PromiseText(
                                    text = target?.label ?: "Free Focus",
                                    style = type.meta,
                                    color = colors.paper,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f, fill = true))
                Spacer(Modifier.height(16.dp))

                // Enlarged 60-Tick Radial Focus Dial with Major 5-Minute Ticks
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

        // Symmetrical Bottom Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PromiseLayout.screenMargin, vertical = 14.dp),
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
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                FocusTimerPhase.PAUSED -> {
                    PromisePrimaryButton(
                        text = "Resume",
                        onClick = { onIntent(StudyIntent.ResumeFocusTimer) },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TimerSecondaryFullButton(
                            text = "Finish & Log",
                            textColor = colors.paper,
                            onClick = { onIntent(StudyIntent.FinishFocusTimer) },
                            modifier = Modifier.weight(1f),
                        )
                        TimerSecondaryFullButton(
                            text = "Discard",
                            textColor = colors.rose,
                            onClick = { onIntent(StudyIntent.DiscardFocusSession) },
                            modifier = Modifier.weight(1f),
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
                        modifier = Modifier.fillMaxWidth(),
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
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    // Essential below-minimum session warning rendered in root PromiseSheetModal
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
            text = "Only $warnMin min elapsed. Sessions under ${XpEconomy.STUDY_MIN_LOG_MINUTES} min cannot earn XP.",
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
private fun CompactTimerModeSwitch(
    mode: TimerMode,
    onSelectMode: (TimerMode) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.drawerPanel)
            .border(1.dp, colors.slateRaised, CircleShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            TimerMode.POMODORO to "Pomodoro",
            TimerMode.STOPWATCH to "Stopwatch",
        ).forEach { (itemMode, label) ->
            val selected = mode == itemMode
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (selected) colors.paper else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelectMode(itemMode) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                PromiseText(
                    text = label,
                    style = type.meta.copy(fontSize = 13.sp),
                    color = if (selected) colors.inkNight else colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TimerSecondaryFullButton(
    text: String,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    TactileLedgeBox(
        fillColor = colors.slateRaised,
        ledgeColor = colors.slateLedge,
        cornerRadius = 999.dp,
        ledgeHeight = PromiseLedge.chip,
        onClick = onClick,
        contentAlignment = Alignment.Center,
        contentPadding = PaddingValues(horizontal = 14.dp),
        modifier = modifier.height(46.dp),
    ) {
        PromiseText(
            text = text,
            style = PromiseTheme.typography.meta,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
            val majorWidth = 3.8.dp.toPx()
            val majorLength = 18.dp.toPx()
            val minorWidth = 2.8.dp.toPx()
            val minorLength = 12.dp.toPx()
            val topInset = 2.dp.toPx()

            for (i in 0 until 60) {
                val isMajor = i % 5 == 0
                val w = if (isMajor) majorWidth else minorWidth
                val h = if (isMajor) majorLength else minorLength
                val corner = CornerRadius(w / 2f, w / 2f)
                val topLeftX = (size.width - w) / 2f
                val offsetY = if (isMajor) topInset else topInset + (majorLength - minorLength) * 0.35f

                rotate(degrees = i * 6f, pivot = center) {
                    drawRoundRect(
                        color = if (i < litTicks) activeTickColor else inactiveTickColor,
                        topLeft = Offset(topLeftX, offsetY),
                        size = Size(w, h),
                        cornerRadius = corner,
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

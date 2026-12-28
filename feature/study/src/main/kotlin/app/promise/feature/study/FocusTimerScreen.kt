package app.promise.feature.study

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.promise.core.designsystem.component.PromiseChip
import app.promise.core.designsystem.component.PromiseDestructiveButton
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseSegmentedPair
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.BricolageGrotesqueFamily
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.model.TimerMode
import app.promise.core.domain.xp.XpEconomy
import app.promise.feature.study.timer.FocusTimerPhase
import app.promise.feature.study.timer.formatTimerSeconds

/**
 * Distraction-free Study Focus Timer (Pomodoro & Stopwatch) backed by StudyFocusTimerService.
 * Zero exit/lock penalty, zero mascot, zero Material.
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

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header: Back minimizes cleanly keeping foreground service alive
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
                text = if (timer.isInBreak) "Break" else "Focus Timer",
                style = type.title,
                modifier = Modifier.align(Alignment.Center),
            )

            if (isIdle && timer.mode == TimerMode.POMODORO) {
                Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    PromiseChip(
                        label = "${timer.pomodoroWorkMinutes}/${timer.pomodoroBreakMinutes}m",
                        onClick = { onIntent(StudyIntent.OpenPomodoroSettings) },
                        modifier = Modifier.semantics { contentDescription = "Timer settings" },
                        leadingIcon = {
                            PromiseStickerIcon(StickerIcon.Clock, colors.xpBlue, size = 20.dp)
                        },
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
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
                Spacer(Modifier.height(16.dp))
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
            } else {
                PromiseOutlinedCard(
                    onClick = if (isIdle) ({ onIntent(StudyIntent.OpenFocusTargetPicker) }) else null,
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
                                text = if (isIdle) "Tap to link Book, Homework, or Exam Chapter"
                                else "Screen lock & app switching never pause this timer",
                                style = type.meta,
                                color = colors.textSecondary,
                                maxLines = 1,
                            )
                        }
                        if (isIdle) {
                            PromiseMinimalIcon(MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 20.dp)
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            // Huge centered digital readout
            PromiseStickerIcon(
                icon = if (timer.isInBreak) StickerIcon.Droplet else StickerIcon.Clock,
                accentColor = if (timer.isInBreak) colors.mint else colors.xpBlue,
                size = 44.dp,
            )
            Spacer(Modifier.height(16.dp))
            PromiseText(
                text = formatTimerSeconds(displayedSeconds),
                style = type.display.copy(
                    fontFamily = BricolageGrotesqueFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 64.sp,
                    lineHeight = 68.sp,
                    letterSpacing = (-2).sp,
                ),
                color = when {
                    timer.isPaused -> colors.textSecondary
                    timer.isInBreak -> colors.mintSoft
                    else -> colors.paper
                },
            )
            Spacer(Modifier.height(10.dp))

            val statusSubtitle = when (timer.phase) {
                FocusTimerPhase.IDLE -> if (timer.isBreakCompleted) {
                    "Break complete · Ready for next block"
                } else {
                    "+${XpEconomy.STUDY_XP_PER_MINUTE} XP / min · Min ${XpEconomy.STUDY_MIN_LOG_MINUTES} min to log"
                }

                FocusTimerPhase.RUNNING, FocusTimerPhase.PAUSED, FocusTimerPhase.AWAITING_LOG -> {
                    val prefix = if (timer.phase == FocusTimerPhase.PAUSED) "Paused · " else ""
                    if (completedMinutes >= XpEconomy.STUDY_MIN_LOG_MINUTES) {
                        "${prefix}${completedMinutes}m logged · +$estimatedXp XP ready"
                    } else {
                        val left = XpEconomy.STUDY_MIN_LOG_MINUTES - completedMinutes
                        "${prefix}${left}m left to unlock XP"
                    }
                }

                FocusTimerPhase.BREAK_RUNNING -> "Recharge before your next focus session"
                FocusTimerPhase.BREAK_PAUSED -> "Break paused"
            }
            PromiseText(
                text = statusSubtitle,
                style = type.body,
                color = if (completedMinutes >= XpEconomy.STUDY_MIN_LOG_MINUTES && !timer.isInBreak) {
                    colors.xpBlue
                } else {
                    colors.textSecondary
                },
            )

            Spacer(Modifier.height(22.dp))
            PromiseProgressBar(
                progress = progress,
                fillColor = if (timer.isInBreak) colors.mint else colors.xpBlue,
                height = 10.dp,
                modifier = Modifier.fillMaxWidth(0.86f),
            )

            val warnMin = timer.belowMinimumWarningMinutes
            if (warnMin != null) {
                Spacer(Modifier.height(20.dp))
                PromisePromoCard(contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PromiseText(
                            text = "Under ${XpEconomy.STUDY_MIN_LOG_MINUTES} minutes ($warnMin min)",
                            style = type.title,
                        )
                        PromiseText(
                            text = "Sessions shorter than ${XpEconomy.STUDY_MIN_LOG_MINUTES} min cannot earn XP.",
                            style = type.body,
                            color = colors.textSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PromiseSecondaryButton(
                                text = "Keep Focusing",
                                onClick = { onIntent(StudyIntent.KeepFocusing) },
                            )
                            PromiseSecondaryButton(
                                text = "Discard",
                                onClick = { onIntent(StudyIntent.DiscardFocusSession) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))
        }

        // Bottom Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        PromiseSecondaryButton(
                            text = "Finish & Log",
                            onClick = { onIntent(StudyIntent.FinishFocusTimer) },
                        )
                    }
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
                    PromiseDestructiveButton(
                        text = "End Break",
                        onClick = { onIntent(StudyIntent.DiscardFocusSession) },
                    )
                }

                FocusTimerPhase.BREAK_PAUSED -> {
                    PromisePrimaryButton(
                        text = "Resume Break",
                        onClick = { onIntent(StudyIntent.ResumeFocusTimer) },
                    )
                    PromiseDestructiveButton(
                        text = "End Break",
                        onClick = { onIntent(StudyIntent.DiscardFocusSession) },
                    )
                }
            }
        }
    }
}

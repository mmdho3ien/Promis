package app.promise.feature.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseDestructiveButton
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseSegmentedPair
import app.promise.core.designsystem.component.PromiseSheetModal
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.PromiseTextField
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TodayTask
import app.promise.core.domain.xp.XpEconomy

@Composable
internal fun TodayModalHost(
    state: TodayUiState,
    onIntent: (TodayIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val modal = state.activeModal
    var lastModal by remember { mutableStateOf<TodayModal>(TodayModal.None) }
    val shown = if (modal != TodayModal.None) modal else lastModal
    SideEffect {
        if (modal != TodayModal.None) lastModal = modal
    }

    PromiseSheetModal(
        visible = modal != TodayModal.None,
        onDismiss = { onIntent(TodayIntent.DismissModal) },
        modifier = modifier,
    ) {
        when (val active = shown) {
            TodayModal.None -> Unit
            is TodayModal.AddTask -> AddTaskSheetContent(
                modal = active,
                occupiedSignalSlots = state.occupiedSignalSlots,
                maxSignalSlots = state.maxSignalSlots,
                onIntent = onIntent,
            )

            is TodayModal.SignalSlotsFull -> SignalSlotsFullSheetContent(
                modal = active,
                existingSignals = state.signalTasks,
                onIntent = onIntent,
            )

            is TodayModal.TaskActions -> TaskActionsSheetContent(
                task = active.task,
                onIntent = onIntent,
            )

            is TodayModal.RolloverReview -> RolloverReviewSheetContent(
                modal = active,
                yesterdayTasks = state.yesterdayUnfinishedTasks,
                onIntent = onIntent,
            )
        }
    }
}

@Composable
private fun AddTaskSheetContent(
    modal: TodayModal.AddTask,
    occupiedSignalSlots: Int,
    maxSignalSlots: Int,
    onIntent: (TodayIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val isSignal = modal.selectedKind == TaskKind.SIGNAL
    val signalFull = occupiedSignalSlots >= maxSignalSlots

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PromiseText(
            text = if (isSignal) "New Signal" else "New Noise",
            style = type.headline,
        )
        PromiseMinimalIcon(
            icon = MinimalIcon.Close,
            tint = colors.textSecondary,
            size = 22.dp,
            modifier = Modifier.clickable { onIntent(TodayIntent.DismissModal) },
        )
    }

    Spacer(Modifier.height(14.dp))

    PromiseSegmentedPair(
        leftLabel = "Signal",
        rightLabel = "Noise",
        isLeftSelected = isSignal,
        onSelectLeft = { onIntent(TodayIntent.SelectDraftKind(TaskKind.SIGNAL)) },
        onSelectRight = { onIntent(TodayIntent.SelectDraftKind(TaskKind.NOISE)) },
        leftLeading = {
            PromiseStickerIcon(
                icon = StickerIcon.Bolt,
                accentColor = colors.streakOrange,
                size = 22.dp,
            )
        },
        rightLeading = {
            PromiseMinimalIcon(
                icon = MinimalIcon.Checklist,
                tint = if (!isSignal) colors.inkNight else colors.textSecondary,
                size = 20.dp,
            )
        },
    )

    Spacer(Modifier.height(12.dp))

    PromiseText(
        text = if (isSignal) {
            if (signalFull) {
                "Signal slots full ($occupiedSignalSlots/$maxSignalSlots) · Submitting lets you replace one or add as Noise"
            } else {
                "High-leverage task · +${XpEconomy.SIGNAL_TASK_XP} XP · $occupiedSignalSlots of $maxSignalSlots slots used"
            }
        } else {
            "Maintenance or busywork · +${XpEconomy.NOISE_TASK_XP} XP · Unlimited"
        },
        style = type.body,
        color = if (isSignal && signalFull) colors.streakOrange else colors.textSecondary,
    )

    Spacer(Modifier.height(14.dp))

    PromiseTextField(
        value = modal.draftTitle,
        onValueChange = { onIntent(TodayIntent.UpdateDraftTitle(it)) },
        placeholder = if (isSignal) "What moves the needle today?" else "Quick task or chore",
        onImeAction = { onIntent(TodayIntent.SubmitNewTask) },
    )

    if (modal.validationError != null) {
        Spacer(Modifier.height(8.dp))
        PromiseText(
            text = modal.validationError,
            style = type.meta,
            color = colors.rose,
        )
    }

    Spacer(Modifier.height(18.dp))

    PromisePrimaryButton(
        text = if (isSignal) "Add Signal" else "Add Noise",
        onClick = { onIntent(TodayIntent.SubmitNewTask) },
    )
}

@Composable
private fun SignalSlotsFullSheetContent(
    modal: TodayModal.SignalSlotsFull,
    existingSignals: List<TodayTask>,
    onIntent: (TodayIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PromiseStickerIcon(
            icon = StickerIcon.Flame,
            accentColor = colors.streakOrange,
            size = 34.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            PromiseText(
                text = "Signal slots full (3/3)",
                style = type.headline,
            )
            Spacer(Modifier.height(2.dp))
            PromiseText(
                text = "Delete an existing Signal task to replace it, or add as Noise.",
                style = type.body,
                color = colors.textSecondary,
            )
        }
    }

    Spacer(Modifier.height(16.dp))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        existingSignals.forEach { signal ->
            PromiseOutlinedCard(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        PromiseText(
                            text = signal.title,
                            style = type.title,
                            color = if (signal.isCompleted) colors.textSecondary else colors.paper,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        PromiseText(
                            text = if (signal.isCompleted) {
                                "Completed · Deleting revokes ${XpEconomy.SIGNAL_TASK_XP} XP"
                            } else {
                                "Active · Slot occupied"
                            },
                            style = type.meta,
                            color = if (signal.isCompleted) colors.rose else colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                    PromiseSecondaryButton(
                        text = if (modal.pendingTitle.isNotBlank() || modal.pendingConvertTaskId != null) {
                            "Replace"
                        } else {
                            "Delete"
                        },
                        onClick = {
                            onIntent(TodayIntent.DeleteSignalAndReplace(signal.id, modal.pendingTitle))
                        },
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(18.dp))

    if (modal.pendingConvertTaskId == null) {
        PromisePrimaryButton(
            text = if (modal.pendingTitle.isNotBlank()) "Add as Noise" else "Add a Noise task instead",
            onClick = { onIntent(TodayIntent.AddPendingAsNoise(modal.pendingTitle)) },
        )
    } else {
        PromisePrimaryButton(
            text = "Keep as Noise",
            onClick = { onIntent(TodayIntent.DismissModal) },
        )
    }
}

@Composable
private fun TaskActionsSheetContent(
    task: TodayTask,
    onIntent: (TodayIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val isSignal = task.kind == TaskKind.SIGNAL
    val oppositeKind = if (isSignal) TaskKind.NOISE else TaskKind.SIGNAL

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            PromiseText(
                text = task.title,
                style = type.headline,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            PromiseText(
                text = buildString {
                    append(if (isSignal) "Signal" else "Noise")
                    append(" · +")
                    append(XpEconomy.taskBaseXp(task.kind))
                    append(" XP")
                    if (task.isCompleted) append(" · Completed")
                },
                style = type.body,
                color = colors.textSecondary,
            )
        }
        PromiseMinimalIcon(
            icon = MinimalIcon.Close,
            tint = colors.textSecondary,
            size = 22.dp,
            modifier = Modifier
                .padding(start = 12.dp)
                .clickable { onIntent(TodayIntent.DismissModal) },
        )
    }

    Spacer(Modifier.height(16.dp))

    PromiseOutlinedCard(
        onClick = { onIntent(TodayIntent.ToggleTask(task.id)) },
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseCompletionRing(checked = task.isCompleted)
            PromiseText(
                text = if (task.isCompleted) "Mark incomplete (undo XP)" else "Mark complete",
                style = type.title,
                modifier = Modifier.weight(1f),
            )
        }
    }

    Spacer(Modifier.height(10.dp))

    PromiseOutlinedCard(
        onClick = { onIntent(TodayIntent.ConvertTaskKind(task.id, oppositeKind)) },
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseMinimalIcon(icon = MinimalIcon.Swap, tint = colors.paper, size = 24.dp)
            PromiseText(
                text = if (isSignal) "Move to Noise (frees Signal slot)" else "Promote to Signal",
                style = type.title,
                modifier = Modifier.weight(1f),
            )
        }
    }

    Spacer(Modifier.height(16.dp))

    PromiseDestructiveButton(
        text = "Delete task",
        onClick = { onIntent(TodayIntent.DeleteTask(task.id)) },
    )

    if (task.isCompleted) {
        Spacer(Modifier.height(8.dp))
        PromiseText(
            text = if (isSignal) {
                "Deleting this completed Signal frees 1 slot and immediately revokes its earned XP."
            } else {
                "Deleting this completed task immediately revokes its earned XP."
            },
            style = type.meta,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun RolloverReviewSheetContent(
    modal: TodayModal.RolloverReview,
    yesterdayTasks: List<TodayTask>,
    onIntent: (TodayIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val hasBlockedSignals = modal.blockedSignalTasks.isNotEmpty()

    PromiseText(
        text = if (hasBlockedSignals) "Signal slots full (3/3)" else "Yesterday's unfinished tasks",
        style = type.headline,
    )
    Spacer(Modifier.height(4.dp))
    PromiseText(
        text = if (hasBlockedSignals) {
            "${modal.blockedSignalTasks.size} Signal task couldn't fit today's 3-slot cap. Move as Noise or leave behind."
        } else {
            "Pick what still matters today and leave the rest behind."
        },
        style = type.body,
        color = colors.textSecondary,
    )

    Spacer(Modifier.height(14.dp))

    val displayTasks = if (hasBlockedSignals) modal.blockedSignalTasks else yesterdayTasks
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        displayTasks.forEach { task ->
            val selected = task.id in modal.selectedIds
            PromiseOutlinedCard(
                onClick = { onIntent(TodayIntent.ToggleRolloverTaskSelection(task.id)) },
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (task.kind == TaskKind.SIGNAL) {
                        PromiseStickerIcon(icon = StickerIcon.Bolt, accentColor = colors.streakOrange, size = 26.dp)
                    } else {
                        PromiseMinimalIcon(icon = MinimalIcon.Checklist, tint = colors.textSecondary, size = 24.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        PromiseText(
                            text = task.title,
                            style = type.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        PromiseText(
                            text = if (task.kind == TaskKind.SIGNAL) "Signal" else "Noise",
                            style = type.meta,
                            color = colors.textSecondary,
                        )
                    }
                    PromiseCompletionRing(checked = selected)
                }
            }
        }
    }

    Spacer(Modifier.height(18.dp))

    if (hasBlockedSignals) {
        PromisePrimaryButton(
            text = "Move overflow as Noise",
            onClick = { onIntent(TodayIntent.ConfirmRolloverMove(downgradeOverflowToNoise = true)) },
        )
    } else {
        PromisePrimaryButton(
            text = if (modal.selectedIds.isEmpty()) "Leave behind" else "Move ${modal.selectedIds.size} to Today",
            onClick = { onIntent(TodayIntent.ConfirmRolloverMove(downgradeOverflowToNoise = false)) },
        )
    }

    Spacer(Modifier.height(10.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        PromiseSecondaryButton(
            text = "Dismiss banner",
            onClick = { onIntent(TodayIntent.DismissRolloverBanner) },
        )
    }
}

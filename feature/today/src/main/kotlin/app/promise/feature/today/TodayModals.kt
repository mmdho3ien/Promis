package app.promise.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseDestructiveButton
import app.promise.core.designsystem.component.PromiseInfoRow
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseSegmentedPair
import app.promise.core.designsystem.component.PromiseSheetHeader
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
import app.promise.core.domain.streak.StreakEngine
import app.promise.core.domain.xp.XpEconomy
import kotlinx.coroutines.delay

@Composable
internal fun TodayModalHost(
    state: TodayUiState,
    onIntent: (TodayIntent) -> Unit,
    onStartFocus: () -> Unit,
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
            TodayModal.FlameRules -> FlameRulesSheetContent(
                state = state,
                onClose = { onIntent(TodayIntent.DismissModal) },
                onStartFocus = {
                    onIntent(TodayIntent.DismissModal)
                    onStartFocus()
                },
            )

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
                modal = active,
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
private fun FlameRulesSheetContent(
    state: TodayUiState,
    onClose: () -> Unit,
    onStartFocus: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val hero = state.flameHero
    val superSignalsMet = hero.totalSignals >= StreakEngine.SUPER_STREAK_MIN_SIGNALS &&
        hero.completedSignals >= hero.totalSignals
    val superStudyMet = state.loggedStudyMinutes >= StreakEngine.SUPER_STREAK_MIN_STUDY_MINUTES

    PromiseSheetHeader(
        title = "Daily Flame Rules",
        onClose = onClose,
        leadingIcon = {
            PromiseStickerIcon(
                icon = StickerIcon.Flame,
                accentColor = if (hero.isStreakLit) colors.streakOrange else colors.violetIcon,
                size = 30.dp,
            )
        },
    )
    PromiseText(
        text = "Your logical day resets at 04:00 AM. Maintain your flame daily or unlock Super Streak for +50% XP.",
        style = type.body,
        color = colors.textSecondary,
    )

    Spacer(Modifier.height(14.dp))

    PromiseInfoRow(contentPadding = PaddingValues(16.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PromiseText(
                text = "Normal Streak",
                style = type.title,
                color = colors.paper,
            )
            FlameRuleCheckRow(
                label = "1 Signal or 50% of today's tasks",
                done = hero.meetsStreakTaskCondition,
            )
            FlameRuleCheckRow(
                label = "30m logged focus study (${state.loggedStudyMinutes}/30m)",
                done = hero.meetsStreakStudyCondition,
            )
        }
    }

    Spacer(Modifier.height(10.dp))

    PromiseInfoRow(contentPadding = PaddingValues(16.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PromiseText(
                text = "Super Streak · +50% Daily XP",
                style = type.title,
                color = colors.streakOrange,
            )
            FlameRuleCheckRow(
                label = "100% of Signals (min 2) · ${hero.completedSignals}/${maxOf(hero.totalSignals, 2)}",
                done = superSignalsMet,
            )
            FlameRuleCheckRow(
                label = "90m logged focus study (${state.loggedStudyMinutes}/90m)",
                done = superStudyMet,
            )
        }
    }

    Spacer(Modifier.height(10.dp))

    PromiseText(
        text = "Freezes: ${state.mainFreezes}/3 held · 7 freeze-free streak days earn +1 Freeze (Super Streak earns +2).",
        style = type.meta,
        color = colors.textSecondary,
    )

    Spacer(Modifier.height(18.dp))

    PromisePrimaryButton(
        text = "Start Focus Session",
        onClick = onStartFocus,
    )
}

@Composable
private fun FlameRuleCheckRow(
    label: String,
    done: Boolean,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PromiseMinimalIcon(
            icon = MinimalIcon.Check,
            tint = if (done) colors.mint else colors.textTertiary,
            size = 18.dp,
        )
        PromiseText(
            text = label,
            style = type.body,
            color = if (done) colors.paper else colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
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
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    PromiseSheetHeader(
        title = if (isSignal) "New Signal" else "New Noise",
        onClose = { onIntent(TodayIntent.DismissModal) },
    )

    Spacer(Modifier.height(10.dp))

    PromiseTextField(
        value = modal.draftTitle,
        onValueChange = { onIntent(TodayIntent.UpdateDraftTitle(it)) },
        placeholder = if (isSignal) "What moves the needle today?" else "Quick task or chore",
        isError = modal.validationError != null,
        onImeAction = { onIntent(TodayIntent.SubmitNewTask) },
        modifier = Modifier.focusRequester(focusRequester),
    )

    if (modal.validationError != null) {
        Spacer(Modifier.height(8.dp))
        PromiseText(
            text = modal.validationError,
            style = type.meta,
            color = colors.rose,
        )
    }

    Spacer(Modifier.height(14.dp))

    PromiseSegmentedPair(
        leftLabel = "Signal ($occupiedSignalSlots/$maxSignalSlots)",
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

    if (isSignal && signalFull) {
        Spacer(Modifier.height(10.dp))
        PromiseText(
            text = "Signal slots full · Replace one or add as Noise",
            style = type.meta,
            color = colors.streakOrange,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }

    Spacer(Modifier.height(18.dp))

    PromisePrimaryButton(
        text = if (isSignal) "Add Signal" else "Add Noise",
        onClick = { onIntent(TodayIntent.SubmitNewTask) },
    )
}

@Composable
private fun ColumnScope.SignalSlotsFullSheetContent(
    modal: TodayModal.SignalSlotsFull,
    existingSignals: List<TodayTask>,
    onIntent: (TodayIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    var armedCompletedSignalId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(armedCompletedSignalId) {
        if (armedCompletedSignalId != null) {
            delay(4_000L)
            armedCompletedSignalId = null
        }
    }

    PromiseSheetHeader(
        title = "Signal slots full (3/3)",
        onClose = { onIntent(TodayIntent.DismissModal) },
        leadingIcon = {
            PromiseStickerIcon(
                icon = StickerIcon.Bolt,
                accentColor = colors.streakOrange,
                size = 28.dp,
            )
        },
    )
    PromiseText(
        text = "Delete an existing Signal task to replace it, or add as Noise.",
        style = type.body,
        color = colors.textSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )

    Spacer(Modifier.height(14.dp))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        existingSignals.forEach { signal ->
            val isArmed = armedCompletedSignalId == signal.id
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
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    PromiseSecondaryButton(
                        text = when {
                            isArmed -> "Confirm"
                            modal.pendingTitle.isNotBlank() || modal.pendingConvertTaskId != null -> "Replace"
                            else -> "Delete"
                        },
                        onClick = {
                            if (signal.isCompleted && !isArmed) {
                                armedCompletedSignalId = signal.id
                            } else {
                                armedCompletedSignalId = null
                                onIntent(TodayIntent.DeleteSignalAndReplace(signal.id, modal.pendingTitle))
                            }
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
    modal: TodayModal.TaskActions,
    onIntent: (TodayIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val task = modal.task
    val isSignal = task.kind == TaskKind.SIGNAL
    val oppositeKind = if (isSignal) TaskKind.NOISE else TaskKind.SIGNAL
    val titleChanged = modal.draftTitle.trim() != task.title
    var confirmDeleteArmed by remember(task.id) { mutableStateOf(false) }

    LaunchedEffect(confirmDeleteArmed) {
        if (confirmDeleteArmed) {
            delay(4_000L)
            confirmDeleteArmed = false
        }
    }

    PromiseSheetHeader(
        title = "Task Details",
        onClose = { onIntent(TodayIntent.DismissModal) },
    )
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

    Spacer(Modifier.height(12.dp))

    PromiseTextField(
        value = modal.draftTitle,
        onValueChange = { onIntent(TodayIntent.UpdateEditTaskTitle(it)) },
        placeholder = "Task title",
        isError = modal.validationError != null,
        onImeAction = { onIntent(TodayIntent.SaveEditTaskTitle) },
    )

    if (modal.validationError != null) {
        Spacer(Modifier.height(6.dp))
        PromiseText(text = modal.validationError, style = type.meta, color = colors.rose)
    }

    if (titleChanged) {
        Spacer(Modifier.height(10.dp))
        PromisePrimaryButton(
            text = "Save Title",
            onClick = { onIntent(TodayIntent.SaveEditTaskTitle) },
        )
    }

    Spacer(Modifier.height(14.dp))

    PromiseOutlinedCard(
        onClick = { onIntent(TodayIntent.ToggleTask(task.id)) },
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseText(
                text = if (task.isCompleted) "Mark incomplete (undo XP)" else "Mark complete",
                style = type.title,
                modifier = Modifier.weight(1f),
            )
            PromiseCompletionRing(checked = task.isCompleted)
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

    Spacer(Modifier.height(18.dp))

    PromiseDestructiveButton(
        text = if (confirmDeleteArmed) "Tap again to delete" else "Delete task",
        onClick = {
            if (task.isCompleted && !confirmDeleteArmed) {
                confirmDeleteArmed = true
            } else {
                confirmDeleteArmed = false
                onIntent(TodayIntent.DeleteTask(task.id))
            }
        },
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
private fun ColumnScope.RolloverReviewSheetContent(
    modal: TodayModal.RolloverReview,
    yesterdayTasks: List<TodayTask>,
    onIntent: (TodayIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val hasBlockedSignals = modal.blockedSignalTasks.isNotEmpty()
    val blockedCount = modal.blockedSignalTasks.size

    PromiseSheetHeader(
        title = if (hasBlockedSignals) "Signal slots full (3/3)" else "Yesterday's unfinished",
        onClose = { onIntent(TodayIntent.DismissModal) },
    )
    PromiseText(
        text = if (hasBlockedSignals) {
            val noun = if (blockedCount == 1) "Signal task" else "Signal tasks"
            "$blockedCount $noun couldn't fit today's 3-slot cap. Move as Noise or leave behind."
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
            .weight(1f, fill = false)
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

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        PromiseSecondaryButton(
            text = "Dismiss",
            onClick = { onIntent(TodayIntent.DismissRolloverBanner) },
        )
    }
}

package app.promise.feature.routines

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.promise.core.data.repository.RoutineWithTodayLog
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseDestructiveButton
import app.promise.core.designsystem.component.PromiseDrumWheelPicker
import app.promise.core.designsystem.component.PromiseOptionPill
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseSegmentedPair
import app.promise.core.designsystem.component.PromiseSheetHeader
import app.promise.core.designsystem.component.PromiseSheetModal
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.PromiseTextField
import app.promise.core.designsystem.component.TactileLedgeBox
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.theme.PromiseLedge
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineMode
import kotlinx.coroutines.delay

@Composable
internal fun RoutinesModalHost(
    modal: RoutinesModal,
    onIntent: (RoutinesIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    var lastModal by remember { mutableStateOf<RoutinesModal>(RoutinesModal.None) }
    val shown = if (modal != RoutinesModal.None) modal else lastModal
    SideEffect {
        if (modal != RoutinesModal.None) lastModal = modal
    }

    PromiseSheetModal(
        visible = modal != RoutinesModal.None,
        onDismiss = { onIntent(RoutinesIntent.DismissModal) },
        modifier = modifier,
    ) {
        when (val active = shown) {
            RoutinesModal.None -> Unit
            is RoutinesModal.Editor -> RoutineEditorSheetContent(modal = active, onIntent = onIntent)
            is RoutinesModal.Actions -> RoutineActionsSheetContent(item = active.item, onIntent = onIntent)
        }
    }
}

@Composable
private fun ColumnScope.RoutineEditorSheetContent(
    modal: RoutinesModal.Editor,
    onIntent: (RoutinesIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val counterValues = remember { (2..30).toList() }
    var confirmDeleteArmed by remember(modal.editingRoutineId) { mutableStateOf(false) }

    LaunchedEffect(confirmDeleteArmed) {
        if (confirmDeleteArmed) {
            delay(4_000L)
            confirmDeleteArmed = false
        }
    }

    PromiseSheetHeader(
        title = if (modal.isEditing) "Edit Routine" else "New Routine",
        onClose = { onIntent(RoutinesIntent.DismissModal) },
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.height(10.dp))

        PromiseTextField(
            value = modal.title,
            onValueChange = { onIntent(RoutinesIntent.UpdateDraftTitle(it)) },
            placeholder = "e.g. Drink water, Read 10 pages",
            isError = modal.validationError != null,
            onImeAction = { onIntent(RoutinesIntent.SubmitEditor) },
        )

        if (modal.validationError != null) {
            Spacer(Modifier.height(6.dp))
            PromiseText(text = modal.validationError, style = type.meta, color = colors.rose)
        }

        Spacer(Modifier.height(18.dp))
        PromiseText(
            text = "Time of day · Everyday",
            style = type.sectionLabel,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RoutineBucket.entries.forEach { bucket ->
                val selected = bucket == modal.bucket
                val label = when (bucket) {
                    RoutineBucket.MORNING -> "Morning"
                    RoutineBucket.DAY -> "Day"
                    RoutineBucket.NIGHT -> "Night"
                }
                PromiseOptionPill(
                    label = label,
                    selected = selected,
                    onClick = { onIntent(RoutinesIntent.SelectDraftBucket(bucket)) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (!modal.isEditing) {
            Spacer(Modifier.height(18.dp))
            PromiseText(
                text = "Tracking mode",
                style = type.sectionLabel,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(10.dp))

            PromiseSegmentedPair(
                leftLabel = "Check",
                rightLabel = "Counter",
                isLeftSelected = modal.mode == RoutineMode.CHECK,
                onSelectLeft = { onIntent(RoutinesIntent.SelectDraftMode(RoutineMode.CHECK)) },
                onSelectRight = { onIntent(RoutinesIntent.SelectDraftMode(RoutineMode.COUNTER)) },
            )
        }

        AnimatedVisibility(
            visible = modal.mode == RoutineMode.COUNTER,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PromiseText(
                        text = "Daily target count",
                        style = type.sectionLabel,
                        color = colors.textSecondary,
                    )
                    PromiseText(
                        text = "${modal.targetCount}x / day",
                        style = type.meta,
                        color = colors.violet,
                    )
                }
                Spacer(Modifier.height(8.dp))
                PromiseDrumWheelPicker(
                    values = counterValues,
                    selectedValue = modal.targetCount.coerceIn(2, 30),
                    onValueSelected = { onIntent(RoutinesIntent.SelectDraftTargetCount(it)) },
                    visibleSideCount = 1,
                    itemHeight = 60.dp,
                )
            }
        }

        Spacer(Modifier.height(18.dp))
    }

    PromisePrimaryButton(
        text = if (modal.isEditing) "Save Changes" else "Create Routine",
        onClick = { onIntent(RoutinesIntent.SubmitEditor) },
    )

    val editingId = modal.editingRoutineId
    if (editingId != null) {
        Spacer(Modifier.height(28.dp))
        PromiseDestructiveButton(
            text = if (confirmDeleteArmed) "Tap again to delete" else "Delete Routine",
            onClick = {
                if (confirmDeleteArmed) {
                    confirmDeleteArmed = false
                    onIntent(RoutinesIntent.DeleteRoutine(editingId))
                } else {
                    confirmDeleteArmed = true
                }
            },
        )
    }
}

@Composable
private fun RoutineActionsSheetContent(
    item: RoutineWithTodayLog,
    onIntent: (RoutinesIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val routine = item.routine
    var confirmDeleteArmed by remember(routine.id) { mutableStateOf(false) }

    LaunchedEffect(confirmDeleteArmed) {
        if (confirmDeleteArmed) {
            delay(4_000L)
            confirmDeleteArmed = false
        }
    }

    PromiseSheetHeader(
        title = routine.title,
        onClose = { onIntent(RoutinesIntent.DismissModal) },
    )
    PromiseText(
        text = "${item.displayedStreak}d streak · Everyday",
        style = type.body,
        color = colors.textSecondary,
    )

    Spacer(Modifier.height(16.dp))

    if (routine.mode == RoutineMode.COUNTER) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TactileLedgeBox(
                fillColor = colors.slateRaised,
                ledgeColor = colors.slateLedge,
                cornerRadius = 999.dp,
                ledgeHeight = PromiseLedge.chip,
                onClick = { onIntent(RoutinesIntent.DecrementCounter(routine.id)) },
                enabled = item.log.currentCount > 0,
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .semantics { contentDescription = "Decrease count" },
            ) {
                PromiseMinimalIcon(
                    icon = MinimalIcon.Minus,
                    tint = if (item.log.currentCount > 0) colors.paper else colors.textTertiary,
                    size = 22.dp,
                )
            }

            PromiseText(
                text = "${item.log.currentCount} / ${item.log.targetCount}",
                style = type.headline,
                color = if (item.isCompletedToday) colors.mint else colors.paper,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            TactileLedgeBox(
                fillColor = if (item.isCompletedToday) colors.slateRaised else colors.paper,
                ledgeColor = if (item.isCompletedToday) colors.slateLedge else colors.paperLedge,
                cornerRadius = 999.dp,
                ledgeHeight = PromiseLedge.chip,
                onClick = { onIntent(RoutinesIntent.TapRoutine(routine.id)) },
                enabled = !item.isCompletedToday,
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .semantics { contentDescription = "Increase count" },
            ) {
                PromiseMinimalIcon(
                    icon = MinimalIcon.Plus,
                    tint = if (item.isCompletedToday) colors.textTertiary else colors.inkNight,
                    size = 22.dp,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
    } else {
        PromiseOutlinedCard(
            onClick = {
                onIntent(RoutinesIntent.TapRoutine(routine.id))
                onIntent(RoutinesIntent.DismissModal)
            },
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PromiseText(
                    text = if (item.isCompletedToday) "Undo today's check" else "Complete for today",
                    style = type.title,
                    modifier = Modifier.weight(1f),
                )
                PromiseCompletionRing(checked = item.isCompletedToday)
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    PromiseOutlinedCard(
        onClick = { onIntent(RoutinesIntent.OpenEdit(item)) },
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseMinimalIcon(icon = MinimalIcon.Pencil, size = 22.dp)
            PromiseText(
                text = "Edit routine",
                style = type.title,
                modifier = Modifier.weight(1f),
            )
            PromiseMinimalIcon(icon = MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 20.dp)
        }
    }

    Spacer(Modifier.height(18.dp))

    PromiseDestructiveButton(
        text = if (confirmDeleteArmed) "Tap again to delete" else "Delete routine",
        onClick = {
            if (confirmDeleteArmed) {
                confirmDeleteArmed = false
                onIntent(RoutinesIntent.DeleteRoutine(routine.id))
            } else {
                confirmDeleteArmed = true
            }
        },
    )
}

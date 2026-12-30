package app.promise.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.component.PromiseDatePickerContent
import app.promise.core.designsystem.component.PromiseDestructiveButton
import app.promise.core.designsystem.component.PromiseInfoRow
import app.promise.core.designsystem.component.PromiseOptionPill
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
import app.promise.core.designsystem.theme.PromiseLayout
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.model.ProjectTask
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.xp.XpEconomy
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DEADLINE_PRESET_DAYS: List<Int> = listOf(3, 7, 14, 30, 60)
private val SHEET_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

@Composable
internal fun ProjectsModalHost(
    state: ProjectsUiState,
    onIntent: (ProjectsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val modal = state.activeModal
    var lastModal by remember { mutableStateOf<ProjectsModal>(ProjectsModal.None) }
    val shown = if (modal != ProjectsModal.None) modal else lastModal
    SideEffect {
        if (modal != ProjectsModal.None) lastModal = modal
    }

    PromiseSheetModal(
        visible = modal != ProjectsModal.None,
        onDismiss = { onIntent(ProjectsIntent.DismissModal) },
        modifier = modifier,
    ) {
        when (val active = shown) {
            ProjectsModal.None -> Unit

            is ProjectsModal.CreateProject -> CreateProjectSheetContent(
                modal = active,
                logicalDate = state.logicalDate,
                onIntent = onIntent,
            )

            is ProjectsModal.EditProject -> EditProjectSheetContent(
                modal = active,
                logicalDate = state.logicalDate,
                onIntent = onIntent,
            )

            is ProjectsModal.AddTask -> AddTaskSheetContent(
                modal = active,
                onIntent = onIntent,
            )

            is ProjectsModal.TaskActions -> TaskActionsSheetContent(
                modal = active,
                logicalDate = state.logicalDate,
                onIntent = onIntent,
            )

            is ProjectsModal.SignalSlotsFull -> SignalSlotsFullSheetContent(
                task = active.task,
                onIntent = onIntent,
            )
        }
    }
}

@Composable
private fun ColorPaletteRow(
    selectedColorHex: Long,
    onSelect: (Long) -> Unit,
) {
    val colors = PromiseTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PROJECT_COLOR_PALETTE.forEachIndexed { index, hex ->
            val isSelected = hex == selectedColorHex
            Box(
                modifier = Modifier
                    .size(PromiseLayout.minTouch)
                    .semantics { contentDescription = "Color option ${index + 1}" }
                    .clickable(role = Role.Button) { onSelect(hex) },
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .border(width = 2.dp, color = colors.paper, shape = CircleShape),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(hex)),
                )
            }
        }
    }
}

@Composable
private fun CreateProjectSheetContent(
    modal: ProjectsModal.CreateProject,
    logicalDate: LocalDate,
    onIntent: (ProjectsIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val resolvedDate = modal.customDeadlineDate
        ?: modal.deadlineOffsetDays?.let { logicalDate.plusDays(it.toLong()) }

    if (modal.showDatePicker) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            PromiseDatePickerContent(
                title = "Project Deadline",
                initialDate = resolvedDate ?: logicalDate.plusDays(14),
                todayDate = logicalDate,
                minDate = logicalDate,
                onSelectDate = { picked -> onIntent(ProjectsIntent.SelectCreateProjectCustomDate(picked)) },
                onClearDate = { onIntent(ProjectsIntent.SelectCreateProjectDeadlineOffset(null)) },
                onClose = { onIntent(ProjectsIntent.ToggleCreateProjectDatePicker(false)) },
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        PromiseSheetHeader(
            title = "New Project",
            onClose = { onIntent(ProjectsIntent.DismissModal) },
        )
        Spacer(Modifier.height(14.dp))

        PromiseTextField(
            value = modal.name,
            onValueChange = { onIntent(ProjectsIntent.UpdateCreateProjectName(it)) },
            placeholder = "e.g. Promise Android v1, Portfolio",
            isError = modal.validationError != null,
            onImeAction = { onIntent(ProjectsIntent.SubmitCreateProject) },
        )
        if (modal.validationError != null) {
            Spacer(Modifier.height(6.dp))
            PromiseText(text = modal.validationError, style = type.meta, color = colors.rose)
        }

        Spacer(Modifier.height(18.dp))
        PromiseText(text = "Color tag", style = type.sectionLabel, color = colors.textSecondary)
        Spacer(Modifier.height(6.dp))
        ColorPaletteRow(
            selectedColorHex = modal.colorHex,
            onSelect = { onIntent(ProjectsIntent.SelectCreateProjectColor(it)) },
        )

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PromiseText(text = "Optional deadline", style = type.sectionLabel, color = colors.textSecondary)
            if (resolvedDate != null) {
                PromiseText(
                    text = "Target · ${resolvedDate.format(SHEET_DATE_FORMAT)}",
                    style = type.meta,
                    color = colors.paper,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PromiseOptionPill(
                label = "None",
                selected = modal.deadlineOffsetDays == null && modal.customDeadlineDate == null,
                onClick = { onIntent(ProjectsIntent.SelectCreateProjectDeadlineOffset(null)) },
            )
            DEADLINE_PRESET_DAYS.forEach { days ->
                PromiseOptionPill(
                    label = "${days}d",
                    selected = modal.customDeadlineDate == null && modal.deadlineOffsetDays == days,
                    onClick = { onIntent(ProjectsIntent.SelectCreateProjectDeadlineOffset(days)) },
                )
            }
            PromiseOptionPill(
                label = modal.customDeadlineDate?.format(SHEET_DATE_FORMAT) ?: "Pick date",
                selected = modal.customDeadlineDate != null,
                onClick = { onIntent(ProjectsIntent.ToggleCreateProjectDatePicker(true)) },
            )
        }

        Spacer(Modifier.height(18.dp))
        PromisePrimaryButton(
            text = "Create Project",
            onClick = { onIntent(ProjectsIntent.SubmitCreateProject) },
            trailingIcon = { PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.inkNight, size = 20.dp) },
        )
    }
}

@Composable
private fun EditProjectSheetContent(
    modal: ProjectsModal.EditProject,
    logicalDate: LocalDate,
    onIntent: (ProjectsIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val presetDates = DEADLINE_PRESET_DAYS.map { days -> days to logicalDate.plusDays(days.toLong()) }
    val hasCustomCurrentDate = modal.deadlineDate != null && presetDates.none { it.second == modal.deadlineDate }
    var armedDelete by remember(modal.projectId) { mutableStateOf(false) }

    LaunchedEffect(armedDelete) {
        if (armedDelete) {
            delay(4_000L)
            armedDelete = false
        }
    }

    if (modal.showDatePicker) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            PromiseDatePickerContent(
                title = "Project Deadline",
                initialDate = modal.deadlineDate ?: logicalDate.plusDays(14),
                todayDate = logicalDate,
                onSelectDate = { picked -> onIntent(ProjectsIntent.SelectEditProjectDeadline(picked)) },
                onClearDate = { onIntent(ProjectsIntent.SelectEditProjectDeadline(null)) },
                onClose = { onIntent(ProjectsIntent.ToggleEditProjectDatePicker(false)) },
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        PromiseSheetHeader(
            title = "Edit Project",
            onClose = { onIntent(ProjectsIntent.DismissModal) },
        )
        Spacer(Modifier.height(14.dp))

        PromiseTextField(
            value = modal.name,
            onValueChange = { onIntent(ProjectsIntent.UpdateEditProjectName(it)) },
            placeholder = "Project name",
            isError = modal.validationError != null,
            onImeAction = { onIntent(ProjectsIntent.SubmitEditProject) },
        )
        if (modal.validationError != null) {
            Spacer(Modifier.height(6.dp))
            PromiseText(text = modal.validationError, style = type.meta, color = colors.rose)
        }

        Spacer(Modifier.height(18.dp))
        PromiseText(text = "Color tag", style = type.sectionLabel, color = colors.textSecondary)
        Spacer(Modifier.height(6.dp))
        ColorPaletteRow(
            selectedColorHex = modal.colorHex,
            onSelect = { onIntent(ProjectsIntent.SelectEditProjectColor(it)) },
        )

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PromiseText(text = "Deadline", style = type.sectionLabel, color = colors.textSecondary)
            if (modal.deadlineDate != null) {
                PromiseText(
                    text = "Target · ${modal.deadlineDate.format(SHEET_DATE_FORMAT)}",
                    style = type.meta,
                    color = colors.paper,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PromiseOptionPill(
                label = "None",
                selected = modal.deadlineDate == null,
                onClick = { onIntent(ProjectsIntent.SelectEditProjectDeadline(null)) },
            )
            presetDates.forEach { (days, date) ->
                PromiseOptionPill(
                    label = "+${days}d",
                    selected = modal.deadlineDate == date,
                    onClick = { onIntent(ProjectsIntent.SelectEditProjectDeadline(date)) },
                )
            }
            PromiseOptionPill(
                label = if (hasCustomCurrentDate) {
                    modal.deadlineDate?.format(SHEET_DATE_FORMAT) ?: "Pick date"
                } else {
                    "Pick date"
                },
                selected = hasCustomCurrentDate,
                onClick = { onIntent(ProjectsIntent.ToggleEditProjectDatePicker(true)) },
            )
        }

        Spacer(Modifier.height(18.dp))
        PromisePrimaryButton(
            text = "Save Changes",
            onClick = { onIntent(ProjectsIntent.SubmitEditProject) },
        )

        Spacer(Modifier.height(28.dp))
        if (armedDelete && modal.hasCompletedTodayTasks) {
            PromiseText(
                text = "Completed tasks pushed to Today will revoke today's XP.",
                style = type.meta,
                color = colors.rose,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        PromiseDestructiveButton(
            text = if (armedDelete) "Tap again to delete" else "Delete Project",
            onClick = {
                if (armedDelete) {
                    onIntent(ProjectsIntent.DeleteProject(modal.projectId))
                } else {
                    armedDelete = true
                }
            },
        )
    }
}

@Composable
private fun AddTaskSheetContent(
    modal: ProjectsModal.AddTask,
    onIntent: (ProjectsIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val isSignal = modal.kind == TaskKind.SIGNAL

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        PromiseSheetHeader(
            title = "Add Task",
            onClose = { onIntent(ProjectsIntent.DismissModal) },
        )
        Spacer(Modifier.height(14.dp))

        PromiseTextField(
            value = modal.title,
            onValueChange = { onIntent(ProjectsIntent.UpdateAddTaskTitle(it)) },
            placeholder = "e.g. Finalize Firestore rules",
            isError = modal.validationError != null,
            onImeAction = { onIntent(ProjectsIntent.SubmitAddTask) },
        )
        if (modal.validationError != null) {
            Spacer(Modifier.height(6.dp))
            PromiseText(text = modal.validationError, style = type.meta, color = colors.rose)
        }

        Spacer(Modifier.height(16.dp))
        PromiseSegmentedPair(
            leftLabel = "Signal",
            rightLabel = "Noise",
            isLeftSelected = isSignal,
            onSelectLeft = { onIntent(ProjectsIntent.SelectAddTaskKind(TaskKind.SIGNAL)) },
            onSelectRight = { onIntent(ProjectsIntent.SelectAddTaskKind(TaskKind.NOISE)) },
            leftLeading = {
                PromiseStickerIcon(
                    icon = StickerIcon.Bolt,
                    accentColor = colors.streakOrange,
                    size = 20.dp,
                )
            },
            rightLeading = {
                PromiseMinimalIcon(
                    icon = MinimalIcon.Checklist,
                    tint = if (!isSignal) colors.inkNight else colors.textSecondary,
                    size = 18.dp,
                )
            },
        )

        Spacer(Modifier.height(20.dp))
        PromisePrimaryButton(
            text = "Add Task",
            onClick = { onIntent(ProjectsIntent.SubmitAddTask) },
            trailingIcon = { PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.inkNight, size = 20.dp) },
        )
    }
}

@Composable
private fun TaskActionsSheetContent(
    modal: ProjectsModal.TaskActions,
    logicalDate: LocalDate,
    onIntent: (ProjectsIntent) -> Unit,
) {
    val task = modal.task
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val isSyncedToday = task.pushedToTodayDate == logicalDate
    val isSignal = task.kind == TaskKind.SIGNAL
    val nextKindLabel = if (isSignal) "Noise" else "Signal"
    val titleChanged = modal.draftTitle.trim() != task.title
    var confirmDeleteArmed by remember(task.id) { mutableStateOf(false) }

    LaunchedEffect(confirmDeleteArmed) {
        if (confirmDeleteArmed) {
            delay(4_000L)
            confirmDeleteArmed = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        PromiseSheetHeader(
            title = "Task Options",
            onClose = { onIntent(ProjectsIntent.DismissModal) },
        )
        Spacer(Modifier.height(14.dp))

        PromiseTextField(
            value = modal.draftTitle,
            onValueChange = { onIntent(ProjectsIntent.UpdateEditTaskTitle(it)) },
            placeholder = "Task title",
            isError = modal.validationError != null,
            onImeAction = { onIntent(ProjectsIntent.SaveEditTaskTitle) },
        )
        if (modal.validationError != null) {
            Spacer(Modifier.height(6.dp))
            PromiseText(text = modal.validationError, style = type.meta, color = colors.rose)
        }
        if (titleChanged) {
            Spacer(Modifier.height(10.dp))
            PromisePrimaryButton(
                text = "Save Title",
                onClick = { onIntent(ProjectsIntent.SaveEditTaskTitle) },
            )
        }

        Spacer(Modifier.height(14.dp))

        if (!task.isCompleted && !isSyncedToday) {
            PromiseOutlinedCard(
                onClick = { onIntent(ProjectsIntent.PushTaskToToday(task.id)) },
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PromiseMinimalIcon(
                        icon = MinimalIcon.Plus,
                        tint = colors.paper,
                        size = 24.dp,
                    )
                    PromiseText(
                        text = "Push to Today",
                        style = type.title,
                        modifier = Modifier.weight(1f),
                    )
                    PromiseMinimalIcon(
                        icon = MinimalIcon.ChevronRight,
                        tint = colors.textSecondary,
                        size = 20.dp,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        } else if (isSyncedToday) {
            PromiseInfoRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PromiseMinimalIcon(
                        icon = MinimalIcon.Check,
                        tint = colors.mint,
                        size = 22.dp,
                    )
                    PromiseText(
                        text = "Synced with Today",
                        style = type.title,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        PromiseOutlinedCard(
            onClick = { onIntent(ProjectsIntent.ToggleTaskKind(task.id)) },
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PromiseMinimalIcon(
                    icon = MinimalIcon.Swap,
                    tint = colors.paper,
                    size = 24.dp,
                )
                PromiseText(
                    text = "Switch to $nextKindLabel",
                    style = type.title,
                    modifier = Modifier.weight(1f),
                )
                PromiseMinimalIcon(
                    icon = MinimalIcon.ChevronRight,
                    tint = colors.textSecondary,
                    size = 20.dp,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        PromiseDestructiveButton(
            text = when {
                task.isCompleted && confirmDeleteArmed -> "Tap again to delete & revoke"
                task.isCompleted -> "Delete & Revoke ${XpEconomy.taskBaseXp(task.kind)} XP"
                else -> "Delete Task"
            },
            onClick = {
                if (task.isCompleted && !confirmDeleteArmed) {
                    confirmDeleteArmed = true
                } else {
                    onIntent(ProjectsIntent.DeleteTask(task.id))
                }
            },
        )
    }
}

@Composable
private fun SignalSlotsFullSheetContent(
    task: ProjectTask,
    onIntent: (ProjectsIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PromiseSheetHeader(
            title = "Signal slots full (3/3)",
            onClose = { onIntent(ProjectsIntent.DismissModal) },
            leadingIcon = {
                PromiseStickerIcon(
                    icon = StickerIcon.Bolt,
                    accentColor = colors.streakOrange,
                    size = 28.dp,
                )
            },
        )
        Spacer(Modifier.height(14.dp))
        PromiseText(
            text = "Delete an existing Signal task in Today to replace it, or push this task as Noise:",
            style = type.body,
            color = colors.textSecondary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        PromiseInfoRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            PromiseText(
                text = "\"${task.title}\"",
                style = type.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(20.dp))
        PromisePrimaryButton(
            text = "Push as Noise (+${XpEconomy.NOISE_TASK_XP} XP)",
            onClick = { onIntent(ProjectsIntent.ConfirmPushTaskAsNoise(task.id)) },
        )
        Spacer(Modifier.height(10.dp))
        PromiseSecondaryButton(
            text = "Cancel",
            onClick = { onIntent(ProjectsIntent.DismissModal) },
        )
    }
}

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
                task = active.task,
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
    val resolvedDate = modal.deadlineOffsetDays?.let { logicalDate.plusDays(it.toLong()) }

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
                selected = modal.deadlineOffsetDays == null,
                onClick = { onIntent(ProjectsIntent.SelectCreateProjectDeadlineOffset(null)) },
            )
            DEADLINE_PRESET_DAYS.forEach { days ->
                PromiseOptionPill(
                    label = "${days}d",
                    selected = modal.deadlineOffsetDays == days,
                    onClick = { onIntent(ProjectsIntent.SelectCreateProjectDeadlineOffset(days)) },
                )
            }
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
            if (hasCustomCurrentDate) {
                modal.deadlineDate?.let { customDate ->
                    PromiseOptionPill(
                        label = customDate.format(SHEET_DATE_FORMAT),
                        selected = true,
                        onClick = {},
                    )
                }
            }
            presetDates.forEach { (days, date) ->
                PromiseOptionPill(
                    label = "+${days}d",
                    selected = modal.deadlineDate == date,
                    onClick = { onIntent(ProjectsIntent.SelectEditProjectDeadline(date)) },
                )
            }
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

        Spacer(Modifier.height(12.dp))
        PromiseText(
            text = if (isSignal) {
                "+${XpEconomy.SIGNAL_TASK_XP} XP · High-leverage milestone · Long-press later to push to Today"
            } else {
                "+${XpEconomy.NOISE_TASK_XP} XP · Maintenance task · Long-press later to push to Today"
            },
            style = type.meta,
            color = colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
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
    task: ProjectTask,
    logicalDate: LocalDate,
    onIntent: (ProjectsIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val isSyncedToday = task.pushedToTodayDate == logicalDate
    val isSignal = task.kind == TaskKind.SIGNAL
    val nextKindLabel = if (isSignal) {
        "Noise (${XpEconomy.NOISE_TASK_XP} XP)"
    } else {
        "Signal (${XpEconomy.SIGNAL_TASK_XP} XP)"
    }
    val currentKindLabel = if (isSignal) {
        "Signal (${XpEconomy.SIGNAL_TASK_XP} XP)"
    } else {
        "Noise (${XpEconomy.NOISE_TASK_XP} XP)"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        PromiseSheetHeader(
            title = task.title,
            onClose = { onIntent(ProjectsIntent.DismissModal) },
        )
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
                    Column(modifier = Modifier.weight(1f)) {
                        PromiseText(text = "Push to Today", style = type.title)
                        PromiseText(
                            text = "Sync as $currentKindLabel",
                            style = type.body,
                            color = colors.textSecondary,
                        )
                    }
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
                    Column(modifier = Modifier.weight(1f)) {
                        PromiseText(text = "Synced with Today", style = type.title)
                        PromiseText(
                            text = "Completion stays in sync both ways",
                            style = type.body,
                            color = colors.textSecondary,
                        )
                    }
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
                Column(modifier = Modifier.weight(1f)) {
                    PromiseText(text = "Switch to $nextKindLabel", style = type.title)
                    PromiseText(
                        text = if (isSyncedToday) "Also updates your Today list" else "Reclassifies task XP value",
                        style = type.body,
                        color = colors.textSecondary,
                    )
                }
                PromiseMinimalIcon(
                    icon = MinimalIcon.ChevronRight,
                    tint = colors.textSecondary,
                    size = 20.dp,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        PromiseDestructiveButton(
            text = if (task.isCompleted) {
                "Delete & Revoke ${XpEconomy.taskBaseXp(task.kind)} XP"
            } else {
                "Delete Task"
            },
            onClick = { onIntent(ProjectsIntent.DeleteTask(task.id)) },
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

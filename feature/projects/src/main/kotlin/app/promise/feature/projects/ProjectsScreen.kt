package app.promise.feature.projects

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.core.data.repository.ProjectWithTasks
import app.promise.core.designsystem.component.PromiseBottomScrollFade
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseFeedbackPill
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromiseSectionHeader
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.PromiseToastHost
import app.promise.core.designsystem.component.PromiseTopBar
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.sound.PromiseSoundCue
import app.promise.core.designsystem.theme.PromiseLayout
import app.promise.core.designsystem.theme.PromiseLedge
import app.promise.core.designsystem.theme.PromiseShapes
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.model.ProjectTask
import app.promise.core.domain.model.TaskKind
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val PROJECT_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

@Composable
fun ProjectsRoute(
    modifier: Modifier = Modifier,
    viewModel: ProjectsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(enabled = state.hasActiveOverlay) {
        viewModel.onIntent(ProjectsIntent.HandleBack)
    }

    LaunchedEffect(state.toast?.id) {
        if (state.toast != null) {
            delay(2_600L)
            viewModel.onIntent(ProjectsIntent.DismissToast)
        }
    }

    ProjectsScreen(
        state = state,
        onIntent = viewModel::onIntent,
        modifier = modifier,
    )
}

@Composable
fun ProjectsScreen(
    state: ProjectsUiState,
    onIntent: (ProjectsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors

    Box(modifier = modifier.fillMaxSize()) {
        val selectedProject = state.selectedProject
        if (state.subView is ProjectsSubView.Detail && selectedProject != null) {
            ProjectDetailContent(
                item = selectedProject,
                logicalDate = state.logicalDate,
                onIntent = onIntent,
            )
        } else {
            ProjectsHubContent(
                state = state,
                onIntent = onIntent,
            )
        }

        // Transient XP / Project Clear / Rank-Up / Warning Pill
        PromiseToastHost(
            toast = state.toast,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 80.dp),
        ) { toast ->
            val accent = when (toast.tone) {
                ProjectsToastTone.XP_GAIN -> colors.xpBlue
                ProjectsToastTone.PROJECT_CLEAR -> colors.sun
                ProjectsToastTone.RANK_UP -> colors.sun
                ProjectsToastTone.REVOKED -> colors.rose
                ProjectsToastTone.WARNING -> colors.streakOrange
                ProjectsToastTone.INFO -> colors.paper
            }
            PromiseFeedbackPill(
                text = toast.message,
                accentColor = accent,
                leadingIcon = when (toast.tone) {
                    ProjectsToastTone.XP_GAIN, ProjectsToastTone.REVOKED -> {
                        { PromiseFlatBoltIcon(color = accent, size = 18.dp) }
                    }

                    ProjectsToastTone.PROJECT_CLEAR -> {
                        { PromiseStickerIcon(StickerIcon.Trophy, colors.sun, size = 20.dp) }
                    }

                    ProjectsToastTone.RANK_UP -> {
                        { PromiseStickerIcon(StickerIcon.Crown, colors.sun, size = 20.dp) }
                    }

                    ProjectsToastTone.WARNING -> {
                        { PromiseStickerIcon(StickerIcon.Flame, colors.streakOrange, size = 18.dp) }
                    }

                    ProjectsToastTone.INFO -> null
                },
            )
        }

        ProjectsModalHost(state = state, onIntent = onIntent)
    }
}

@Composable
private fun ProjectsHubContent(
    state: ProjectsUiState,
    onIntent: (ProjectsIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = PromiseLayout.maxContentWidth)
                .height(PromiseLayout.topBarHeight)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PromiseText(text = "Projects", style = type.display)
        }

        if (state.isLoading) {
            ProjectsLoadingSkeleton(modifier = Modifier.weight(1f))
        } else if (state.projects.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = PromiseLayout.maxContentWidth)
                    .padding(horizontal = 28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PromiseStickerIcon(
                    icon = StickerIcon.Rocket,
                    accentColor = colors.streakOrange,
                    size = 56.dp,
                )
                Spacer(Modifier.height(16.dp))
                PromiseText(
                    text = "No projects yet",
                    style = type.headline.copy(textAlign = TextAlign.Center),
                )
            }
        } else {
            val active = state.activeProjects
            val cleared = state.clearedProjects

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = PromiseLayout.maxContentWidth)
                            .padding(horizontal = PromiseLayout.screenMargin, vertical = 10.dp),
                    ) {
                        if (active.isNotEmpty()) {
                            PromiseSectionHeader(
                                title = "Active",
                                countLabel = "${active.size}",
                            )
                            Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))
                            Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
                                active.forEach { item ->
                                    ProjectSummaryCard(
                                        item = item,
                                        logicalDate = state.logicalDate,
                                        onClick = { onIntent(ProjectsIntent.OpenProjectDetail(item.project.id)) },
                                        onLongClick = { onIntent(ProjectsIntent.OpenEditProject(item.project.id)) },
                                    )
                                }
                            }
                        }

                        if (cleared.isNotEmpty()) {
                            if (active.isNotEmpty()) {
                                Spacer(Modifier.height(PromiseLayout.sectionGap))
                            }
                            PromiseSectionHeader(
                                title = "Cleared",
                                countLabel = "${cleared.size}",
                            )
                            Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))
                            Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
                                cleared.forEach { item ->
                                    ProjectSummaryCard(
                                        item = item,
                                        logicalDate = state.logicalDate,
                                        onClick = { onIntent(ProjectsIntent.OpenProjectDetail(item.project.id)) },
                                        onLongClick = { onIntent(ProjectsIntent.OpenEditProject(item.project.id)) },
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(24.dp))
                    }
                }

                PromiseBottomScrollFade(
                    visible = scrollState.canScrollForward,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }

        // Floating primary CTA on #090B18 (zero divider lines)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = PromiseLayout.maxContentWidth)
                .padding(horizontal = PromiseLayout.screenMargin, vertical = 8.dp),
        ) {
            PromisePrimaryButton(
                text = "New Project",
                onClick = { onIntent(ProjectsIntent.OpenCreateProject) },
                trailingIcon = {
                    PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.inkNight, size = 21.dp)
                },
            )
        }
    }
}

@Composable
private fun ProjectSummaryCard(
    item: ProjectWithTasks,
    logicalDate: LocalDate,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val project = item.project
    val accent = Color(project.colorHex)
    val isCleared = project.clearBonusAwarded && item.totalCount > 0 && item.completedCount == item.totalCount
    val deadline = project.deadlineDate
    val isOverdue = !isCleared && deadline != null && deadline.isBefore(logicalDate)

    val countText = if (item.totalCount == 0) {
        "No tasks yet"
    } else {
        "${item.completedCount} of ${item.totalCount} tasks"
    }
    val statusText = when {
        isCleared -> "Cleared"
        isOverdue -> "Overdue"
        deadline != null -> "Due ${deadline.format(PROJECT_DATE_FORMAT)}"
        else -> null
    }

    PromiseOutlinedCard(
        onClick = onClick,
        onLongClick = onLongClick,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseStickerIcon(
                icon = if (isCleared) StickerIcon.Trophy else StickerIcon.Rocket,
                accentColor = if (isCleared) colors.sun else accent,
                size = 32.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                PromiseText(
                    text = project.name,
                    style = type.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PromiseText(
                        text = if (statusText != null) "$countText · " else countText,
                        style = type.body,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                    if (statusText != null) {
                        PromiseText(
                            text = statusText,
                            style = type.body,
                            color = if (isOverdue) colors.rose else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                PromiseProgressBar(
                    progress = item.completionFraction,
                    fillColor = accent,
                    height = 6.dp,
                )
            }
            PromiseMinimalIcon(
                icon = MinimalIcon.ChevronRight,
                tint = colors.textSecondary,
                size = 20.dp,
            )
        }
    }
}

@Composable
private fun ProjectDetailContent(
    item: ProjectWithTasks,
    logicalDate: LocalDate,
    onIntent: (ProjectsIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val project = item.project
    val accent = Color(project.colorHex)
    val signalTasks = item.tasks.filter { it.kind == TaskKind.SIGNAL }
    val noiseTasks = item.tasks.filter { it.kind == TaskKind.NOISE }
    val isIncomplete = item.totalCount == 0 || item.completedCount < item.totalCount
    val deadline = project.deadlineDate
    val isOverdue = deadline != null && deadline.isBefore(logicalDate) && isIncomplete

    val fadeStartPx = with(density) { 68.dp.toPx() }
    val fadeRangePx = with(density) { 56.dp.toPx() }.coerceAtLeast(1f)
    val headerTitleAlpha by remember(scrollState, fadeStartPx, fadeRangePx) {
        derivedStateOf {
            ((scrollState.value - fadeStartPx) / fadeRangePx).coerceIn(0f, 1f)
        }
    }

    val heroSubtitle = when {
        item.totalCount == 0 -> "No tasks yet"
        project.clearBonusAwarded -> "${item.completedCount} of ${item.totalCount} tasks done · Cleared"
        else -> "${item.completedCount} of ${item.totalCount} tasks done"
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PromiseTopBar(
            title = project.name,
            titleAlpha = headerTitleAlpha,
            onBack = { onIntent(ProjectsIntent.ReturnToHub) },
            backContentDescription = "Back to projects",
            trailingSlot = {
                Box(
                    modifier = Modifier
                        .size(PromiseLayout.minTouch)
                        .semantics { contentDescription = "Edit project" }
                        .clickable(role = Role.Button) {
                            onIntent(ProjectsIntent.OpenEditProject(project.id))
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    PromiseMinimalIcon(
                        icon = MinimalIcon.Pencil,
                        tint = colors.textSecondary,
                        size = 20.dp,
                    )
                }
            },
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = PromiseLayout.maxContentWidth)
                        .padding(horizontal = PromiseLayout.screenMargin, vertical = 6.dp),
                ) {
                    // Centered Hero matching Style Board 03 · Projects (Detail View)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PromiseStickerIcon(
                            icon = if (project.clearBonusAwarded) StickerIcon.Trophy else StickerIcon.Rocket,
                            accentColor = if (project.clearBonusAwarded) colors.sun else accent,
                            size = 52.dp,
                        )
                        Spacer(Modifier.height(12.dp))
                        PromiseText(
                            text = project.name,
                            style = type.display.copy(textAlign = TextAlign.Center),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        PromiseText(
                            text = heroSubtitle,
                            style = type.body.copy(textAlign = TextAlign.Center),
                            color = colors.textSecondary,
                        )
                        if (deadline != null) {
                            Spacer(Modifier.height(4.dp))
                            PromiseText(
                                text = if (isOverdue) {
                                    "Overdue · ${deadline.format(PROJECT_DATE_FORMAT)}"
                                } else {
                                    "Due ${deadline.format(PROJECT_DATE_FORMAT)}"
                                },
                                style = type.meta,
                                color = if (isOverdue) colors.rose else colors.textSecondary,
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        PromiseProgressBar(
                            progress = item.completionFraction,
                            fillColor = accent,
                            height = 8.dp,
                            modifier = Modifier.fillMaxWidth(0.62f),
                        )
                    }

                    if (item.tasks.isEmpty()) {
                        Spacer(Modifier.height(PromiseLayout.sectionGap))
                        PromiseOutlinedCard(
                            onClick = { onIntent(ProjectsIntent.OpenAddTask(project.id)) },
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                PromiseStickerIcon(
                                    icon = StickerIcon.Bolt,
                                    accentColor = colors.streakOrange,
                                    size = 30.dp,
                                )
                                PromiseText(
                                    text = "Add your first task",
                                    style = type.title,
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                                PromiseMinimalIcon(
                                    icon = MinimalIcon.Plus,
                                    tint = colors.textSecondary,
                                    size = 20.dp,
                                )
                            }
                        }
                    } else {
                        if (signalTasks.isNotEmpty()) {
                            Spacer(Modifier.height(PromiseLayout.sectionGap))
                            PromiseSectionHeader(
                                title = "Signal",
                                countLabel = "${signalTasks.size}",
                            )
                            Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))
                            Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
                                signalTasks.forEach { task ->
                                    ProjectTaskRowCard(
                                        task = task,
                                        logicalDate = logicalDate,
                                        onToggle = { onIntent(ProjectsIntent.ToggleTaskCompletion(task.id)) },
                                        onOpenActions = { onIntent(ProjectsIntent.OpenTaskActions(task)) },
                                    )
                                }
                            }
                        }

                        if (noiseTasks.isNotEmpty()) {
                            Spacer(Modifier.height(PromiseLayout.sectionGap))
                            PromiseSectionHeader(
                                title = "Noise",
                                countLabel = "${noiseTasks.size}",
                            )
                            Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))
                            Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
                                noiseTasks.forEach { task ->
                                    ProjectTaskRowCard(
                                        task = task,
                                        logicalDate = logicalDate,
                                        onToggle = { onIntent(ProjectsIntent.ToggleTaskCompletion(task.id)) },
                                        onOpenActions = { onIntent(ProjectsIntent.OpenTaskActions(task)) },
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                }
            }

            PromiseBottomScrollFade(
                visible = scrollState.canScrollForward,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // Floating primary CTA on #090B18 (zero divider lines)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = PromiseLayout.maxContentWidth)
                .padding(horizontal = PromiseLayout.screenMargin, vertical = 8.dp),
        ) {
            PromisePrimaryButton(
                text = "Add Task",
                onClick = { onIntent(ProjectsIntent.OpenAddTask(project.id)) },
                trailingIcon = {
                    PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.inkNight, size = 21.dp)
                },
            )
        }
    }
}

@Composable
private fun ProjectTaskRowCard(
    task: ProjectTask,
    logicalDate: LocalDate,
    onToggle: () -> Unit,
    onOpenActions: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val soundEnabled = PromiseTheme.soundEffectsEnabled
    val soundPlayer = PromiseTheme.soundPlayer
    val isSignal = task.kind == TaskKind.SIGNAL
    val subtitle = when {
        task.isCompleted -> "Completed"
        task.pushedToTodayDate == logicalDate -> "Added to Today"
        else -> null
    }

    // Separate tap zones: card body opens task actions/edit; dedicated 48dp right ring toggles completion
    PromiseOutlinedCard(
        onClick = onOpenActions,
        onLongClick = onOpenActions,
        contentPadding = PaddingValues(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isSignal) {
                PromiseStickerIcon(
                    icon = StickerIcon.Bolt,
                    accentColor = if (task.isCompleted) colors.textTertiary else colors.streakOrange,
                    size = 29.dp,
                )
            } else {
                PromiseMinimalIcon(
                    icon = MinimalIcon.Checklist,
                    tint = if (task.isCompleted) colors.textTertiary else colors.textSecondary,
                    size = 24.dp,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                PromiseText(
                    text = task.title,
                    style = type.title,
                    color = if (task.isCompleted) colors.textTertiary else colors.paper,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    PromiseText(
                        text = subtitle,
                        style = type.body,
                        color = if (task.isCompleted) colors.textTertiary else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(PromiseLayout.minTouch)
                    .clip(CircleShape)
                    .semantics {
                        contentDescription = if (task.isCompleted) {
                            "Mark ${task.title} incomplete"
                        } else {
                            "Complete ${task.title}"
                        }
                    }
                    .clickable(role = Role.Checkbox) {
                        if (!task.isCompleted && soundEnabled) {
                            soundPlayer.play(PromiseSoundCue.TASK_COMPLETE)
                        }
                        onToggle()
                    },
                contentAlignment = Alignment.Center,
            ) {
                PromiseCompletionRing(checked = task.isCompleted)
            }
        }
    }
}

@Composable
private fun ProjectsLoadingSkeleton(modifier: Modifier = Modifier) {
    val colors = PromiseTheme.colors
    val cardShape = PromiseShapes.card
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PromiseLayout.screenMargin, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap),
    ) {
        repeat(3) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(cardShape)
                    .background(colors.inkNight)
                    .border(PromiseLedge.stroke, colors.slateRaised, cardShape)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.slateRaised),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(14.dp)
                            .clip(PromiseShapes.pill)
                            .background(colors.slateRaised),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.38f)
                            .height(10.dp)
                            .clip(PromiseShapes.pill)
                            .background(colors.slateRaised),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(PromiseShapes.pill)
                            .background(colors.slateRaised),
                    )
                }
            }
        }
    }
}

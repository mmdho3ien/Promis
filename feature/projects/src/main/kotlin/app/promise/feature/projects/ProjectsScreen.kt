package app.promise.feature.projects

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.core.data.repository.ProjectWithTasks
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseFeedbackPill
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.sound.PromiseSoundCue
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.model.ProjectTask
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.xp.XpEconomy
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
                showClearedBanner = state.clearedBannerProjectId == selectedProject.project.id,
                onIntent = onIntent,
            )
        } else {
            ProjectsHubContent(
                state = state,
                onIntent = onIntent,
            )
        }

        // Transient XP / Project Clear / Rank-Up / Warning Pill
        AnimatedVisibility(
            visible = state.toast != null,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(150)),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 80.dp),
        ) {
            state.toast?.let { toast ->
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

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(start = 20.dp, end = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PromiseText(text = "Projects", style = type.display)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = "New project" }
                    .clickable { onIntent(ProjectsIntent.OpenCreateProject) },
                contentAlignment = Alignment.Center,
            ) {
                PromiseMinimalIcon(icon = MinimalIcon.Plus, size = 24.dp)
            }
        }

        if (state.isLoading) {
            ProjectsLoadingSkeleton(modifier = Modifier.weight(1f))
        } else if (state.projects.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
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
                Spacer(Modifier.height(6.dp))
                PromiseText(
                    text = "Flat task lists split by Signal and Noise. Clear a project once for +${XpEconomy.PROJECT_CLEAR_BONUS_XP} XP.",
                    style = type.body.copy(textAlign = TextAlign.Center),
                    color = colors.textSecondary,
                )
            }
        } else {
            val active = state.activeProjects
            val cleared = state.clearedProjects

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                if (active.isNotEmpty()) {
                    ProjectsSectionHeader(
                        title = "Active",
                        trailing = "${active.size}",
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        Spacer(Modifier.height(28.dp))
                    }
                    ProjectsSectionHeader(
                        title = "Cleared",
                        trailing = "${cleared.size}",
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

                Spacer(Modifier.height(16.dp))
            }
        }

        // Floating primary CTA on #090B18 (zero divider lines)
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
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

    val subtitle = buildString {
        if (item.totalCount == 0) {
            append("No tasks yet")
        } else {
            append("${item.completedCount} of ${item.totalCount} tasks")
        }
        val deadline = project.deadlineDate
        when {
            isCleared -> append(" · Cleared")
            deadline != null && deadline.isBefore(logicalDate) -> append(" · Overdue")
            deadline != null -> append(" · Due ${deadline.format(PROJECT_DATE_FORMAT)}")
            else -> append(" · +${XpEconomy.PROJECT_CLEAR_BONUS_XP} XP bonus")
        }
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
                PromiseText(
                    text = subtitle,
                    style = type.body,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
    showClearedBanner: Boolean,
    onIntent: (ProjectsIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val project = item.project
    val accent = Color(project.colorHex)
    val signalTasks = item.tasks.filter { it.kind == TaskKind.SIGNAL }
    val noiseTasks = item.tasks.filter { it.kind == TaskKind.NOISE }
    val isIncomplete = item.totalCount == 0 || item.completedCount < item.totalCount
    val deadline = project.deadlineDate
    val isOverdue = deadline != null && deadline.isBefore(logicalDate) && isIncomplete

    val heroSubtitle = when {
        item.totalCount == 0 -> "No tasks yet · +${XpEconomy.PROJECT_CLEAR_BONUS_XP} XP clear bonus"
        project.clearBonusAwarded -> "${item.completedCount} of ${item.totalCount} tasks done · +${XpEconomy.PROJECT_CLEAR_BONUS_XP} XP bonus claimed"
        else -> "${item.completedCount} of ${item.totalCount} tasks done · +${XpEconomy.PROJECT_CLEAR_BONUS_XP} XP clear bonus"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Style Board 03 · Top Bar: Back (left), "Projects" (center), Edit + Plus (right)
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
                    .semantics { contentDescription = "Back to projects" }
                    .clickable { onIntent(ProjectsIntent.ReturnToHub) },
                contentAlignment = Alignment.Center,
            ) {
                PromiseMinimalIcon(icon = MinimalIcon.Back, size = 24.dp)
            }

            PromiseText(
                text = "Projects",
                style = type.title.copy(fontSize = 18.sp),
                modifier = Modifier.align(Alignment.Center),
            )

            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = "Edit project" }
                        .clickable { onIntent(ProjectsIntent.OpenEditProject(project.id)) },
                    contentAlignment = Alignment.Center,
                ) {
                    PromiseMinimalIcon(
                        icon = MinimalIcon.Pencil,
                        tint = colors.textSecondary,
                        size = 20.dp,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = "Add task" }
                        .clickable { onIntent(ProjectsIntent.OpenAddTask(project.id)) },
                    contentAlignment = Alignment.Center,
                ) {
                    PromiseMinimalIcon(icon = MinimalIcon.Plus, size = 24.dp)
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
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
                    style = type.display.copy(fontSize = 25.sp, textAlign = TextAlign.Center),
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
                    modifier = Modifier.width(190.dp),
                )
            }

            AnimatedVisibility(
                visible = showClearedBanner,
                enter = fadeIn(tween(200)) + slideInVertically(initialOffsetY = { -it / 4 }),
                exit = fadeOut(tween(150)),
            ) {
                Column {
                    Spacer(Modifier.height(20.dp))
                    PromisePromoCard(contentPadding = PaddingValues(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            PromiseStickerIcon(
                                icon = StickerIcon.Trophy,
                                accentColor = colors.sun,
                                size = 38.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                PromiseText(text = "Project Cleared!", style = type.headline)
                                PromiseText(
                                    text = "+${XpEconomy.PROJECT_CLEAR_BONUS_XP} XP one-time bonus added to your ledger",
                                    style = type.body,
                                    color = colors.textSecondary,
                                )
                            }
                            PromiseSecondaryButton(
                                text = "Nice",
                                onClick = { onIntent(ProjectsIntent.DismissClearedBanner) },
                            )
                        }
                    }
                }
            }

            if (item.tasks.isEmpty()) {
                Spacer(Modifier.height(28.dp))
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
                        Column(modifier = Modifier.weight(1f)) {
                            PromiseText(text = "Add your first task", style = type.title)
                            PromiseText(
                                text = "Tag high-leverage milestones as Signal (${XpEconomy.SIGNAL_TASK_XP} XP) or maintenance as Noise (${XpEconomy.NOISE_TASK_XP} XP)",
                                style = type.body,
                                color = colors.textSecondary,
                            )
                        }
                        PromiseMinimalIcon(
                            icon = MinimalIcon.Plus,
                            tint = colors.violet,
                            size = 22.dp,
                        )
                    }
                }
            } else {
                if (signalTasks.isNotEmpty()) {
                    Spacer(Modifier.height(28.dp))
                    ProjectsSectionHeader(
                        title = "Signal Tasks",
                        trailing = "${XpEconomy.SIGNAL_TASK_XP} XP",
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        signalTasks.forEach { task ->
                            ProjectTaskRowCard(
                                task = task,
                                logicalDate = logicalDate,
                                onToggle = { onIntent(ProjectsIntent.ToggleTaskCompletion(task.id)) },
                                onLongPress = { onIntent(ProjectsIntent.OpenTaskActions(task)) },
                            )
                        }
                    }
                }

                if (noiseTasks.isNotEmpty()) {
                    Spacer(Modifier.height(28.dp))
                    ProjectsSectionHeader(
                        title = "Noise Tasks",
                        trailing = "${XpEconomy.NOISE_TASK_XP} XP",
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        noiseTasks.forEach { task ->
                            ProjectTaskRowCard(
                                task = task,
                                logicalDate = logicalDate,
                                onToggle = { onIntent(ProjectsIntent.ToggleTaskCompletion(task.id)) },
                                onLongPress = { onIntent(ProjectsIntent.OpenTaskActions(task)) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }

        // Floating primary CTA on #090B18 (zero divider lines)
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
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
    onLongPress: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val soundEnabled = PromiseTheme.soundEffectsEnabled
    val soundPlayer = PromiseTheme.soundPlayer
    val isSignal = task.kind == TaskKind.SIGNAL
    val subtitle = when {
        task.isCompleted -> "Completed"
        task.pushedToTodayDate == logicalDate -> "Added to Today"
        else -> "Hold for + Today & options"
    }

    // Strictly One Card, One Thought (DESIGN.md): [Leading Icon] + [Title + 1 calm subtitle] + [Right #9178E6 Ring]
    PromiseOutlinedCard(
        onClick = {
            if (!task.isCompleted && soundEnabled) {
                soundPlayer.play(PromiseSoundCue.TASK_COMPLETE)
            }
            onToggle()
        },
        onLongClick = onLongPress,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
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
                PromiseText(
                    text = subtitle,
                    style = type.body,
                    color = if (task.isCompleted) colors.iconInactive else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            PromiseCompletionRing(checked = task.isCompleted)
        }
    }
}

@Composable
private fun ProjectsSectionHeader(
    title: String,
    trailing: String,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PromiseText(
            text = title,
            style = type.sectionLabel,
            color = colors.paper,
        )
        PromiseText(
            text = trailing,
            style = type.meta,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun ProjectsLoadingSkeleton(modifier: Modifier = Modifier) {
    val colors = PromiseTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.slateRaised.copy(alpha = 0.5f)),
            )
        }
    }
}

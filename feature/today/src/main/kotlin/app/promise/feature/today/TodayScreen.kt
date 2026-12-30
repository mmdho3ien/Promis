package app.promise.feature.today

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.core.data.repository.RoutineWithTodayLog
import app.promise.core.designsystem.component.PromiseBottomScrollFade
import app.promise.core.designsystem.component.PromiseChip
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseFeedbackPill
import app.promise.core.designsystem.component.PromiseInfoRow
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseSectionHeader
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.PromiseToastHost
import app.promise.core.designsystem.component.TactileLedgeBox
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
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineMode
import app.promise.core.domain.model.TaskKind
import app.promise.core.domain.model.TaskOrigin
import app.promise.core.domain.model.TodayTask
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

@Composable
fun TodayRoute(
    onOpenDrawer: () -> Unit,
    onOpenRoutinesSheet: () -> Unit,
    onStartFocus: () -> Unit,
    openAddTaskRequestId: Int = 0,
    modifier: Modifier = Modifier,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(openAddTaskRequestId) {
        if (openAddTaskRequestId > 0) {
            viewModel.onIntent(TodayIntent.OpenQuickAddTask)
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.onIntent(TodayIntent.RefreshRollover)
        onPauseOrDispose {}
    }

    // PRD v1.3 §5: Back button closes active modal first before tab/exit handling
    BackHandler(enabled = state.activeModal != TodayModal.None) {
        viewModel.onIntent(TodayIntent.DismissModal)
    }

    // Auto-dismiss transient XP / Streak feedback pills after 2.4s
    LaunchedEffect(state.toast?.id) {
        if (state.toast != null) {
            delay(2_400L)
            viewModel.onIntent(TodayIntent.DismissToast)
        }
    }

    TodayScreen(
        state = state,
        onIntent = viewModel::onIntent,
        onOpenDrawer = onOpenDrawer,
        onOpenRoutinesSheet = onOpenRoutinesSheet,
        onStartFocus = onStartFocus,
        modifier = modifier,
    )
}

@Composable
fun TodayScreen(
    state: TodayUiState,
    onIntent: (TodayIntent) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenRoutinesSheet: () -> Unit,
    onStartFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val scrollState = rememberScrollState()

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar: Left ≡ opens Push-Aside Underlay Drawer, Center live XP/Streak/Freeze stats, Right Focus Timer button
            TodayTopBar(
                totalXp = state.totalXp,
                displayedStreak = state.displayedMainStreak,
                mainFreezes = state.mainFreezes,
                onOpenDrawer = onOpenDrawer,
                onStartFocus = onStartFocus,
            )

            if (state.isLoading) {
                TodayLoadingSkeleton(modifier = Modifier.weight(1f))
            } else {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = PromiseLayout.maxContentWidth)
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = PromiseLayout.screenMargin, vertical = 8.dp),
                    ) {
                        // Living Flame Hero Card (Zero mascot) — tappable to inspect live streak & super streak rules
                        LivingFlameHeroCard(
                            model = state.flameHero,
                            activeBoosterLabel = state.activeBoosterLabel,
                            onClick = { onIntent(TodayIntent.OpenFlameRules) },
                        )

                        // Yesterday's Rollover Banner (appears after 04:00 AM only if unfinished tasks remain)
                        AnimatedVisibility(
                            visible = state.showYesterdayBanner,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            Column {
                                Spacer(Modifier.height(14.dp))
                                YesterdayRolloverBanner(
                                    count = state.yesterdayUnfinishedTasks.size,
                                    onClick = { onIntent(TodayIntent.OpenRolloverReview) },
                                )
                            }
                        }

                        // Routines Strip: smartly prioritizes current time-of-day incomplete routines first
                        Spacer(Modifier.height(PromiseLayout.sectionGap))
                        DailyRoutinesSection(
                            routinesByBucket = state.routinesByBucket,
                            activeBucket = state.activeRoutineBucket,
                            onTapRoutine = { onIntent(TodayIntent.TapRoutine(it)) },
                            onOpenRoutinesSheet = onOpenRoutinesSheet,
                        )

                        // Signal Tasks (Hard daily cap: 3/3 total slots)
                        Spacer(Modifier.height(PromiseLayout.sectionGap))
                        val signalCapFull = state.occupiedSignalSlots >= state.maxSignalSlots
                        PromiseSectionHeader(
                            title = "Signal",
                            countLabel = if (signalCapFull) null else "${state.occupiedSignalSlots}/${state.maxSignalSlots}",
                            actionLabel = if (signalCapFull) "3/3 · Full" else "+ Add",
                            actionColor = if (signalCapFull) colors.streakOrange else colors.paper,
                            onActionClick = { onIntent(TodayIntent.OpenAddTask(TaskKind.SIGNAL)) },
                        )
                        Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))

                        if (state.signalTasks.isEmpty()) {
                            EmptySignalCard(
                                onAddSignal = { onIntent(TodayIntent.OpenAddTask(TaskKind.SIGNAL)) },
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
                                state.signalTasks.forEach { task ->
                                    TodayTaskCard(
                                        task = task,
                                        onToggle = { onIntent(TodayIntent.ToggleTask(task.id)) },
                                        onOpenActions = { onIntent(TodayIntent.OpenTaskActions(task)) },
                                    )
                                }
                            }
                        }

                        // Noise Tasks
                        Spacer(Modifier.height(PromiseLayout.sectionGap))
                        PromiseSectionHeader(
                            title = "Noise",
                            actionLabel = "+ Add",
                            onActionClick = { onIntent(TodayIntent.OpenAddTask(TaskKind.NOISE)) },
                        )
                        Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))

                        if (state.noiseTasks.isEmpty()) {
                            EmptyNoiseCard(
                                onAddNoise = { onIntent(TodayIntent.OpenAddTask(TaskKind.NOISE)) },
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
                                state.noiseTasks.forEach { task ->
                                    TodayTaskCard(
                                        task = task,
                                        onToggle = { onIntent(TodayIntent.ToggleTask(task.id)) },
                                        onOpenActions = { onIntent(TodayIntent.OpenTaskActions(task)) },
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(28.dp))
                    }

                    PromiseBottomScrollFade(
                        visible = scrollState.canScrollForward,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }

        // Transient XP / Streak / Revocation Feedback Pill
        PromiseToastHost(
            toast = state.toast,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp),
        ) { toast ->
            val accent = when (toast.tone) {
                TodayToastTone.XP_GAIN -> colors.xpBlue
                TodayToastTone.SUPER_STREAK -> colors.streakOrange
                TodayToastTone.RANK_UP -> colors.sun
                TodayToastTone.REVOKED -> colors.rose
                TodayToastTone.INFO -> colors.paper
            }
            PromiseFeedbackPill(
                text = toast.message,
                accentColor = accent,
                leadingIcon = when (toast.tone) {
                    TodayToastTone.XP_GAIN, TodayToastTone.REVOKED -> {
                        { PromiseFlatBoltIcon(color = accent, size = 18.dp) }
                    }

                    TodayToastTone.SUPER_STREAK -> {
                        { PromiseStickerIcon(StickerIcon.Flame, colors.streakOrange, size = 22.dp) }
                    }

                    TodayToastTone.RANK_UP -> {
                        { PromiseStickerIcon(StickerIcon.Crown, colors.sun, size = 22.dp) }
                    }

                    TodayToastTone.INFO -> null
                },
            )
        }

        // Tactile Night Modal Sheet Host
        TodayModalHost(
            state = state,
            onIntent = onIntent,
            onStartFocus = onStartFocus,
        )
    }
}

@Composable
private fun TodayTopBar(
    totalXp: Int,
    displayedStreak: Int,
    mainFreezes: Int,
    onOpenDrawer: () -> Unit,
    onStartFocus: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val xpFormatted = NumberFormat.getIntegerInstance(Locale.US).format(totalXp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(PromiseLayout.topBarHeight)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(PromiseLayout.minTouch)
                .semantics { contentDescription = "Open menu" }
                .clickable(role = Role.Button, onClick = onOpenDrawer),
            contentAlignment = Alignment.Center,
        ) {
            PromiseMinimalIcon(icon = MinimalIcon.Menu, size = 24.dp)
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatCounter(value = xpFormatted, icon = StickerIcon.Bolt, color = colors.xpBlue)
            StatCounter(value = displayedStreak.toString(), icon = StickerIcon.Flame, color = colors.streakOrange)
            StatCounter(value = mainFreezes.toString(), icon = StickerIcon.Freeze, color = colors.sky)
        }

        Box(
            modifier = Modifier
                .size(PromiseLayout.minTouch)
                .semantics { contentDescription = "Start focus timer" }
                .clickable(role = Role.Button, onClick = onStartFocus),
            contentAlignment = Alignment.Center,
        ) {
            TactileLedgeBox(
                fillColor = colors.slateRaised,
                ledgeColor = colors.slateLedge,
                cornerRadius = 999.dp,
                ledgeHeight = PromiseLedge.compact,
                onClick = onStartFocus,
                contentAlignment = Alignment.Center,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(38.dp),
            ) {
                PromiseMinimalIcon(
                    icon = MinimalIcon.Timer,
                    tint = colors.paper,
                    size = 20.dp,
                )
            }
        }
    }
}

@Composable
private fun StatCounter(
    value: String,
    icon: StickerIcon,
    color: Color,
) {
    val slidePx = with(LocalDensity.current) { 8.dp.roundToPx() }
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            targetState = value,
            transitionSpec = {
                (slideInVertically(tween(180)) { slidePx } + fadeIn(tween(180))) togetherWith
                    (slideOutVertically(tween(180)) { -slidePx } + fadeOut(tween(140)))
            },
            label = "stat_counter_roll",
        ) { animatedValue ->
            PromiseText(text = animatedValue, style = PromiseTheme.typography.stat, color = color)
        }
        PromiseStickerIcon(icon = icon, accentColor = color, size = 23.dp)
    }
}

@Composable
private fun LivingFlameHeroCard(
    model: FlameHeroModel,
    activeBoosterLabel: String?,
    onClick: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val progressColor by animateColorAsState(
        targetValue = if (model.isSuperStreak) colors.streakOrange else colors.violet,
        animationSpec = tween(250),
        label = "flame_progress_color",
    )
    val flameColor by animateColorAsState(
        targetValue = if (model.isStreakLit) colors.streakOrange else colors.violetIcon,
        animationSpec = tween(250),
        label = "flame_icon_color",
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PromisePromoCard(
            onClick = onClick,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                PromiseStickerIcon(
                    icon = StickerIcon.Flame,
                    accentColor = flameColor,
                    size = 54.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PromiseText(
                            text = model.headline,
                            style = type.headline,
                            color = colors.paper,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        PromiseText(
                            text = model.trailingStat,
                            style = type.meta,
                            color = if (model.isSuperStreak) colors.streakOrange else colors.paper,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    PromiseProgressBar(
                        progress = model.progress,
                        fillColor = progressColor,
                        trackColor = colors.inkNight,
                        height = 10.dp,
                    )
                    Spacer(Modifier.height(7.dp))
                    PromiseText(
                        text = model.subtitle,
                        style = type.meta,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (activeBoosterLabel != null) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PromiseFlatBoltIcon(color = colors.sun, size = 16.dp)
                PromiseText(
                    text = activeBoosterLabel,
                    style = type.meta,
                    color = colors.sun,
                )
            }
        }
    }
}

@Composable
private fun YesterdayRolloverBanner(
    count: Int,
    onClick: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    PromiseOutlinedCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseStickerIcon(
                icon = StickerIcon.Clock,
                accentColor = colors.sun,
                size = 30.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                PromiseText(
                    text = "Unfinished from yesterday",
                    style = type.title,
                    maxLines = 1,
                )
                PromiseText(
                    text = "$count ${if (count == 1) "task" else "tasks"}",
                    style = type.body,
                    color = colors.textSecondary,
                    maxLines = 1,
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
private fun DailyRoutinesSection(
    routinesByBucket: Map<RoutineBucket, List<RoutineWithTodayLog>>,
    activeBucket: RoutineBucket,
    onTapRoutine: (String) -> Unit,
    onOpenRoutinesSheet: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val allRoutines = RoutineBucket.entries
        .flatMap { routinesByBucket[it].orEmpty() }
        .sortedWith(
            compareBy<RoutineWithTodayLog>(
                { it.isCompletedToday },
                { it.routine.bucket != activeBucket },
                { it.routine.bucket.ordinal },
            ),
        )

    PromiseSectionHeader(
        title = "Routines",
        actionLabel = "Manage",
        onActionClick = onOpenRoutinesSheet,
    )

    Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))

    if (allRoutines.isEmpty()) {
        PromiseChip(
            label = "Add routine",
            onClick = onOpenRoutinesSheet,
            leadingIcon = {
                PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.violet, size = 18.dp)
            },
        )
    } else {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            allRoutines.forEach { item ->
                val label = when (item.routine.mode) {
                    RoutineMode.COUNTER -> "${item.routine.title} ${item.log.currentCount}/${item.routine.targetCount}"
                    RoutineMode.CHECK -> item.routine.title
                }
                val icon = when (item.routine.bucket) {
                    RoutineBucket.MORNING -> StickerIcon.Sun
                    RoutineBucket.DAY -> StickerIcon.Droplet
                    RoutineBucket.NIGHT -> StickerIcon.Moon
                }
                val iconColor = when {
                    item.isCompletedToday -> colors.mint
                    item.routine.bucket == RoutineBucket.MORNING -> colors.sun
                    item.routine.bucket == RoutineBucket.DAY -> colors.xpBlue
                    else -> colors.violet
                }
                PromiseChip(
                    label = label,
                    onClick = { onTapRoutine(item.routine.id) },
                    leadingIcon = {
                        PromiseStickerIcon(icon = icon, accentColor = iconColor, size = 22.dp)
                    },
                    trailingIcon = if (item.isCompletedToday) {
                        {
                            PromiseMinimalIcon(
                                icon = MinimalIcon.Check,
                                tint = colors.mint,
                                size = 16.dp,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun TodayTaskCard(
    task: TodayTask,
    onToggle: () -> Unit,
    onOpenActions: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val soundEnabled = PromiseTheme.soundEffectsEnabled
    val soundPlayer = PromiseTheme.soundPlayer
    val isSignal = task.kind == TaskKind.SIGNAL
    val subtitle = when (task.origin) {
        TaskOrigin.MANUAL -> null
        TaskOrigin.PROJECT -> "Project"
        TaskOrigin.HOMEWORK -> "Homework"
        TaskOrigin.EXAM_STAGE -> "Exam"
    }

    // Card body tap opens edit/actions cleanly; dedicated 48dp right ring toggles completion immediately
    PromiseOutlinedCard(
        onClick = onOpenActions,
        onLongClick = onOpenActions,
        contentPadding = PaddingValues(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isSignal) {
                val sticker = when (task.origin) {
                    TaskOrigin.PROJECT -> StickerIcon.Rocket
                    TaskOrigin.EXAM_STAGE -> StickerIcon.Cap
                    TaskOrigin.HOMEWORK -> StickerIcon.Doc
                    TaskOrigin.MANUAL -> StickerIcon.Bolt
                }
                PromiseStickerIcon(
                    icon = sticker,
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

/**
 * Visualizes the hard 3-Signal daily cap cleanly without tutorial clutter.
 */
@Composable
private fun EmptySignalCard(
    onAddSignal: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
        PromiseOutlinedCard(
            onClick = onAddSignal,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            modifier = Modifier.heightIn(min = 64.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PromiseStickerIcon(
                    icon = StickerIcon.Bolt,
                    accentColor = colors.streakOrange,
                    size = 28.dp,
                )
                PromiseText(
                    text = "Add Signal",
                    style = type.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                PromiseMinimalIcon(
                    icon = MinimalIcon.Plus,
                    tint = colors.violet,
                    size = 22.dp,
                )
            }
        }

        listOf(2, 3).forEach { slotNumber ->
            PromiseInfoRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier.heightIn(min = 58.dp),
            ) {
                PromiseText(
                    text = "Slot $slotNumber",
                    style = type.body,
                    color = colors.textTertiary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun EmptyNoiseCard(
    onAddNoise: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    PromiseOutlinedCard(
        onClick = onAddNoise,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseMinimalIcon(
                icon = MinimalIcon.Checklist,
                tint = colors.textSecondary,
                size = 24.dp,
            )
            PromiseText(
                text = "Add Noise",
                style = type.title,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            PromiseMinimalIcon(
                icon = MinimalIcon.Plus,
                tint = colors.textSecondary,
                size = 22.dp,
            )
        }
    }
}

@Composable
private fun TodayLoadingSkeleton(modifier: Modifier = Modifier) {
    val colors = PromiseTheme.colors
    Column(
        modifier = modifier.padding(horizontal = PromiseLayout.screenMargin, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp)
                .clip(PromiseShapes.card)
                .background(colors.inkNight)
                .border(PromiseLedge.stroke, colors.slateRaised, PromiseShapes.card),
        )
        Spacer(Modifier.height(10.dp))
        repeat(3) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(PromiseShapes.card)
                    .background(colors.inkNight)
                    .border(PromiseLedge.stroke, colors.slateRaised, PromiseShapes.card),
            )
        }
    }
}

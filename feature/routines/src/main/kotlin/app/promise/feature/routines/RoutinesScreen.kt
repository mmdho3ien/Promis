package app.promise.feature.routines

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.core.data.repository.RoutineFreezeSummary
import app.promise.core.data.repository.RoutineWithTodayLog
import app.promise.core.designsystem.component.PromiseBottomScrollFade
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseInfoRow
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseSheetHeader
import app.promise.core.designsystem.component.PromiseSheetModal
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.sound.PromiseSoundCue
import app.promise.core.designsystem.theme.PromiseLayout
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineMode
import kotlinx.coroutines.delay

/**
 * Unified bottom-sheet manager for all Daily Routines (replaces the old full-screen Routines page).
 * Hosts the full routine list, compact 7-segment Routine Freeze strip, quick add/edit form, and
 * counter actions inside a single root PromiseSheetModal.
 */
@Composable
fun RoutinesSheetHost(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoutinesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleResumeEffect(Unit) {
        viewModel.onIntent(RoutinesIntent.RefreshDate)
        onPauseOrDispose {}
    }

    LaunchedEffect(visible) {
        if (!visible && state.activeModal != RoutinesModal.None) {
            viewModel.onIntent(RoutinesIntent.DismissModal)
        }
    }

    BackHandler(enabled = visible) {
        if (state.activeModal != RoutinesModal.None) {
            viewModel.onIntent(RoutinesIntent.DismissModal)
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(state.toast?.id) {
        if (state.toast != null) {
            delay(2_400L)
            viewModel.onIntent(RoutinesIntent.DismissToast)
        }
    }

    PromiseSheetModal(
        visible = visible,
        onDismiss = {
            if (state.activeModal != RoutinesModal.None) {
                viewModel.onIntent(RoutinesIntent.DismissModal)
            } else {
                onDismiss()
            }
        },
        modifier = modifier,
    ) {
        when (val activeModal = state.activeModal) {
            is RoutinesModal.Editor -> {
                RoutineEditorSheetContent(
                    modal = activeModal,
                    onIntent = viewModel::onIntent,
                )
            }

            is RoutinesModal.Actions -> {
                RoutineActionsSheetContent(
                    item = activeModal.item,
                    onIntent = viewModel::onIntent,
                )
            }

            RoutinesModal.None -> {
                RoutinesListSheetContent(
                    state = state,
                    onIntent = viewModel::onIntent,
                    onClose = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.RoutinesListSheetContent(
    state: RoutinesUiState,
    onIntent: (RoutinesIntent) -> Unit,
    onClose: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val allRoutines = RoutineBucket.entries.flatMap { state.routinesByBucket[it].orEmpty() }
    val scrollState = rememberScrollState()

    PromiseSheetHeader(
        title = "Routines",
        onClose = onClose,
    )

    Spacer(Modifier.height(10.dp))

    CompactRoutineFreezeStrip(
        summary = state.freezeSummary,
    )

    Spacer(Modifier.height(14.dp))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap),
        ) {
            if (allRoutines.isEmpty()) {
                EmptyRoutinesPrompt(
                    onAddInBucket = { bucket -> onIntent(RoutinesIntent.OpenCreate(bucket)) },
                )
            } else {
                allRoutines.forEach { item ->
                    RoutineSheetRowCard(
                        item = item,
                        onTap = { onIntent(RoutinesIntent.TapRoutine(item.routine.id)) },
                        onOpenActions = { onIntent(RoutinesIntent.OpenActions(item)) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        PromiseBottomScrollFade(
            visible = scrollState.canScrollForward,
            fadeColor = colors.inkNight,
            height = 32.dp,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    Spacer(Modifier.height(14.dp))

    PromisePrimaryButton(
        text = "Add Routine",
        onClick = { onIntent(RoutinesIntent.OpenCreate()) },
        trailingIcon = {
            PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.inkNight, size = 20.dp)
        },
    )
}

@Composable
private fun CompactRoutineFreezeStrip(
    summary: RoutineFreezeSummary,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val isFull = summary.routineFreezeWallet >= summary.maxRoutineFreezes
    val cycleDays = summary.consecutivePerfectRoutineDays
    val totalSegments = summary.daysPerFreezeEarn.coerceAtLeast(1)
    val filledSegments = if (isFull) totalSegments else cycleDays.coerceIn(0, totalSegments)

    PromiseInfoRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PromiseStickerIcon(
                        icon = StickerIcon.Freeze,
                        accentColor = colors.mintSoft,
                        size = 22.dp,
                    )
                    PromiseText(
                        text = "${summary.routineFreezeWallet}/${summary.maxRoutineFreezes} Freezes",
                        style = type.title,
                    )
                }
                PromiseText(
                    text = if (isFull) "Max" else "$cycleDays/${summary.daysPerFreezeEarn}d",
                    style = type.meta,
                    color = if (isFull) colors.mintSoft else colors.textSecondary,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(totalSegments) { index ->
                    val segColor by animateColorAsState(
                        targetValue = if (index < filledSegments) colors.mintSoft else colors.slateRaised,
                        animationSpec = tween(220),
                        label = "freeze_day_seg_$index",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(segColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun RoutineSheetRowCard(
    item: RoutineWithTodayLog,
    onTap: () -> Unit,
    onOpenActions: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val soundEnabled = PromiseTheme.soundEffectsEnabled
    val soundPlayer = PromiseTheme.soundPlayer
    val routine = item.routine
    val done = item.isCompletedToday

    val sticker = when (routine.bucket) {
        RoutineBucket.MORNING -> StickerIcon.Sun
        RoutineBucket.DAY -> StickerIcon.Droplet
        RoutineBucket.NIGHT -> StickerIcon.Moon
    }
    val stickerColor = when {
        done -> colors.mint
        routine.bucket == RoutineBucket.MORNING -> colors.sun
        routine.bucket == RoutineBucket.DAY -> colors.xpBlue
        else -> colors.violet
    }

    PromiseOutlinedCard(
        onClick = {
            val willCompleteNow = !done && (
                routine.mode == RoutineMode.CHECK ||
                    item.log.currentCount + 1 >= item.log.targetCount
                )
            if (willCompleteNow && soundEnabled) {
                soundPlayer.play(PromiseSoundCue.TASK_COMPLETE)
            }
            onTap()
        },
        onLongClick = onOpenActions,
        contentPadding = PaddingValues(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PromiseStickerIcon(
                icon = sticker,
                accentColor = stickerColor,
                size = 28.dp,
            )

            Column(modifier = Modifier.weight(1f)) {
                PromiseText(
                    text = routine.title,
                    style = type.title,
                    color = if (done) colors.textTertiary else colors.paper,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PromiseText(
                    text = "${item.displayedStreak}d",
                    style = type.meta,
                    color = if (done) colors.textTertiary else colors.textSecondary,
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .size(PromiseLayout.minTouch)
                    .semantics { contentDescription = "Edit ${routine.title}" }
                    .clickable(role = Role.Button, onClick = onOpenActions),
                contentAlignment = Alignment.Center,
            ) {
                PromiseMinimalIcon(
                    icon = MinimalIcon.Pencil,
                    tint = colors.textSecondary,
                    size = 18.dp,
                )
            }

            if (routine.mode == RoutineMode.COUNTER && !done) {
                RoutineCounterRing(
                    currentCount = item.log.currentCount,
                    targetCount = item.log.targetCount,
                )
            } else {
                PromiseCompletionRing(checked = done)
            }
        }
    }
}

@Composable
private fun RoutineCounterRing(
    currentCount: Int,
    targetCount: Int,
) {
    val colors = PromiseTheme.colors
    val fraction = (currentCount.toFloat() / targetCount.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    Box(
        modifier = Modifier.size(34.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sw = 2.5.dp.toPx()
            val inset = sw / 2f
            val arcSize = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw)
            drawArc(
                color = colors.slateRaised,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = sw),
            )
            if (fraction > 0f) {
                drawArc(
                    color = colors.violet,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = sw, cap = StrokeCap.Round),
                )
            }
        }
        PromiseText(
            text = currentCount.toString(),
            style = PromiseTheme.typography.meta,
            color = colors.paper,
            maxLines = 1,
        )
    }
}

@Composable
private fun EmptyRoutinesPrompt(
    onAddInBucket: (RoutineBucket) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val items = listOf(
        Triple(RoutineBucket.MORNING, StickerIcon.Sun, colors.sun) to "Morning",
        Triple(RoutineBucket.DAY, StickerIcon.Droplet, colors.xpBlue) to "Day",
        Triple(RoutineBucket.NIGHT, StickerIcon.Moon, colors.violet) to "Night",
    )
    Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
        items.forEach { (meta, label) ->
            val (bucket, icon, accent) = meta
            PromiseOutlinedCard(
                onClick = { onAddInBucket(bucket) },
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PromiseStickerIcon(icon = icon, accentColor = accent, size = 26.dp)
                    PromiseText(
                        text = label,
                        style = type.title,
                        modifier = Modifier.weight(1f),
                    )
                    PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.violet, size = 20.dp)
                }
            }
        }
    }
}

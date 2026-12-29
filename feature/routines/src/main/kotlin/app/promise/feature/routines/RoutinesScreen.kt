package app.promise.feature.routines

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.core.data.repository.RoutineFreezeSummary
import app.promise.core.data.repository.RoutineWithTodayLog
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseFeedbackPill
import app.promise.core.designsystem.component.PromiseInfoRow
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromisePromoCard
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
import app.promise.core.domain.model.RoutineBucket
import app.promise.core.domain.model.RoutineMode
import kotlinx.coroutines.delay

@Composable
fun RoutinesRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoutinesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleResumeEffect(Unit) {
        viewModel.onIntent(RoutinesIntent.RefreshDate)
        onPauseOrDispose {}
    }

    BackHandler(enabled = state.activeModal != RoutinesModal.None) {
        viewModel.onIntent(RoutinesIntent.DismissModal)
    }

    LaunchedEffect(state.toast?.id) {
        if (state.toast != null) {
            delay(2_400L)
            viewModel.onIntent(RoutinesIntent.DismissToast)
        }
    }

    RoutinesScreen(
        state = state,
        onIntent = viewModel::onIntent,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
fun RoutinesScreen(
    state: RoutinesUiState,
    onIntent: (RoutinesIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Single clear Add CTA at bottom (no duplicate + icon in top bar)
            PromiseTopBar(
                title = "Daily Routines",
                onBack = onBack,
            )

            if (state.isLoading) {
                RoutinesLoadingSkeleton(modifier = Modifier.weight(1f))
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = PromiseLayout.screenMargin, vertical = 8.dp),
                ) {
                    // Shared Routine Freeze Wallet Card (Snowflake die-cut sticker, max 3)
                    RoutineFreezeWalletCard(
                        summary = state.freezeSummary,
                        completedToday = state.completedTodayCount,
                        totalActive = state.totalActiveCount,
                        isPerfectToday = state.isPerfectToday,
                    )

                    if (state.isEmpty) {
                        Spacer(Modifier.height(PromiseLayout.sectionGap))
                        EmptyRoutinesCard(
                            onAddInBucket = { bucket -> onIntent(RoutinesIntent.OpenCreate(bucket)) },
                        )
                    } else {
                        RoutineBucket.entries.forEach { bucket ->
                            val items = state.routinesByBucket[bucket].orEmpty()
                            if (items.isNotEmpty()) {
                                Spacer(Modifier.height(PromiseLayout.sectionGap))
                                val bucketLabel = when (bucket) {
                                    RoutineBucket.MORNING -> "Morning"
                                    RoutineBucket.DAY -> "Day"
                                    RoutineBucket.NIGHT -> "Night"
                                }
                                PromiseSectionHeader(
                                    title = bucketLabel,
                                    actionLabel = "+ Add",
                                    actionColor = colors.violet,
                                    onActionClick = { onIntent(RoutinesIntent.OpenCreate(bucket)) },
                                )
                                Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))
                                Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
                                    items.forEach { item ->
                                        RoutineRowCard(
                                            item = item,
                                            onTap = { onIntent(RoutinesIntent.TapRoutine(item.routine.id)) },
                                            onLongPress = { onIntent(RoutinesIntent.OpenActions(item)) },
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        PromiseText(
                            text = "Hold any routine to adjust counter, edit, or delete",
                            style = type.meta,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                }
            }

            // Bottom Primary CTA flush with 16dp screen margins
            Column(modifier = Modifier.padding(horizontal = PromiseLayout.screenMargin, vertical = 10.dp)) {
                PromisePrimaryButton(
                    text = "Add Routine",
                    onClick = { onIntent(RoutinesIntent.OpenCreate()) },
                )
            }
        }

        // Transient Toast Pill (Milestones, Rank-Up, CRUD feedback)
        PromiseToastHost(
            toast = state.toast,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 80.dp),
        ) { toast ->
            val accent = when (toast.tone) {
                RoutinesToastTone.MILESTONE_XP -> colors.xpBlue
                RoutinesToastTone.RANK_UP -> colors.sun
                RoutinesToastTone.INFO -> colors.paper
            }
            PromiseFeedbackPill(
                text = toast.message,
                accentColor = accent,
                leadingIcon = when (toast.tone) {
                    RoutinesToastTone.MILESTONE_XP -> {
                        { PromiseFlatBoltIcon(color = colors.xpBlue, size = 18.dp) }
                    }

                    RoutinesToastTone.RANK_UP -> {
                        { PromiseStickerIcon(StickerIcon.Crown, colors.sun, size = 20.dp) }
                    }

                    RoutinesToastTone.INFO -> null
                },
            )
        }

        RoutinesModalHost(modal = state.activeModal, onIntent = onIntent)
    }
}

@Composable
private fun RoutineFreezeWalletCard(
    summary: RoutineFreezeSummary,
    completedToday: Int,
    totalActive: Int,
    isPerfectToday: Boolean,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val isFull = summary.routineFreezeWallet >= summary.maxRoutineFreezes
    val cycleDays = summary.consecutivePerfectRoutineDays
    val totalSegments = summary.daysPerFreezeEarn.coerceAtLeast(1)
    val filledSegments = if (isFull) totalSegments else cycleDays.coerceIn(0, totalSegments)

    PromisePromoCard(contentPadding = PaddingValues(20.dp)) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PromiseStickerIcon(
                    icon = StickerIcon.Freeze,
                    accentColor = colors.mintSoft,
                    size = 40.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        PromiseText(
                            text = "Routine Freezes · ${summary.routineFreezeWallet}/${summary.maxRoutineFreezes}",
                            style = type.headline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        PromiseText(
                            text = if (isFull) "Max" else "$cycleDays/${summary.daysPerFreezeEarn}d",
                            style = type.meta,
                            color = if (isFull) colors.mintSoft else colors.textSecondary,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    PromiseText(
                        text = when {
                            isPerfectToday -> "All $totalActive routines completed today"
                            totalActive > 0 -> "$completedToday of $totalActive done today · 7 perfect days = +1 Freeze"
                            else -> "Auto-saves missed routines · 7 perfect days = +1 Freeze"
                        },
                        style = type.body,
                        color = if (isPerfectToday) colors.mintSoft else colors.textSecondary,
                        maxLines = 2,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            // 7 discrete day segments (8dp height, 4dp gap, 220ms fill tween) — P2-5
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(totalSegments) { index ->
                    val segColor by animateColorAsState(
                        targetValue = if (index < filledSegments) colors.mintSoft else colors.inkNight,
                        animationSpec = tween(220),
                        label = "freeze_day_seg_$index",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(segColor),
                    )
                }
            }
        }
    }
}

/**
 * Strictly honors PRD §3.4 & DESIGN.md:
 * - Shows ONLY the current mini-streak integer (never "X days to next milestone" bars).
 * - One Card, One Thought: [Sticker Icon] + [Title + streak integer] + [Single Right Control].
 */
@Composable
private fun RoutineRowCard(
    item: RoutineWithTodayLog,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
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
        RoutineBucket.NIGHT -> StickerIcon.Book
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
        onLongClick = onLongPress,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseStickerIcon(
                icon = sticker,
                accentColor = stickerColor,
                size = 29.dp,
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
                    text = "${item.displayedStreak}d streak",
                    style = type.body,
                    color = if (done) colors.textTertiary else colors.textSecondary,
                    maxLines = 1,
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

/**
 * 34dp progress ring with 2.5dp violet arc and centered count so counter rows read cleanly
 * as status indicators rather than a nested button inside a clickable card.
 */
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
private fun EmptyRoutinesCard(onAddInBucket: (RoutineBucket) -> Unit) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
        PromiseOutlinedCard(
            onClick = { onAddInBucket(RoutineBucket.MORNING) },
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PromiseStickerIcon(icon = StickerIcon.Sun, accentColor = colors.sun, size = 28.dp)
                Column(modifier = Modifier.weight(1f)) {
                    PromiseText(text = "Morning · Sunlight & stretch", style = type.title)
                    PromiseText(
                        text = "Tap to create your first Morning habit",
                        style = type.body,
                        color = colors.textSecondary,
                    )
                }
                PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.violet, size = 22.dp)
            }
        }

        PromiseInfoRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PromiseStickerIcon(icon = StickerIcon.Droplet, accentColor = colors.xpBlue, size = 28.dp)
                Column(modifier = Modifier.weight(1f)) {
                    PromiseText(text = "Day · Hydrate 6x", style = type.title, color = colors.textSecondary)
                    PromiseText(
                        text = "Counter routine for midday habits",
                        style = type.meta,
                        color = colors.textTertiary,
                    )
                }
            }
        }

        PromiseInfoRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PromiseStickerIcon(icon = StickerIcon.Book, accentColor = colors.violet, size = 28.dp)
                Column(modifier = Modifier.weight(1f)) {
                    PromiseText(text = "Night · Wind down & read", style = type.title, color = colors.textSecondary)
                    PromiseText(
                        text = "Evening habit to close your day",
                        style = type.meta,
                        color = colors.textTertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun RoutinesLoadingSkeleton(modifier: Modifier = Modifier) {
    val colors = PromiseTheme.colors
    Column(
        modifier = modifier.padding(horizontal = PromiseLayout.screenMargin, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp)
                .clip(PromiseShapes.card)
                .background(colors.inkNight)
                .border(PromiseLedge.stroke, colors.slateRaised, PromiseShapes.card),
        )
        repeat(3) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(70.dp)
                    .clip(PromiseShapes.card)
                    .background(colors.inkNight)
                    .border(PromiseLedge.stroke, colors.slateRaised, PromiseShapes.card),
            )
        }
    }
}

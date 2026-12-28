package app.promise.feature.routines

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.core.data.repository.RoutineFreezeSummary
import app.promise.core.data.repository.RoutineWithTodayLog
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseFeedbackPill
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.sound.PromiseSoundCue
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
            // Top Header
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
                        .semantics { contentDescription = "Back" }
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    PromiseMinimalIcon(icon = MinimalIcon.Back, size = 24.dp)
                }

                PromiseText(
                    text = "Daily Routines",
                    style = type.title,
                    modifier = Modifier.align(Alignment.Center),
                )

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .align(Alignment.CenterEnd)
                        .semantics { contentDescription = "New routine" }
                        .clickable { onIntent(RoutinesIntent.OpenCreate()) },
                    contentAlignment = Alignment.Center,
                ) {
                    PromiseMinimalIcon(icon = MinimalIcon.Plus, size = 24.dp)
                }
            }

            if (state.isLoading) {
                RoutinesLoadingSkeleton(modifier = Modifier.weight(1f))
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    // Shared Routine Freeze Wallet Card (Snowflake die-cut sticker, max 3)
                    RoutineFreezeWalletCard(
                        summary = state.freezeSummary,
                        completedToday = state.completedTodayCount,
                        totalActive = state.totalActiveCount,
                        isPerfectToday = state.isPerfectToday,
                    )

                    if (state.isEmpty) {
                        Spacer(Modifier.height(24.dp))
                        EmptyRoutinesCard(
                            onAdd = { onIntent(RoutinesIntent.OpenCreate()) },
                        )
                    } else {
                        RoutineBucket.entries.forEach { bucket ->
                            val items = state.routinesByBucket[bucket].orEmpty()
                            if (items.isNotEmpty()) {
                                Spacer(Modifier.height(26.dp))
                                BucketSectionHeader(
                                    bucket = bucket,
                                    onAddInBucket = { onIntent(RoutinesIntent.OpenCreate(bucket)) },
                                )
                                Spacer(Modifier.height(12.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            color = colors.textTertiary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                }
            }

            // Bottom Primary CTA floating cleanly on #090B18
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                PromisePrimaryButton(
                    text = "Add Routine",
                    onClick = { onIntent(RoutinesIntent.OpenCreate()) },
                )
            }
        }

        // Transient Toast Pill (Milestones, Rank-Up, CRUD feedback)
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
    val progress = if (isFull) {
        1f
    } else {
        (cycleDays.toFloat() / summary.daysPerFreezeEarn.toFloat()).coerceIn(0.05f, 1f)
    }

    PromisePromoCard(contentPadding = PaddingValues(20.dp)) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PromiseStickerIcon(
                    icon = StickerIcon.Freeze,
                    accentColor = colors.sky,
                    size = 38.dp,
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
                            color = if (isFull) colors.sky else colors.textSecondary,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    PromiseText(
                        text = when {
                            isPerfectToday -> "All $totalActive routines completed today ✓"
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
            PromiseProgressBar(
                progress = progress,
                fillColor = colors.sky,
                trackColor = colors.violetDeepTrack,
            )
        }
    }
}

@Composable
private fun BucketSectionHeader(
    bucket: RoutineBucket,
    onAddInBucket: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val label = when (bucket) {
        RoutineBucket.MORNING -> "Morning"
        RoutineBucket.DAY -> "Day"
        RoutineBucket.NIGHT -> "Night"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        PromiseText(
            text = label,
            style = PromiseTheme.typography.sectionLabel,
            color = colors.textSecondary,
        )
        PromiseText(
            text = "+ Add",
            style = PromiseTheme.typography.meta,
            color = colors.violet,
            modifier = Modifier.clickable(onClick = onAddInBucket),
        )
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
                    color = if (done) colors.iconInactive else colors.textSecondary,
                    maxLines = 1,
                )
            }

            if (routine.mode == RoutineMode.COUNTER && !done) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.slateRaised)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PromiseText(
                        text = "${item.log.currentCount}/${item.log.targetCount}",
                        style = type.meta,
                        color = colors.paper,
                    )
                }
            } else {
                PromiseCompletionRing(checked = done)
            }
        }
    }
}

@Composable
private fun EmptyRoutinesCard(onAdd: () -> Unit) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    PromiseOutlinedCard(
        onClick = onAdd,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseStickerIcon(icon = StickerIcon.Sun, accentColor = colors.sun, size = 32.dp)
            Column(modifier = Modifier.weight(1f)) {
                PromiseText(text = "Build your daily baseline", style = type.title)
                PromiseText(
                    text = "Everyday Check or Counter habits across Morning, Day & Night",
                    style = type.body,
                    color = colors.textSecondary,
                )
            }
            PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.violet, size = 22.dp)
        }
    }
}

@Composable
private fun RoutinesLoadingSkeleton(modifier: Modifier = Modifier) {
    val slate = PromiseTheme.colors.slateRaised
    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(108.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(slate.copy(alpha = 0.55f)),
        )
        repeat(3) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(70.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(slate.copy(alpha = 0.35f)),
            )
        }
    }
}

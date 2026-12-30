package app.promise.feature.progress

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.core.data.repository.DayFlameStatus
import app.promise.core.data.repository.DayStudyMinutes
import app.promise.core.data.repository.ProgressOverview
import app.promise.core.designsystem.component.PromiseBottomScrollFade
import app.promise.core.designsystem.component.PromiseFeedbackPill
import app.promise.core.designsystem.component.PromiseInfoRow
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseRankCrest
import app.promise.core.designsystem.component.PromiseSectionHeader
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.PromiseToastHost
import app.promise.core.designsystem.component.RankCrestPalette
import app.promise.core.designsystem.component.TactileLedgeBox
import app.promise.core.designsystem.component.rankCrestPaletteForLevel
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.PromiseColorScheme
import app.promise.core.designsystem.theme.PromiseLayout
import app.promise.core.designsystem.theme.PromiseLedge
import app.promise.core.designsystem.theme.PromiseShapes
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.achievement.AchievementEngine
import app.promise.core.domain.achievement.AchievementProgress
import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.quest.ActiveWeeklyQuest
import app.promise.core.domain.quest.QuestMetricKind
import app.promise.core.domain.quest.QuestTier
import app.promise.core.domain.rank.RankLadder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun formatNumber(value: Int): String =
    NumberFormat.getIntegerInstance(Locale.US).format(value)

private fun formatDurationCompact(totalMinutes: Int): String {
    if (totalMinutes <= 0) return "0m"
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return when {
        hours > 0 && mins > 0 -> "${hours}h ${mins}m"
        hours > 0 -> "${hours}h"
        else -> "${mins}m"
    }
}

private fun shortWeekdayLabel(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
    DayOfWeek.SATURDAY -> "Sa"
    DayOfWeek.SUNDAY -> "Su"
    DayOfWeek.MONDAY -> "Mo"
    DayOfWeek.TUESDAY -> "Tu"
    DayOfWeek.WEDNESDAY -> "We"
    DayOfWeek.THURSDAY -> "Th"
    DayOfWeek.FRIDAY -> "Fr"
}

fun achievementVisualFor(
    category: AchievementCategory,
    colors: PromiseColorScheme,
): Pair<StickerIcon, Color> = when (category) {
    AchievementCategory.DEEP_SCHOLAR -> StickerIcon.Book to colors.mint
    AchievementCategory.CHAPTER_MASTER -> StickerIcon.Cap to colors.xpBlue
    AchievementCategory.ACE_STUDENT -> StickerIcon.Trophy to colors.sun
    AchievementCategory.TASK_CRUSHER -> StickerIcon.Bolt to colors.violetIcon
    AchievementCategory.FINISHER -> StickerIcon.Rocket to colors.streakOrange
    AchievementCategory.INFERNO -> StickerIcon.Flame to colors.streakOrange
    AchievementCategory.UNSTOPPABLE -> StickerIcon.Crown to colors.sun
    AchievementCategory.IRON_HABIT -> StickerIcon.Sun to colors.mintSoft
}

@Composable
fun ProgressRoute(
    profileName: String = "Promise",
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: ProgressViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleResumeEffect(Unit) {
        viewModel.onIntent(ProgressIntent.RefreshDate)
        onPauseOrDispose {}
    }

    BackHandler(enabled = state.hasActiveOverlay) {
        viewModel.onIntent(ProgressIntent.HandleBack)
    }

    LaunchedEffect(state.toast?.id) {
        if (state.toast != null) {
            delay(2_600L)
            viewModel.onIntent(ProgressIntent.DismissToast)
        }
    }

    ProgressScreen(
        state = state,
        profileName = profileName,
        onOpenSettings = onOpenSettings,
        onIntent = viewModel::onIntent,
        modifier = modifier,
    )
}

@Composable
fun ProgressScreen(
    state: ProgressUiState,
    onIntent: (ProgressIntent) -> Unit,
    modifier: Modifier = Modifier,
    profileName: String = "Promise",
    onOpenSettings: () -> Unit = {},
) {
    val colors = PromiseTheme.colors

    Box(modifier = modifier.fillMaxSize()) {
        val overview = state.overview
        if (state.isLoading || overview == null) {
            ProgressLoadingSkeleton()
        } else {
            ProgressContent(
                overview = overview,
                logicalDate = state.logicalDate,
                profileName = profileName,
                boosterLabel = state.activeBoosterRemainingLabel,
                unlockedLevelsCount = state.totalAchievementLevelsUnlocked,
                onOpenSettings = onOpenSettings,
                onIntent = onIntent,
            )
        }

        PromiseToastHost(
            toast = state.toast,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp),
        ) { toast ->
            val accent = when (toast.tone) {
                ProgressToastTone.XP_GAIN -> colors.xpBlue
                ProgressToastTone.WARNING -> colors.streakOrange
                ProgressToastTone.INFO -> colors.paper
            }
            PromiseFeedbackPill(
                text = toast.message,
                accentColor = accent,
                leadingIcon = when (toast.tone) {
                    ProgressToastTone.XP_GAIN -> {
                        { PromiseFlatBoltIcon(color = colors.xpBlue, size = 18.dp) }
                    }

                    ProgressToastTone.WARNING -> {
                        { PromiseStickerIcon(StickerIcon.Flame, colors.streakOrange, size = 18.dp) }
                    }

                    ProgressToastTone.INFO -> null
                },
            )
        }

        ProgressModalHost(state = state, onIntent = onIntent)
    }
}

@Composable
private fun ProgressContent(
    overview: ProgressOverview,
    logicalDate: LocalDate,
    profileName: String,
    boosterLabel: String?,
    unlockedLevelsCount: Int,
    onOpenSettings: () -> Unit,
    onIntent: (ProgressIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled = PromiseTheme.hapticsEnabled

    val rank = overview.rankProgress
    val currentLevel = rank.currentRank.level
    val nextRank = rank.nextRank
    val cycle = overview.weeklyQuestCycle
    val completedQuestsCount = cycle?.allQuests?.count { it.isCompleted } ?: 0
    val canRerollAny = cycle != null && !cycle.rerollUsed && cycle.allQuests.any { !it.isCompleted }
    var isRerollMode by remember(cycle?.weekAnchorSaturday, cycle?.rerollUsed) { mutableStateOf(false) }

    // Scroll-reactive top status-bar scrim so scrolled cards never bleed behind Android clock/battery icons
    val scrimRangePx = with(density) { 44.dp.toPx() }.coerceAtLeast(1f)
    val statusBarScrimAlpha by remember(scrollState, scrimRangePx) {
        derivedStateOf {
            (scrollState.value / scrimRangePx).coerceIn(0f, 1f)
        }
    }

    // Continuous spring-driven arc position across Ranks 1..10 (replaces old Ladder sheet)
    val arcPosition = remember { Animatable(currentLevel.toFloat()) }
    LaunchedEffect(currentLevel) {
        arcPosition.animateTo(
            targetValue = currentLevel.toFloat(),
            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        )
    }

    val inspectedLevel = arcPosition.value.roundToInt().coerceIn(1, 10)
    val inspectedPalette = remember(inspectedLevel) { rankCrestPaletteForLevel(inspectedLevel) }
    val isInspectedLocked = inspectedLevel > currentLevel

    val animatedAmbientColor by animateColorAsState(
        targetValue = inspectedPalette.ambientGlow,
        animationSpec = tween(durationMillis = 360),
        label = "rank_ambient_glow_color",
    )
    val animatedHighlightColor by animateColorAsState(
        targetValue = inspectedPalette.highlight,
        animationSpec = tween(durationMillis = 360),
        label = "rank_highlight_color",
    )

    val initial = profileName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "P"
    val selectRank: (Int) -> Unit = { targetLevel ->
        if (hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        scope.launch {
            arcPosition.animateTo(
                targetValue = targetLevel.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.80f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Scrollable full-bleed column: atmospheric rank glow sits at the very top behind status bar
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Hero Zone: Centered Profile & Name + Curved 5-Badge Rank Arc + Info Stack
                Box(modifier = Modifier.fillMaxWidth()) {
                    // Full-bleed edge-to-edge ambient radial glow fading smoothly into #090B18 Ink Night
                    RankAmbientGlowBackdrop(
                        glowColor = animatedAmbientColor,
                        isLocked = isInspectedLocked,
                        isPrismatic = inspectedPalette.isPrismatic && !isInspectedLocked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(490.dp),
                    )

                    // Direct Settings shortcut in top-right corner of Progress hero
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(top = 8.dp, end = 12.dp)
                            .size(PromiseLayout.minTouch)
                            .clip(CircleShape)
                            .semantics { contentDescription = "Open settings" }
                            .clickable(role = Role.Button, onClick = onOpenSettings),
                        contentAlignment = Alignment.Center,
                    ) {
                        PromiseMinimalIcon(
                            icon = MinimalIcon.Gear,
                            tint = colors.paper.copy(alpha = 0.78f),
                            size = 22.dp,
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(top = 12.dp, bottom = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // 1. Centered Profile & Name
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(colors.inkNight.copy(alpha = 0.56f))
                                .border(
                                    width = 1.6.dp,
                                    color = if (isInspectedLocked) {
                                        colors.paper.copy(alpha = 0.24f)
                                    } else {
                                        animatedHighlightColor.copy(alpha = 0.72f)
                                    },
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            PromiseText(
                                text = initial,
                                style = type.headline.copy(fontSize = 22.sp),
                                color = colors.paper,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        PromiseText(
                            text = profileName,
                            style = type.headline.copy(fontSize = 21.sp, textAlign = TextAlign.Center),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 60.dp),
                        )
                        Spacer(Modifier.height(3.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                PromiseFlatBoltIcon(color = colors.xpBlue, size = 14.dp)
                                PromiseText(
                                    text = "${formatNumber(rank.totalXp)} XP",
                                    style = type.meta,
                                    color = colors.paper.copy(alpha = 0.76f),
                                )
                            }
                            PromiseText(
                                text = "·",
                                style = type.meta,
                                color = colors.paper.copy(alpha = 0.36f),
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                PromiseStickerIcon(
                                    icon = StickerIcon.Flame,
                                    accentColor = colors.streakOrange,
                                    size = 16.dp,
                                )
                                PromiseText(
                                    text = "${overview.displayedMainStreak}d streak",
                                    style = type.meta,
                                    color = colors.paper.copy(alpha = 0.76f),
                                )
                            }
                        }

                        if (boosterLabel != null) {
                            Spacer(Modifier.height(10.dp))
                            TactileLedgeBox(
                                fillColor = colors.slateRaised,
                                ledgeColor = colors.slateLedge,
                                cornerRadius = 999.dp,
                                ledgeHeight = PromiseLedge.compact,
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    PromiseFlatBoltIcon(color = colors.sun, size = 16.dp)
                                    PromiseText(
                                        text = boosterLabel,
                                        style = type.meta,
                                        color = colors.paper,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // 2. Curved 5-Badge Interactive Rank Arc (Swipe or Tap any rank 1..10)
                        RankCurvedArcCarousel(
                            arcPosition = arcPosition,
                            currentLevel = currentLevel,
                            lockedTint = animatedAmbientColor,
                            onSelectRank = selectRank,
                        )

                        Spacer(Modifier.height(4.dp))

                        // Centered Rank Title, Status Pill & Progress Bar directly below arc
                        AnimatedContent(
                            targetState = inspectedLevel,
                            transitionSpec = {
                                fadeIn(tween(150)) togetherWith fadeOut(tween(110))
                            },
                            label = "rank_info_crossfade",
                        ) { shownLevel ->
                            val shownTier = remember(shownLevel) {
                                RankLadder.orderedTiers.first { it.level == shownLevel }
                            }
                            val shownPalette = remember(shownLevel) { rankCrestPaletteForLevel(shownLevel) }
                            val shownLocked = shownLevel > currentLevel
                            val shownCurrent = shownLevel == currentLevel

                            val subtitleText = when {
                                shownCurrent && nextRank != null -> {
                                    "Rank $currentLevel of 10 · ${formatNumber(rank.totalXp)} / ${formatNumber(nextRank.requiredXp)} XP"
                                }

                                shownCurrent -> "Rank 10 of 10 · Max Rank"
                                shownLocked -> "Rank $shownLevel of 10 · Unlocks at ${formatNumber(shownTier.requiredXp)} XP"
                                else -> "Rank $shownLevel of 10 · Unlocked at ${formatNumber(shownTier.requiredXp)} XP"
                            }

                            val pillText = when {
                                shownCurrent && nextRank != null -> {
                                    "${formatNumber(rank.xpRemainingToNextRank)} XP to ${nextRank.displayName}"
                                }

                                shownCurrent -> "Apex Champion"
                                shownLocked -> {
                                    val needed = (shownTier.requiredXp - rank.totalXp).coerceAtLeast(0)
                                    "${formatNumber(needed)} XP needed"
                                }

                                else -> "Completed · Tap for mine"
                            }

                            val progressFraction = when {
                                shownCurrent -> rank.progressFraction
                                shownLocked -> 0f
                                else -> 1f
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = PromiseLayout.maxContentWidth)
                                    .padding(horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                PromiseText(
                                    text = shownTier.displayName,
                                    style = type.display.copy(
                                        fontSize = 27.sp,
                                        lineHeight = 31.sp,
                                        textAlign = TextAlign.Center,
                                    ),
                                    color = if (shownLocked) colors.paper.copy(alpha = 0.80f) else colors.paper,
                                )
                                Spacer(Modifier.height(3.dp))
                                PromiseText(
                                    text = subtitleText,
                                    style = type.body.copy(textAlign = TextAlign.Center),
                                    color = colors.paper.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(11.dp))

                                // Official DESIGN.md Hero Aura Pill exception
                                RankStatusPill(
                                    text = pillText,
                                    palette = shownPalette,
                                    isLocked = shownLocked,
                                    isCompleted = !shownCurrent && !shownLocked,
                                    onClick = if (!shownCurrent) {
                                        { selectRank(currentLevel) }
                                    } else {
                                        null
                                    },
                                )

                                Spacer(Modifier.height(12.dp))
                                PromiseProgressBar(
                                    progress = progressFraction,
                                    fillColor = if (shownLocked) colors.iconInactive else shownPalette.accent,
                                    trackColor = colors.paper.copy(alpha = 0.12f),
                                    height = 6.dp,
                                    modifier = Modifier.fillMaxWidth(0.72f),
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // 10-rank position indicator dots (tappable to jump across Ranks 1..10)
                        RankLadderDotsRow(
                            currentLevel = currentLevel,
                            inspectedLevel = inspectedLevel,
                            accentColor = inspectedPalette.accent,
                            onSelectRank = selectRank,
                        )

                        Spacer(Modifier.height(6.dp))

                        // Compact Freeze Wallets Strip
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .heightIn(min = PromiseLayout.minTouch)
                                .clip(RoundedCornerShape(14.dp))
                                .semantics { contentDescription = "View freeze wallets info" }
                                .clickable(role = Role.Button) { onIntent(ProgressIntent.OpenFreezeInfo) }
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                PromiseStickerIcon(icon = StickerIcon.Freeze, accentColor = colors.sky, size = 20.dp)
                                PromiseText(
                                    text = "${overview.streakState.mainFreezeWallet}/${StreakState.MAX_MAIN_FREEZES} Main",
                                    style = type.meta,
                                    color = colors.textSecondary,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                PromiseStickerIcon(icon = StickerIcon.Freeze, accentColor = colors.mintSoft, size = 20.dp)
                                PromiseText(
                                    text = "${overview.streakState.routineFreezeWallet}/${StreakState.MAX_ROUTINE_FREEZES} Routine",
                                    style = type.meta,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                }

                // Body Sections on Pure #090B18 Ink Night: Focus Rhythm -> Achievements -> Weekly Quests -> Weekly Reward
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = PromiseLayout.maxContentWidth)
                        .padding(horizontal = PromiseLayout.screenMargin),
                ) {
                    // 3. Focus Rhythm (7-day Study Bars + 28-day Flame Heatmap)
                    if (overview.last7DaysStudy.isNotEmpty() || overview.last28DaysFlame.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        val weeklyMinutes = overview.last7DaysStudy.sumOf { it.minutes }
                        PromiseSectionHeader(
                            title = "Focus Rhythm",
                            countLabel = "${formatDurationCompact(weeklyMinutes)} · 7d",
                        )
                        Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))
                        FocusRhythmCard(
                            last7DaysStudy = overview.last7DaysStudy,
                            last28DaysFlame = overview.last28DaysFlame,
                            todayDate = logicalDate,
                        )
                        Spacer(Modifier.height(PromiseLayout.sectionGap))
                    } else {
                        Spacer(Modifier.height(14.dp))
                    }

                    // 4. Achievements Section
                    PromiseSectionHeader(
                        title = "Achievements",
                        countLabel = "$unlockedLevelsCount/64",
                    )
                    Spacer(Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        overview.achievements.forEach { progress ->
                            AchievementRow(
                                progress = progress,
                                onClick = { onIntent(ProgressIntent.OpenAchievementDetail(progress.category)) },
                            )
                        }
                    }

                    // 5. Weekly Quests Section
                    Spacer(Modifier.height(PromiseLayout.sectionGap))
                    PromiseSectionHeader(
                        title = "Weekly Quests",
                        countLabel = if (cycle != null) "$completedQuestsCount/3" else null,
                        actionLabel = if (canRerollAny) (if (isRerollMode) "Cancel" else "Reroll") else null,
                        actionIcon = if (canRerollAny && !isRerollMode) MinimalIcon.Refresh else null,
                        onActionClick = if (canRerollAny) ({ isRerollMode = !isRerollMode }) else null,
                    )
                    AnimatedVisibility(visible = isRerollMode && canRerollAny) {
                        PromiseText(
                            text = "Tap an unfinished quest to reroll",
                            style = type.meta,
                            color = colors.violet,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))

                    if (cycle == null) {
                        PromiseInfoRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)) {
                            PromiseText(
                                text = "Preparing weekly quests...",
                                style = type.body,
                                color = colors.textSecondary,
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(PromiseLayout.cardGap)) {
                            cycle.allQuests.forEach { quest ->
                                val selectableForReroll = isRerollMode && !cycle.rerollUsed && !quest.isCompleted
                                WeeklyQuestRowCard(
                                    quest = quest,
                                    selectableForReroll = selectableForReroll,
                                    onClick = {
                                        isRerollMode = false
                                        onIntent(ProgressIntent.OpenRerollQuest(quest.tier))
                                    },
                                )
                            }
                        }
                    }

                    // 6. Weekly Reward Section (bottom)
                    Spacer(Modifier.height(PromiseLayout.sectionGap))
                    PromiseSectionHeader(
                        title = "Weekly Reward",
                        countLabel = if (cycle != null && !cycle.chestOpened) "$completedQuestsCount/3" else null,
                    )
                    Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))

                    when {
                        cycle != null && cycle.isChestUnlocked -> {
                            PromisePromoCard(
                                onClick = { onIntent(ProgressIntent.OpenWeeklyChest) },
                                contentPadding = PaddingValues(18.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    PromiseStickerIcon(
                                        icon = StickerIcon.Ticket,
                                        accentColor = colors.violetIcon,
                                        size = 40.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        PromiseText(text = "Weekly chest ready", style = type.title)
                                        PromiseText(
                                            text = "Tap to open reward",
                                            style = type.body,
                                            color = colors.paper.copy(alpha = 0.80f),
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        PromiseText(text = "Open", style = type.meta, color = colors.paper)
                                        PromiseMinimalIcon(
                                            icon = MinimalIcon.ChevronRight,
                                            tint = colors.paper,
                                            size = 20.dp,
                                        )
                                    }
                                }
                            }
                        }

                        cycle != null && cycle.chestOpened -> {
                            PromiseInfoRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    PromiseStickerIcon(
                                        icon = StickerIcon.Trophy,
                                        accentColor = colors.sun,
                                        size = 32.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        PromiseText(text = "Weekly reward claimed", style = type.title)
                                        PromiseText(
                                            text = "Resets Saturday 4:00 AM",
                                            style = type.body,
                                            color = colors.textSecondary,
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            PromiseInfoRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        PromiseStickerIcon(
                                            icon = StickerIcon.Ticket,
                                            accentColor = colors.violetIcon,
                                            size = 34.dp,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            PromiseText(text = "Weekly Reward Chest", style = type.title)
                                            PromiseText(
                                                text = "$completedQuestsCount of 3 quests cleared",
                                                style = type.body,
                                                color = colors.textSecondary,
                                            )
                                        }
                                    }
                                    PromiseProgressBar(
                                        progress = completedQuestsCount / 3f,
                                        fillColor = colors.violet,
                                        height = 6.dp,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(30.dp))
                }
            }

            // Scroll-reactive status-bar backdrop scrim (non-blocking)
            if (statusBarScrimAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .graphicsLayer { alpha = statusBarScrimAlpha }
                        .background(
                            brush = Brush.verticalGradient(
                                0f to colors.inkNight,
                                0.72f to colors.inkNight.copy(alpha = 0.92f),
                                1f to Color.Transparent,
                            ),
                        ),
                ) {
                    Spacer(
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .height(20.dp),
                    )
                }
            }

            PromiseBottomScrollFade(
                visible = scrollState.canScrollForward,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun RankLadderDotsRow(
    currentLevel: Int,
    inspectedLevel: Int,
    accentColor: Color,
    onSelectRank: (Int) -> Unit,
) {
    val colors = PromiseTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (level in 1..10) {
            val isInspected = level == inspectedLevel
            val isUnlocked = level <= currentLevel
            val dotColor = when {
                isInspected && isUnlocked -> accentColor
                isInspected -> colors.paper.copy(alpha = 0.75f)
                isUnlocked -> colors.paper.copy(alpha = 0.42f)
                else -> colors.paper.copy(alpha = 0.16f)
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .semantics { contentDescription = "Jump to rank $level of 10" }
                    .clickable(role = Role.Button) { onSelectRank(level) }
                    .padding(horizontal = 3.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(if (isInspected) 18.dp else 6.dp)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
        }
    }
}

@Composable
private fun FocusRhythmCard(
    last7DaysStudy: List<DayStudyMinutes>,
    last28DaysFlame: List<DayFlameStatus>,
    todayDate: LocalDate,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography

    PromiseInfoRow(contentPadding = PaddingValues(18.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (last7DaysStudy.isNotEmpty()) {
                val maxDayMinutes = last7DaysStudy.maxOf { it.minutes }
                val chartCeiling = maxOf(90, maxDayMinutes)
                val activeStudyDays = last7DaysStudy.count { it.minutes > 0 }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PromiseText(
                            text = "Last 7 days",
                            style = type.sectionLabel,
                            color = colors.paper,
                        )
                        PromiseText(
                            text = "$activeStudyDays/7 active · 30m / 90m",
                            style = type.meta,
                            color = colors.textTertiary,
                        )
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(82.dp),
                    ) {
                        val count = last7DaysStudy.size.coerceAtLeast(1)
                        val gapPx = 10.dp.toPx()
                        val totalGap = gapPx * (count - 1)
                        val barWidth = ((size.width - totalGap) / count).coerceAtLeast(8f)
                        val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                        // Reference threshold hairlines at 30m (Streak) and 90m (Super Streak)
                        val y30 = size.height * (1f - (30f / chartCeiling.toFloat()).coerceIn(0f, 1f))
                        drawLine(
                            color = colors.violet.copy(alpha = 0.28f),
                            start = Offset(0f, y30),
                            end = Offset(size.width, y30),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dash,
                        )
                        val y90 = size.height * (1f - (90f / chartCeiling.toFloat()).coerceIn(0f, 1f))
                        drawLine(
                            color = colors.streakOrange.copy(alpha = 0.26f),
                            start = Offset(0f, y90),
                            end = Offset(size.width, y90),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dash,
                        )

                        last7DaysStudy.forEachIndexed { idx, day ->
                            val left = idx * (barWidth + gapPx)
                            // Subtle bar track
                            drawRoundRect(
                                color = colors.slateRaised.copy(alpha = 0.55f),
                                topLeft = Offset(left, 0f),
                                size = Size(barWidth, size.height),
                                cornerRadius = radius,
                            )
                            if (day.minutes > 0) {
                                val fraction = (day.minutes.toFloat() / chartCeiling.toFloat()).coerceIn(0f, 1f)
                                val barHeight = (size.height * fraction).coerceAtLeast(8.dp.toPx())
                                val barColor = when {
                                    day.minutes >= 90 -> colors.streakOrange
                                    day.minutes >= 30 -> colors.violet
                                    else -> colors.xpBlue
                                }
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(left, size.height - barHeight),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = radius,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        last7DaysStudy.forEach { day ->
                            val isToday = day.date == todayDate
                            PromiseText(
                                text = shortWeekdayLabel(day.date.dayOfWeek),
                                style = type.meta.copy(textAlign = TextAlign.Center, fontSize = 11.5.sp),
                                color = if (isToday) colors.paper else colors.textTertiary,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            if (last28DaysFlame.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PromiseText(
                            text = "28-day flame",
                            style = type.sectionLabel,
                            color = colors.paper,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(colors.violet),
                                )
                                PromiseText(text = "Streak", style = type.meta, color = colors.textTertiary)
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(colors.streakOrange),
                                )
                                PromiseText(text = "Super", style = type.meta, color = colors.textTertiary)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        last28DaysFlame.chunked(7).forEach { week ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                week.forEach { day ->
                                    val cellColor = when (day.tier) {
                                        DailyStreakTier.SUPER_STREAK -> colors.streakOrange
                                        DailyStreakTier.STREAK -> colors.violet
                                        DailyStreakTier.NONE -> colors.slateRaised
                                    }
                                    val isToday = day.date == todayDate
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(cellColor)
                                            .then(
                                                if (isToday) {
                                                    Modifier.border(
                                                        width = 1.2.dp,
                                                        color = colors.paper.copy(alpha = 0.72f),
                                                        shape = RoundedCornerShape(4.dp),
                                                    )
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    )
                                }
                                repeat((7 - week.size).coerceAtLeast(0)) {
                                    Spacer(modifier = Modifier.weight(1f).height(14.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-bleed radial top ambient glow radiating from behind the status bar into #090B18 Ink Night,
 * echoing Reference 3's signature atmospheric backdrop.
 */
@Composable
private fun RankAmbientGlowBackdrop(
    glowColor: Color,
    isLocked: Boolean,
    isPrismatic: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val baseRadius = maxOf(w * 0.92f, h * 0.85f)

        if (isPrismatic) {
            drawRect(
                brush = Brush.radialGradient(
                    0f to Color(0xFFFF94DF).copy(alpha = 0.42f),
                    0.55f to Color(0xFF9B7BFF).copy(alpha = 0.14f),
                    1f to Color.Transparent,
                    center = Offset(w * 0.22f, h * 0.04f),
                    radius = baseRadius * 0.78f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    0f to Color(0xFF3BF0D0).copy(alpha = 0.36f),
                    0.55f to Color(0xFF2884E8).copy(alpha = 0.12f),
                    1f to Color.Transparent,
                    center = Offset(w * 0.78f, h * 0.08f),
                    radius = baseRadius * 0.78f,
                ),
            )
        }

        val topAlpha = if (isLocked) 0.26f else 0.56f
        val midAlpha = if (isLocked) 0.08f else 0.22f
        drawRect(
            brush = Brush.radialGradient(
                0f to glowColor.copy(alpha = topAlpha),
                0.48f to glowColor.copy(alpha = midAlpha),
                0.86f to glowColor.copy(alpha = 0.03f),
                1f to Color.Transparent,
                center = Offset(w * 0.5f, -h * 0.04f),
                radius = baseRadius,
            ),
        )
    }
}

/**
 * Interactive 5-badge curved arc carousel across all 10 Promise Ranks (swipeable + tappable).
 * Replaces the separate Rank Ladder sheet by letting users glide directly across every unlocked
 * and frosted-locked tier along a graceful parabolic arc.
 */
@Composable
private fun RankCurvedArcCarousel(
    arcPosition: Animatable<Float, *>,
    currentLevel: Int,
    lockedTint: Color,
    onSelectRank: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled = PromiseTheme.hapticsEnabled
    var lastHapticRank by remember { mutableIntStateOf(currentLevel) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(162.dp)
            .pointerInput(Unit) {
                val stepPx = (size.width * 0.28f).coerceAtLeast(1f)
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val nextPos = (arcPosition.value - dragAmount / stepPx).coerceIn(0.65f, 10.35f)
                        val nearest = nextPos.roundToInt().coerceIn(1, 10)
                        if (nearest != lastHapticRank) {
                            lastHapticRank = nearest
                            if (hapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        scope.launch { arcPosition.snapTo(nextPos) }
                    },
                    onDragEnd = {
                        val snapped = arcPosition.value.roundToInt().coerceIn(1, 10)
                        lastHapticRank = snapped
                        scope.launch {
                            arcPosition.animateTo(
                                targetValue = snapped.toFloat(),
                                animationSpec = spring(
                                    dampingRatio = 0.80f,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                        }
                    },
                    onDragCancel = {
                        val snapped = arcPosition.value.roundToInt().coerceIn(1, 10)
                        scope.launch {
                            arcPosition.animateTo(
                                targetValue = snapped.toFloat(),
                                animationSpec = spring(
                                    dampingRatio = 0.80f,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                        }
                    },
                )
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val centerSizeDp = 116.dp
        val pos = arcPosition.value

        // Draw back-to-front so the center active badge always layers cleanly above neighbors
        val visibleRanks = (1..10)
            .filter { abs(it - pos) <= 2.45f }
            .sortedByDescending { abs(it - pos) }

        visibleRanks.forEach { rankNum ->
            val delta = rankNum - pos
            val absD = abs(delta)

            // Smooth piecewise interpolation matching Image 3's exact 5-badge arc rhythm
            val xFraction = if (absD <= 1f) {
                delta * 0.285f
            } else {
                val sign = if (delta >= 0f) 1f else -1f
                sign * (0.285f + (absD - 1f) * 0.195f)
            }
            val yDropDp = if (absD <= 1f) {
                absD * 22f
            } else {
                22f + (absD - 1f) * 24f
            }
            val scaleFactor = when {
                absD <= 1f -> 1f - 0.42f * absD
                absD <= 2f -> 0.58f - 0.14f * (absD - 1f)
                else -> (0.44f - 0.18f * (absD - 2f)).coerceAtLeast(0.28f)
            }
            val alphaValue = when {
                absD <= 1f -> 1f - 0.10f * absD
                absD <= 2f -> 0.90f - 0.34f * (absD - 1f)
                else -> (0.56f * (1f - ((absD - 2f) / 0.45f))).coerceIn(0f, 0.56f)
            }

            val yDropPx = with(density) { (10.dp + yDropDp.dp).toPx() }
            val tier = RankLadder.orderedTiers[rankNum - 1]
            val interaction = remember { MutableInteractionSource() }

            Box(
                modifier = Modifier
                    .size(centerSizeDp)
                    .graphicsLayer {
                        translationX = xFraction * widthPx
                        translationY = yDropPx
                        scaleX = scaleFactor
                        scaleY = scaleFactor
                        alpha = alphaValue
                    }
                    .semantics {
                        contentDescription = "Rank $rankNum ${tier.displayName}"
                    }
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = { onSelectRank(rankNum) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                PromiseRankCrest(
                    rankLevel = rankNum,
                    size = centerSizeDp,
                    locked = rankNum > currentLevel,
                    lockedTint = lockedTint,
                )
            }
        }
    }
}

@Composable
private fun RankStatusPill(
    text: String,
    palette: RankCrestPalette,
    isLocked: Boolean,
    isCompleted: Boolean,
    onClick: (() -> Unit)?,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val bgColor = if (isLocked) {
        colors.paper.copy(alpha = 0.08f)
    } else {
        palette.ambientGlow.copy(alpha = 0.18f)
    }
    val borderColor = if (isLocked) {
        colors.paper.copy(alpha = 0.16f)
    } else {
        palette.accent.copy(alpha = 0.42f)
    }
    val contentColor = if (isLocked) colors.textSecondary else palette.highlight

    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bgColor)
            .border(width = 1.dp, color = borderColor, shape = CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        when {
            isLocked -> MinimalPadlockGlyph(color = contentColor)
            isCompleted -> PromiseMinimalIcon(icon = MinimalIcon.Check, tint = contentColor, size = 14.dp)
            else -> PromiseFlatBoltIcon(color = contentColor, size = 14.dp)
        }
        PromiseText(
            text = text,
            style = type.meta,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun MinimalPadlockGlyph(color: Color) {
    Canvas(modifier = Modifier.size(13.dp)) {
        val w = size.width
        val h = size.height
        drawArc(
            color = color,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.24f, h * 0.08f),
            size = Size(w * 0.52f, h * 0.52f),
            style = Stroke(width = w * 0.14f, cap = StrokeCap.Round),
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.14f, h * 0.44f),
            size = Size(w * 0.72f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
        )
    }
}

@Composable
private fun WeeklyQuestRowCard(
    quest: ActiveWeeklyQuest,
    selectableForReroll: Boolean,
    onClick: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val icon = when (quest.tier) {
        QuestTier.BRONZE -> StickerIcon.Trophy
        QuestTier.SILVER -> StickerIcon.Bolt
        QuestTier.GOLD -> StickerIcon.Crown
    }
    val accent = when (quest.tier) {
        QuestTier.BRONZE -> colors.streakOrange
        QuestTier.SILVER -> colors.sky
        QuestTier.GOLD -> colors.sun
    }
    val statusText = when {
        quest.isCompleted -> "Done"
        quest.template.metricKind == QuestMetricKind.PROJECT_CLEAR_OR_EXAM_STAGES -> {
            "${quest.currentValue}/${quest.template.primaryTarget} · ${quest.secondaryCurrentValue}/${quest.template.secondaryTarget}"
        }

        else -> "${quest.currentValue} / ${quest.template.primaryTarget}"
    }

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseStickerIcon(icon = icon, accentColor = accent, size = 29.dp)
            Column(modifier = Modifier.weight(1f)) {
                PromiseText(
                    text = quest.template.title,
                    style = type.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                PromiseProgressBar(
                    progress = quest.progressFraction,
                    fillColor = if (quest.isCompleted) colors.mint else accent,
                    height = 6.dp,
                )
            }
            if (selectableForReroll) {
                PromiseMinimalIcon(
                    icon = MinimalIcon.Refresh,
                    tint = colors.violet,
                    size = 20.dp,
                )
            } else {
                PromiseText(
                    text = statusText,
                    style = type.meta,
                    color = if (quest.isCompleted) colors.mintSoft else colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }

    if (selectableForReroll) {
        PromiseOutlinedCard(
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        ) {
            rowContent()
        }
    } else {
        PromiseInfoRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        ) {
            rowContent()
        }
    }
}

@Composable
private fun AchievementRow(
    progress: AchievementProgress,
    onClick: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val (icon, accent) = achievementVisualFor(progress.category, colors)
    val nextThreshold = progress.nextThreshold
    val subtitle = if (nextThreshold != null) {
        "${formatNumber(progress.currentValue)} / ${formatNumber(nextThreshold)} ${progress.category.unitLabel}"
    } else {
        "Max level · ${formatNumber(progress.currentValue)} ${progress.category.unitLabel}"
    }
    val rightXpText = if (!progress.isMaxed) {
        val nextXp = AchievementEngine.xpForLevel(progress.currentLevel + 1)
        "${formatNumber(nextXp)} XP"
    } else {
        "Max"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.slateRaised),
            contentAlignment = Alignment.Center,
        ) {
            PromiseStickerIcon(icon = icon, accentColor = accent, size = 23.dp)
        }
        Column(modifier = Modifier.weight(1f)) {
            PromiseText(
                text = "${progress.category.displayName} · Lv ${progress.currentLevel}",
                style = type.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            PromiseText(
                text = subtitle,
                style = type.body,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PromiseFlatBoltIcon(color = colors.textSecondary, size = 14.dp)
            PromiseText(text = rightXpText, style = type.meta, color = colors.textSecondary)
        }
    }
}

@Composable
private fun ProgressLoadingSkeleton() {
    val colors = PromiseTheme.colors
    val cardShape = PromiseShapes.card
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = PromiseLayout.screenMargin, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(colors.slateRaised),
        )
        Box(
            modifier = Modifier
                .width(130.dp)
                .height(22.dp)
                .clip(PromiseShapes.pill)
                .background(colors.slateRaised),
        )
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .size(116.dp)
                .clip(CircleShape)
                .background(colors.slateRaised),
        )
        Box(
            modifier = Modifier
                .width(160.dp)
                .height(26.dp)
                .clip(PromiseShapes.pill)
                .background(colors.slateRaised),
        )
        Spacer(Modifier.height(12.dp))
        repeat(3) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .clip(cardShape)
                    .background(colors.inkNight)
                    .border(PromiseLedge.stroke, colors.slateRaised, cardShape)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(29.dp)
                        .clip(CircleShape)
                        .background(colors.slateRaised),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.6f)
                            .height(14.dp)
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

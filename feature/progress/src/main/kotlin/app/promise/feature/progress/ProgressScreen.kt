package app.promise.feature.progress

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.core.data.repository.ProgressOverview
import app.promise.core.designsystem.component.PromiseFeedbackPill
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseRankCrest
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.TactileLedgeBox
import app.promise.core.designsystem.component.rankCrestPaletteForLevel
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.PromiseColorScheme
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.achievement.AchievementEngine
import app.promise.core.domain.achievement.AchievementProgress
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.quest.ActiveWeeklyQuest
import app.promise.core.domain.quest.QuestMetricKind
import app.promise.core.domain.quest.QuestTier
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

private fun formatNumber(value: Int): String =
    NumberFormat.getIntegerInstance(Locale.US).format(value)

internal fun achievementVisualFor(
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
        onIntent = viewModel::onIntent,
        modifier = modifier,
    )
}

@Composable
fun ProgressScreen(
    state: ProgressUiState,
    onIntent: (ProgressIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors

    Box(modifier = modifier.fillMaxSize()) {
        val overview = state.overview
        if (state.isLoading || overview == null) {
            ProgressLoadingSkeleton()
        } else {
            ProgressContent(
                overview = overview,
                boosterLabel = state.activeBoosterRemainingLabel,
                unlockedLevelsCount = state.totalAchievementLevelsUnlocked,
                onIntent = onIntent,
            )
        }

        AnimatedVisibility(
            visible = state.toast != null,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(150)),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp),
        ) {
            state.toast?.let { toast ->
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
        }

        ProgressModalHost(state = state, onIntent = onIntent)
    }
}

@Composable
private fun ProgressContent(
    overview: ProgressOverview,
    boosterLabel: String?,
    unlockedLevelsCount: Int,
    onIntent: (ProgressIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val rank = overview.rankProgress
    val nextRank = rank.nextRank
    val crestPalette = rankCrestPaletteForLevel(rank.currentRank.level)
    val cycle = overview.weeklyQuestCycle

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        // 1. Centered Rank Hero (1:1 Style Board 04 · Progress, zero mascot)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PromiseText(
                text = "Rank ${rank.currentRank.level} · ${rank.currentRank.displayName}",
                style = type.display.copy(textAlign = TextAlign.Center),
            )
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PromiseStickerIcon(icon = StickerIcon.Clock, accentColor = colors.xpBlue, size = 20.dp)
                val xpLine = if (nextRank != null) {
                    "${formatNumber(rank.totalXp)} / ${formatNumber(nextRank.requiredXp)} XP to ${nextRank.displayName}"
                } else {
                    "${formatNumber(rank.totalXp)} XP · Max Rank"
                }
                PromiseText(
                    text = xpLine,
                    style = type.meta,
                    color = colors.textSecondary,
                )
            }
            Spacer(Modifier.height(10.dp))
            PromiseProgressBar(
                progress = rank.progressFraction,
                fillColor = crestPalette.accent,
                height = 6.dp,
                modifier = Modifier.width(190.dp),
            )

            if (boosterLabel != null) {
                Spacer(Modifier.height(12.dp))
                TactileLedgeBox(
                    fillColor = colors.slateRaised,
                    ledgeColor = colors.slateLedge,
                    cornerRadius = 999.dp,
                    ledgeHeight = 3.5.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        PromiseStickerIcon(
                            icon = StickerIcon.Bolt,
                            accentColor = colors.sun,
                            size = 18.dp,
                        )
                        PromiseText(
                            text = boosterLabel,
                            style = type.meta,
                            color = colors.paper,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { onIntent(ProgressIntent.OpenRankLadder) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                PromiseRankCrest(
                    rankLevel = rank.currentRank.level,
                    size = 92.dp,
                    showNeighbors = true,
                )
            }
            Spacer(Modifier.height(14.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onIntent(ProgressIntent.OpenFreezeInfo) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PromiseStickerIcon(icon = StickerIcon.Freeze, accentColor = colors.sky, size = 20.dp)
                    PromiseText(
                        text = "${overview.streakState.mainFreezeWallet}/${StreakState.MAX_MAIN_FREEZES} Main Freezes",
                        style = type.meta,
                        color = colors.textSecondary,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PromiseStickerIcon(icon = StickerIcon.Flame, accentColor = colors.streakOrange, size = 20.dp)
                    PromiseText(
                        text = "${overview.streakState.routineFreezeWallet}/${StreakState.MAX_ROUTINE_FREEZES} Routine",
                        style = type.meta,
                        color = colors.textSecondary,
                    )
                }
            }
        }

        // 2. Weekly Reward Chest Banner (unlocked or claimed)
        if (cycle != null && cycle.isChestUnlocked) {
            Spacer(Modifier.height(22.dp))
            PromisePromoCard(contentPadding = PaddingValues(18.dp)) {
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
                            text = "All 3 quests cleared · Tap to open",
                            style = type.body,
                            color = colors.textSecondary,
                        )
                    }
                    PromiseSecondaryButton(
                        text = "Open",
                        onClick = { onIntent(ProgressIntent.OpenWeeklyChest) },
                    )
                }
            }
        } else if (cycle != null && cycle.chestOpened) {
            Spacer(Modifier.height(22.dp))
            PromiseOutlinedCard(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PromiseStickerIcon(
                        icon = StickerIcon.Trophy,
                        accentColor = colors.sun,
                        size = 30.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        PromiseText(text = "Weekly chest claimed", style = type.title)
                        PromiseText(
                            text = "Fresh quests reset Saturday at 4:00 AM",
                            style = type.body,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
        }

        // 3. Weekly Quests
        Spacer(Modifier.height(28.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PromiseText(text = "Weekly Quests", style = type.sectionLabel, color = colors.textSecondary)
            if (cycle != null && !cycle.rerollUsed) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PromiseMinimalIcon(icon = MinimalIcon.Refresh, tint = colors.violet, size = 15.dp)
                    PromiseText(text = "1 reroll", style = type.meta, color = colors.violet)
                }
            } else {
                PromiseText(text = "Resets Sat 4:00 AM", style = type.meta, color = colors.textTertiary)
            }
        }
        Spacer(Modifier.height(12.dp))

        if (cycle == null) {
            PromiseOutlinedCard(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)) {
                PromiseText(
                    text = "Preparing this week's quests...",
                    style = type.body,
                    color = colors.textSecondary,
                )
            }
        } else {
            val rerollAvailable = !cycle.rerollUsed
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                cycle.allQuests.forEach { quest ->
                    WeeklyQuestRowCard(
                        quest = quest,
                        canReroll = rerollAvailable && !quest.isCompleted,
                        onClick = { onIntent(ProgressIntent.OpenRerollQuest(quest.tier)) },
                    )
                }
            }
            if (!cycle.isChestUnlocked && !cycle.chestOpened) {
                val doneCount = cycle.allQuests.count { it.isCompleted }
                Spacer(Modifier.height(10.dp))
                PromiseText(
                    text = "$doneCount/3 quests done · Clear all 3 to unlock Reward Chest",
                    style = type.meta,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        // 4. Achievements (ALL 8 visible Day 1, flat 60dp rows matching Style Board 04 · Progress)
        Spacer(Modifier.height(28.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PromiseText(text = "Achievements", style = type.sectionLabel, color = colors.textSecondary)
            PromiseText(
                text = "8 total · $unlockedLevelsCount/64",
                style = type.meta,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            overview.achievements.forEach { progress ->
                AchievementRow(
                    progress = progress,
                    onClick = { onIntent(ProgressIntent.OpenAchievementDetail(progress.category)) },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun WeeklyQuestRowCard(
    quest: ActiveWeeklyQuest,
    canReroll: Boolean,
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
        QuestTier.SILVER -> colors.xpBlue
        QuestTier.GOLD -> colors.sun
    }
    val statusText = when {
        quest.isCompleted -> "Done"
        quest.template.metricKind == QuestMetricKind.PROJECT_CLEAR_OR_EXAM_STAGES -> {
            "${quest.currentValue}/${quest.template.primaryTarget} · ${quest.secondaryCurrentValue}/${quest.template.secondaryTarget}"
        }

        else -> "${quest.currentValue} / ${quest.template.primaryTarget}"
    }

    PromiseOutlinedCard(
        onClick = if (canReroll) onClick else null,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                PromiseProgressBar(
                    progress = quest.progressFraction,
                    fillColor = if (quest.isCompleted) colors.mint else accent,
                    height = 6.dp,
                )
            }
            PromiseText(
                text = statusText,
                style = type.meta,
                color = if (quest.isCompleted) colors.mintSoft else colors.textSecondary,
                maxLines = 1,
            )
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
            .height(60.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .width(210.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.slateRaised.copy(alpha = 0.5f)),
        )
        Box(
            modifier = Modifier
                .size(width = 88.dp, height = 96.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(colors.slateRaised.copy(alpha = 0.5f)),
        )
        Spacer(Modifier.height(10.dp))
        repeat(3) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.slateRaised.copy(alpha = 0.5f)),
            )
        }
    }
}

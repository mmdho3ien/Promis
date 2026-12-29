package app.promise.feature.progress

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.quest.ActiveWeeklyQuest
import app.promise.core.domain.quest.QuestMetricKind
import app.promise.core.domain.quest.QuestTier
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

private fun formatNumber(value: Int): String =
    NumberFormat.getIntegerInstance(Locale.US).format(value)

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
) {
    val colors = PromiseTheme.colors

    Box(modifier = modifier.fillMaxSize()) {
        val overview = state.overview
        if (state.isLoading || overview == null) {
            ProgressLoadingSkeleton()
        } else {
            ProgressContent(
                overview = overview,
                profileName = profileName,
                boosterLabel = state.activeBoosterRemainingLabel,
                unlockedLevelsCount = state.totalAchievementLevelsUnlocked,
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
    profileName: String,
    boosterLabel: String?,
    unlockedLevelsCount: Int,
    onIntent: (ProgressIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val scrollState = rememberScrollState()
    val rank = overview.rankProgress
    val currentLevel = rank.currentRank.level
    val nextRank = rank.nextRank
    val crestPalette = rankCrestPaletteForLevel(currentLevel)
    val cycle = overview.weeklyQuestCycle
    val completedQuestsCount = cycle?.allQuests?.count { it.isCompleted } ?: 0
    val canRerollAny = cycle != null && !cycle.rerollUsed && cycle.allQuests.any { !it.isCompleted }
    var isRerollMode by remember(cycle?.weekAnchorSaturday, cycle?.rerollUsed) { mutableStateOf(false) }
    val initial = profileName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "P"

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = PromiseLayout.screenMargin, vertical = 18.dp),
        ) {
            // 1. Centered Profile & Name
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .background(colors.violetDeep)
                        .border(width = 2.dp, color = colors.violet, shape = CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    PromiseText(
                        text = initial,
                        style = type.display.copy(fontSize = 30.sp),
                        color = colors.paper,
                    )
                }
                Spacer(Modifier.height(12.dp))
                PromiseText(
                    text = profileName,
                    style = type.display.copy(textAlign = TextAlign.Center),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        PromiseFlatBoltIcon(color = colors.xpBlue, size = 16.dp)
                        PromiseText(
                            text = "${formatNumber(rank.totalXp)} XP",
                            style = type.meta,
                            color = colors.textSecondary,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        PromiseStickerIcon(
                            icon = StickerIcon.Flame,
                            accentColor = colors.streakOrange,
                            size = 18.dp,
                        )
                        PromiseText(
                            text = "${overview.streakState.currentMainStreak}d streak",
                            style = type.meta,
                            color = colors.textSecondary,
                        )
                    }
                }

                if (boosterLabel != null) {
                    Spacer(Modifier.height(12.dp))
                    TactileLedgeBox(
                        fillColor = colors.slateRaised,
                        ledgeColor = colors.slateLedge,
                        cornerRadius = 999.dp,
                        ledgeHeight = PromiseLedge.compact,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            PromiseFlatBoltIcon(color = colors.sun, size = 17.dp)
                            PromiseText(
                                text = boosterLabel,
                                style = type.meta,
                                color = colors.paper,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // 2. Rank Section
            Spacer(Modifier.height(PromiseLayout.sectionGap))
            PromiseSectionHeader(
                title = "Rank",
                actionLabel = "Ladder",
                onActionClick = { onIntent(ProgressIntent.OpenRankLadder) },
            )
            Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))

            PromiseOutlinedCard(
                onClick = { onIntent(ProgressIntent.OpenRankLadder) },
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (currentLevel > 1) {
                            PromiseRankCrest(rankLevel = currentLevel - 1, size = 40.dp)
                        } else {
                            Spacer(Modifier.width(40.dp))
                        }
                        PromiseRankCrest(rankLevel = currentLevel, size = 104.dp)
                        if (currentLevel < 10) {
                            PromiseRankCrest(rankLevel = currentLevel + 1, size = 40.dp)
                        } else {
                            Spacer(Modifier.width(40.dp))
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    PromiseText(
                        text = "Rank $currentLevel · ${rank.currentRank.displayName}",
                        style = type.headline.copy(textAlign = TextAlign.Center),
                    )
                    Spacer(Modifier.height(4.dp))
                    val xpLine = if (nextRank != null) {
                        "${formatNumber(rank.totalXp)} / ${formatNumber(nextRank.requiredXp)} XP to ${nextRank.displayName}"
                    } else {
                        "${formatNumber(rank.totalXp)} XP · Max Rank"
                    }
                    PromiseText(
                        text = xpLine,
                        style = type.meta,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(10.dp))
                    PromiseProgressBar(
                        progress = rank.progressFraction,
                        fillColor = crestPalette.accent,
                        height = 6.dp,
                        modifier = Modifier.fillMaxWidth(0.76f),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .heightIn(min = PromiseLayout.minTouch)
                            .clip(RoundedCornerShape(14.dp))
                            .semantics { contentDescription = "View freeze wallets info" }
                            .clickable(role = Role.Button) { onIntent(ProgressIntent.OpenFreezeInfo) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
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

            // 3. Achievements Section
            Spacer(Modifier.height(PromiseLayout.sectionGap))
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

            // 4. Weekly Quests Section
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

            // 5. Weekly Reward Section (bottom)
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

            Spacer(Modifier.height(28.dp))
        }

        PromiseBottomScrollFade(
            visible = scrollState.canScrollForward,
            modifier = Modifier.align(Alignment.BottomCenter),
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
            .padding(horizontal = PromiseLayout.screenMargin, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(74.dp)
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
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(cardShape)
                .background(colors.inkNight)
                .border(PromiseLedge.stroke, colors.slateRaised, cardShape),
        )
        Spacer(Modifier.height(10.dp))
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

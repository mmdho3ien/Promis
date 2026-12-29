package app.promise.feature.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.component.PromiseInfoRow
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromiseRankCrest
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseSheetHeader
import app.promise.core.designsystem.component.PromiseSheetModal
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.achievement.AchievementEngine
import app.promise.core.domain.achievement.AchievementProgress
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.quest.ActiveWeeklyQuest
import app.promise.core.domain.quest.QuestTier
import app.promise.core.domain.rank.RankLadder
import java.text.NumberFormat
import java.util.Locale

private fun formatXpInt(value: Int): String =
    NumberFormat.getIntegerInstance(Locale.US).format(value)

@Composable
internal fun ProgressModalHost(
    state: ProgressUiState,
    onIntent: (ProgressIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val modal = state.activeModal
    var lastModal by remember { mutableStateOf<ProgressModal>(ProgressModal.None) }
    val shown = if (modal != ProgressModal.None) modal else lastModal
    SideEffect {
        if (modal != ProgressModal.None) lastModal = modal
    }

    PromiseSheetModal(
        visible = modal != ProgressModal.None,
        onDismiss = { onIntent(ProgressIntent.DismissModal) },
        modifier = modifier,
    ) {
        when (val active = shown) {
            ProgressModal.None -> Unit

            is ProgressModal.ConfirmReroll -> ConfirmRerollSheetContent(
                quest = active.quest,
                onIntent = onIntent,
            )

            is ProgressModal.AchievementDetail -> AchievementDetailSheetContent(
                progress = active.progress,
                onClose = { onIntent(ProgressIntent.DismissModal) },
            )

            ProgressModal.RankLadderOverview -> RankLadderOverviewSheetContent(
                totalXp = state.overview?.rankProgress?.totalXp ?: 0,
                onClose = { onIntent(ProgressIntent.DismissModal) },
            )

            ProgressModal.FreezeWalletsInfo -> FreezeWalletsInfoSheetContent(
                streakState = state.overview?.streakState ?: StreakState(),
                onClose = { onIntent(ProgressIntent.DismissModal) },
            )
        }
    }
}

@Composable
private fun ConfirmRerollSheetContent(
    quest: ActiveWeeklyQuest,
    onIntent: (ProgressIntent) -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val tierName = when (quest.tier) {
        QuestTier.BRONZE -> "Bronze"
        QuestTier.SILVER -> "Silver"
        QuestTier.GOLD -> "Gold"
    }
    val tierColor = when (quest.tier) {
        QuestTier.BRONZE -> colors.streakOrange
        QuestTier.SILVER -> colors.sky
        QuestTier.GOLD -> colors.sun
    }
    val tierIcon = when (quest.tier) {
        QuestTier.BRONZE -> StickerIcon.Trophy
        QuestTier.SILVER -> StickerIcon.Bolt
        QuestTier.GOLD -> StickerIcon.Crown
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PromiseSheetHeader(
            title = "Reroll $tierName Quest?",
            onClose = { onIntent(ProgressIntent.DismissModal) },
            leadingIcon = {
                PromiseStickerIcon(icon = tierIcon, accentColor = tierColor, size = 26.dp)
            },
        )
        Spacer(Modifier.height(14.dp))

        PromiseInfoRow(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
            Column(modifier = Modifier.fillMaxWidth()) {
                PromiseText(text = quest.template.title, style = type.title)
                Spacer(Modifier.height(3.dp))
                PromiseText(
                    text = "$tierName tier · +${quest.rewardXp} XP",
                    style = type.body,
                    color = colors.textSecondary,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        PromiseText(
            text = "1 free reroll per week · Progress carries over",
            style = type.body,
            color = colors.textSecondary,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(22.dp))
        PromisePrimaryButton(
            text = "Reroll Quest",
            onClick = { onIntent(ProgressIntent.ConfirmRerollQuest(quest.tier)) },
        )
        Spacer(Modifier.height(10.dp))
        PromiseSecondaryButton(
            text = "Cancel",
            onClick = { onIntent(ProgressIntent.DismissModal) },
        )
    }
}

@Composable
private fun ColumnScope.AchievementDetailSheetContent(
    progress: AchievementProgress,
    onClose: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val (sticker, accent) = achievementVisualFor(progress.category, colors)

    PromiseSheetHeader(
        title = progress.category.displayName,
        onClose = onClose,
    )
    Spacer(Modifier.height(14.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(colors.slateRaised),
            contentAlignment = Alignment.Center,
        ) {
            PromiseStickerIcon(icon = sticker, accentColor = accent, size = 30.dp)
        }
        Column(modifier = Modifier.weight(1f)) {
            PromiseText(
                text = "Lv ${progress.currentLevel} / ${progress.maxLevel}",
                style = type.headline,
            )
            val progressCopy = if (progress.nextThreshold != null) {
                "${formatXpInt(progress.currentValue)} / ${formatXpInt(progress.nextThreshold!!)} ${progress.category.unitLabel}"
            } else {
                "Max level · ${formatXpInt(progress.currentValue)} ${progress.category.unitLabel}"
            }
            PromiseText(text = progressCopy, style = type.body, color = colors.textSecondary)
            Spacer(Modifier.height(8.dp))
            PromiseProgressBar(
                progress = progress.progressFraction,
                fillColor = accent,
                height = 6.dp,
            )
        }
    }

    Spacer(Modifier.height(18.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        progress.category.thresholds.forEachIndexed { idx, threshold ->
            val level = idx + 1
            val unlocked = level <= progress.currentLevel
            val xpReward = AchievementEngine.xpForLevel(level)
            PromiseInfoRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        PromiseText(
                            text = "Level $level · ${formatXpInt(threshold)} ${progress.category.unitLabel}",
                            style = type.title,
                            color = if (unlocked) colors.paper else colors.textSecondary,
                        )
                        PromiseText(
                            text = "+${formatXpInt(xpReward)} XP reward",
                            style = type.meta,
                            color = if (unlocked) accent else colors.textTertiary,
                        )
                    }
                    if (unlocked) {
                        PromiseMinimalIcon(
                            icon = MinimalIcon.Check,
                            tint = accent,
                            size = 20.dp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.RankLadderOverviewSheetContent(
    totalXp: Int,
    onClose: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val currentRank = remember(totalXp) { RankLadder.rankForXp(totalXp) }
    val currentIndex = remember(currentRank.level) {
        RankLadder.orderedTiers.indexOfFirst { it.level == currentRank.level }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (currentIndex - 1).coerceAtLeast(0),
    )

    PromiseSheetHeader(
        title = "Rank Ladder",
        onClose = onClose,
    )
    Spacer(Modifier.height(6.dp))
    PromiseText(
        text = "${formatXpInt(totalXp)} total XP earned · Rank ${currentRank.level} ${currentRank.displayName}",
        style = type.body,
        color = colors.textSecondary,
    )
    Spacer(Modifier.height(14.dp))

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(RankLadder.orderedTiers, key = { it.level }) { tier ->
            val isCurrent = tier.level == currentRank.level
            val reached = totalXp >= tier.requiredXp
            PromiseInfoRow(
                fillColor = if (isCurrent) colors.violetDeep else colors.inkNight,
                borderColor = if (isCurrent) colors.violet else colors.slateRaised,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PromiseRankCrest(rankLevel = tier.level, size = 36.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        PromiseText(
                            text = "Rank ${tier.level} · ${tier.displayName}",
                            style = type.title,
                            color = if (reached) colors.paper else colors.textSecondary,
                        )
                        PromiseText(
                            text = if (isCurrent) {
                                "Current rank · ${formatXpInt(tier.requiredXp)} XP"
                            } else {
                                "${formatXpInt(tier.requiredXp)} XP required"
                            },
                            style = type.meta,
                            color = if (isCurrent) colors.paper else colors.textSecondary,
                        )
                    }
                    if (reached) {
                        PromiseMinimalIcon(
                            icon = MinimalIcon.Check,
                            tint = if (isCurrent) colors.paper else colors.mint,
                            size = 20.dp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FreezeWalletsInfoSheetContent(
    streakState: StreakState,
    onClose: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography

    Column(modifier = Modifier.fillMaxWidth()) {
        PromiseSheetHeader(
            title = "Freeze Wallets",
            onClose = onClose,
        )
        Spacer(Modifier.height(14.dp))

        FreezeWalletInfoCard(
            title = "Main Freezes",
            balance = streakState.mainFreezeWallet,
            capacity = StreakState.MAX_MAIN_FREEZES,
            accentColor = colors.sky,
            description = "7 freeze-free Streak days earn +1 Freeze. 7 Super Streak days earn +2 Freezes (capped at 3).",
        )

        Spacer(Modifier.height(10.dp))

        FreezeWalletInfoCard(
            title = "Routine Freezes",
            balance = streakState.routineFreezeWallet,
            capacity = StreakState.MAX_ROUTINE_FREEZES,
            accentColor = colors.mintSoft,
            description = "Shared wallet for missed routines at 4:00 AM. 7 consecutive 100% Routine days earn +1 (capped at 3).",
        )

        Spacer(Modifier.height(18.dp))
        PromisePrimaryButton(
            text = "Got it",
            onClick = onClose,
        )
    }
}

@Composable
private fun FreezeWalletInfoCard(
    title: String,
    balance: Int,
    capacity: Int,
    accentColor: Color,
    description: String,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography

    PromiseInfoRow(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PromiseText(
                    text = "$title · $balance/$capacity",
                    style = type.title,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(capacity) { idx ->
                        val filled = idx < balance
                        PromiseStickerIcon(
                            icon = StickerIcon.Freeze,
                            accentColor = if (filled) accentColor else colors.iconInactive,
                            size = 24.dp,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            PromiseText(
                text = description,
                style = type.body,
                color = colors.textSecondary,
            )
        }
    }
}

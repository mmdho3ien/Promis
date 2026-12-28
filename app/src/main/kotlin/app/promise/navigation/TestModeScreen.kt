package app.promise.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.promise.core.data.repository.TestChestPreview
import app.promise.core.data.repository.TestModeSnapshot
import app.promise.core.designsystem.component.PromiseFeedbackPill
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.TactileLedgeBox
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.model.DailyStreakTier
import app.promise.core.domain.rank.RankTier
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class TestJumpDestination {
    Today,
    Routines,
    Study,
    FocusTimer,
    Projects,
    Progress,
}

@Composable
internal fun TestModeScreen(
    snapshot: TestModeSnapshot,
    feedback: String?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onDismissFeedback: () -> Unit,
    onJumpToScreen: (TestJumpDestination) -> Unit,
    onAdvanceDays: (Int) -> Unit,
    onJumpNextSaturday: () -> Unit,
    onResetClock: () -> Unit,
    onQualifyNormalStreak: () -> Unit,
    onQualifySuperStreak: () -> Unit,
    onSetStreakDays: (Int) -> Unit,
    onSetFreezes: (Int, Int) -> Unit,
    onToggleBooster: () -> Unit,
    onGrantXp: (Int) -> Unit,
    onJumpNextRank: () -> Unit,
    onCompleteWeeklyQuests: () -> Unit,
    onPreviewRankUp: (Int) -> Unit,
    onPreviewAchievement: (AchievementCategory) -> Unit,
    onPreviewProjectCleared: () -> Unit,
    onPreviewWeeklyChest: (TestChestPreview) -> Unit,
    onSeedDemoWorkspace: () -> Unit,
    onWipeLocalData: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US) }

    var nextRankPreviewLevel by remember { mutableIntStateOf(RankTier.EMBER.level) }
    var nextAchievementIndex by remember { mutableIntStateOf(0) }
    var confirmWipeArmed by remember { mutableStateOf(false) }

    LaunchedEffect(feedback) {
        if (feedback != null) {
            delay(3_200L)
            onDismissFeedback()
        }
    }

    LaunchedEffect(confirmWipeArmed) {
        if (confirmWipeArmed) {
            delay(4_000L)
            confirmWipeArmed = false
        }
    }

    val offsetBadge = when {
        snapshot.dayOffsetDays > 0 -> "+${snapshot.dayOffsetDays}d"
        snapshot.dayOffsetDays < 0 -> "${snapshot.dayOffsetDays}d"
        else -> null
    }
    val streakTierLabel = when (snapshot.todayStreakTier) {
        DailyStreakTier.SUPER_STREAK -> "Super"
        DailyStreakTier.STREAK -> "Active"
        DailyStreakTier.NONE -> "Not yet"
    }
    val streakAccent = when (snapshot.todayStreakTier) {
        DailyStreakTier.SUPER_STREAK -> colors.sun
        DailyStreakTier.STREAK -> colors.streakOrange
        DailyStreakTier.NONE -> colors.textSecondary
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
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
                    text = "QA Lab",
                    style = type.title,
                    modifier = Modifier.align(Alignment.Center),
                )

                if (offsetBadge != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 8.dp)
                            .clip(CircleShape)
                            .background(colors.sun)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        PromiseText(
                            text = offsetBadge,
                            style = type.sectionLabel,
                            color = colors.inkNight,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Live State Snapshot Card
                PromiseOutlinedCard(contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PromiseStickerIcon(
                                icon = StickerIcon.Flask,
                                accentColor = colors.mint,
                                size = 38.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                PromiseText(
                                    text = "Rank ${snapshot.rankProgress.currentRank.level} · ${snapshot.rankProgress.currentRank.displayName}",
                                    style = type.title,
                                )
                                PromiseText(
                                    text = "${snapshot.logicalDate.format(dateFmt)} · ${if (offsetBadge == null) "Live clock" else "Simulated $offsetBadge"}",
                                    style = type.meta,
                                    color = if (offsetBadge == null) colors.textSecondary else colors.sun,
                                )
                            }
                            if (snapshot.activeBooster != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.sun)
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                ) {
                                    PromiseText(
                                        text = "2x XP",
                                        style = type.sectionLabel,
                                        color = colors.inkNight,
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            QaMetricCell(
                                label = "TOTAL XP",
                                value = numFmt.format(snapshot.totalXp),
                                valueColor = colors.xpBlue,
                                modifier = Modifier.weight(1f),
                            )
                            QaMetricCell(
                                label = "MAIN STREAK",
                                value = "${snapshot.displayedMainStreak}d · $streakTierLabel",
                                valueColor = streakAccent,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            QaMetricCell(
                                label = "FREEZE WALLETS",
                                value = "Main ${snapshot.streakState.mainFreezeWallet}/3 · Rtn ${snapshot.streakState.routineFreezeWallet}/3",
                                valueColor = colors.sky,
                                modifier = Modifier.weight(1f),
                            )
                            QaMetricCell(
                                label = "STUDY · QUESTS",
                                value = "${snapshot.todayStudyMinutes}m · ${snapshot.completedQuestsCount}/3",
                                valueColor = colors.mint,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 1. Quick Jump to Any Screen
                QaSectionHeader("JUMP TO SCREEN")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QaActionChip(
                            label = "Today",
                            accentColor = colors.streakOrange,
                            enabled = !isBusy,
                            onClick = { onJumpToScreen(TestJumpDestination.Today) },
                            modifier = Modifier.weight(1f),
                        )
                        QaActionChip(
                            label = "Routines",
                            accentColor = colors.mint,
                            enabled = !isBusy,
                            onClick = { onJumpToScreen(TestJumpDestination.Routines) },
                            modifier = Modifier.weight(1f),
                        )
                        QaActionChip(
                            label = "Study",
                            accentColor = colors.xpBlue,
                            enabled = !isBusy,
                            onClick = { onJumpToScreen(TestJumpDestination.Study) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QaActionChip(
                            label = "Focus Timer",
                            accentColor = colors.sky,
                            enabled = !isBusy,
                            onClick = { onJumpToScreen(TestJumpDestination.FocusTimer) },
                            modifier = Modifier.weight(1f),
                        )
                        QaActionChip(
                            label = "Projects",
                            accentColor = colors.violetIcon,
                            enabled = !isBusy,
                            onClick = { onJumpToScreen(TestJumpDestination.Projects) },
                            modifier = Modifier.weight(1f),
                        )
                        QaActionChip(
                            label = "Progress",
                            accentColor = colors.sun,
                            enabled = !isBusy,
                            onClick = { onJumpToScreen(TestJumpDestination.Progress) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // 2. Time Travel & 04:00 AM Rollover
                QaSectionHeader("TIME TRAVEL & 04:00 AM ROLLOVER")
                PromiseOutlinedCard(contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PromiseText(
                            text = "Advance logical days to test overnight rollover, yesterday's banner, freeze consumption, streak breaks, and Saturday quest resets.",
                            style = type.meta,
                            color = colors.textSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QaActionChip(
                                label = "+1 Day",
                                accentColor = colors.paper,
                                enabled = !isBusy,
                                onClick = { onAdvanceDays(1) },
                                modifier = Modifier.weight(1f),
                            )
                            QaActionChip(
                                label = "Miss 2 Days",
                                accentColor = colors.rose,
                                enabled = !isBusy,
                                onClick = { onAdvanceDays(2) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QaActionChip(
                                label = "Next Saturday",
                                accentColor = colors.violetIcon,
                                enabled = !isBusy,
                                onClick = onJumpNextSaturday,
                                modifier = Modifier.weight(1f),
                            )
                            QaActionChip(
                                label = "Reset Live Clock",
                                accentColor = colors.sky,
                                enabled = !isBusy && snapshot.dayOffsetDays != 0,
                                onClick = onResetClock,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 3. Streak, Freezes & Booster
                QaSectionHeader("STREAK, FREEZES & BOOSTER")
                PromiseOutlinedCard(contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QaActionChip(
                                label = "Normal Streak",
                                accentColor = colors.streakOrange,
                                enabled = !isBusy,
                                onClick = onQualifyNormalStreak,
                                modifier = Modifier.weight(1f),
                            )
                            QaActionChip(
                                label = "Super Streak",
                                accentColor = colors.sun,
                                enabled = !isBusy,
                                onClick = onQualifySuperStreak,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QaActionChip(
                                label = "Set 6d",
                                accentColor = colors.paper,
                                enabled = !isBusy,
                                onClick = { onSetStreakDays(6) },
                                modifier = Modifier.weight(1f),
                            )
                            QaActionChip(
                                label = "Set 14d",
                                accentColor = colors.paper,
                                enabled = !isBusy,
                                onClick = { onSetStreakDays(14) },
                                modifier = Modifier.weight(1f),
                            )
                            QaActionChip(
                                label = "Set 0d",
                                accentColor = colors.rose,
                                enabled = !isBusy,
                                onClick = { onSetStreakDays(0) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QaActionChip(
                                label = "Freezes 3/3",
                                accentColor = colors.sky,
                                enabled = !isBusy,
                                onClick = { onSetFreezes(3, 3) },
                                modifier = Modifier.weight(1f),
                            )
                            QaActionChip(
                                label = "Freezes 0/3",
                                accentColor = colors.textSecondary,
                                enabled = !isBusy,
                                onClick = { onSetFreezes(0, 0) },
                                modifier = Modifier.weight(1f),
                            )
                            QaActionChip(
                                label = if (snapshot.activeBooster != null) "2x: ON" else "2x: OFF",
                                accentColor = colors.sun,
                                enabled = !isBusy,
                                onClick = onToggleBooster,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 4. XP, Ranks & Weekly Quests
                QaSectionHeader("XP, RANKS & WEEKLY QUESTS")
                PromiseOutlinedCard(contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QaActionChip(
                                label = "+250 XP",
                                accentColor = colors.xpBlue,
                                enabled = !isBusy,
                                onClick = { onGrantXp(250) },
                                modifier = Modifier.weight(1f),
                            )
                            QaActionChip(
                                label = "+1,000 XP",
                                accentColor = colors.xpBlue,
                                enabled = !isBusy,
                                onClick = { onGrantXp(1_000) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QaActionChip(
                                label = "Jump Next Rank",
                                accentColor = colors.sun,
                                enabled = !isBusy,
                                onClick = onJumpNextRank,
                                modifier = Modifier.weight(1f),
                            )
                            QaActionChip(
                                label = "Finish 3 Quests",
                                accentColor = colors.mint,
                                enabled = !isBusy,
                                onClick = onCompleteWeeklyQuests,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 5. Instant Celebration Overlays
                QaSectionHeader("CELEBRATION OVERLAYS (INSTANT PREVIEW)")
                PromiseOutlinedCard(contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val previewAch = AchievementCategory.entries[nextAchievementIndex % AchievementCategory.entries.size]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QaActionChip(
                                label = "Rank Up (Lv $nextRankPreviewLevel)",
                                accentColor = colors.sun,
                                enabled = !isBusy,
                                onClick = {
                                    onPreviewRankUp(nextRankPreviewLevel)
                                    nextRankPreviewLevel = if (nextRankPreviewLevel >= RankTier.APEX.level) {
                                        RankTier.EMBER.level
                                    } else {
                                        nextRankPreviewLevel + 1
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            QaActionChip(
                                label = previewAch.displayName,
                                accentColor = colors.violetIcon,
                                enabled = !isBusy,
                                onClick = {
                                    onPreviewAchievement(previewAch)
                                    nextAchievementIndex = (nextAchievementIndex + 1) % AchievementCategory.entries.size
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QaActionChip(
                                label = "Project Clear",
                                accentColor = colors.streakOrange,
                                enabled = !isBusy,
                                onClick = onPreviewProjectCleared,
                                modifier = Modifier.weight(1f),
                            )
                            QaActionChip(
                                label = "Chest: XP",
                                accentColor = colors.xpBlue,
                                enabled = !isBusy,
                                onClick = { onPreviewWeeklyChest(TestChestPreview.XP_BONUS) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QaActionChip(
                                label = "Chest: Freeze",
                                accentColor = colors.sky,
                                enabled = !isBusy,
                                onClick = { onPreviewWeeklyChest(TestChestPreview.MAIN_FREEZE) },
                                modifier = Modifier.weight(1f),
                            )
                            QaActionChip(
                                label = "Chest: 2x XP",
                                accentColor = colors.sun,
                                enabled = !isBusy,
                                onClick = { onPreviewWeeklyChest(TestChestPreview.XP_BOOSTER_2X) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 6. Workspace Seed & Factory Reset
                QaSectionHeader("WORKSPACE DATA")
                PromiseOutlinedCard(contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PromiseText(
                            text = "Seed realistic tasks, yesterday rollover, routines, books, exams (upcoming & awaiting score), and projects across every tab — or wipe local Room data to test Day-0 empty states.",
                            style = type.meta,
                            color = colors.textSecondary,
                        )
                        QaActionChip(
                            label = if (isBusy) "Working..." else "Seed Full Demo Workspace",
                            accentColor = colors.mint,
                            enabled = !isBusy,
                            onClick = {
                                confirmWipeArmed = false
                                onSeedDemoWorkspace()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        QaActionChip(
                            label = if (confirmWipeArmed) "Tap again to confirm wipe" else "Wipe All Local Data",
                            accentColor = colors.rose,
                            highlighted = confirmWipeArmed,
                            enabled = !isBusy,
                            onClick = {
                                if (confirmWipeArmed) {
                                    confirmWipeArmed = false
                                    onWipeLocalData()
                                } else {
                                    confirmWipeArmed = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Spacer(Modifier.height(72.dp))
            }
        }

        AnimatedVisibility(
            visible = feedback != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp, start = 16.dp, end = 16.dp),
        ) {
            feedback?.let { msg ->
                PromiseFeedbackPill(
                    text = msg,
                    accentColor = colors.mint,
                )
            }
        }
    }
}

@Composable
private fun QaSectionHeader(title: String) {
    PromiseText(
        text = title,
        style = PromiseTheme.typography.overlineCaps,
        color = PromiseTheme.colors.textTertiary,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
    )
}

@Composable
private fun QaMetricCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.drawerPanel)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        PromiseText(
            text = label,
            style = type.overlineCaps,
            color = colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        PromiseText(
            text = value,
            style = type.sectionLabel,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QaActionChip(
    label: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val fill = when {
        !enabled -> colors.drawerPanel
        highlighted -> accentColor
        else -> colors.slateRaised
    }
    val ledge = when {
        !enabled -> colors.inkNight
        highlighted -> colors.inkNight
        else -> colors.slateLedge
    }
    val textColor = when {
        !enabled -> colors.textTertiary
        highlighted -> colors.inkNight
        else -> accentColor
    }

    TactileLedgeBox(
        fillColor = fill,
        ledgeColor = ledge,
        cornerRadius = 14.dp,
        ledgeHeight = 3.5.dp,
        onClick = onClick,
        enabled = enabled,
        contentAlignment = Alignment.Center,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 11.dp),
        modifier = modifier,
    ) {
        PromiseText(
            text = label,
            style = type.sectionLabel.copy(textAlign = TextAlign.Center),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

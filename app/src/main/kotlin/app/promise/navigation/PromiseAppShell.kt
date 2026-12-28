package app.promise.navigation

import android.content.Context
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.core.data.auth.AuthState
import app.promise.core.data.repository.PromiseCelebrationEvent
import app.promise.core.data.sync.SyncStatus
import app.promise.core.designsystem.component.LocalPromiseOverlayHost
import app.promise.core.designsystem.component.PromiseBottomNav
import app.promise.core.designsystem.component.PromiseCelebrationOverlay
import app.promise.core.designsystem.component.PromiseDestructiveButton
import app.promise.core.designsystem.component.PromiseFeedbackPill
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromiseOverlayHost
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseRankCrest
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseSheetHeader
import app.promise.core.designsystem.component.PromiseSheetModal
import app.promise.core.designsystem.component.PromiseSwitch
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.PromiseToastHost
import app.promise.core.designsystem.component.PromiseTopBar
import app.promise.core.designsystem.component.rankCrestPaletteForLevel
import app.promise.core.designsystem.component.rememberPromiseOverlayHostState
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.NavTabIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.sound.PromiseSoundCue
import app.promise.core.designsystem.theme.PromiseLayout
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.quest.ChestReward
import app.promise.feature.progress.ProgressRoute
import app.promise.feature.projects.ProjectsRoute
import app.promise.feature.routines.RoutinesRoute
import app.promise.feature.study.StudyRoute
import app.promise.feature.today.TodayRoute
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

private enum class OverlayScreen {
    None,
    Routines,
    Settings,
    TestMode,
}

@Composable
fun PromiseAppShell(
    onExitApp: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AppShellViewModel = hiltViewModel(),
) {
    val shellState by viewModel.uiState.collectAsStateWithLifecycle()

    PromiseTheme(
        hapticsEnabled = shellState.preferences.hapticFeedbackEnabled,
        soundEffectsEnabled = shellState.preferences.soundEffectsEnabled,
    ) {
        val colors = PromiseTheme.colors
        val overlayHostState = rememberPromiseOverlayHostState()
        val tabStateHolder = rememberSaveableStateHolder()
        val slideOffsetPx = with(LocalDensity.current) { 24.dp.roundToPx() }

        var selectedTab by rememberSaveable { mutableStateOf(NavTabIcon.TodayFlame) }
        var overlay by rememberSaveable { mutableStateOf(OverlayScreen.None) }
        var focusTimerTrigger by rememberSaveable { mutableIntStateOf(0) }
        var lastBackPressMs by remember { mutableLongStateOf(0L) }
        var showExitHint by remember { mutableStateOf(false) }

        LaunchedEffect(showExitHint) {
            if (showExitHint) {
                delay(2_000L)
                showExitHint = false
            }
        }

        // PRD v1.3 §5 Back Button Mandate:
        // 1) Dismiss active celebration -> 2) Close active modal/sub-screen -> 3) Return to Today from other tabs -> 4) Double-tap within 2s to exit Today.
        BackHandler(enabled = true) {
            when {
                shellState.activeCelebration != null -> viewModel.dismissCelebration()
                overlay == OverlayScreen.TestMode -> overlay = OverlayScreen.Settings
                overlay != OverlayScreen.None -> overlay = OverlayScreen.None
                selectedTab != NavTabIcon.TodayFlame -> selectedTab = NavTabIcon.TodayFlame
                else -> {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastBackPressMs <= 2_000L) {
                        onExitApp()
                    } else {
                        lastBackPressMs = now
                        showExitHint = true
                    }
                }
            }
        }

        CompositionLocalProvider(LocalPromiseOverlayHost provides overlayHostState) {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(colors.inkNight),
            ) {
                // Layer 1: Inset-bounded app shell & bottom navigation
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    AnimatedContent(
                        targetState = overlay,
                        transitionSpec = {
                            val enteringOverlay = targetState != OverlayScreen.None &&
                                (initialState == OverlayScreen.None || targetState == OverlayScreen.TestMode)
                            if (enteringOverlay) {
                                (fadeIn(tween(160)) + slideInHorizontally(tween(180)) { slideOffsetPx }) togetherWith
                                    (fadeOut(tween(120)) + slideOutHorizontally(tween(160)) { -slideOffsetPx / 2 })
                            } else {
                                (fadeIn(tween(160)) + slideInHorizontally(tween(180)) { -slideOffsetPx }) togetherWith
                                    (fadeOut(tween(120)) + slideOutHorizontally(tween(160)) { slideOffsetPx / 2 })
                            }
                        },
                        label = "shell_overlay_transition",
                    ) { currentOverlay ->
                        when (currentOverlay) {
                            OverlayScreen.Routines -> {
                                RoutinesRoute(onBack = { overlay = OverlayScreen.None })
                            }

                            OverlayScreen.Settings -> {
                                SettingsScreen(
                                    state = shellState,
                                    onBack = { overlay = OverlayScreen.None },
                                    onToggleHaptics = viewModel::setHapticFeedback,
                                    onToggleSounds = viewModel::setSoundEffects,
                                    onToggleTestMode = viewModel::setTestModeEnabled,
                                    onOpenTestLab = { overlay = OverlayScreen.TestMode },
                                    onSyncNow = viewModel::triggerManualSync,
                                    onSignIn = viewModel::signInWithGoogle,
                                    onSignOut = viewModel::signOut,
                                    onDismissAuthMessage = viewModel::dismissAuthMessage,
                                )
                            }

                            OverlayScreen.TestMode -> {
                                TestModeScreen(
                                    snapshot = shellState.testMode,
                                    feedback = shellState.testModeFeedback,
                                    isBusy = shellState.isTestActionRunning,
                                    onBack = { overlay = OverlayScreen.Settings },
                                    onDismissFeedback = viewModel::dismissTestModeFeedback,
                                    onJumpToScreen = { destination ->
                                        when (destination) {
                                            TestJumpDestination.Today -> {
                                                selectedTab = NavTabIcon.TodayFlame
                                                overlay = OverlayScreen.None
                                            }
                                            TestJumpDestination.Routines -> {
                                                overlay = OverlayScreen.Routines
                                            }
                                            TestJumpDestination.Study -> {
                                                selectedTab = NavTabIcon.StudyBook
                                                overlay = OverlayScreen.None
                                            }
                                            TestJumpDestination.FocusTimer -> {
                                                focusTimerTrigger++
                                                selectedTab = NavTabIcon.StudyBook
                                                overlay = OverlayScreen.None
                                            }
                                            TestJumpDestination.Projects -> {
                                                selectedTab = NavTabIcon.ProjectsTarget
                                                overlay = OverlayScreen.None
                                            }
                                            TestJumpDestination.Progress -> {
                                                selectedTab = NavTabIcon.ProgressTrophy
                                                overlay = OverlayScreen.None
                                            }
                                        }
                                    },
                                    onAdvanceDays = viewModel::advanceDaysAndRollover,
                                    onJumpNextSaturday = viewModel::jumpToNextSaturdayAndRollover,
                                    onResetClock = viewModel::resetClockToLive,
                                    onQualifyNormalStreak = viewModel::qualifyNormalStreakToday,
                                    onQualifySuperStreak = viewModel::qualifySuperStreakToday,
                                    onSetStreakDays = viewModel::setMainStreakDays,
                                    onSetFreezes = viewModel::setFreezeWallets,
                                    onToggleBooster = viewModel::toggle2xBooster,
                                    onGrantXp = viewModel::grantTestXp,
                                    onJumpNextRank = viewModel::jumpToNextRank,
                                    onCompleteWeeklyQuests = viewModel::completeAllWeeklyQuests,
                                    onPreviewRankUp = viewModel::previewRankUp,
                                    onPreviewAchievement = viewModel::previewAchievement,
                                    onPreviewProjectCleared = viewModel::previewProjectCleared,
                                    onPreviewWeeklyChest = viewModel::previewWeeklyChest,
                                    onSeedDemoWorkspace = viewModel::seedFullDemoWorkspace,
                                    onWipeLocalData = viewModel::wipeAllLocalData,
                                )
                            }

                            OverlayScreen.None -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        AnimatedContent(
                                            targetState = selectedTab,
                                            transitionSpec = {
                                                fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                                            },
                                            label = "shell_tab_crossfade",
                                        ) { tab ->
                                            tabStateHolder.SaveableStateProvider(tab) {
                                                when (tab) {
                                                    NavTabIcon.TodayFlame -> TodayRoute(
                                                        onOpenRoutines = { overlay = OverlayScreen.Routines },
                                                        onOpenSettings = { overlay = OverlayScreen.Settings },
                                                        onStartFocus = {
                                                            focusTimerTrigger++
                                                            selectedTab = NavTabIcon.StudyBook
                                                        },
                                                    )

                                                    NavTabIcon.StudyBook -> StudyRoute(
                                                        openFocusTimerRequestId = focusTimerTrigger,
                                                    )

                                                    NavTabIcon.ProjectsTarget -> ProjectsRoute()
                                                    NavTabIcon.ProgressTrophy -> ProgressRoute()
                                                }
                                            }
                                        }
                                    }

                                    PromiseBottomNav(
                                        selectedTab = selectedTab,
                                        onSelectTab = { selectedTab = it },
                                    )
                                }
                            }
                        }
                    }
                }

                // Layer 2: Root Overlay Host for all PromiseSheetModals (covers bottom nav & system bars)
                PromiseOverlayHost(state = overlayHostState)

                // Layer 3: Double-back Exit Hint Pill
                PromiseToastHost(
                    toast = if (showExitHint) "Tap back again to exit" else null,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 76.dp, start = 16.dp, end = 16.dp),
                ) { hint ->
                    PromiseFeedbackPill(
                        text = hint,
                        accentColor = colors.paper,
                    )
                }

                // Layer 4: Full-screen Global Celebration Overlay (highest Back priority)
                GlobalCelebrationHost(
                    celebration = shellState.activeCelebration,
                    onDismiss = viewModel::dismissCelebration,
                )
            }
        }
    }
}

@Composable
private fun GlobalCelebrationHost(
    celebration: PromiseCelebrationEvent?,
    onDismiss: () -> Unit,
) {
    // Composed last inside root Box so active celebrations intercept Back before any tab modal BackHandler
    BackHandler(enabled = celebration != null) {
        onDismiss()
    }
    val colors = PromiseTheme.colors
    var lastEvent by remember { mutableStateOf<PromiseCelebrationEvent?>(null) }
    LaunchedEffect(celebration) {
        if (celebration != null) {
            lastEvent = celebration
        }
    }
    val displayed = celebration ?: lastEvent ?: return
    val visible = celebration != null
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    when (displayed) {
        is PromiseCelebrationEvent.RankUp -> {
            val palette = rankCrestPaletteForLevel(displayed.newRank.level)
            PromiseCelebrationOverlay(
                visible = visible,
                celebrationKey = displayed.id,
                eyebrow = "RANK UP",
                title = "Rank ${displayed.newRank.level} · ${displayed.newRank.displayName}",
                subtitle = "Promoted from ${displayed.previousRank.displayName} · ${numFmt.format(displayed.totalXp)} Total XP",
                accentColor = palette.accent,
                soundCue = PromiseSoundCue.RANK_UP,
                onDismiss = onDismiss,
                emblem = {
                    PromiseRankCrest(rankLevel = displayed.newRank.level, size = 96.dp)
                },
            )
        }

        is PromiseCelebrationEvent.AchievementUnlocked -> {
            val (icon, accent) = when (displayed.levelUp.category) {
                AchievementCategory.DEEP_SCHOLAR -> StickerIcon.Book to colors.mint
                AchievementCategory.CHAPTER_MASTER -> StickerIcon.Cap to colors.xpBlue
                AchievementCategory.ACE_STUDENT -> StickerIcon.Trophy to colors.sun
                AchievementCategory.TASK_CRUSHER -> StickerIcon.Bolt to colors.violetIcon
                AchievementCategory.FINISHER -> StickerIcon.Rocket to colors.streakOrange
                AchievementCategory.INFERNO -> StickerIcon.Flame to colors.streakOrange
                AchievementCategory.UNSTOPPABLE -> StickerIcon.Crown to colors.sun
                AchievementCategory.IRON_HABIT -> StickerIcon.Sun to colors.mintSoft
            }
            PromiseCelebrationOverlay(
                visible = visible,
                celebrationKey = displayed.id,
                eyebrow = "ACHIEVEMENT UNLOCKED",
                title = "${displayed.levelUp.category.displayName} · Lv ${displayed.levelUp.newLevel}",
                subtitle = "Milestone reached in ${displayed.levelUp.category.unitLabel}",
                accentColor = accent,
                soundCue = PromiseSoundCue.ACHIEVEMENT_UNLOCKED,
                rewardPillText = "+${numFmt.format(displayed.levelUp.xpReward)} XP",
                onDismiss = onDismiss,
                emblem = {
                    PromiseStickerIcon(icon = icon, accentColor = accent, size = 60.dp)
                },
            )
        }

        is PromiseCelebrationEvent.ProjectCleared -> {
            PromiseCelebrationOverlay(
                visible = visible,
                celebrationKey = displayed.id,
                eyebrow = "PROJECT CLEARED",
                title = "All Tasks Complete!",
                subtitle = "One-time Project Clear Bonus added to your XP Ledger",
                accentColor = colors.sun,
                soundCue = PromiseSoundCue.PROJECT_CLEARED,
                rewardPillText = "+${numFmt.format(displayed.bonusXp)} XP",
                onDismiss = onDismiss,
                emblem = {
                    PromiseStickerIcon(icon = StickerIcon.Trophy, accentColor = colors.sun, size = 62.dp)
                },
            )
        }

        is PromiseCelebrationEvent.WeeklyChestOpened -> {
            when (val reward = displayed.reward) {
                is ChestReward.XpBonus -> {
                    PromiseCelebrationOverlay(
                        visible = visible,
                        celebrationKey = displayed.id,
                        eyebrow = "WEEKLY CHEST",
                        title = "Bonus XP Unlocked",
                        subtitle = "All 3 weekly quests cleared for this cycle",
                        accentColor = colors.xpBlue,
                        soundCue = PromiseSoundCue.WEEKLY_CHEST,
                        rewardPillText = "+${numFmt.format(reward.xpAmount)} XP",
                        onDismiss = onDismiss,
                        emblem = {
                            PromiseStickerIcon(icon = StickerIcon.Bolt, accentColor = colors.xpBlue, size = 62.dp)
                        },
                    )
                }

                is ChestReward.MainFreeze -> {
                    PromiseCelebrationOverlay(
                        visible = visible,
                        celebrationKey = displayed.id,
                        eyebrow = "WEEKLY CHEST",
                        title = "Main Freeze Earned",
                        subtitle = "Protects your daily streak if life gets hectic",
                        accentColor = colors.sky,
                        soundCue = PromiseSoundCue.WEEKLY_CHEST,
                        rewardPillText = "+1 Main Freeze (${reward.newWalletBalance}/3)",
                        onDismiss = onDismiss,
                        emblem = {
                            PromiseStickerIcon(icon = StickerIcon.Freeze, accentColor = colors.sky, size = 62.dp)
                        },
                    )
                }

                is ChestReward.XpBooster2x -> {
                    PromiseCelebrationOverlay(
                        visible = visible,
                        celebrationKey = displayed.id,
                        eyebrow = "WEEKLY CHEST",
                        title = "2x XP Booster",
                        subtitle = "Your Main Freezes were full (3/3), so your reward upgraded to double XP",
                        accentColor = colors.sun,
                        soundCue = PromiseSoundCue.WEEKLY_CHEST,
                        rewardPillText = "2x XP Booster · 24 Hours",
                        onDismiss = onDismiss,
                        emblem = {
                            PromiseStickerIcon(icon = StickerIcon.Bolt, accentColor = colors.sun, size = 62.dp)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    state: AppShellUiState,
    onBack: () -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleSounds: (Boolean) -> Unit,
    onToggleTestMode: (Boolean) -> Unit,
    onOpenTestLab: () -> Unit,
    onSyncNow: () -> Unit,
    onSignIn: (Context) -> Unit,
    onSignOut: () -> Unit,
    onDismissAuthMessage: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val context = LocalContext.current
    var showSignOutConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = showSignOutConfirm) {
        showSignOutConfirm = false
    }

    LaunchedEffect(state.authMessage) {
        if (state.authMessage != null) {
            delay(3_000L)
            onDismissAuthMessage()
        }
    }

    val syncSubtitle = when (val auth = state.authState) {
        is AuthState.Unavailable -> "Saved on this device"
        AuthState.SignedOut -> "Saved on this device · Sign in to back up"
        is AuthState.SignedIn -> when (val sync = state.syncStatus) {
            SyncStatus.Syncing -> "Backing up..."
            is SyncStatus.Idle -> "Backed up · ${auth.user.email ?: "Signed in"}"
            is SyncStatus.OfflinePending -> "${sync.pendingCount} changes waiting for connection"
            is SyncStatus.Error -> "Will retry automatically · ${sync.pendingCount} waiting"
            SyncStatus.LocalOnly -> "Signed in · ${auth.user.email ?: "Cloud backup ready"}"
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            PromiseTopBar(
                title = "Settings",
                onBack = onBack,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = PromiseLayout.screenMargin, vertical = 8.dp),
            ) {
                PromisePromoCard(contentPadding = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(colors.violetDeepTrack),
                            contentAlignment = Alignment.Center,
                        ) {
                            PromiseMinimalIcon(
                                icon = MinimalIcon.Cloud,
                                tint = colors.violetIcon,
                                size = 24.dp,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            PromiseText(text = "Cloud backup", style = type.title)
                            PromiseText(
                                text = syncSubtitle,
                                style = type.body,
                                color = colors.textSecondary,
                            )
                        }
                        PromiseSecondaryButton(
                            text = if (state.syncStatus is SyncStatus.Syncing) "..." else "Sync",
                            onClick = onSyncNow,
                        )
                    }
                }

                Spacer(Modifier.height(PromiseLayout.sectionGap))
                PromiseText(
                    text = "YOU",
                    style = type.overlineCaps,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))
                val accountClick: () -> Unit = when (state.authState) {
                    is AuthState.SignedIn -> ({ showSignOutConfirm = true })
                    AuthState.SignedOut -> ({ onSignIn(context) })
                    is AuthState.Unavailable -> onSyncNow
                }
                PromiseOutlinedCard(onClick = accountClick) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        PromiseMinimalIcon(icon = MinimalIcon.User, size = 24.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            val user = (state.authState as? AuthState.SignedIn)?.user
                            PromiseText(
                                text = user?.displayName ?: "Google account",
                                style = type.title,
                            )
                            PromiseText(
                                text = when (state.authState) {
                                    is AuthState.SignedIn -> "${user?.email ?: "Signed in"} · Tap to sign out"
                                    AuthState.SignedOut -> "Tap to sign in with Google"
                                    is AuthState.Unavailable -> "Cloud backup unavailable"
                                },
                                style = type.body,
                                color = colors.textSecondary,
                            )
                        }
                        PromiseMinimalIcon(icon = MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 20.dp)
                    }
                }

                Spacer(Modifier.height(PromiseLayout.sectionGap))
                PromiseText(
                    text = "APP",
                    style = type.overlineCaps,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))
                SettingToggleCard(
                    icon = MinimalIcon.Haptic,
                    title = "Haptic feedback",
                    checked = state.preferences.hapticFeedbackEnabled,
                    onCheckedChange = onToggleHaptics,
                )
                Spacer(Modifier.height(PromiseLayout.cardGap))
                val soundPlayer = PromiseTheme.soundPlayer
                SettingToggleCard(
                    icon = MinimalIcon.Volume,
                    title = "Sound effects",
                    checked = state.preferences.soundEffectsEnabled,
                    onCheckedChange = { enabled ->
                        onToggleSounds(enabled)
                        if (enabled) {
                            soundPlayer.play(PromiseSoundCue.TASK_COMPLETE)
                        }
                    },
                )

                Spacer(Modifier.height(PromiseLayout.sectionGap))
                PromiseText(
                    text = "QA & TESTING",
                    style = type.overlineCaps,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))
                SettingToggleCard(
                    icon = MinimalIcon.Swap,
                    title = "Test mode",
                    checked = state.testMode.testModeEnabled,
                    onCheckedChange = onToggleTestMode,
                )

                AnimatedVisibility(visible = state.testMode.testModeEnabled) {
                    Column {
                        Spacer(Modifier.height(PromiseLayout.cardGap))
                        val offsetText = when {
                            state.testMode.dayOffsetDays > 0 -> " · Clock +${state.testMode.dayOffsetDays}d"
                            state.testMode.dayOffsetDays < 0 -> " · Clock ${state.testMode.dayOffsetDays}d"
                            else -> ""
                        }
                        PromisePromoCard(
                            onClick = onOpenTestLab,
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                PromiseStickerIcon(
                                    icon = StickerIcon.Flask,
                                    accentColor = colors.mint,
                                    size = 38.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    PromiseText(text = "Open QA Lab", style = type.title)
                                    PromiseText(
                                        text = "Simulate streaks, ranks, rollover & screens$offsetText",
                                        style = type.body,
                                        color = colors.textSecondary,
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
                }

                Spacer(Modifier.height(28.dp))
            }
        }

        PromiseToastHost(
            toast = state.authMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp, start = 16.dp, end = 16.dp),
        ) { message ->
            PromiseFeedbackPill(
                text = message,
                accentColor = colors.paper,
            )
        }

        PromiseSheetModal(
            visible = showSignOutConfirm,
            onDismiss = { showSignOutConfirm = false },
        ) {
            PromiseSheetHeader(
                title = "Sign out?",
                onClose = { showSignOutConfirm = false },
            )
            Spacer(Modifier.height(8.dp))
            PromiseText(
                text = "Your tasks, streaks, and study logs stay saved on this device, but cloud backup will pause until you sign back in.",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(20.dp))
            PromiseDestructiveButton(
                text = "Sign out",
                onClick = {
                    showSignOutConfirm = false
                    onSignOut()
                },
            )
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                PromiseSecondaryButton(
                    text = "Cancel",
                    onClick = { showSignOutConfirm = false },
                )
            }
        }
    }
}

@Composable
private fun SettingToggleCard(
    icon: MinimalIcon,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    PromiseOutlinedCard(onClick = { onCheckedChange(!checked) }) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PromiseMinimalIcon(icon = icon, size = 24.dp)
            PromiseText(text = title, style = PromiseTheme.typography.title, modifier = Modifier.weight(1f))
            PromiseSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

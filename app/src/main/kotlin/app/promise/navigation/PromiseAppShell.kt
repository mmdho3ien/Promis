package app.promise.navigation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.BuildConfig
import app.promise.core.data.auth.AuthState
import app.promise.core.data.repository.PromiseCelebrationEvent
import app.promise.core.data.sync.SyncStatus
import app.promise.core.designsystem.component.LocalPromiseOverlayHost
import app.promise.core.designsystem.component.PromiseBottomNav
import app.promise.core.designsystem.component.PromiseBottomScrollFade
import app.promise.core.designsystem.component.PromiseCelebrationOverlay
import app.promise.core.designsystem.component.PromiseDestructiveButton
import app.promise.core.designsystem.component.PromiseFeedbackPill
import app.promise.core.designsystem.component.PromiseInfoRow
import app.promise.core.designsystem.component.PromiseOptionPill
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromiseOverlayHost
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseRankCrest
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseSectionHeader
import app.promise.core.designsystem.component.PromiseSheetHeader
import app.promise.core.designsystem.component.PromiseSheetModal
import app.promise.core.designsystem.component.PromiseSwitch
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.component.PromiseTextField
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
import app.promise.core.domain.model.StreakState
import app.promise.core.domain.quest.ActiveWeeklyQuest
import app.promise.core.domain.quest.ChestReward
import app.promise.core.domain.quest.QuestMetricKind
import app.promise.core.domain.quest.QuestTier
import app.promise.feature.progress.ProgressRoute
import app.promise.feature.progress.achievementVisualFor
import app.promise.feature.projects.ProjectsRoute
import app.promise.feature.routines.RoutinesSheetHost
import app.promise.feature.study.StudyRoute
import app.promise.feature.today.TodayRoute
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

private enum class OverlayScreen {
    None,
    Settings,
    TestMode,
}

private const val DRAWER_WIDTH_FRACTION = 0.82f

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
        val density = LocalDensity.current
        val slideOffsetPx = with(density) { 24.dp.roundToPx() }
        val edgeSwipeZonePx = with(density) { 28.dp.toPx() }
        val edgeSwipeTriggerPx = with(density) { 44.dp.toPx() }

        var selectedTab by rememberSaveable { mutableStateOf(NavTabIcon.TodayFlame) }
        var overlay by rememberSaveable { mutableStateOf(OverlayScreen.None) }
        var drawerOpen by rememberSaveable { mutableStateOf(false) }
        var routinesSheetOpen by rememberSaveable { mutableStateOf(false) }
        var focusTimerTrigger by rememberSaveable { mutableIntStateOf(0) }
        var openAddTaskRequestId by rememberSaveable { mutableIntStateOf(0) }
        var openBooksRequestId by rememberSaveable { mutableIntStateOf(0) }
        var isFocusTimerVisible by remember { mutableStateOf(false) }
        var lastBackPressMs by remember { mutableLongStateOf(0L) }
        var showExitHint by remember { mutableStateOf(false) }

        val profileName = remember(shellState.authState, shellState.localSettings.localDisplayName) {
            shellState.localSettings.localDisplayName.takeIf { it.isNotBlank() }
                ?: when (val auth = shellState.authState) {
                    is AuthState.SignedIn -> auth.user.displayName?.takeIf { it.isNotBlank() }
                        ?: auth.user.email?.substringBefore('@')?.takeIf { it.isNotBlank() }
                        ?: "Promise"

                    else -> "Promise"
                }
        }

        val drawerProgress by animateFloatAsState(
            targetValue = if (drawerOpen) 1f else 0f,
            animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
            label = "underlay_drawer_progress",
        )

        val canEdgeSwipeDrawer = !drawerOpen &&
            overlay == OverlayScreen.None &&
            !routinesSheetOpen &&
            !isFocusTimerVisible &&
            shellState.activeCelebration == null

        LaunchedEffect(showExitHint) {
            if (showExitHint) {
                delay(2_000L)
                showExitHint = false
            }
        }

        // PRD v1.3 §5 Back Button Mandate:
        // 1) Dismiss active celebration -> 2) Close routines sheet / drawer / overlay -> 3) Return to Today -> 4) Double-tap within 2s to exit.
        BackHandler(enabled = true) {
            when {
                shellState.activeCelebration != null -> viewModel.dismissCelebration()
                routinesSheetOpen -> routinesSheetOpen = false
                drawerOpen -> drawerOpen = false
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
            BoxWithConstraints(
                modifier = modifier
                    .fillMaxSize()
                    .background(colors.inkNight),
            ) {
                val maxSlidePx = with(density) { (maxWidth * DRAWER_WIDTH_FRACTION).toPx() }
                val drawerCornerDp = (28.dp * drawerProgress)
                val drawerShape = RoundedCornerShape(topStart = drawerCornerDp, bottomStart = drawerCornerDp)

                // Layer 0: Underlay Drawer (sits underneath main app; exposed as main app slides right)
                if (drawerProgress > 0.005f) {
                    PromiseUnderlayDrawer(
                        profileName = profileName,
                        summary = shellState.drawerSummary,
                        onOpenSettings = {
                            drawerOpen = false
                            overlay = OverlayScreen.Settings
                        },
                        onOpenWeeklyChest = {
                            drawerOpen = false
                            viewModel.openWeeklyChestFromDrawer()
                        },
                        onOpenRoutines = {
                            drawerOpen = false
                            routinesSheetOpen = true
                        },
                        onOpenBooks = {
                            drawerOpen = false
                            selectedTab = NavTabIcon.StudyBook
                            openBooksRequestId++
                        },
                        onOpenFocusTimer = {
                            drawerOpen = false
                            focusTimerTrigger++
                            selectedTab = NavTabIcon.StudyBook
                        },
                        onOpenProgress = {
                            drawerOpen = false
                            selectedTab = NavTabIcon.ProgressTrophy
                        },
                        onNewTask = {
                            drawerOpen = false
                            selectedTab = NavTabIcon.TodayFlame
                            openAddTaskRequestId++
                        },
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(DRAWER_WIDTH_FRACTION)
                            .align(Alignment.CenterStart),
                    )
                }

                // Layer 1: Main App Surface (slides aside to the right when underlay drawer opens)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = maxSlidePx * drawerProgress
                        }
                        .then(
                            if (drawerProgress > 0.005f) {
                                Modifier
                                    .clip(drawerShape)
                                    .border(
                                        width = 1.5.dp,
                                        color = colors.slateRaised.copy(alpha = drawerProgress),
                                        shape = drawerShape,
                                    )
                            } else {
                                Modifier
                            },
                        )
                        .background(colors.inkNight)
                        .pointerInput(canEdgeSwipeDrawer, edgeSwipeZonePx, edgeSwipeTriggerPx) {
                            if (!canEdgeSwipeDrawer) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (down.position.x > edgeSwipeZonePx) return@awaitEachGesture
                                var totalDx = 0f
                                val slopChange = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                                    if (over > 0f) {
                                        totalDx += over
                                        change.consume()
                                    }
                                }
                                if (slopChange != null && totalDx > 0f) {
                                    horizontalDrag(slopChange.id) { change ->
                                        val dx = change.position.x - change.previousPosition.x
                                        totalDx += dx
                                        if (dx > 0f) change.consume()
                                        if (totalDx >= edgeSwipeTriggerPx) {
                                            drawerOpen = true
                                        }
                                    }
                                }
                            }
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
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
                                OverlayScreen.Settings -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .windowInsetsPadding(WindowInsets.statusBars),
                                    ) {
                                        SettingsScreen(
                                            state = shellState,
                                            effectiveProfileName = profileName,
                                            onBack = { overlay = OverlayScreen.None },
                                            onToggleHaptics = viewModel::setHapticFeedback,
                                            onToggleSounds = viewModel::setSoundEffects,
                                            onSaveDisplayName = viewModel::setLocalDisplayName,
                                            onUpdateFlameReminder = viewModel::setFlameReminder,
                                            onExportBackup = viewModel::exportBackupToUri,
                                            onImportBackup = viewModel::importBackupFromUri,
                                            onUnlockQaLab = viewModel::unlockQaLab,
                                            onToggleTestMode = viewModel::setTestModeEnabled,
                                            onOpenTestLab = { overlay = OverlayScreen.TestMode },
                                            onSyncNow = viewModel::triggerManualSync,
                                            onSignIn = viewModel::signInWithGoogle,
                                            onSignOut = viewModel::signOut,
                                            onResolveAccountSwitchReplace = viewModel::resolveAccountSwitchReplace,
                                            onResolveAccountSwitchMerge = viewModel::resolveAccountSwitchMerge,
                                            onCancelAccountSwitch = viewModel::cancelAccountSwitch,
                                            onDismissAuthMessage = viewModel::dismissAuthMessage,
                                        )
                                    }
                                }

                                OverlayScreen.TestMode -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .windowInsetsPadding(WindowInsets.statusBars),
                                    ) {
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
                                                        selectedTab = NavTabIcon.TodayFlame
                                                        overlay = OverlayScreen.None
                                                        routinesSheetOpen = true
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
                                                            onOpenDrawer = { drawerOpen = true },
                                                            onOpenRoutinesSheet = { routinesSheetOpen = true },
                                                            onStartFocus = {
                                                                focusTimerTrigger++
                                                                selectedTab = NavTabIcon.StudyBook
                                                            },
                                                            openAddTaskRequestId = openAddTaskRequestId,
                                                            modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
                                                        )

                                                        NavTabIcon.StudyBook -> StudyRoute(
                                                            openFocusTimerRequestId = focusTimerTrigger,
                                                            openBooksRequestId = openBooksRequestId,
                                                            onFocusTimerVisibilityChanged = { isFocusTimerVisible = it },
                                                            modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
                                                        )

                                                        NavTabIcon.ProjectsTarget -> ProjectsRoute(
                                                            modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
                                                        )

                                                        NavTabIcon.ProgressTrophy -> ProgressRoute(
                                                            profileName = profileName,
                                                            onOpenSettings = { overlay = OverlayScreen.Settings },
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        AnimatedVisibility(
                                            visible = !(selectedTab == NavTabIcon.StudyBook && isFocusTimerVisible),
                                        ) {
                                            PromiseBottomNav(
                                                selectedTab = selectedTab,
                                                onSelectTab = { selectedTab = it },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Dim + tap/swipe-to-close scrim over the pushed-aside foreground surface
                    if (drawerProgress > 0.005f) {
                        val scrimInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colors.inkNight.copy(alpha = 0.34f * drawerProgress))
                                .semantics { contentDescription = "Close menu" }
                                .clickable(
                                    interactionSource = scrimInteraction,
                                    indication = null,
                                    enabled = drawerOpen,
                                    role = Role.Button,
                                    onClick = { drawerOpen = false },
                                )
                                .pointerInput(drawerOpen) {
                                    if (!drawerOpen) return@pointerInput
                                    var totalDrag = 0f
                                    detectHorizontalDragGestures(
                                        onDragStart = { totalDrag = 0f },
                                        onHorizontalDrag = { _, dragAmount ->
                                            totalDrag += dragAmount
                                            if (totalDrag < -40f) {
                                                drawerOpen = false
                                            }
                                        },
                                    )
                                },
                        )
                    }
                }

                // Layer 2: Root Overlay Host for all PromiseSheetModals (covers bottom nav, drawer & system bars)
                PromiseOverlayHost(state = overlayHostState)

                // Routines Manager Bottom Sheet (portaled into Layer 2 via LocalPromiseOverlayHost)
                RoutinesSheetHost(
                    visible = routinesSheetOpen,
                    onDismiss = { routinesSheetOpen = false },
                )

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
private fun PromiseUnderlayDrawer(
    profileName: String,
    summary: DrawerSummary,
    onOpenSettings: () -> Unit,
    onOpenWeeklyChest: () -> Unit,
    onOpenRoutines: () -> Unit,
    onOpenBooks: () -> Unit,
    onOpenFocusTimer: () -> Unit,
    onOpenProgress: () -> Unit,
    onNewTask: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val scrollState = rememberScrollState()
    val cycle = summary.weeklyQuestCycle
    val completedQuests = cycle?.allQuests?.count { it.isCompleted } ?: 0
    val initial = profileName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "P"

    Column(
        modifier = modifier
            .background(colors.inkNight)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 18.dp),
    ) {
        // Profile Header + Settings Gear
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.violetDeep)
                    .border(width = 1.5.dp, color = colors.violet, shape = CircleShape)
                    .semantics { contentDescription = "Open progress" }
                    .clickable(role = Role.Button, onClick = onOpenProgress),
                contentAlignment = Alignment.Center,
            ) {
                PromiseText(
                    text = initial,
                    style = type.title.copy(fontSize = 19.sp),
                    color = colors.paper,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onOpenProgress)
                    .padding(vertical = 2.dp),
            ) {
                PromiseText(
                    text = profileName,
                    style = type.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PromiseText(
                    text = "Rank ${summary.rankLevel} · ${summary.rankName}",
                    style = type.meta,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(PromiseLayout.minTouch)
                    .clip(CircleShape)
                    .semantics { contentDescription = "Open settings" }
                    .clickable(role = Role.Button, onClick = onOpenSettings),
                contentAlignment = Alignment.Center,
            ) {
                PromiseMinimalIcon(
                    icon = MinimalIcon.Gear,
                    tint = colors.textSecondary,
                    size = 24.dp,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Scrollable Drawer Body with bottom fade veil
        Box(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
            ) {
                // Weekly Reward Hero Slot
                when {
                    cycle != null && cycle.isChestUnlocked -> {
                        PromisePromoCard(
                            onClick = onOpenWeeklyChest,
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PromiseStickerIcon(
                                    icon = StickerIcon.Ticket,
                                    accentColor = colors.violetIcon,
                                    size = 34.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    PromiseText(
                                        text = "Weekly Reward",
                                        style = type.title,
                                        maxLines = 1,
                                    )
                                    PromiseText(
                                        text = "Chest ready · Tap to open",
                                        style = type.meta,
                                        color = colors.paper.copy(alpha = 0.82f),
                                        maxLines = 1,
                                    )
                                }
                                PromiseMinimalIcon(
                                    icon = MinimalIcon.ChevronRight,
                                    tint = colors.paper,
                                    size = 18.dp,
                                )
                            }
                        }
                    }

                    cycle != null && cycle.chestOpened -> {
                        PromiseInfoRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PromiseStickerIcon(
                                    icon = StickerIcon.Trophy,
                                    accentColor = colors.sun,
                                    size = 28.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    PromiseText(
                                        text = "Weekly Reward",
                                        style = type.title,
                                        maxLines = 1,
                                    )
                                    PromiseText(
                                        text = "Claimed · Resets Sat 4 AM",
                                        style = type.meta,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        PromisePromoCard(
                            onClick = onOpenProgress,
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    PromiseStickerIcon(
                                        icon = StickerIcon.Ticket,
                                        accentColor = colors.violetIcon,
                                        size = 32.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        PromiseText(
                                            text = "Weekly Reward",
                                            style = type.title,
                                            maxLines = 1,
                                        )
                                        PromiseText(
                                            text = "$completedQuests / 3 quests cleared",
                                            style = type.meta,
                                            color = colors.paper.copy(alpha = 0.80f),
                                            maxLines = 1,
                                        )
                                    }
                                    PromiseMinimalIcon(
                                        icon = MinimalIcon.ChevronRight,
                                        tint = colors.paper.copy(alpha = 0.85f),
                                        size = 18.dp,
                                    )
                                }
                                PromiseProgressBar(
                                    progress = completedQuests / 3f,
                                    fillColor = colors.violet,
                                    trackColor = colors.violetDeepTrack,
                                    height = 5.dp,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Quick Navigation Options
                DrawerQuickOptionRow(
                    label = "Routines",
                    leadingIcon = {
                        PromiseMinimalIcon(
                            icon = MinimalIcon.SunRoutine,
                            tint = colors.paper,
                            size = 21.dp,
                        )
                    },
                    badgeText = if (summary.routinesTotal > 0) "${summary.routinesDone}/${summary.routinesTotal}" else null,
                    badgeHighlight = summary.routinesTotal > 0 && summary.routinesDone < summary.routinesTotal,
                    onClick = onOpenRoutines,
                )
                DrawerQuickOptionRow(
                    label = "Books",
                    leadingIcon = {
                        PromiseMinimalIcon(
                            icon = MinimalIcon.Book,
                            tint = colors.paper,
                            size = 21.dp,
                        )
                    },
                    badgeText = summary.booksCount.takeIf { it > 0 }?.toString(),
                    onClick = onOpenBooks,
                )
                DrawerQuickOptionRow(
                    label = "Focus Timer",
                    leadingIcon = {
                        PromiseMinimalIcon(
                            icon = MinimalIcon.Timer,
                            tint = colors.paper,
                            size = 21.dp,
                        )
                    },
                    onClick = onOpenFocusTimer,
                )
                DrawerQuickOptionRow(
                    label = "Freezes",
                    leadingIcon = {
                        PromiseStickerIcon(
                            icon = StickerIcon.Freeze,
                            accentColor = colors.sky,
                            size = 22.dp,
                        )
                    },
                    badgeText = "${summary.mainFreezes}/${StreakState.MAX_MAIN_FREEZES} · ${summary.routineFreezes}/${StreakState.MAX_ROUTINE_FREEZES}",
                    onClick = onOpenProgress,
                )

                // Weekly Quests Section
                if (cycle != null) {
                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        PromiseText(
                            text = "Weekly Quests",
                            style = type.sectionTitle.copy(fontSize = 18.sp),
                            color = colors.paper,
                        )
                        PromiseText(
                            text = "$completedQuests/3",
                            style = type.meta,
                            color = colors.textSecondary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        cycle.allQuests.forEach { quest ->
                            DrawerQuestRow(
                                quest = quest,
                                onClick = onOpenProgress,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
            }

            PromiseBottomScrollFade(
                visible = scrollState.canScrollForward,
                height = 36.dp,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        Spacer(Modifier.height(10.dp))

        // Floating White Primary CTA at bottom of drawer
        PromisePrimaryButton(
            text = "New Task",
            onClick = onNewTask,
            trailingIcon = {
                PromiseMinimalIcon(
                    icon = MinimalIcon.Plus,
                    tint = colors.inkNight,
                    size = 20.dp,
                )
            },
        )
    }
}

@Composable
private fun DrawerQuickOptionRow(
    label: String,
    leadingIcon: @Composable () -> Unit,
    onClick: () -> Unit,
    badgeText: String? = null,
    badgeHighlight: Boolean = false,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PromiseLayout.minTouch)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(26.dp),
            contentAlignment = Alignment.Center,
        ) {
            leadingIcon()
        }
        PromiseText(
            text = label,
            style = type.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (badgeText != null) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (badgeHighlight) colors.violetDeep else colors.slateRaised)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                PromiseText(
                    text = badgeText,
                    style = type.meta.copy(fontSize = 12.sp),
                    color = if (badgeHighlight) colors.paper else colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DrawerQuestRow(
    quest: ActiveWeeklyQuest,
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

        else -> "${quest.currentValue}/${quest.template.primaryTarget}"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.drawerPanel)
            .border(width = 1.dp, color = colors.slateRaised, shape = RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                PromiseStickerIcon(icon = icon, accentColor = accent, size = 22.dp)
                PromiseText(
                    text = quest.template.title,
                    style = type.meta.copy(color = colors.paper),
                    color = colors.paper,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                PromiseText(
                    text = statusText,
                    style = type.meta.copy(fontSize = 12.sp),
                    color = if (quest.isCompleted) colors.mintSoft else colors.textSecondary,
                    maxLines = 1,
                )
            }
            PromiseProgressBar(
                progress = quest.progressFraction,
                fillColor = if (quest.isCompleted) colors.mint else accent,
                height = 5.dp,
            )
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
            val (icon, accent) = achievementVisualFor(
                category = displayed.levelUp.category,
                colors = colors,
            )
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

        is PromiseCelebrationEvent.SuperStreakReached -> {
            PromiseCelebrationOverlay(
                visible = visible,
                celebrationKey = displayed.id,
                eyebrow = "SUPER STREAK",
                title = "${displayed.streakDays}-Day Super Streak!",
                subtitle = "${displayed.studyMinutes}m focused · All Signals cleared today",
                accentColor = colors.streakOrange,
                soundCue = PromiseSoundCue.SUPER_STREAK,
                rewardPillText = "2x Freeze Pace Active",
                onDismiss = onDismiss,
                emblem = {
                    PromiseStickerIcon(icon = StickerIcon.Flame, accentColor = colors.streakOrange, size = 64.dp)
                },
            )
        }

        is PromiseCelebrationEvent.RoutineMilestoneReached -> {
            PromiseCelebrationOverlay(
                visible = visible,
                celebrationKey = displayed.id,
                eyebrow = "ROUTINE MILESTONE",
                title = "${displayed.milestoneDays}-Day Consistency",
                subtitle = displayed.routineTitle,
                accentColor = colors.mint,
                soundCue = PromiseSoundCue.ROUTINE_MILESTONE,
                rewardPillText = "+${numFmt.format(displayed.xpReward)} XP",
                onDismiss = onDismiss,
                emblem = {
                    PromiseStickerIcon(icon = StickerIcon.Sun, accentColor = colors.mint, size = 62.dp)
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

private val REMINDER_HOUR_OPTIONS: List<Int> = listOf(20, 21, 22, 23)

@Composable
private fun SettingsScreen(
    state: AppShellUiState,
    effectiveProfileName: String,
    onBack: () -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleSounds: (Boolean) -> Unit,
    onSaveDisplayName: (String) -> Unit,
    onUpdateFlameReminder: (Boolean, Int) -> Unit,
    onExportBackup: (Context, Uri) -> Unit,
    onImportBackup: (Context, Uri, Boolean) -> Unit,
    onUnlockQaLab: () -> Unit,
    onToggleTestMode: (Boolean) -> Unit,
    onOpenTestLab: () -> Unit,
    onSyncNow: () -> Unit,
    onSignIn: (Context) -> Unit,
    onSignOut: () -> Unit,
    onResolveAccountSwitchReplace: () -> Unit,
    onResolveAccountSwitchMerge: () -> Unit,
    onCancelAccountSwitch: () -> Unit,
    onDismissAuthMessage: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showDisplayNameSheet by remember { mutableStateOf(false) }
    var draftDisplayName by remember { mutableStateOf(state.localSettings.localDisplayName) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var versionTapCount by remember { mutableIntStateOf(0) }
    var lastVersionTapMs by remember { mutableLongStateOf(0L) }

    val showQaSection = BuildConfig.DEBUG || state.localSettings.qaLabUnlocked || state.testMode.testModeEnabled

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            onExportBackup(context, uri)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onUpdateFlameReminder(true, state.localSettings.flameReminderHour)
        }
    }

    BackHandler(
        enabled = showSignOutConfirm || showDisplayNameSheet || pendingRestoreUri != null || state.pendingAccountSwitch != null,
    ) {
        when {
            state.pendingAccountSwitch != null -> onCancelAccountSwitch()
            pendingRestoreUri != null -> pendingRestoreUri = null
            showDisplayNameSheet -> showDisplayNameSheet = false
            showSignOutConfirm -> showSignOutConfirm = false
        }
    }

    LaunchedEffect(state.authMessage) {
        if (state.authMessage != null) {
            delay(3_000L)
            onDismissAuthMessage()
        }
    }

    val syncSubtitle = when {
        state.testMode.testModeEnabled -> "Paused while Test Mode is active"
        state.authState is AuthState.Unavailable -> "Saved on this device"
        state.authState is AuthState.SignedOut -> "Saved on this device · Sign in to back up"
        state.authState is AuthState.SignedIn -> when (val sync = state.syncStatus) {
            SyncStatus.Syncing -> "Backing up..."
            is SyncStatus.Idle -> "Backed up · ${state.authState.user.email ?: "Signed in"}"
            is SyncStatus.OfflinePending -> "${sync.pendingCount} changes pending"
            is SyncStatus.Error -> "Retrying · ${sync.pendingCount} pending"
            SyncStatus.LocalOnly -> "Signed in · ${state.authState.user.email ?: "Ready"}"
        }

        else -> "Saved on this device"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PromiseTopBar(
                title = "Settings",
                onBack = onBack,
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = PromiseLayout.maxContentWidth)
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
                        PromiseSectionHeader(title = "Account & Profile")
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
                                            is AuthState.SignedIn -> user?.email ?: "Signed in"
                                            AuthState.SignedOut -> "Sign in with Google"
                                            is AuthState.Unavailable -> "Cloud backup unavailable"
                                        },
                                        style = type.body,
                                        color = colors.textSecondary,
                                    )
                                }
                                PromiseMinimalIcon(icon = MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 20.dp)
                            }
                        }

                        Spacer(Modifier.height(PromiseLayout.cardGap))
                        PromiseOutlinedCard(
                            onClick = {
                                draftDisplayName = state.localSettings.localDisplayName.ifBlank { effectiveProfileName }
                                showDisplayNameSheet = true
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                PromiseMinimalIcon(icon = MinimalIcon.Pencil, size = 22.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    PromiseText(text = "Display name", style = type.title)
                                    PromiseText(
                                        text = effectiveProfileName,
                                        style = type.body,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                PromiseMinimalIcon(icon = MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 20.dp)
                            }
                        }

                        Spacer(Modifier.height(PromiseLayout.sectionGap))
                        PromiseSectionHeader(title = "Local Backup")
                        Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))
                        PromiseInfoRow(contentPadding = PaddingValues(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                PromiseText(
                                    text = "Export or restore your full Promise workspace as a portable JSON file — works 100% offline.",
                                    style = type.body,
                                    color = colors.textSecondary,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    PromiseSecondaryButton(
                                        text = if (state.isBackupBusy) "Working..." else "Export JSON",
                                        enabled = !state.isBackupBusy,
                                        onClick = {
                                            exportLauncher.launch("promise-backup-${LocalDate.now()}.json")
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    PromiseSecondaryButton(
                                        text = "Restore JSON",
                                        enabled = !state.isBackupBusy,
                                        onClick = {
                                            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(PromiseLayout.sectionGap))
                        PromiseSectionHeader(title = "Preferences")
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
                        Spacer(Modifier.height(PromiseLayout.cardGap))
                        SettingToggleCard(
                            icon = MinimalIcon.Bell,
                            title = "Gentle flame reminder",
                            subtitle = "Only if today's flame isn't lit yet",
                            checked = state.localSettings.flameReminderEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        onUpdateFlameReminder(true, state.localSettings.flameReminderHour)
                                    } else {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                } else {
                                    onUpdateFlameReminder(enabled, state.localSettings.flameReminderHour)
                                }
                            },
                        )
                        AnimatedVisibility(visible = state.localSettings.flameReminderEnabled) {
                            Column(modifier = Modifier.padding(top = 10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    REMINDER_HOUR_OPTIONS.forEach { hour ->
                                        val label = String.format(Locale.US, "%02d:00", hour)
                                        PromiseOptionPill(
                                            label = label,
                                            selected = state.localSettings.flameReminderHour == hour,
                                            onClick = { onUpdateFlameReminder(true, hour) },
                                        )
                                    }
                                }
                            }
                        }

                        if (showQaSection) {
                            Spacer(Modifier.height(PromiseLayout.sectionGap))
                            PromiseSectionHeader(title = "QA & Testing")
                            Spacer(Modifier.height(PromiseLayout.sectionHeaderGap))
                            SettingToggleCard(
                                icon = MinimalIcon.Swap,
                                title = "Test mode",
                                subtitle = "Pauses cloud sync while active",
                                checked = state.testMode.testModeEnabled,
                                onCheckedChange = onToggleTestMode,
                            )

                            AnimatedVisibility(visible = state.testMode.testModeEnabled) {
                                Column {
                                    Spacer(Modifier.height(PromiseLayout.cardGap))
                                    val offsetText = when {
                                        state.testMode.dayOffsetDays > 0 -> "Clock +${state.testMode.dayOffsetDays}d"
                                        state.testMode.dayOffsetDays < 0 -> "Clock ${state.testMode.dayOffsetDays}d"
                                        else -> "Live clock"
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
                                                    text = offsetText,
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
                        }

                        Spacer(Modifier.height(28.dp))
                        val footerInteraction = remember { MutableInteractionSource() }
                        PromiseText(
                            text = "Promise v${BuildConfig.VERSION_NAME}",
                            style = type.meta.copy(textAlign = TextAlign.Center),
                            color = colors.textTertiary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    interactionSource = footerInteraction,
                                    indication = null,
                                ) {
                                    if (!showQaSection) {
                                        val now = SystemClock.elapsedRealtime()
                                        versionTapCount = if (now - lastVersionTapMs <= 3_000L) {
                                            versionTapCount + 1
                                        } else {
                                            1
                                        }
                                        lastVersionTapMs = now
                                        if (versionTapCount >= 5) {
                                            versionTapCount = 0
                                            onUnlockQaLab()
                                        }
                                    }
                                }
                                .padding(vertical = 10.dp),
                        )

                        Spacer(Modifier.height(24.dp))
                    }
                }

                PromiseBottomScrollFade(
                    visible = scrollState.canScrollForward,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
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

        // Display name edit sheet
        PromiseSheetModal(
            visible = showDisplayNameSheet,
            onDismiss = { showDisplayNameSheet = false },
        ) {
            PromiseSheetHeader(
                title = "Display Name",
                onClose = { showDisplayNameSheet = false },
            )
            Spacer(Modifier.height(14.dp))
            PromiseTextField(
                value = draftDisplayName,
                onValueChange = { draftDisplayName = it },
                placeholder = "Your name (leave empty for default)",
                onImeAction = {
                    onSaveDisplayName(draftDisplayName)
                    showDisplayNameSheet = false
                },
            )
            Spacer(Modifier.height(18.dp))
            PromisePrimaryButton(
                text = "Save Name",
                onClick = {
                    onSaveDisplayName(draftDisplayName)
                    showDisplayNameSheet = false
                },
            )
        }

        // Restore JSON Backup mode sheet (Merge vs Replace)
        PromiseSheetModal(
            visible = pendingRestoreUri != null,
            onDismiss = { pendingRestoreUri = null },
        ) {
            val uri = pendingRestoreUri
            PromiseSheetHeader(
                title = "Restore Backup",
                onClose = { pendingRestoreUri = null },
            )
            Spacer(Modifier.height(10.dp))
            PromiseText(
                text = "Merge keeps newer local items and unions XP events. Replace clears this device first before restoring the file.",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(20.dp))
            PromisePrimaryButton(
                text = "Merge into Device",
                onClick = {
                    if (uri != null) onImportBackup(context, uri, false)
                    pendingRestoreUri = null
                },
            )
            Spacer(Modifier.height(10.dp))
            PromiseDestructiveButton(
                text = "Replace Local Data",
                onClick = {
                    if (uri != null) onImportBackup(context, uri, true)
                    pendingRestoreUri = null
                },
            )
        }

        // Account-Switch Confirmation Sheet
        val pendingSwitch = state.pendingAccountSwitch
        PromiseSheetModal(
            visible = pendingSwitch != null,
            onDismiss = onCancelAccountSwitch,
        ) {
            PromiseSheetHeader(
                title = "Switch Google Account?",
                onClose = onCancelAccountSwitch,
            )
            Spacer(Modifier.height(10.dp))
            PromiseText(
                text = "Signed in as ${pendingSwitch?.email ?: pendingSwitch?.displayName ?: "a different account"}. Choose what to do with data currently on this device:",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(20.dp))
            PromisePrimaryButton(
                text = "Replace with Cloud Data",
                onClick = onResolveAccountSwitchReplace,
            )
            Spacer(Modifier.height(10.dp))
            PromiseSecondaryButton(
                text = "Merge Local Data into Account",
                onClick = onResolveAccountSwitchMerge,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Sign-Out Confirmation Sheet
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
                text = "Local data stays on this device, and cloud backup pauses until you sign in again.",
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
    subtitle: String? = null,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    PromiseOutlinedCard(onClick = { onCheckedChange(!checked) }) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PromiseMinimalIcon(icon = icon, size = 24.dp)
            Column(modifier = Modifier.weight(1f)) {
                PromiseText(text = title, style = type.title)
                if (subtitle != null) {
                    PromiseText(
                        text = subtitle,
                        style = type.body,
                        color = colors.textSecondary,
                    )
                }
            }
            PromiseSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

package app.promise.navigation

import android.os.SystemClock
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.promise.core.data.auth.AuthState
import app.promise.core.data.sync.SyncStatus
import app.promise.core.designsystem.component.PromiseBottomNav
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseSwitch
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.NavTabIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.feature.progress.ProgressRoute
import app.promise.feature.projects.ProjectsRoute
import app.promise.feature.routines.RoutinesRoute
import app.promise.feature.study.StudyRoute
import app.promise.feature.today.TodayRoute
import kotlinx.coroutines.delay

private enum class OverlayScreen {
    None,
    Routines,
    Settings,
}

@Composable
fun PromiseAppShell(
    onExitApp: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AppShellViewModel = hiltViewModel(),
) {
    val shellState by viewModel.uiState.collectAsStateWithLifecycle()

    PromiseTheme(hapticsEnabled = shellState.preferences.hapticFeedbackEnabled) {
        val colors = PromiseTheme.colors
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
        // 1) Close active modal/sub-screen -> 2) Return to Today from other tabs -> 3) Double-tap within 2s to exit Today.
        BackHandler(enabled = true) {
            when {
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

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.inkNight)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            when (overlay) {
                OverlayScreen.Routines -> {
                    RoutinesRoute(onBack = { overlay = OverlayScreen.None })
                }

                OverlayScreen.Settings -> {
                    SettingsScreen(
                        state = shellState,
                        onBack = { overlay = OverlayScreen.None },
                        onToggleHaptics = viewModel::setHapticFeedback,
                        onToggleSounds = viewModel::setSoundEffects,
                        onSyncNow = viewModel::triggerManualSync,
                        onSignOut = viewModel::signOut,
                    )
                }

                OverlayScreen.None -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f)) {
                            when (selectedTab) {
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

                        PromiseBottomNav(
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showExitHint,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 76.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.slateRaised)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    PromiseText(
                        text = "Tap back again to exit",
                        style = PromiseTheme.typography.meta,
                        color = colors.paper,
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
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography

    val syncSubtitle = when (val auth = state.authState) {
        is AuthState.Unavailable -> "Offline-first Room DB · Add Firebase to enable cloud sync"
        AuthState.SignedOut -> "Offline-first Room DB · Sign in for cloud backup"
        is AuthState.SignedIn -> when (val sync = state.syncStatus) {
            SyncStatus.Syncing -> "Syncing to Firestore..."
            is SyncStatus.Idle -> "Backed up · ${auth.user.email ?: auth.user.uid}"
            is SyncStatus.OfflinePending -> "${sync.pendingCount} changes queued offline"
            is SyncStatus.Error -> "Will retry automatically · ${sync.pendingCount} queued"
            SyncStatus.LocalOnly -> "Signed in · ${auth.user.email ?: auth.user.uid}"
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 20.dp),
        ) {
            PromiseMinimalIcon(
                icon = MinimalIcon.Back,
                size = 24.dp,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .clickable(onClick = onBack),
            )
            PromiseText(
                text = "Settings",
                style = type.title,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            PromisePromoCard(contentPadding = PaddingValues(16.dp)) {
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

            Spacer(Modifier.height(26.dp))
            PromiseText(
                text = "YOU",
                style = type.overlineCaps,
                color = colors.textTertiary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(10.dp))
            PromiseOutlinedCard(onClick = if (state.authState is AuthState.SignedIn) onSignOut else onSyncNow) {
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
                                AuthState.SignedOut -> "Not signed in · Local Room DB active"
                                is AuthState.Unavailable -> "Local-only build (no google-services.json)"
                            },
                            style = type.body,
                            color = colors.textSecondary,
                        )
                    }
                    PromiseMinimalIcon(icon = MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 20.dp)
                }
            }

            Spacer(Modifier.height(26.dp))
            PromiseText(
                text = "APP",
                style = type.overlineCaps,
                color = colors.textTertiary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(10.dp))
            SettingToggleCard(
                icon = MinimalIcon.Haptic,
                title = "Haptic feedback",
                checked = state.preferences.hapticFeedbackEnabled,
                onCheckedChange = onToggleHaptics,
            )
            Spacer(Modifier.height(10.dp))
            SettingToggleCard(
                icon = MinimalIcon.Volume,
                title = "Sound effects",
                checked = state.preferences.soundEffectsEnabled,
                onCheckedChange = onToggleSounds,
            )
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

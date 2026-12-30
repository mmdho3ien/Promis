package app.promise.navigation

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.promise.core.data.auth.AuthRepository
import app.promise.core.data.auth.AuthResult
import app.promise.core.data.auth.AuthState
import app.promise.core.data.auth.GoogleCredentialSignInHelper
import app.promise.core.data.backup.LocalBackupImportResult
import app.promise.core.data.backup.LocalBackupManager
import app.promise.core.data.local.LocalAppSettings
import app.promise.core.data.local.LocalAppSettingsStore
import app.promise.core.data.local.LocalDatabaseResetter
import app.promise.core.data.local.dao.SyncOutboxDao
import app.promise.core.data.local.mapper.UserPreferences
import app.promise.core.data.repository.CelebrationEventBus
import app.promise.core.data.repository.PreferencesRepository
import app.promise.core.data.repository.ProgressRepository
import app.promise.core.data.repository.PromiseCelebrationEvent
import app.promise.core.data.repository.RoutineRepository
import app.promise.core.data.repository.StudyRepository
import app.promise.core.data.repository.TestChestPreview
import app.promise.core.data.repository.TestModeRepository
import app.promise.core.data.repository.TestModeSnapshot
import app.promise.core.data.sync.SyncCoordinator
import app.promise.core.data.sync.SyncScheduler
import app.promise.core.data.sync.SyncStatus
import app.promise.core.domain.achievement.AchievementCategory
import app.promise.core.domain.quest.WeeklyQuestCycle
import app.promise.core.domain.time.DayClock
import app.promise.reminder.FlameReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject

data class PendingAccountSwitch(
    val newUid: String,
    val displayName: String?,
    val email: String?,
)

data class DrawerSummary(
    val rankLevel: Int = 1,
    val rankName: String = "Novice",
    val mainFreezes: Int = 0,
    val routineFreezes: Int = 0,
    val routinesDone: Int = 0,
    val routinesTotal: Int = 0,
    val booksCount: Int = 0,
    val weeklyQuestCycle: WeeklyQuestCycle? = null,
)

data class AppShellUiState(
    val preferences: UserPreferences = UserPreferences(),
    val localSettings: LocalAppSettings = LocalAppSettings(),
    val authState: AuthState = AuthState.SignedOut,
    val syncStatus: SyncStatus = SyncStatus.LocalOnly,
    val pendingSyncCount: Int = 0,
    val activeCelebration: PromiseCelebrationEvent? = null,
    val authMessage: String? = null,
    val pendingAccountSwitch: PendingAccountSwitch? = null,
    val isBackupBusy: Boolean = false,
    val testMode: TestModeSnapshot = TestModeSnapshot(),
    val testModeFeedback: String? = null,
    val isTestActionRunning: Boolean = false,
    val drawerSummary: DrawerSummary = DrawerSummary(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AppShellViewModel @Inject constructor(
    private val preferencesRepository: PreferencesRepository,
    private val localAppSettingsStore: LocalAppSettingsStore,
    private val localBackupManager: LocalBackupManager,
    private val databaseResetter: LocalDatabaseResetter,
    private val flameReminderScheduler: FlameReminderScheduler,
    private val authRepository: AuthRepository,
    private val syncCoordinator: SyncCoordinator,
    private val syncScheduler: SyncScheduler,
    private val celebrationEventBus: CelebrationEventBus,
    private val testModeRepository: TestModeRepository,
    private val progressRepository: ProgressRepository,
    private val routineRepository: RoutineRepository,
    private val studyRepository: StudyRepository,
    private val dayClock: DayClock,
    syncOutboxDao: SyncOutboxDao,
) : ViewModel() {

    private val authMessageFlow = MutableStateFlow<String?>(null)
    private val pendingAccountSwitchFlow = MutableStateFlow<PendingAccountSwitch?>(null)
    private val backupBusyFlow = MutableStateFlow(false)
    private val testModeFeedbackFlow = MutableStateFlow<String?>(null)
    private val testActionBusyFlow = MutableStateFlow(false)

    private val testSnapshotFlow: StateFlow<TestModeSnapshot> = testModeRepository.observeSnapshot()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TestModeSnapshot())

    private val drawerSummaryFlow: StateFlow<DrawerSummary> = testSnapshotFlow
        .map { it.logicalDate }
        .distinctUntilChanged()
        .flatMapLatest { date ->
            combine(
                progressRepository.observeProgressOverview(date),
                routineRepository.observeRoutinesForDate(date),
                studyRepository.observeBooks(),
            ) { overview, routines, books ->
                DrawerSummary(
                    rankLevel = overview.rankProgress.currentRank.level,
                    rankName = overview.rankProgress.currentRank.displayName,
                    mainFreezes = overview.streakState.mainFreezeWallet,
                    routineFreezes = overview.streakState.routineFreezeWallet,
                    routinesDone = routines.count { it.isCompletedToday },
                    routinesTotal = routines.size,
                    booksCount = books.size,
                    weeklyQuestCycle = overview.weeklyQuestCycle,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DrawerSummary())

    private val coreState = combine(
        preferencesRepository.observePreferences(),
        authRepository.authState,
        syncCoordinator.syncStatus,
        syncOutboxDao.observePendingCount(),
        celebrationEventBus.queue,
    ) { prefs, auth, sync, pendingCount, celebrationQueue ->
        AppShellUiState(
            preferences = prefs,
            authState = auth,
            syncStatus = sync,
            pendingSyncCount = pendingCount,
            activeCelebration = celebrationQueue.firstOrNull(),
        )
    }

    private val auxState = combine(
        authMessageFlow,
        testSnapshotFlow,
        testModeFeedbackFlow,
        testActionBusyFlow,
        drawerSummaryFlow,
    ) { message, testSnapshot, testFeedback, busy, drawer ->
        AuxShellState(message, testSnapshot, testFeedback, busy, drawer)
    }

    private val deviceState = combine(
        localAppSettingsStore.settings,
        pendingAccountSwitchFlow,
        backupBusyFlow,
    ) { localSettings, pendingSwitch, backupBusy ->
        DeviceShellState(localSettings, pendingSwitch, backupBusy)
    }

    val uiState: StateFlow<AppShellUiState> = combine(coreState, auxState, deviceState) { core, aux, device ->
        core.copy(
            localSettings = device.localSettings,
            authMessage = aux.authMessage,
            pendingAccountSwitch = device.pendingAccountSwitch,
            isBackupBusy = device.isBackupBusy,
            testMode = aux.testMode,
            testModeFeedback = aux.testModeFeedback,
            isTestActionRunning = aux.isTestActionRunning,
            drawerSummary = aux.drawerSummary,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppShellUiState(localSettings = localAppSettingsStore.settings.value),
    )

    init {
        viewModelScope.launch {
            progressRepository.ensureWeeklyQuestsReady(dayClock.logicalDateAt())
        }
        val initialLocal = localAppSettingsStore.settings.value
        if (initialLocal.flameReminderEnabled) {
            flameReminderScheduler.scheduleNext(
                hour = initialLocal.flameReminderHour,
                minute = initialLocal.flameReminderMinute,
            )
        }
        viewModelScope.launch {
            authRepository.authState.collect { auth ->
                if (auth is AuthState.SignedIn) {
                    val lastUid = localAppSettingsStore.settings.value.lastSignedInUid
                    val isDifferentAccount = lastUid != null && lastUid != auth.user.uid
                    if (!isDifferentAccount && pendingAccountSwitchFlow.value == null) {
                        syncScheduler.schedulePeriodicSync()
                    }
                }
            }
        }
    }

    fun openWeeklyChestFromDrawer() {
        viewModelScope.launch {
            progressRepository.openWeeklyRewardChest()
        }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setHapticFeedback(enabled)
        }
    }

    fun setSoundEffects(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSoundEffects(enabled)
        }
    }

    fun setLocalDisplayName(name: String) {
        val cleaned = name.trim()
        val previous = localAppSettingsStore.settings.value.localDisplayName
        if (cleaned == previous) return
        localAppSettingsStore.setLocalDisplayName(cleaned)
        authMessageFlow.value = if (cleaned.isEmpty()) "Display name reset" else "Display name saved"
    }

    fun setFlameReminder(
        enabled: Boolean,
        hour: Int = localAppSettingsStore.settings.value.flameReminderHour,
        minute: Int = 0,
    ) {
        localAppSettingsStore.setFlameReminder(enabled = enabled, hour = hour, minute = minute)
        if (enabled) {
            flameReminderScheduler.scheduleNext(hour, minute)
            val timeLabel = String.format(Locale.US, "%02d:%02d", hour, minute)
            authMessageFlow.value = "Gentle flame reminder set for $timeLabel"
        } else {
            flameReminderScheduler.cancel()
            authMessageFlow.value = "Flame reminder turned off"
        }
    }

    fun unlockQaLab() {
        if (!localAppSettingsStore.settings.value.qaLabUnlocked) {
            localAppSettingsStore.setQaLabUnlocked(true)
            authMessageFlow.value = "QA Lab unlocked"
        }
    }

    fun exportBackupToUri(context: Context, uri: Uri) {
        if (backupBusyFlow.value) return
        viewModelScope.launch {
            backupBusyFlow.value = true
            try {
                val json = localBackupManager.exportBackupJson()
                val written = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                            stream.flush()
                        } ?: error("Unable to open destination file")
                    }
                }
                authMessageFlow.value = written.fold(
                    onSuccess = { "Local JSON backup exported" },
                    onFailure = { err -> err.localizedMessage ?: "Export failed" },
                )
            } finally {
                backupBusyFlow.value = false
            }
        }
    }

    fun importBackupFromUri(context: Context, uri: Uri, replaceExisting: Boolean = false) {
        if (backupBusyFlow.value) return
        viewModelScope.launch {
            backupBusyFlow.value = true
            try {
                val rawResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        } ?: error("Unable to read backup file")
                    }
                }
                val rawJson = rawResult.getOrElse { err ->
                    authMessageFlow.value = err.localizedMessage ?: "Unable to read backup file"
                    return@launch
                }
                when (val outcome = localBackupManager.importBackupJson(rawJson, replaceExisting)) {
                    is LocalBackupImportResult.Restored -> {
                        authMessageFlow.value = "Backup restored (${outcome.recordsImported} records)"
                    }

                    is LocalBackupImportResult.InvalidBackup -> {
                        authMessageFlow.value = outcome.reason
                    }
                }
            } finally {
                backupBusyFlow.value = false
            }
        }
    }

    fun dismissCelebration() {
        celebrationEventBus.dismissCurrent()
    }

    fun dismissAuthMessage() {
        authMessageFlow.value = null
    }

    fun dismissTestModeFeedback() {
        testModeFeedbackFlow.value = null
    }

    fun triggerManualSync() {
        viewModelScope.launch {
            if (testSnapshotFlow.value.testModeEnabled) {
                authMessageFlow.value = "Cloud sync is paused while Test Mode is active"
                return@launch
            }
            syncCoordinator.syncNow()
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        val webClientIdRes = resolveDefaultWebClientId(activityContext)
        if (webClientIdRes == 0) {
            authMessageFlow.value = "Cloud backup unavailable in this build"
            return
        }
        val webClientId = activityContext.getString(webClientIdRes)
        viewModelScope.launch {
            val previousUid = localAppSettingsStore.settings.value.lastSignedInUid
            GoogleCredentialSignInHelper.requestGoogleIdToken(activityContext, webClientId)
                .onSuccess { idToken ->
                    when (val res = authRepository.signInWithGoogleIdToken(idToken)) {
                        is AuthResult.Success -> {
                            val user = res.user
                            when {
                                previousUid == null -> {
                                    // First Google Sign-In on this device: back up existing offline data cleanly
                                    localAppSettingsStore.setLastSignedInUid(user.uid)
                                    syncCoordinator.enqueueFullLocalBackup()
                                    syncCoordinator.resetLastSyncCursor()
                                    syncScheduler.schedulePeriodicSync()
                                    syncCoordinator.syncNow()
                                    authMessageFlow.value = "Signed in · Local progress backed up"
                                }

                                previousUid == user.uid -> {
                                    syncScheduler.schedulePeriodicSync()
                                    syncCoordinator.syncNow()
                                    authMessageFlow.value = "Signed in · Cloud backup active"
                                }

                                else -> {
                                    // Different Google account detected: ask user before mixing local data
                                    syncScheduler.cancelAllSync()
                                    pendingAccountSwitchFlow.value = PendingAccountSwitch(
                                        newUid = user.uid,
                                        displayName = user.displayName,
                                        email = user.email,
                                    )
                                }
                            }
                        }

                        is AuthResult.Error -> {
                            authMessageFlow.value = res.message
                        }
                    }
                }
                .onFailure { err ->
                    authMessageFlow.value = err.localizedMessage ?: "Sign-in cancelled"
                }
        }
    }

    fun resolveAccountSwitchReplace() {
        val pending = pendingAccountSwitchFlow.value ?: return
        pendingAccountSwitchFlow.value = null
        viewModelScope.launch {
            databaseResetter.clearAllLocalTables()
            syncCoordinator.clearLocalOutbox()
            syncCoordinator.resetLastSyncCursor()
            localAppSettingsStore.setLastSignedInUid(pending.newUid)
            syncScheduler.schedulePeriodicSync()
            syncCoordinator.syncNow()
            authMessageFlow.value = "Switched account · Cloud data restored"
        }
    }

    fun resolveAccountSwitchMerge() {
        val pending = pendingAccountSwitchFlow.value ?: return
        pendingAccountSwitchFlow.value = null
        viewModelScope.launch {
            localAppSettingsStore.setLastSignedInUid(pending.newUid)
            syncCoordinator.enqueueFullLocalBackup()
            syncCoordinator.resetLastSyncCursor()
            syncScheduler.schedulePeriodicSync()
            syncCoordinator.syncNow()
            authMessageFlow.value = "Switched account · Local data merged"
        }
    }

    fun cancelAccountSwitch() {
        pendingAccountSwitchFlow.value = null
        viewModelScope.launch {
            authRepository.signOut()
            syncScheduler.cancelAllSync()
            authMessageFlow.value = "Account switch cancelled"
        }
    }

    @SuppressLint("DiscouragedApi")
    private fun resolveDefaultWebClientId(context: Context): Int =
        context.resources.getIdentifier("default_web_client_id", "string", context.packageName)

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
            syncScheduler.cancelAllSync()
            authMessageFlow.value = "Signed out · Saved on this device"
        }
    }

    // --- Test Mode / QA Lab Actions ---

    fun setTestModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            testModeRepository.setTestModeEnabled(enabled)
            authMessageFlow.value = if (enabled) {
                "Test mode enabled · Cloud sync paused"
            } else {
                "Test mode disabled · Live clock active"
            }
        }
    }

    fun advanceDaysAndRollover(days: Int) = runTestAction {
        testModeRepository.advanceDaysAndRollover(days)
    }

    fun jumpToNextSaturdayAndRollover() = runTestAction {
        testModeRepository.jumpToNextSaturdayAndRollover()
    }

    fun resetClockToLive() = runTestAction {
        testModeRepository.resetClockToLive()
    }

    fun qualifyNormalStreakToday() = runTestAction {
        testModeRepository.qualifyNormalStreakToday()
    }

    fun qualifySuperStreakToday() = runTestAction {
        testModeRepository.qualifySuperStreakToday()
    }

    fun setMainStreakDays(days: Int) = runTestAction {
        testModeRepository.setMainStreakDays(days)
    }

    fun setFreezeWallets(mainFreezes: Int, routineFreezes: Int) = runTestAction {
        testModeRepository.setFreezeWallets(mainFreezes, routineFreezes)
    }

    fun toggle2xBooster() = runTestAction {
        testModeRepository.toggle2xBooster()
    }

    fun grantTestXp(amount: Int) = runTestAction {
        testModeRepository.grantTestXp(amount)
    }

    fun jumpToNextRank() = runTestAction {
        testModeRepository.jumpToNextRank()
    }

    fun completeAllWeeklyQuests() = runTestAction {
        testModeRepository.completeAllWeeklyQuests()
    }

    fun previewRankUp(targetLevel: Int) {
        testModeRepository.previewRankUp(targetLevel)
    }

    fun previewAchievement(category: AchievementCategory, level: Int = 1) {
        testModeRepository.previewAchievement(category, level)
    }

    fun previewProjectCleared() {
        testModeRepository.previewProjectCleared()
    }

    fun previewWeeklyChest(variant: TestChestPreview) {
        testModeRepository.previewWeeklyChest(variant)
    }

    fun seedFullDemoWorkspace() = runTestAction {
        testModeRepository.seedFullDemoWorkspace()
    }

    fun wipeAllLocalData() = runTestAction {
        testModeRepository.wipeAllLocalData()
    }

    private fun runTestAction(block: suspend () -> String) {
        if (testActionBusyFlow.value) return
        viewModelScope.launch {
            testActionBusyFlow.value = true
            try {
                testModeFeedbackFlow.value = block()
            } finally {
                testActionBusyFlow.value = false
            }
        }
    }
}

private data class AuxShellState(
    val authMessage: String?,
    val testMode: TestModeSnapshot,
    val testModeFeedback: String?,
    val isTestActionRunning: Boolean,
    val drawerSummary: DrawerSummary,
)

private data class DeviceShellState(
    val localSettings: LocalAppSettings,
    val pendingAccountSwitch: PendingAccountSwitch?,
    val isBackupBusy: Boolean,
)

package app.promise.navigation

import android.annotation.SuppressLint
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.promise.core.data.auth.AuthRepository
import app.promise.core.data.auth.AuthResult
import app.promise.core.data.auth.AuthState
import app.promise.core.data.auth.GoogleCredentialSignInHelper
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
import dagger.hilt.android.lifecycle.HiltViewModel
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
import javax.inject.Inject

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
    val authState: AuthState = AuthState.SignedOut,
    val syncStatus: SyncStatus = SyncStatus.LocalOnly,
    val pendingSyncCount: Int = 0,
    val activeCelebration: PromiseCelebrationEvent? = null,
    val authMessage: String? = null,
    val testMode: TestModeSnapshot = TestModeSnapshot(),
    val testModeFeedback: String? = null,
    val isTestActionRunning: Boolean = false,
    val drawerSummary: DrawerSummary = DrawerSummary(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AppShellViewModel @Inject constructor(
    private val preferencesRepository: PreferencesRepository,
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

    val uiState: StateFlow<AppShellUiState> = combine(coreState, auxState) { core, aux ->
        core.copy(
            authMessage = aux.authMessage,
            testMode = aux.testMode,
            testModeFeedback = aux.testModeFeedback,
            isTestActionRunning = aux.isTestActionRunning,
            drawerSummary = aux.drawerSummary,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppShellUiState(),
    )

    init {
        viewModelScope.launch {
            progressRepository.ensureWeeklyQuestsReady(dayClock.logicalDateAt())
        }
        viewModelScope.launch {
            authRepository.authState.collect { auth ->
                if (auth is AuthState.SignedIn) {
                    syncScheduler.schedulePeriodicSync()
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
            syncCoordinator.syncNow()
            syncScheduler.requestImmediateSync()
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
            GoogleCredentialSignInHelper.requestGoogleIdToken(activityContext, webClientId)
                .onSuccess { idToken ->
                    when (val res = authRepository.signInWithGoogleIdToken(idToken)) {
                        is AuthResult.Success -> {
                            syncScheduler.schedulePeriodicSync()
                            syncScheduler.requestImmediateSync()
                            authMessageFlow.value = "Signed in · Cloud backup active"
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
                "Test mode enabled · Open QA Lab below"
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

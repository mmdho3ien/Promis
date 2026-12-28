package app.promise.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.promise.core.data.auth.AuthRepository
import app.promise.core.data.auth.AuthState
import app.promise.core.data.local.dao.SyncOutboxDao
import app.promise.core.data.local.mapper.UserPreferences
import app.promise.core.data.repository.CelebrationEventBus
import app.promise.core.data.repository.PreferencesRepository
import app.promise.core.data.repository.PromiseCelebrationEvent
import app.promise.core.data.sync.SyncCoordinator
import app.promise.core.data.sync.SyncScheduler
import app.promise.core.data.sync.SyncStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AppShellUiState(
    val preferences: UserPreferences = UserPreferences(),
    val authState: AuthState = AuthState.SignedOut,
    val syncStatus: SyncStatus = SyncStatus.LocalOnly,
    val pendingSyncCount: Int = 0,
    val activeCelebration: PromiseCelebrationEvent? = null,
)

@HiltViewModel
class AppShellViewModel @Inject constructor(
    private val preferencesRepository: PreferencesRepository,
    private val authRepository: AuthRepository,
    private val syncCoordinator: SyncCoordinator,
    private val syncScheduler: SyncScheduler,
    private val celebrationEventBus: CelebrationEventBus,
    syncOutboxDao: SyncOutboxDao,
) : ViewModel() {

    val uiState: StateFlow<AppShellUiState> = combine(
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
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppShellUiState(),
    )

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

    fun triggerManualSync() {
        viewModelScope.launch {
            syncCoordinator.syncNow()
            syncScheduler.requestImmediateSync()
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
            syncScheduler.cancelAllSync()
        }
    }
}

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
import app.promise.core.data.repository.PromiseCelebrationEvent
import app.promise.core.data.sync.SyncCoordinator
import app.promise.core.data.sync.SyncScheduler
import app.promise.core.data.sync.SyncStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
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
    val authMessage: String? = null,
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

    private val authMessageFlow = MutableStateFlow<String?>(null)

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

    val uiState: StateFlow<AppShellUiState> = combine(
        coreState,
        authMessageFlow,
    ) { core, message ->
        core.copy(authMessage = message)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppShellUiState(),
    )

    init {
        viewModelScope.launch {
            authRepository.authState.collect { auth ->
                if (auth is AuthState.SignedIn) {
                    syncScheduler.schedulePeriodicSync()
                }
            }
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

    fun triggerManualSync() {
        viewModelScope.launch {
            syncCoordinator.syncNow()
            syncScheduler.requestImmediateSync()
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        val webClientIdRes = resolveDefaultWebClientId(activityContext)
        if (webClientIdRes == 0) {
            authMessageFlow.value = "Add google-services.json to enable Google Sign-In"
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
            authMessageFlow.value = "Signed out · Local Room DB active"
        }
    }
}

package app.promise.core.data.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class AuthUser(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val photoUrl: String?,
)

sealed interface AuthState {
    data object SignedOut : AuthState
    data class SignedIn(val user: AuthUser) : AuthState
    data class Unavailable(val reason: String) : AuthState
}

sealed interface AuthResult {
    data class Success(val user: AuthUser) : AuthResult
    data class Error(val message: String) : AuthResult
}

interface AuthRepository {
    val authState: StateFlow<AuthState>
    fun currentUserIdOrNull(): String?
    suspend fun signInWithGoogleIdToken(idToken: String): AuthResult
    suspend fun signOut()
}

/**
 * Firebase Auth repository (Spark free tier).
 * Gracefully degrades to [AuthState.Unavailable] when `google-services.json` is absent
 * (e.g. local debug builds without Firebase configured), so offline Room usage never crashes.
 */
@Singleton
class FirebaseAuthRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : AuthRepository {

    private val firebaseAuth: FirebaseAuth? = resolveFirebaseAuth(context)

    private val _authState = MutableStateFlow(initialState())
    override val authState: StateFlow<AuthState> = _authState.asStateFlow()

    init {
        firebaseAuth?.addAuthStateListener { auth ->
            val current = auth.currentUser
            _authState.value = if (current != null) {
                AuthState.SignedIn(current.toAuthUser())
            } else {
                AuthState.SignedOut
            }
        }
    }

    override fun currentUserIdOrNull(): String? =
        (authState.value as? AuthState.SignedIn)?.user?.uid

    override suspend fun signInWithGoogleIdToken(idToken: String): AuthResult {
        val auth = firebaseAuth
            ?: return AuthResult.Error("Cloud backup is unavailable: Firebase is not configured in this build.")
        return runCatching {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val result = auth.signInWithCredential(credential).await()
            val user = requireNotNull(result.user) { "Firebase returned a null user after Google Sign-In." }
            val authUser = user.toAuthUser()
            _authState.value = AuthState.SignedIn(authUser)
            AuthResult.Success(authUser)
        }.getOrElse { error ->
            AuthResult.Error(error.localizedMessage ?: "Google Sign-In failed.")
        }
    }

    override suspend fun signOut() {
        firebaseAuth?.signOut()
        if (firebaseAuth != null) {
            _authState.value = AuthState.SignedOut
        }
    }

    private fun initialState(): AuthState {
        val auth = firebaseAuth
            ?: return AuthState.Unavailable("Firebase not configured (local-only mode)")
        val user = auth.currentUser
        return if (user != null) AuthState.SignedIn(user.toAuthUser()) else AuthState.SignedOut
    }

    private fun FirebaseUser.toAuthUser(): AuthUser = AuthUser(
        uid = uid,
        email = email,
        displayName = displayName,
        photoUrl = photoUrl?.toString(),
    )

    companion object {
        fun isFirebaseConfigured(context: Context): Boolean =
            runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

        private fun resolveFirebaseAuth(context: Context): FirebaseAuth? {
            if (!isFirebaseConfigured(context)) return null
            return runCatching { FirebaseAuth.getInstance() }.getOrNull()
        }
    }
}

/**
 * Helper invoking AndroidX Credential Manager to obtain a Google ID Token from an Activity context.
 */
object GoogleCredentialSignInHelper {
    suspend fun requestGoogleIdToken(
        activityContext: Context,
        webClientId: String,
        filterByAuthorizedAccounts: Boolean = false,
    ): Result<String> = runCatching {
        require(webClientId.isNotBlank()) { "Web Client ID is required for Google Sign-In." }
        val credentialManager = CredentialManager.create(activityContext)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(filterByAuthorizedAccounts)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val response = credentialManager.getCredential(
            request = request,
            context = activityContext,
        )
        val credential = response.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            GoogleIdTokenCredential.createFrom(credential.data).idToken
        } else {
            error("Unexpected credential type returned by Credential Manager.")
        }
    }
}

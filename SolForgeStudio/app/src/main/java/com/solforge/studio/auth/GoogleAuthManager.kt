package com.solforge.studio.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.solforge.studio.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

data class GoogleAuthUiState(
    val isSignedIn: Boolean = false,
    val uid: String? = null,
    val email: String? = null,
    val displayName: String? = null,
    val photoUrl: String? = null,
    val busy: Boolean = false,
    val error: String? = null
)

/**
 * Handles Google Sign-In inside the Android app via Android Credential Manager + Firebase Auth.
 * Signed-in users automatically unlock all SolForge AI Studio backend endpoints and Firestore cloud sync.
 */
class GoogleAuthManager(context: Context) {
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()
    private val credentialManager: CredentialManager = CredentialManager.create(context)

    private val _authState = MutableStateFlow(snapshot(firebaseAuth.currentUser))
    val authState: StateFlow<GoogleAuthUiState> = _authState.asStateFlow()

    private val authListener = FirebaseAuth.AuthStateListener { auth ->
        _authState.value = snapshot(auth.currentUser, busy = false, error = null)
    }

    init {
        firebaseAuth.addAuthStateListener(authListener)
    }

    private fun snapshot(
        user: FirebaseUser?,
        busy: Boolean = false,
        error: String? = null
    ): GoogleAuthUiState = GoogleAuthUiState(
        isSignedIn = user != null,
        uid = user?.uid,
        email = user?.email,
        displayName = user?.displayName,
        photoUrl = user?.photoUrl?.toString(),
        busy = busy,
        error = error
    )

    suspend fun signInWithGoogle(activityContext: Context): Result<FirebaseUser> {
        _authState.value = _authState.value.copy(busy = true, error = null)
        return runCatching {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                .setAutoSelectEnabled(false)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(
                request = request,
                context = activityContext
            )

            val cred = result.credential
            if (cred !is CustomCredential ||
                cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                throw IllegalStateException("Unexpected credential type returned by Google Identity.")
            }

            val googleIdTokenCred = GoogleIdTokenCredential.createFrom(cred.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleIdTokenCred.idToken, null)
            val authResult = firebaseAuth.signInWithCredential(firebaseCred).await()
            val user = authResult.user
                ?: throw IllegalStateException("Firebase Google Sign-In succeeded without user profile.")

            _authState.value = snapshot(user, busy = false, error = null)
            user
        }.onFailure { err ->
            _authState.value = _authState.value.copy(
                busy = false,
                error = err.message ?: "Google Sign-In failed or cancelled."
            )
        }
    }

    suspend fun signOut() {
        runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
        firebaseAuth.signOut()
        _authState.value = GoogleAuthUiState(isSignedIn = false)
    }

    suspend fun getIdToken(forceRefresh: Boolean = false): String? {
        val user = firebaseAuth.currentUser ?: return null
        return runCatching {
            user.getIdToken(forceRefresh).await().token
        }.getOrNull()
    }

    fun release() {
        firebaseAuth.removeAuthStateListener(authListener)
    }
}

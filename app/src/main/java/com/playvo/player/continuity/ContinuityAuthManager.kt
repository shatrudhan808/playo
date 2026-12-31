package com.playvo.player.continuity

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.playvo.player.BuildConfig
import com.playvo.player.R
import com.playvo.player.domain.model.ContinuityAccountState
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Singleton
class ContinuityAuthManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val _accountState = MutableStateFlow(ContinuityAccountState())
    val accountState: StateFlow<ContinuityAccountState> = _accountState.asStateFlow()

    private val auth: FirebaseAuth? by lazy {
        runCatching { FirebaseAuth.getInstance() }.getOrNull()
    }

    private val credentialManager: CredentialManager? by lazy {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        syncFromFirebaseAuth(firebaseAuth)
    }

    init {
        runCatching {
            auth?.let { firebaseAuth ->
                firebaseAuth.addAuthStateListener(authListener)
                syncFromFirebaseAuth(firebaseAuth)
            }
        }
    }

    fun currentUserId(): String? = runCatching { auth?.currentUser?.uid }.getOrNull()

    suspend fun tryAutoSignIn(): Result<ContinuityAccountState> {
        val firebaseAuth = auth
            ?: return Result.failure(IllegalStateException("Firebase Auth is not initialized."))
        firebaseAuth.currentUser?.let {
            syncFromFirebaseAuth(firebaseAuth)
            return Result.success(_accountState.value)
        }
        val activity = context.findActivity()
            ?: return Result.success(_accountState.value)
        val cm = credentialManager
            ?: return Result.failure(IllegalStateException("CredentialManager unavailable."))
        val clientId = resolveWebClientId()
            ?: return Result.failure(IllegalStateException("Google Sign-In client configuration missing."))

        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        return try {
            val cred = cm.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                firebaseAuth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                syncFromFirebaseAuth(firebaseAuth)
                Result.success(_accountState.value)
            } else {
                Result.success(_accountState.value)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d("ContinuityAuth", "Silent auto sign-in skipped: ${e.javaClass.simpleName}")
            Result.failure(e)
        }
    }

    suspend fun signInWithGoogle(activity: Activity): Result<ContinuityAccountState> {
        val firebaseAuth = auth
            ?: return Result.failure(IllegalStateException("Firebase Auth is not initialized."))
        val hostActivity = activity.findActivity()
            ?: return Result.failure(IllegalStateException("Unable to launch Google Sign-In without an Activity."))
        val cm = credentialManager
            ?: return Result.failure(IllegalStateException("CredentialManager unavailable."))
        val clientId = resolveWebClientId()
            ?: return Result.failure(IllegalStateException("default_web_client_id missing from google-services.json."))

        _accountState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = "Opening Google Sign-In...") }

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val response = cm.getCredential(hostActivity, request)
            val cred = response.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                firebaseAuth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                syncFromFirebaseAuth(firebaseAuth)
                _accountState.update { it.copy(isBusy = false, statusMessage = "Signed in for cross-device continuity.") }
                Result.success(_accountState.value)
            } else {
                val msg = "Unexpected credential type returned by Google Sign-In."
                _accountState.update { it.copy(isBusy = false, errorMessage = msg, statusMessage = null) }
                Result.failure(IllegalStateException(msg))
            }
        } catch (e: GetCredentialCancellationException) {
            if (BuildConfig.DEBUG) {
                Log.w("Auth", "Google Sign-In cancelled or dismissed: ${e.message}", e)
            }
            _accountState.update { it.copy(isBusy = false, statusMessage = "Sign-in cancelled", errorMessage = null) }
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.e("Auth", "Google Sign-In failed", e)
            } else {
                Log.e("Auth", "Google Sign-In failed (${e.javaClass.simpleName})")
            }
            val msg = if (BuildConfig.DEBUG) {
                e.localizedMessage ?: "Google Sign-In failed"
            } else {
                "Google Sign-In failed. Please try again."
            }
            _accountState.update { it.copy(isBusy = false, errorMessage = msg, statusMessage = null) }
            Result.failure(e)
        }
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            try {
                credentialManager?.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) {
                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                }
            } finally {
                runCatching { auth?.signOut() }
                _accountState.value = ContinuityAccountState(statusMessage = "Signed out from Playo Continuity")
            }
        }
    }

    suspend fun deleteCurrentUserAccount(): Result<Unit> = withContext(NonCancellable) {
        val user = auth?.currentUser
            ?: return@withContext Result.failure(IllegalStateException("No signed-in account found."))
        return@withContext try {
            user.delete().await()
            runCatching { credentialManager?.clearCredentialState(ClearCredentialStateRequest()) }
            runCatching { auth?.signOut() }
            _accountState.value = ContinuityAccountState(statusMessage = "Account and cloud data deleted")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w("Auth", "Account deletion failed: ${e.message}", e)
            } else {
                Log.w("Auth", "Account deletion failed (${e.javaClass.simpleName})")
            }
            Result.failure(e)
        }
    }

    private fun resolveWebClientId(): String? = runCatching {
        context.getString(R.string.default_web_client_id).takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun syncFromFirebaseAuth(firebaseAuth: FirebaseAuth) {
        val user = firebaseAuth.currentUser
        if (user == null) {
            _accountState.update {
                ContinuityAccountState(isSignedIn = false, isBusy = false)
            }
        } else {
            _accountState.update {
                it.copy(
                    isSignedIn = true,
                    uid = user.uid,
                    displayName = user.displayName.orEmpty().ifBlank { user.email ?: "Playo User" },
                    email = user.email.orEmpty(),
                    photoUrl = user.photoUrl?.toString(),
                    isBusy = false,
                    errorMessage = null
                )
            }
        }
    }
}

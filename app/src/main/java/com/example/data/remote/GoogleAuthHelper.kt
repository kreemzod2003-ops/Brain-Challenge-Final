package com.example.data.remote

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.BuildConfig
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Primary interactive Google Sign-In request using [GetSignInWithGoogleOption].
 * Lists existing Google accounts already added to the Android device in the native
 * account chooser dialog, even when One-Tap "Google Sign-in prompts" are disabled
 * or temporarily suppressed by Play Services cooldown.
 *
 * Strictly contains ONE credential option per [GetCredentialRequest].
 */
internal fun buildSignInWithGoogleRequest(serverClientId: String): GetCredentialRequest {
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = serverClientId)
        .build()
    return GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
}

/**
 * One-Tap Google ID request using [GetGoogleIdOption].
 * Used for silent startup auto sign-in (`filterByAuthorizedAccounts = true`,
 * `autoSelectEnabled = true`) and as a secondary fallback when
 * [GetSignInWithGoogleOption] returns [NoCredentialException].
 *
 * Strictly contains ONE credential option per [GetCredentialRequest].
 */
internal fun buildOneTapGoogleIdRequest(
    serverClientId: String,
    filterByAuthorizedAccounts: Boolean = false,
    autoSelectEnabled: Boolean = false
): GetCredentialRequest {
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(filterByAuthorizedAccounts)
        .setServerClientId(serverClientId)
        .setAutoSelectEnabled(autoSelectEnabled)
        .build()
    return GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
}

internal suspend fun requestGoogleCredentialWithPicker(
    serverClientId: String,
    getCredential: suspend (GetCredentialRequest) -> GetCredentialResponse
): GetCredentialResponse {
    return try {
        getCredential(buildSignInWithGoogleRequest(serverClientId))
    } catch (e: NoCredentialException) {
        Log.w(
            "Auth",
            "GetSignInWithGoogleOption returned NoCredentialException (type=${e.type}): ${e.errorMessage}. Falling back to GetGoogleIdOption.",
            e
        )
        getCredential(
            buildOneTapGoogleIdRequest(
                serverClientId = serverClientId,
                filterByAuthorizedAccounts = false,
                autoSelectEnabled = false
            )
        )
    }
}

private suspend fun signInFirebaseWithGoogleResponse(
    response: GetCredentialResponse
): FirebaseUser? {
    val cred = response.credential
    if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        val authResult = Firebase.auth
            .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
            .await()
        return authResult.user
    }
    throw IllegalStateException("Unexpected credential type: ${cred.type}")
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: (FirebaseUser) -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    val existingUser = Firebase.auth.currentUser
    if (existingUser != null) {
        onAuthSuccess(existingUser)
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id).trim()
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    if (clientId.isBlank()) {
        onUnauthenticated()
        return
    }
    val request = buildOneTapGoogleIdRequest(
        serverClientId = clientId,
        filterByAuthorizedAccounts = true,
        autoSelectEnabled = true
    )

    scope.launch {
        try {
            val response = credentialManager.getCredential(activity, request)
            val user = signInFirebaseWithGoogleResponse(response)
            if (user != null) {
                onAuthSuccess(user)
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: (FirebaseUser) -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
    noEligibleAccountMessage: String = "No Google account is available for sign-in on this device. Make sure you are signed into a Google account in device settings, or tap Retry.",
    unsupportedMessage: String = "Google Sign-In via Credential Manager is unavailable on this device. Please update Google Play services or continue as Guest."
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id).trim()
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing")
        return
    }
    if (clientId.isBlank()) {
        onAuthError("Google Sign-In configuration missing")
        return
    }
    if (BuildConfig.DEBUG) {
        Log.d("Auth", "Launching interactive Google Sign-In for package=${context.packageName}")
    }

    scope.launch {
        try {
            val response = requestGoogleCredentialWithPicker(
                serverClientId = clientId,
                getCredential = { req -> credentialManager.getCredential(activity, req) }
            )
            val user = signInFirebaseWithGoogleResponse(response)
            if (user != null) {
                if (BuildConfig.DEBUG) {
                    Log.d("Auth", "Firebase Google Sign-In succeeded for uid=${user.uid}")
                }
                onAuthSuccess(user)
            } else {
                onAuthError("Google Sign-In returned an empty user")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google account picker cancelled or dismissed (type=${e.type}): ${e.errorMessage}", e)
            onAuthCancelled()
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google accounts available after primary and fallback requests (type=${e.type}): ${e.errorMessage}", e)
            val detail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() } ?: "null"
            onAuthError("NoCredentialException\ntype: ${e.type}\nerrorMessage: $detail")
        } catch (e: GetCredentialUnsupportedException) {
            Log.e("Auth", "Credential Manager unsupported (type=${e.type}): ${e.errorMessage}", e)
            onAuthError(unsupportedMessage)
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.e("Auth", "Credential Manager provider unavailable (type=${e.type}): ${e.errorMessage}", e)
            onAuthError(unsupportedMessage)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GoogleIdTokenParsingException) {
            Log.e("Auth", "Invalid Google ID token response", e)
            onAuthError(e.localizedMessage ?: "Invalid Google account token")
        } catch (e: FirebaseAuthException) {
            Log.e("Auth", "Firebase Auth rejected Google credential (code=${e.errorCode}): ${e.message}", e)
            onAuthError(e.localizedMessage ?: "Google Sign-In failed (${e.errorCode})")
        } catch (e: GetCredentialException) {
            val rawMessage = e.errorMessage?.toString().orEmpty()
            Log.e("Auth", "Credential Manager error (type=${e.type}): $rawMessage", e)
            val friendlyMessage = if (rawMessage.contains("28444") || rawMessage.contains("DEVELOPER_ERROR", ignoreCase = true)) {
                "Google Sign-In configuration mismatch (DEVELOPER_ERROR). Verify package name and SHA-1/SHA-256 fingerprints in Firebase Console."
            } else {
                rawMessage.ifBlank { e.localizedMessage ?: "Google Sign-In failed" }
            }
            onAuthError(friendlyMessage)
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Google Sign-In failed")
        }
    }
}

fun signOutFromGoogle(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

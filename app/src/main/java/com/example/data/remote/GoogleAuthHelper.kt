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
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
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

internal fun buildAccountPickerRequest(serverClientId: String): GetCredentialRequest {
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(false)
        .setServerClientId(serverClientId)
        .setAutoSelectEnabled(false)
        .build()
    return GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
}

internal suspend fun requestGoogleCredentialWithPicker(
    serverClientId: String,
    getCredential: suspend (GetCredentialRequest) -> GetCredentialResponse
): GetCredentialResponse {
    // Strictly one GetGoogleIdOption per GetCredentialRequest.
    // Displays existing Google accounts already on the device in the native
    // Credential Manager bottom-sheet picker without EVER launching
    // GetSignInWithGoogleOption, AccountManager.addAccount(), or Android Settings.
    return getCredential(buildAccountPickerRequest(serverClientId))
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
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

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
    noEligibleAccountMessage: String = "No eligible Google account found for one-tap sign-in on this device.",
    unsupportedMessage: String = "Google Sign-In via Credential Manager is unavailable on this device."
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing")
        return
    }

    scope.launch {
        try {
            val response = requestGoogleCredentialWithPicker(
                serverClientId = clientId,
                getCredential = { req -> credentialManager.getCredential(activity, req) }
            )
            val user = signInFirebaseWithGoogleResponse(response)
            if (user != null) {
                onAuthSuccess(user)
            } else {
                onAuthError("Google Sign-In returned an empty user")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google account picker cancelled or dismissed (type=${e.type}): ${e.errorMessage}", e)
            onAuthCancelled()
        } catch (e: NoCredentialException) {
            // Do NOT fall back to GetSignInWithGoogleOption or AccountManager.addAccount(),
            // because those launch Android's "Add Google Account to Device" email screen.
            Log.w("Auth", "No eligible Google accounts returned by Credential Manager (type=${e.type}): ${e.errorMessage}", e)
            onAuthError(noEligibleAccountMessage)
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
        } catch (e: GetCredentialException) {
            Log.e("Auth", "Credential Manager error (type=${e.type}): ${e.errorMessage}", e)
            onAuthError(e.errorMessage?.toString() ?: e.localizedMessage ?: "Google Sign-In failed")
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

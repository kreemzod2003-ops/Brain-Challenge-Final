package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.ActionCodeSettings
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

sealed interface EmailLinkSendResult {
    data class Sent(val email: String) : EmailLinkSendResult
    data class Error(val errorCode: String, val message: String) : EmailLinkSendResult
}

sealed interface EmailLinkVerifyResult {
    data class Success(val user: FirebaseUser) : EmailLinkVerifyResult
    data class Error(val errorCode: String, val message: String) : EmailLinkVerifyResult
}

object EmailLinkAuthHelper {

    private const val TAG = "EmailLinkAuth"
    private const val EMAIL_LINK_PATH = "/email-signin"

    private val EMAIL_REGEX = Regex(
        "^[A-Za-z0-9._%+\\-]{1,64}@[A-Za-z0-9.\\-]{1,255}\\.[A-Za-z]{2,24}$"
    )

    fun normalizeEmail(raw: String): String = raw.trim().lowercase(java.util.Locale.US)

    fun isValidEmailAddress(raw: String): Boolean {
        val clean = normalizeEmail(raw)
        return clean.length in 5..254 && EMAIL_REGEX.matches(clean)
    }

    fun buildActionCodeSettings(projectId: String, packageName: String): ActionCodeSettings {
        val safeProjectId = projectId.trim()
        require(safeProjectId.isNotBlank()) { "Firebase project_id is missing." }
        return ActionCodeSettings.newBuilder()
            .setUrl("https://$safeProjectId.firebaseapp.com$EMAIL_LINK_PATH")
            .setHandleCodeInApp(true)
            .setAndroidPackageName(packageName, true, null)
            .build()
    }

    fun isSignInEmailLink(rawLink: String, auth: FirebaseAuth? = null): Boolean {
        val clean = rawLink.trim()
        if (clean.isBlank() || !clean.startsWith("https://")) return false
        if (auth == null && (!clean.contains("oobCode=") || !clean.contains("mode=signIn"))) {
            return false
        }
        return try {
            (auth ?: Firebase.auth).isSignInWithEmailLink(clean)
        } catch (_: Exception) {
            false
        }
    }

    fun extractSignInEmailLink(intent: Intent?, auth: FirebaseAuth? = null): String? {
        val data = intent?.data?.toString()?.trim().orEmpty()
        return data.takeIf { isSignInEmailLink(it, auth) }
    }

    suspend fun sendSignInLink(
        context: Context,
        rawEmail: String,
        auth: FirebaseAuth = Firebase.auth
    ): EmailLinkSendResult {
        val email = normalizeEmail(rawEmail)
        if (!isValidEmailAddress(email)) {
            return EmailLinkSendResult.Error(
                errorCode = "INVALID_EMAIL",
                message = "Please enter a valid email address."
            )
        }
        val projectId = try {
            context.getString(R.string.project_id).trim()
        } catch (_: Exception) {
            ""
        }
        if (projectId.isBlank()) {
            return EmailLinkSendResult.Error(
                errorCode = "CONFIG_MISSING",
                message = "Firebase project configuration is missing."
            )
        }
        return try {
            val settings = buildActionCodeSettings(projectId, context.packageName)
            auth.sendSignInLinkToEmail(email, settings).await()
            EmailLinkSendResult.Sent(email)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthException) {
            Log.w(TAG, "sendSignInLinkToEmail failed (code=${e.errorCode}): ${e.message}", e)
            EmailLinkSendResult.Error(
                errorCode = e.errorCode,
                message = e.localizedMessage ?: "Failed to send verification email."
            )
        } catch (e: Exception) {
            Log.e(TAG, "sendSignInLinkToEmail unexpected error", e)
            EmailLinkSendResult.Error(
                errorCode = "NETWORK_OR_UNKNOWN",
                message = e.localizedMessage ?: "Failed to send verification email."
            )
        }
    }

    suspend fun verifyEmailLink(
        rawEmail: String,
        rawLink: String,
        auth: FirebaseAuth = Firebase.auth
    ): EmailLinkVerifyResult {
        val email = normalizeEmail(rawEmail)
        if (!isValidEmailAddress(email)) {
            return EmailLinkVerifyResult.Error(
                errorCode = "INVALID_EMAIL",
                message = "Please enter a valid email address."
            )
        }
        val link = rawLink.trim()
        if (!isSignInEmailLink(link, auth)) {
            return EmailLinkVerifyResult.Error(
                errorCode = "INVALID_LINK",
                message = "That is not a valid Firebase sign-in verification link."
            )
        }
        return try {
            val result = auth.signInWithEmailLink(email, link).await()
            val user = result.user ?: return EmailLinkVerifyResult.Error(
                errorCode = "EMPTY_USER",
                message = "Verification completed without a Firebase user."
            )
            // Refresh token/profile state so email_verified claim is authoritative
            try {
                user.reload().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep existing user snapshot if reload fails transiently
            }
            try {
                user.getIdToken(true).await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep existing token snapshot if forced refresh fails transiently
            }
            val verifiedUser = auth.currentUser ?: user
            if (!verifiedUser.isEmailVerified) {
                auth.signOut()
                return EmailLinkVerifyResult.Error(
                    errorCode = "EMAIL_NOT_VERIFIED",
                    message = "Email address is not verified."
                )
            }
            EmailLinkVerifyResult.Success(verifiedUser)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthException) {
            Log.w(TAG, "signInWithEmailLink failed (code=${e.errorCode}): ${e.message}", e)
            EmailLinkVerifyResult.Error(
                errorCode = e.errorCode,
                message = e.localizedMessage ?: "Email verification failed."
            )
        } catch (e: Exception) {
            Log.e(TAG, "signInWithEmailLink unexpected error", e)
            EmailLinkVerifyResult.Error(
                errorCode = "NETWORK_OR_UNKNOWN",
                message = e.localizedMessage ?: "Email verification failed."
            )
        }
    }
}

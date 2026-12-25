package com.example

import android.os.Bundle
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.data.remote.buildOneTapGoogleIdRequest
import com.example.data.remote.buildSignInWithGoogleRequest
import com.example.data.remote.requestGoogleCredentialWithPicker
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleAuthHelperTest {

    private val testClientId = "test-web-client-id"

    private fun fakeGoogleResponse(): GetCredentialResponse {
        val bundle = Bundle().apply {
            putString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID", "user@example.com")
            putString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID_TOKEN", "fake.jwt.token")
        }
        return GetCredentialResponse(
            CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, bundle)
        )
    }

    @Test
    fun signInWithGoogleRequestUsesSingleGetSignInWithGoogleOption() {
        val request = buildSignInWithGoogleRequest(testClientId)
        assertEquals(1, request.credentialOptions.size)
        val option = request.credentialOptions.first()
        assertTrue(option is GetSignInWithGoogleOption)
        option as GetSignInWithGoogleOption
        assertEquals(testClientId, option.serverClientId)
    }

    @Test
    fun oneTapGoogleIdRequestUsesSingleGetGoogleIdOption() {
        val request = buildOneTapGoogleIdRequest(
            serverClientId = testClientId,
            filterByAuthorizedAccounts = false,
            autoSelectEnabled = false
        )
        assertEquals(1, request.credentialOptions.size)
        val option = request.credentialOptions.first()
        assertTrue(option is GetGoogleIdOption)
        option as GetGoogleIdOption
        assertFalse(option.filterByAuthorizedAccounts)
        assertFalse(option.autoSelectEnabled)
        assertEquals(testClientId, option.serverClientId)
    }

    @Test
    fun pickerUsesSignInWithGoogleOptionFirstAndReturnsSelectedCredential() = runTest {
        val captured = mutableListOf<GetCredentialRequest>()
        val expected = fakeGoogleResponse()

        val result = requestGoogleCredentialWithPicker(testClientId) { req ->
            captured.add(req)
            expected
        }

        assertEquals(expected, result)
        assertEquals(1, captured.size)
        assertEquals(1, captured.first().credentialOptions.size)
        assertTrue(captured.first().credentialOptions.first() is GetSignInWithGoogleOption)
    }

    @Test
    fun pickerFallsBackToSeparateOneTapGoogleIdRequestOnNoCredentialException() = runTest {
        val captured = mutableListOf<GetCredentialRequest>()
        val expected = fakeGoogleResponse()

        val result = requestGoogleCredentialWithPicker(testClientId) { req ->
            captured.add(req)
            if (captured.size == 1) {
                throw NoCredentialException("No account from primary chooser")
            }
            expected
        }

        assertEquals(expected, result)
        assertEquals(2, captured.size)
        assertEquals(1, captured[0].credentialOptions.size)
        assertTrue(captured[0].credentialOptions.first() is GetSignInWithGoogleOption)
        assertEquals(1, captured[1].credentialOptions.size)
        val fallbackOption = captured[1].credentialOptions.first() as GetGoogleIdOption
        assertFalse(fallbackOption.filterByAuthorizedAccounts)
        assertFalse(fallbackOption.autoSelectEnabled)
        assertEquals(testClientId, fallbackOption.serverClientId)
    }

    @Test
    fun pickerSurfacesNoCredentialExceptionWhenBothRequestsFail() = runTest {
        var calls = 0
        try {
            requestGoogleCredentialWithPicker(testClientId) {
                calls++
                throw NoCredentialException("No Google accounts available")
            }
            fail("Expected NoCredentialException")
        } catch (_: NoCredentialException) {
            assertEquals(2, calls)
        }
    }

    @Test
    fun pickerDoesNotRetryOnCancellation() = runTest {
        var calls = 0
        try {
            requestGoogleCredentialWithPicker(testClientId) {
                calls++
                throw GetCredentialCancellationException("User dismissed picker")
            }
            fail("Expected GetCredentialCancellationException")
        } catch (_: GetCredentialCancellationException) {
            assertEquals(1, calls)
        }
    }
}

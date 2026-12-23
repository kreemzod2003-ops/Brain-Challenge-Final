package com.example

import android.os.Bundle
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.data.remote.buildAccountPickerRequest
import com.example.data.remote.requestGoogleCredentialWithPicker
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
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
    fun accountPickerRequestShowsAllDeviceAccountsWithSingleOption() {
        val request = buildAccountPickerRequest(testClientId)
        assertEquals(1, request.credentialOptions.size)
        val option = request.credentialOptions.first()
        assertTrue(option is GetGoogleIdOption)
        option as GetGoogleIdOption
        assertFalse(option.filterByAuthorizedAccounts)
        assertFalse(option.autoSelectEnabled)
        assertEquals(testClientId, option.serverClientId)
    }

    @Test
    fun pickerUsesGoogleIdOptionOnlyAndReturnsSelectedCredential() = runTest {
        val captured = mutableListOf<GetCredentialRequest>()
        val expected = fakeGoogleResponse()

        val result = requestGoogleCredentialWithPicker(testClientId) { req ->
            captured.add(req)
            expected
        }

        assertEquals(expected, result)
        assertEquals(1, captured.size)
        assertTrue(captured.first().credentialOptions.first() is GetGoogleIdOption)
    }

    @Test
    fun pickerDoesNotFallbackToAddAccountFlowOnNoCredentialException() = runTest {
        var calls = 0
        try {
            requestGoogleCredentialWithPicker(testClientId) {
                calls++
                throw NoCredentialException("No eligible Google accounts")
            }
            fail("Expected NoCredentialException")
        } catch (_: NoCredentialException) {
            assertEquals(1, calls)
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

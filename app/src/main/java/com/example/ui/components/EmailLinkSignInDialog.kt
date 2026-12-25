package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.remote.EmailLinkAuthHelper
import com.example.data.remote.EmailLinkSendResult
import com.example.data.remote.EmailLinkVerifyResult
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonWrong
import com.example.ui.theme.CyanLogic
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldCorrect
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun EmailLinkSignInDialog(
    initialEmail: String,
    initialVerificationLink: String?,
    onSavePendingEmail: (String) -> Unit,
    onVerified: (FirebaseUser) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var emailInput by remember(initialEmail) { mutableStateOf(initialEmail) }
    var sentToEmail by remember(initialEmail, initialVerificationLink) {
        mutableStateOf(
            if (initialEmail.isNotBlank() && !initialVerificationLink.isNullOrBlank()) initialEmail
            else if (initialEmail.isNotBlank()) initialEmail
            else ""
        )
    }
    var linkInput by remember(initialVerificationLink) {
        mutableStateOf(initialVerificationLink.orEmpty())
    }
    var linkSentStep by remember(initialEmail, initialVerificationLink) {
        mutableStateOf(initialEmail.isNotBlank() || !initialVerificationLink.isNullOrBlank())
    }
    var isSending by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var resendCooldownSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(resendCooldownSeconds) {
        if (resendCooldownSeconds > 0) {
            delay(1000L)
            resendCooldownSeconds -= 1
        }
    }

    fun mapSendError(code: String, fallback: String): String = when (code) {
        "INVALID_EMAIL", "ERROR_INVALID_EMAIL" -> strings.invalidEmailError
        "ERROR_OPERATION_NOT_ALLOWED", "ERROR_ADMIN_RESTRICTED_OPERATION" ->
            strings.emailVerifyProviderDisabledError
        "ERROR_TOO_MANY_REQUESTS" -> strings.emailVerifyTooManyRequestsError
        "ERROR_UNAUTHORIZED_DOMAIN" -> strings.emailVerifyProviderDisabledError
        else -> fallback.ifBlank { strings.emailVerifyGenericError }
    }

    fun mapVerifyError(code: String, fallback: String): String = when (code) {
        "INVALID_EMAIL", "ERROR_INVALID_EMAIL" -> strings.invalidEmailError
        "INVALID_LINK", "ERROR_INVALID_ACTION_CODE", "ERROR_EXPIRED_ACTION_CODE" ->
            strings.emailVerifyInvalidLinkError
        "EMAIL_NOT_VERIFIED" -> strings.emailVerifyNotVerifiedError
        "ERROR_OPERATION_NOT_ALLOWED" -> strings.emailVerifyProviderDisabledError
        "ERROR_TOO_MANY_REQUESTS" -> strings.emailVerifyTooManyRequestsError
        else -> fallback.ifBlank { strings.emailVerifyGenericError }
    }

    fun sendLink(targetEmail: String) {
        if (isSending || isVerifying) return
        val normalized = EmailLinkAuthHelper.normalizeEmail(targetEmail)
        if (!EmailLinkAuthHelper.isValidEmailAddress(normalized)) {
            errorMessage = strings.invalidEmailError
            return
        }
        errorMessage = null
        isSending = true
        scope.launch {
            when (val result = EmailLinkAuthHelper.sendSignInLink(context, normalized)) {
                is EmailLinkSendResult.Sent -> {
                    isSending = false
                    sentToEmail = result.email
                    emailInput = result.email
                    onSavePendingEmail(result.email)
                    linkSentStep = true
                    resendCooldownSeconds = 60
                }
                is EmailLinkSendResult.Error -> {
                    isSending = false
                    errorMessage = mapSendError(result.errorCode, result.message)
                }
            }
        }
    }

    fun verifyLink() {
        if (isSending || isVerifying) return
        val targetEmail = EmailLinkAuthHelper.normalizeEmail(
            sentToEmail.ifBlank { emailInput }
        )
        if (!EmailLinkAuthHelper.isValidEmailAddress(targetEmail)) {
            errorMessage = strings.invalidEmailError
            return
        }
        if (linkInput.isBlank()) {
            errorMessage = strings.emailVerifyInvalidLinkError
            return
        }
        errorMessage = null
        isVerifying = true
        scope.launch {
            when (val result = EmailLinkAuthHelper.verifyEmailLink(targetEmail, linkInput)) {
                is EmailLinkVerifyResult.Success -> {
                    isVerifying = false
                    onVerified(result.user)
                }
                is EmailLinkVerifyResult.Error -> {
                    isVerifying = false
                    errorMessage = mapVerifyError(result.errorCode, result.message)
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isSending && !isVerifying) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ElevatedSlate,
            border = BorderStroke(1.2.dp, CyanLogic.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (linkSentStep) Icons.Rounded.MarkEmailRead else Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = if (linkSentStep) EmeraldCorrect else CyanLogic,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (linkSentStep) strings.emailVerifyStepSentTitle else strings.emailVerifyDialogTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = StarlightWhite,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSending && !isVerifying,
                        modifier = Modifier.testTag("email_verify_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.emailVerifyCloseButton,
                            tint = MistSilver
                        )
                    }
                }

                if (!linkSentStep) {
                    Text(
                        text = strings.emailVerifyDialogSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistSilver
                    )

                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = {
                            emailInput = it
                            if (errorMessage != null) errorMessage = null
                        },
                        label = { Text(strings.emailAddressLabel) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.AlternateEmail,
                                contentDescription = null,
                                tint = CyanLogic
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanLogic,
                            unfocusedBorderColor = SlateBorder,
                            focusedTextColor = StarlightWhite,
                            unfocusedTextColor = StarlightWhite,
                            focusedLabelColor = CyanLogic,
                            unfocusedLabelColor = MistSilver,
                            focusedContainerColor = MidnightSurface,
                            unfocusedContainerColor = MidnightSurface
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("leaderboard_email_input")
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MidnightSurface.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.emailVerifyGuestLinkNote,
                            style = MaterialTheme.typography.labelMedium,
                            color = MistSilver,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    if (errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CrimsonContainer,
                            border = BorderStroke(1.dp, CrimsonWrong.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = CrimsonWrong,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { sendLink(emailInput) },
                        enabled = !isSending,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmberOrange,
                            contentColor = ObsidianVoid
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("leaderboard_email_send_button")
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(
                                color = ObsidianVoid,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(strings.emailVerifySendingLabel, fontWeight = FontWeight.Bold)
                        } else {
                            Text(strings.emailVerifySendButton, fontWeight = FontWeight.Bold)
                        }
                    }

                    Text(
                        text = strings.emailVerifyLinkHintNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MistSilver.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EmeraldContainer.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, EmeraldCorrect.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldCorrect,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = strings.emailVerifyStepSentBody(
                                    sentToEmail.ifBlank { emailInput }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = StarlightWhite
                            )
                        }
                    }

                    if (sentToEmail.isBlank()) {
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = {
                                emailInput = it
                                if (errorMessage != null) errorMessage = null
                            },
                            label = { Text(strings.emailAddressLabel) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanLogic,
                                unfocusedBorderColor = SlateBorder,
                                focusedTextColor = StarlightWhite,
                                unfocusedTextColor = StarlightWhite,
                                focusedLabelColor = CyanLogic,
                                unfocusedLabelColor = MistSilver,
                                focusedContainerColor = MidnightSurface,
                                unfocusedContainerColor = MidnightSurface
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("leaderboard_email_confirm_input")
                        )
                    }

                    OutlinedTextField(
                        value = linkInput,
                        onValueChange = {
                            linkInput = it
                            if (errorMessage != null) errorMessage = null
                        },
                        label = { Text(strings.emailVerifyPasteLinkLabel) },
                        placeholder = { Text(strings.emailVerifyPasteLinkHint) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MoltenGold
                            )
                        },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MoltenGold,
                            unfocusedBorderColor = SlateBorder,
                            focusedTextColor = StarlightWhite,
                            unfocusedTextColor = StarlightWhite,
                            focusedLabelColor = MoltenGold,
                            unfocusedLabelColor = MistSilver,
                            focusedContainerColor = MidnightSurface,
                            unfocusedContainerColor = MidnightSurface
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("leaderboard_email_link_input")
                    )

                    if (errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CrimsonContainer,
                            border = BorderStroke(1.dp, CrimsonWrong.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = CrimsonWrong,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { verifyLink() },
                        enabled = !isVerifying && !isSending,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldCorrect,
                            contentColor = ObsidianVoid
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("leaderboard_email_verify_button")
                    ) {
                        if (isVerifying) {
                            CircularProgressIndicator(
                                color = ObsidianVoid,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(strings.emailVerifyVerifyingLabel, fontWeight = FontWeight.Bold)
                        } else {
                            Text(strings.emailVerifyConfirmButton, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(
                            onClick = {
                                linkSentStep = false
                                errorMessage = null
                            },
                            enabled = !isVerifying && !isSending,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("leaderboard_email_change_button")
                        ) {
                            Text(strings.emailVerifyChangeEmailButton, color = MistSilver)
                        }
                        TextButton(
                            onClick = { sendLink(sentToEmail.ifBlank { emailInput }) },
                            enabled = !isVerifying && !isSending && resendCooldownSeconds == 0,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("leaderboard_email_resend_button")
                        ) {
                            Text(
                                text = if (resendCooldownSeconds > 0) {
                                    strings.emailVerifyResendCooldown(resendCooldownSeconds)
                                } else {
                                    strings.emailVerifyResendButton
                                },
                                color = if (resendCooldownSeconds > 0) MistSilver.copy(alpha = 0.6f) else CyanLogic,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                }
            }
        }
    }
}

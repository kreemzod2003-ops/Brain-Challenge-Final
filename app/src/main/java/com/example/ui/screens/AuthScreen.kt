package com.example.ui.screens

import android.util.Patterns
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.credentials.CredentialManager
import com.example.data.local.PlayerProfileEntity
import com.example.data.remote.onGoogleSignInClicked
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.GlowActionButton
import com.example.ui.components.GlowingBrainEmblem
import com.example.ui.components.GoogleGLogo
import com.example.ui.components.LanguageToggleButton
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.ObsidianSecondaryButton
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonWrong
import com.example.ui.theme.CyanLogic
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite
import com.google.firebase.auth.FirebaseUser

@Composable
fun AuthScreen(
    existingProfiles: List<PlayerProfileEntity>,
    hapticsEnabled: Boolean,
    onGoogleSignInSuccess: (FirebaseUser) -> Unit,
    onGuestLogin: () -> Unit,
    onEmailLogin: (displayName: String, email: String) -> Unit,
    onSelectProfile: (String) -> Unit,
    onToggleLanguage: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showEmailForm by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var googleError by remember { mutableStateOf<String?>(null) }
    var isGoogleLoading by remember { mutableStateOf(false) }

    ObsidianBackdrop {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 18.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LanguageToggleButton(
                        hapticsEnabled = hapticsEnabled,
                        onToggle = onToggleLanguage,
                        testTag = "auth_language_toggle"
                    )
                }

                GlowingBrainEmblem(size = 104.dp)

                Spacer(Modifier.height(10.dp))

                Text(
                    text = strings.appName,
                    style = MaterialTheme.typography.displayMedium,
                    color = StarlightWhite,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = strings.taglineMystery,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MistSilver,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(24.dp))

                val startGoogleSignIn = {
                    if (!isGoogleLoading) {
                        googleError = null
                        isGoogleLoading = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = { user ->
                                isGoogleLoading = false
                                onGoogleSignInSuccess(user)
                            },
                            onAuthError = { msg ->
                                isGoogleLoading = false
                                googleError = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isGoogleLoading = false
                            },
                            noEligibleAccountMessage = strings.googleNoEligibleAccountError,
                            unsupportedMessage = strings.googleSignInUnsupportedError
                        )
                    }
                }

                // Google Sign-In Glass Card
                GlassSurfaceCard(
                    cornerRadius = 20.dp,
                    borderColor = CyanLogic.copy(alpha = 0.6f),
                    glowAccent = CyanLogic,
                    onClick = if (isGoogleLoading) null else startGoogleSignIn,
                    testTag = "google_login_button",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 15.dp)
                    ) {
                        if (isGoogleLoading) {
                            CircularProgressIndicator(
                                color = CyanLogic,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = StarlightWhite.copy(alpha = 0.95f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    GoogleGLogo(size = 22.dp)
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isGoogleLoading) strings.googleSigningInLabel else strings.googleSignInButton,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = StarlightWhite
                            )
                            Text(
                                text = strings.googleSignInSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistSilver
                            )
                        }
                    }
                }

                if (googleError != null) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CrimsonContainer,
                        border = BorderStroke(1.dp, CrimsonWrong.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = googleError!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CrimsonWrong
                            )
                            Row(
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TextButton(
                                    onClick = startGoogleSignIn,
                                    enabled = !isGoogleLoading,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("auth_google_retry_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = StarlightWhite,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = strings.googleSignInRetryButton,
                                        color = StarlightWhite,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                GlowActionButton(
                    text = strings.guestLoginButton,
                    subtitle = strings.guestLoginSubtitle,
                    icon = Icons.Rounded.PlayArrow,
                    hapticsEnabled = hapticsEnabled,
                    onClick = onGuestLogin,
                    testTag = "guest_login_button"
                )

                Spacer(Modifier.height(14.dp))

                ObsidianSecondaryButton(
                    text = strings.emailLoginButton,
                    subtitle = strings.emailLoginSubtitle,
                    icon = Icons.Rounded.AlternateEmail,
                    accentColor = MoltenGold,
                    hapticsEnabled = hapticsEnabled,
                    onClick = { showEmailForm = !showEmailForm },
                    testTag = "toggle_email_login_button"
                )

                AnimatedVisibility(visible = showEmailForm) {
                    GlassSurfaceCard(
                        cornerRadius = 22.dp,
                        borderColor = SlateBorder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = strings.localEmailProfileTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = StarlightWhite
                            )
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = {
                                    displayName = it
                                    errorMessage = null
                                },
                                label = { Text(strings.playerNameLabel) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Person, contentDescription = null)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = EmberOrange,
                                    unfocusedBorderColor = SlateBorder,
                                    focusedTextColor = StarlightWhite,
                                    unfocusedTextColor = StarlightWhite
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("email_name_input")
                            )
                            OutlinedTextField(
                                value = email,
                                onValueChange = {
                                    email = it
                                    errorMessage = null
                                },
                                label = { Text(strings.emailAddressLabel) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.AlternateEmail, contentDescription = null)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Done
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = EmberOrange,
                                    unfocusedBorderColor = SlateBorder,
                                    focusedTextColor = StarlightWhite,
                                    unfocusedTextColor = StarlightWhite
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("email_address_input")
                            )
                            if (errorMessage != null) {
                                Text(
                                    text = errorMessage!!,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CrimsonWrong
                                )
                            }
                            GlowActionButton(
                                text = strings.enterVaultButton,
                                hapticsEnabled = hapticsEnabled,
                                onClick = {
                                    val trimmedEmail = email.trim()
                                    if (trimmedEmail.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
                                        errorMessage = strings.invalidEmailError
                                    } else {
                                        onEmailLogin(displayName, trimmedEmail)
                                    }
                                },
                                testTag = "submit_email_login_button"
                            )
                        }
                    }
                }

                if (existingProfiles.isNotEmpty()) {
                    Spacer(Modifier.height(22.dp))
                    Text(
                        text = strings.savedChallengersTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = MistSilver,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        existingProfiles.forEach { profile ->
                            GlassSurfaceCard(
                                cornerRadius = 16.dp,
                                borderColor = SlateBorder,
                                onClick = { onSelectProfile(profile.playerId) },
                                testTag = "saved_profile_${profile.playerId}",
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = if (profile.isGoogleAccount) Icons.Rounded.CloudDone else Icons.Rounded.SwitchAccount,
                                        contentDescription = null,
                                        tint = if (profile.isGoogleAccount) CyanLogic else EmberOrange
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (profile.isGuest) strings.guestDefaultName else profile.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = StarlightWhite
                                        )
                                        Text(
                                            text = profile.email ?: strings.guestProfileLabel,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MistSilver
                                        )
                                    }
                                    Text(
                                        text = "${profile.highestRoundScore}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MoltenGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MidnightSurface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MistSilver,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = strings.authLocalNotice,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MistSilver
                        )
                    }
                }
            }
        }
    }
}

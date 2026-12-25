package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.remote.onGoogleSignInClicked
import com.example.model.AppLanguage
import com.google.firebase.auth.FirebaseUser
import com.example.ui.AppOverviewState
import com.example.ui.components.BrainTopBar
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.GoogleGLogo
import com.example.ui.components.LocalGameHaptics
import com.example.ui.components.LocalGameSound
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CrimsonWrong
import com.example.ui.theme.CyanLogic
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite

@Composable
fun SettingsScreen(
    overview: AppOverviewState,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onChangeSoundVolume: (Float) -> Unit,
    onToggleMusic: (Boolean) -> Unit,
    onChangeMusicVolume: (Float) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onSelectTimerSeconds: (Int) -> Unit,
    onSwitchProfile: () -> Unit,
    onGoogleSignInSuccess: (FirebaseUser) -> Unit,
    onSignOut: () -> Unit,
    onResetProgress: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var isGoogleLoading by remember { mutableStateOf(false) }
    var googleError by remember { mutableStateOf<String?>(null) }
    val settings = overview.settings
    val profile = overview.activeProfile
    val isGoogle = profile?.isGoogleAccount == true

    ObsidianBackdrop {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottomPadding)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxSize()
            ) {
                BrainTopBar(
                    title = strings.settingsTitle,
                    onBack = onBack,
                    trailing = {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = MistSilver,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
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

                    // Google Account Card — opens native Credential Manager account chooser directly
                    GlassSurfaceCard(
                        cornerRadius = 20.dp,
                        borderColor = if (isGoogle) CyanLogic.copy(alpha = 0.55f) else EmberOrange.copy(alpha = 0.45f),
                        glowAccent = if (isGoogle) CyanLogic else EmberOrange,
                        onClick = if (isGoogleLoading) null else startGoogleSignIn,
                        testTag = "settings_google_account_card",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 16.dp)
                            ) {
                                if (isGoogleLoading) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = CyanLogic,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = StarlightWhite.copy(alpha = 0.95f),
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            GoogleGLogo(size = 24.dp)
                                        }
                                    }
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when {
                                            isGoogleLoading -> strings.googleSigningInLabel
                                            isGoogle -> strings.signedInWithGoogleTitle
                                            else -> strings.connectGoogleTitle
                                        },
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = StarlightWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isGoogle) {
                                            profile.email ?: profile.displayName.ifBlank { strings.googleSyncBadge }
                                        } else {
                                            strings.connectGoogleSubtitle
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MistSilver,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MistSilver
                                )
                            }
                            if (googleError != null) {
                                Column(
                                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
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
                                                .testTag("settings_google_retry_button")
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
                    }

                    // Language, Sound, Volume, Haptics & Timer Glass Card
                    GlassSurfaceCard(
                        cornerRadius = 20.dp,
                        borderColor = SlateBorder,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = null,
                                    tint = MistSilver
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = strings.languageSectionTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StarlightWhite,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                AppLanguage.entries.forEach { lang ->
                                    val selected = settings.language == lang
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectLanguage(lang) },
                                        label = {
                                            Text(
                                                text = if (lang == AppLanguage.ARABIC) {
                                                    strings.arabicOptionLabel
                                                } else {
                                                    strings.englishOptionLabel
                                                },
                                                textAlign = TextAlign.Center,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmberOrange,
                                            selectedLabelColor = ObsidianVoid,
                                            containerColor = ElevatedSlate,
                                            labelColor = StarlightWhite
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("settings_lang_${lang.code}")
                                    )
                                }
                            }

                            HorizontalDivider(color = SlateBorder.copy(alpha = 0.6f))

                            SettingSwitchRow(
                                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                title = strings.soundTitle,
                                subtitle = strings.soundSubtitle,
                                checked = settings.soundEnabled,
                                onCheckedChange = onToggleSound,
                                testTag = "settings_sound_switch"
                            )

                            // Interactive Sound Effects Volume Slider
                            VolumeSliderRow(
                                icon = Icons.Rounded.GraphicEq,
                                title = strings.volumeTitle,
                                value = settings.soundVolume,
                                enabled = settings.soundEnabled,
                                onValueChange = onChangeSoundVolume,
                                testTag = "settings_volume_slider"
                            )

                            HorizontalDivider(color = SlateBorder.copy(alpha = 0.6f))

                            SettingSwitchRow(
                                icon = Icons.Rounded.MusicNote,
                                title = strings.musicTitle,
                                subtitle = strings.musicSubtitle,
                                checked = settings.musicEnabled,
                                onCheckedChange = onToggleMusic,
                                testTag = "settings_music_switch"
                            )

                            // Interactive Background Music Volume Slider
                            VolumeSliderRow(
                                icon = Icons.Rounded.MusicNote,
                                title = strings.musicVolumeTitle,
                                value = settings.musicVolume,
                                enabled = settings.musicEnabled,
                                onValueChange = onChangeMusicVolume,
                                testTag = "settings_music_volume_slider"
                            )

                            HorizontalDivider(color = SlateBorder.copy(alpha = 0.6f))

                            SettingSwitchRow(
                                icon = Icons.Rounded.Vibration,
                                title = strings.hapticsTitle,
                                subtitle = strings.hapticsSubtitle,
                                checked = settings.hapticsEnabled,
                                onCheckedChange = onToggleHaptics,
                                testTag = "settings_haptics_switch"
                            )

                            HorizontalDivider(color = SlateBorder.copy(alpha = 0.6f))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = EmberOrange
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = strings.timerTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = StarlightWhite
                                    )
                                    Text(
                                        text = strings.timerSubtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MistSilver
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                listOf(15, 25, 35).forEach { sec ->
                                    val selected = settings.timerSeconds == sec
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectTimerSeconds(sec) },
                                        label = {
                                            Text(
                                                text = strings.secondsUnit(sec),
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmberOrange,
                                            selectedLabelColor = ObsidianVoid,
                                            containerColor = ElevatedSlate,
                                            labelColor = StarlightWhite
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("settings_timer_$sec")
                                    )
                                }
                            }
                        }
                    }

                    // Account Actions & Data Glass Card
                    GlassSurfaceCard(
                        cornerRadius = 20.dp,
                        borderColor = SlateBorder,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsActionRow(
                                icon = Icons.Rounded.SwitchAccount,
                                iconTint = MoltenGold,
                                title = strings.switchAccountButton,
                                onClick = onSwitchProfile,
                                testTag = "settings_switch_account"
                            )
                            HorizontalDivider(
                                color = SlateBorder.copy(alpha = 0.6f),
                                modifier = Modifier.padding(horizontal = 18.dp)
                            )
                            SettingsActionRow(
                                icon = Icons.AutoMirrored.Rounded.Logout,
                                iconTint = MistSilver,
                                title = strings.signOutButton,
                                onClick = onSignOut,
                                testTag = "settings_sign_out"
                            )
                            HorizontalDivider(
                                color = SlateBorder.copy(alpha = 0.6f),
                                modifier = Modifier.padding(horizontal = 18.dp)
                            )
                            SettingsActionRow(
                                icon = Icons.Rounded.DeleteForever,
                                iconTint = CrimsonWrong,
                                title = strings.resetProgressButton,
                                titleColor = CrimsonWrong,
                                onClick = { showResetDialog = true },
                                testTag = "settings_reset_progress"
                            )
                            HorizontalDivider(
                                color = SlateBorder.copy(alpha = 0.6f),
                                modifier = Modifier.padding(horizontal = 18.dp)
                            )
                            SettingsActionRow(
                                icon = Icons.Rounded.Info,
                                iconTint = CyanLogic,
                                title = strings.aboutAppTitle,
                                onClick = { showAboutDialog = true },
                                testTag = "settings_about_app"
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = ElevatedSlate,
            titleContentColor = StarlightWhite,
            textContentColor = MistSilver,
            title = { Text(strings.resetDialogTitle) },
            text = { Text(strings.resetDialogBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        onResetProgress()
                    }
                ) {
                    Text(strings.resetConfirm, color = CrimsonWrong)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(strings.cancelAction, color = StarlightWhite)
                }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = ElevatedSlate,
            titleContentColor = StarlightWhite,
            textContentColor = MistSilver,
            title = { Text(strings.aboutAppTitle) },
            text = { Text(strings.aboutAppBody(overview.totalQuestions)) },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text(strings.closeAction, color = MoltenGold)
                }
            }
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    titleColor: Color = StarlightWhite,
    onClick: () -> Unit,
    testTag: String
) {
    val gameSound = LocalGameSound.current
    val gameHaptics = LocalGameHaptics.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable {
                gameSound.playMenuNav()
                gameHaptics.vibrateMenuNav()
                onClick()
            }
            .padding(horizontal = 18.dp, vertical = 15.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = titleColor,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MistSilver
        )
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = EmberOrange
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = StarlightWhite
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MistSilver
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = StarlightWhite,
                checkedTrackColor = EmberOrange,
                uncheckedThumbColor = MistSilver,
                uncheckedTrackColor = ElevatedSlate
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun VolumeSliderRow(
    icon: ImageVector,
    title: String,
    value: Float,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) EmberOrange else MistSilver.copy(alpha = 0.5f)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) StarlightWhite else MistSilver,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${(value * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) MoltenGold else MistSilver.copy(alpha = 0.5f)
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = StarlightWhite,
                activeTrackColor = EmberOrange,
                inactiveTrackColor = ElevatedSlate
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

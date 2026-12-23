package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.CountryCatalog
import com.example.model.NameChangeResult
import com.example.model.NameValidationResult
import com.example.model.PlayerNameValidator
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CrimsonWrong
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldCorrect
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StarlightWhite

@Composable
fun FirstTimeProfileSetupDialog(
    initialName: String,
    initialCountryCode: String?,
    isSubmitting: Boolean,
    errorResult: NameChangeResult?,
    customError: String?,
    onSave: (name: String, countryCode: String) -> Unit
) {
    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current.profileCustomization
    var nameInput by remember(initialName) { mutableStateOf(initialName) }
    var selectedCountryCode by remember(initialCountryCode) { mutableStateOf(initialCountryCode) }
    var showCountryPicker by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val selectedCountry = remember(selectedCountryCode) {
        CountryCatalog.findByCode(selectedCountryCode)
    }

    val errorMessage = localError ?: customError ?: when (errorResult) {
        is NameChangeResult.InvalidName -> when (errorResult.reason) {
            NameValidationResult.TooShort -> strings.nameTooShortError
            NameValidationResult.TooLong -> strings.nameTooLongError
            NameValidationResult.InvalidCharacters -> strings.nameInvalidCharsError
            NameValidationResult.Inappropriate -> strings.nameInappropriateError
            is NameValidationResult.Valid -> null
        }
        NameChangeResult.NameTaken -> strings.nameTakenError
        NameChangeResult.SameName -> strings.nameSameError
        is NameChangeResult.InsufficientCoins -> strings.nameInsufficientCoinsError(
            (errorResult.requiredCoins - errorResult.currentCoins).coerceAtLeast(0L),
            errorResult.requiredCoins
        )
        is NameChangeResult.Error -> errorResult.message
        else -> null
    }

    Dialog(
        onDismissRequest = { /* Required first-time profile setup */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("first_time_setup_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MidnightSurface,
            border = BorderStroke(1.2.dp, MoltenGold.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MoltenGold.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MoltenGold,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.firstTimeTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = StarlightWhite
                        )
                        Text(
                            text = strings.firstTimeFreeBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = EmeraldCorrect
                        )
                    }
                }

                Text(
                    text = strings.firstTimeSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MistSilver
                )

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it.take(PlayerNameValidator.MAX_NAME_LENGTH)
                        localError = null
                    },
                    label = { Text(LocalAppStrings.current.playerNameLabel) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MoltenGold
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MoltenGold,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                        focusedContainerColor = ObsidianVoid.copy(alpha = 0.6f),
                        unfocusedContainerColor = ObsidianVoid.copy(alpha = 0.45f),
                        focusedTextColor = StarlightWhite,
                        unfocusedTextColor = StarlightWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("first_time_name_input")
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedSlate,
                    border = BorderStroke(
                        1.dp,
                        if (selectedCountry != null) MoltenGold.copy(alpha = 0.45f)
                        else Color.White.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { showCountryPicker = true }
                        .testTag("first_time_country_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedCountry != null) {
                            Text(text = selectedCountry.flagEmoji, fontSize = 22.sp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = selectedCountry.localizedName(language),
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = StarlightWhite,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MoltenGold,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = strings.selectCountryButton,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MistSilver,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MistSilver
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = CrimsonWrong,
                        modifier = Modifier.testTag("first_time_error_text")
                    )
                }

                Button(
                    onClick = {
                        val code = selectedCountryCode
                        if (code.isNullOrBlank()) {
                            localError = strings.firstTimeSelectCountryError
                            return@Button
                        }
                        localError = null
                        onSave(nameInput, code)
                    },
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MoltenGold,
                        contentColor = ObsidianVoid
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("first_time_save_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = ObsidianVoid
                        )
                    } else {
                        Text(
                            text = strings.firstTimeSaveButton,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }

    if (showCountryPicker) {
        CountryPickerDialog(
            selectedCountryCode = selectedCountryCode,
            onSelect = { country ->
                selectedCountryCode = country.code
                localError = null
                showCountryPicker = false
            },
            onDismiss = { showCountryPicker = false }
        )
    }
}

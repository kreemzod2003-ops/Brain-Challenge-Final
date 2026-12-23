package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.ui.localization.AppStrings
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings

private val BrainDarkColorScheme = darkColorScheme(
    primary = EmberOrange,
    onPrimary = ObsidianVoid,
    primaryContainer = EmberContainer,
    onPrimaryContainer = MoltenGold,
    secondary = MoltenGold,
    onSecondary = ObsidianVoid,
    secondaryContainer = SurfaceHighlight,
    onSecondaryContainer = StarlightWhite,
    tertiary = CyanLogic,
    onTertiary = ObsidianVoid,
    tertiaryContainer = ElevatedSlate,
    onTertiaryContainer = CyanLogic,
    background = ObsidianVoid,
    onBackground = StarlightWhite,
    surface = MidnightSurface,
    onSurface = StarlightWhite,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = MistSilver,
    outline = SlateBorder,
    outlineVariant = SurfaceHighlight,
    error = CrimsonWrong,
    onError = StarlightWhite,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonWrong
)

val BrainShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun BrainChallengeTheme(
    language: AppLanguage = AppLanguage.ARABIC,
    content: @Composable () -> Unit
) {
    val isArabic = language == AppLanguage.ARABIC
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    val strings = AppStrings.forLanguage(language)

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalAppLanguage provides language,
        LocalAppStrings provides strings
    ) {
        MaterialTheme(
            colorScheme = BrainDarkColorScheme,
            typography = brainTypography(isArabic = isArabic),
            shapes = BrainShapes,
            content = content
        )
    }
}

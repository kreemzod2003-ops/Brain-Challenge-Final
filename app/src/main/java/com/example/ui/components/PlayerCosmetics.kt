package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.io.File
import com.example.R
import com.example.model.AppLanguage
import com.example.model.ShopAccentStyle
import com.example.model.ShopCatalog
import com.example.model.ShopItem
import com.example.ui.theme.EmberContainer
import com.example.ui.theme.EmberGlow
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.EmeraldCorrect
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.RiddlesLightPurple
import com.example.ui.theme.ScienceBrightBlue
import com.example.ui.theme.StarlightWhite

val SilverHighlight = Color(0xFFF3F6FB)
val SilverMid = Color(0xFFC5CEDD)
val SilverDeep = Color(0xFF7B879B)
val ImperialGoldBright = Color(0xFFFFE58F)
val ObsidianCrownPurple = Color(0xFFB388FF)
val ObsidianCrownDeep = Color(0xFF3E1F7A)

@DrawableRes
fun resolveAvatarDrawable(avatarId: String?): Int? = when (avatarId) {
    ShopCatalog.AVATAR_PHOENIX -> R.drawable.ic_avatar_phoenix_1797755743874
    ShopCatalog.AVATAR_COSMIC -> R.drawable.ic_avatar_cosmic_1797755743832
    ShopCatalog.AVATAR_ROYAL_OWL -> R.drawable.ic_avatar_owl_1797755745573
    ShopCatalog.AVATAR_QUANTUM_SAGE -> R.drawable.ic_avatar_sage_1797755744331
    else -> null
}

fun avatarZoomScale(avatarId: String?): Float = when (avatarId) {
    // Cosmic and Quantum Sage portraits have white corners outside their circular ring.
    ShopCatalog.AVATAR_COSMIC,
    ShopCatalog.AVATAR_QUANTUM_SAGE -> 1.12f
    ShopCatalog.AVATAR_PHOENIX,
    ShopCatalog.AVATAR_ROYAL_OWL -> 1.04f
    else -> 1f
}

fun resolveFrameBrush(frameId: String?): Brush = when (frameId) {
    ShopCatalog.FRAME_SILVER_AURORA -> Brush.sweepGradient(
        colors = listOf(SilverHighlight, SilverMid, SilverDeep, SilverHighlight, SilverMid, SilverHighlight)
    )
    ShopCatalog.FRAME_MOLTEN_GOLD -> Brush.sweepGradient(
        colors = listOf(MoltenGold, EmberGlow, StarlightWhite.copy(alpha = 0.9f), EmberOrange, MoltenGold)
    )
    ShopCatalog.FRAME_IMPERIAL_GOLD -> Brush.sweepGradient(
        colors = listOf(ImperialGoldBright, MoltenGold, EmberOrange, ImperialGoldBright, MoltenGold, ImperialGoldBright)
    )
    ShopCatalog.FRAME_OBSIDIAN_CROWN -> Brush.sweepGradient(
        colors = listOf(ObsidianCrownPurple, ImperialGoldBright, ObsidianCrownDeep, MoltenGold, ObsidianCrownPurple)
    )
    else -> Brush.linearGradient(colors = listOf(MoltenGold, MoltenGold))
}

fun resolveFrameGlowColor(frameId: String?): Color = when (frameId) {
    ShopCatalog.FRAME_SILVER_AURORA -> SilverMid
    ShopCatalog.FRAME_MOLTEN_GOLD -> EmberGlow
    ShopCatalog.FRAME_IMPERIAL_GOLD -> ImperialGoldBright
    ShopCatalog.FRAME_OBSIDIAN_CROWN -> ObsidianCrownPurple
    else -> MoltenGold
}

fun shopAccentColor(style: ShopAccentStyle): Color = when (style) {
    ShopAccentStyle.GOLD -> MoltenGold
    ShopAccentStyle.SILVER -> SilverMid
    ShopAccentStyle.EMBER -> EmberOrange
    ShopAccentStyle.CYAN -> ScienceBrightBlue
    ShopAccentStyle.PURPLE -> RiddlesLightPurple
    ShopAccentStyle.EMERALD -> EmeraldCorrect
}

/**
 * Renders the player's avatar framed by their equipped gold/silver profile frame.
 * Falls back cleanly to Google photoUrl or initial letter when no custom avatar is equipped.
 */
@Composable
fun EquippedPlayerAvatar(
    displayName: String,
    photoUrl: String?,
    equippedAvatarId: String? = null,
    equippedFrameId: String? = null,
    customAvatarUri: String? = null,
    size: Dp = 44.dp,
    defaultBorderColor: Color = MoltenGold,
    defaultBorderWidth: Dp = 1.6.dp,
    modifier: Modifier = Modifier
) {
    val avatarRes = resolveAvatarDrawable(equippedAvatarId)
    val hasCustomFrame = equippedFrameId != null && ShopCatalog.findById(equippedFrameId) != null
    val isDoubleRing = equippedFrameId == ShopCatalog.FRAME_IMPERIAL_GOLD ||
        equippedFrameId == ShopCatalog.FRAME_OBSIDIAN_CROWN
    val isImperial = equippedFrameId == ShopCatalog.FRAME_IMPERIAL_GOLD
    val isMolten = equippedFrameId == ShopCatalog.FRAME_MOLTEN_GOLD
    val frameBrush = if (hasCustomFrame) {
        resolveFrameBrush(equippedFrameId)
    } else {
        Brush.linearGradient(listOf(defaultBorderColor, defaultBorderColor))
    }
    val glowColor = if (hasCustomFrame) resolveFrameGlowColor(equippedFrameId) else defaultBorderColor
    val ringWidth = when {
        isDoubleRing -> if (size >= 72.dp) 4.2.dp else 3.dp
        isMolten -> if (size >= 72.dp) 3.4.dp else 2.5.dp
        hasCustomFrame -> if (size >= 72.dp) 3.dp else 2.2.dp
        else -> defaultBorderWidth
    }
    val initial = displayName.trim().take(1).uppercase().ifBlank { "B" }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .then(
                if (hasCustomFrame) {
                    Modifier.drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    glowColor.copy(alpha = if (isDoubleRing) 0.52f else 0.34f),
                                    Color.Transparent
                                ),
                                radius = this.size.minDimension * 0.64f
                            ),
                            radius = this.size.minDimension * 0.64f
                        )
                    }
                } else Modifier
            )
    ) {
        if (isDoubleRing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = 1.2.dp,
                        color = (if (isImperial) ImperialGoldBright else ObsidianCrownPurple).copy(alpha = 0.78f),
                        shape = CircleShape
                    )
            )
        }
        val innerPadding = if (isDoubleRing) 4.dp else 0.dp
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .clip(CircleShape)
                .background(MidnightSurface)
                .border(width = ringWidth, brush = frameBrush, shape = CircleShape)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(ringWidth)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                glowColor.copy(alpha = 0.28f),
                                MidnightSurface
                            )
                        )
                    )
            ) {
                when {
                    avatarRes != null -> {
                        val zoom = avatarZoomScale(equippedAvatarId)
                        Image(
                            painter = painterResource(id = avatarRes),
                            contentDescription = displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                }
                        )
                    }
                    !customAvatarUri.isNullOrBlank() -> {
                        val model: Any = if (customAvatarUri.startsWith("/") && File(customAvatarUri).exists()) {
                            File(customAvatarUri)
                        } else {
                            customAvatarUri
                        }
                        Text(
                            text = initial,
                            style = if (size >= 72.dp) {
                                MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold)
                            } else if (size >= 48.dp) {
                                MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            } else {
                                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            },
                            color = StarlightWhite
                        )
                        AsyncImage(
                            model = model,
                            contentDescription = displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    }
                    !photoUrl.isNullOrBlank() -> {
                        Text(
                            text = initial,
                            style = if (size >= 72.dp) {
                                MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold)
                            } else if (size >= 48.dp) {
                                MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            } else {
                                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            },
                            color = StarlightWhite
                        )
                        AsyncImage(
                            model = photoUrl,
                            contentDescription = displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    }
                    else -> {
                        Text(
                            text = initial,
                            style = if (size >= 72.dp) {
                                MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold)
                            } else if (size >= 48.dp) {
                                MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            } else {
                                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            },
                            color = StarlightWhite
                        )
                    }
                }
            }
        }
    }
}

/**
 * Displays an equipped exclusive player title pill beneath the player's name.
 */
@Composable
fun PlayerTitleBadge(
    titleItem: ShopItem,
    language: AppLanguage,
    modifier: Modifier = Modifier,
    testTag: String = "equipped_title_badge"
) {
    val accent = shopAccentColor(titleItem.accentStyle)
    val bgTint = if (titleItem.accentStyle == ShopAccentStyle.GOLD) {
        EmberContainer.copy(alpha = 0.90f)
    } else {
        accent.copy(alpha = 0.16f)
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = bgTint,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.72f)),
        modifier = modifier.testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = titleItem.localizedName(language),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (titleItem.accentStyle == ShopAccentStyle.GOLD) MoltenGold else accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Small crisp preview badge showing a metallic frame ring around a dark avatar silhouette.
 */
@Composable
fun FramePreviewRing(
    frameId: String,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    val brush = resolveFrameBrush(frameId)
    val isDoubleRing = frameId == ShopCatalog.FRAME_IMPERIAL_GOLD ||
        frameId == ShopCatalog.FRAME_OBSIDIAN_CROWN
    val glow = resolveFrameGlowColor(frameId)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glow.copy(alpha = 0.42f), Color.Transparent),
                        radius = this.size.minDimension * 0.65f
                    ),
                    radius = this.size.minDimension * 0.65f
                )
            }
    ) {
        if (isDoubleRing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.2.dp, glow.copy(alpha = 0.78f), CircleShape)
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isDoubleRing) 4.dp else 0.dp)
                .clip(CircleShape)
                .background(MidnightSurface)
                .border(width = 3.5.dp, brush = brush, shape = CircleShape)
        ) {
            Text(
                text = "★",
                style = MaterialTheme.typography.titleMedium,
                color = glow
            )
        }
    }
}

@Composable
fun CosmeticHintLabel(
    text: String,
    color: Color = MistSilver,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

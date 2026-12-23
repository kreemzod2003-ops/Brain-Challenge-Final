package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CoinWallet
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.EmberContainer
import com.example.ui.theme.EmberGlow
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.StarlightWhite

/**
 * Premium 3D metallic gold coin featuring the glowing embossed brain emblem.
 * Clipped cleanly to a circular silhouette with a warm animated golden halo.
 */
@Composable
fun BrainGoldCoin(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    showGlow: Boolean = true,
    contentDescription: String? = null
) {
    val transition = rememberInfiniteTransition(label = "goldCoinHalo")
    val glowAlpha by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.56f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "goldCoinHaloAlpha"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .then(
                if (showGlow) {
                    Modifier.drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    MoltenGold.copy(alpha = glowAlpha),
                                    EmberOrange.copy(alpha = glowAlpha * 0.45f),
                                    Color.Transparent
                                ),
                                radius = this.size.minDimension * 0.72f
                            ),
                            radius = this.size.minDimension * 0.72f
                        )
                    }
                } else {
                    Modifier
                }
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .border(
                    width = if (size >= 40.dp) 1.5.dp else 0.9.dp,
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            MoltenGold,
                            EmberGlow,
                            StarlightWhite.copy(alpha = 0.85f),
                            MoltenGold,
                            EmberOrange,
                            MoltenGold
                        )
                    ),
                    shape = CircleShape
                )
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_gold_coin_brain_1797711625858),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Trim the solid black padding around the generated circular coin
                        scaleX = 1.12f
                        scaleY = 1.12f
                    }
            )
        }
    }
}

/**
 * Compact display pill showing the player's separate Gold Coin balance on the main screen.
 */
@Composable
fun GoldCoinBalancePill(
    wallet: CoinWallet,
    modifier: Modifier = Modifier,
    testTag: String = "coin_balance_pill"
) {
    val strings = LocalAppStrings.current
    val formatted = wallet.formattedBalance()

    Surface(
        shape = RoundedCornerShape(50),
        color = MidnightSurface.copy(alpha = 0.92f),
        border = BorderStroke(
            width = 1.1.dp,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    MoltenGold.copy(alpha = 0.78f),
                    EmberOrange.copy(alpha = 0.55f),
                    MoltenGold.copy(alpha = 0.78f)
                )
            )
        ),
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription = strings.coins.balanceAccessibility(formatted)
            }
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            EmberContainer.copy(alpha = 0.60f),
                            MidnightNavy.copy(alpha = 0.90f),
                            EmberContainer.copy(alpha = 0.45f)
                        )
                    )
                )
                .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp)
        ) {
            BrainGoldCoin(
                size = 24.dp,
                showGlow = true,
                contentDescription = null
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = formatted,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MoltenGold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("${testTag}_amount")
            )
        }
    }
}

/**
 * Showcase wallet card for the Profile screen displaying the 3D golden brain coin,
 * current coin balance, and explicit separation from leaderboard points and XP.
 */
@Composable
fun GoldCoinBalanceCard(
    wallet: CoinWallet,
    modifier: Modifier = Modifier,
    testTag: String = "profile_coin_balance_card"
) {
    val strings = LocalAppStrings.current
    val formatted = wallet.formattedBalance()

    GlassSurfaceCard(
        cornerRadius = 22.dp,
        borderColor = MoltenGold.copy(alpha = 0.60f),
        glowAccent = MoltenGold,
        testTag = testTag,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "${strings.coins.currencyName}: ${strings.coins.balanceAccessibility(formatted)}"
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp)
        ) {
            BrainGoldCoin(
                size = 56.dp,
                showGlow = true,
                contentDescription = null
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.coins.currencyName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = StarlightWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = formatted,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MoltenGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("${testTag}_amount")
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = EmberContainer.copy(alpha = 0.85f),
                    border = BorderStroke(0.8.dp, MoltenGold.copy(alpha = 0.45f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MoltenGold,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = strings.coins.separateBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MoltenGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = strings.coins.futureUseNote,
                    style = MaterialTheme.typography.labelMedium,
                    color = MistSilver,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

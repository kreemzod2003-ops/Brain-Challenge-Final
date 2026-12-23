package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.RoundPlayMode
import com.example.data.RoundSummary
import com.example.ui.components.BrainGoldCoin
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.GlowActionButton
import com.example.ui.components.GlowingTrophyCrest
import com.example.ui.components.LanguageToggleButton
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.ObsidianSecondaryButton
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CyanLogic
import com.example.ui.theme.EmberContainer
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.EmeraldCorrect
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite

@Composable
fun ResultsScreen(
    summary: RoundSummary?,
    nextStandardRound: Int,
    hapticsEnabled: Boolean,
    onPlayNextRound: () -> Unit,
    onBackHome: () -> Unit,
    onToggleLanguage: () -> Unit
) {
    val strings = LocalAppStrings.current

    BackHandler {
        onBackHome()
    }

    val roundScore = summary?.roundScore ?: 0
    val animatedScore by animateIntAsState(
        targetValue = roundScore,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "scoreReveal"
    )

    val correct = summary?.correctCount ?: 0
    val total = (summary?.totalQuestions ?: 10).coerceAtLeast(1)
    val accuracy = (correct * 100) / total
    val nextRound = if (summary?.playMode is RoundPlayMode.Standard) {
        summary.roundNumber + 1
    } else {
        nextStandardRound.coerceAtLeast(1)
    }
    val nextDifficultyName = difficultyLabelForRound(nextRound, strings)

    ObsidianBackdrop(showHorizonGlow = true) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LanguageToggleButton(
                        hapticsEnabled = hapticsEnabled,
                        onToggle = onToggleLanguage,
                        testTag = "results_language_toggle"
                    )
                }

                GlowingTrophyCrest(size = 144.dp)

                if (summary?.isNewHighScore == true) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = EmberContainer,
                        border = BorderStroke(1.dp, MoltenGold)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MoltenGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = strings.newPersonalBest,
                                style = MaterialTheme.typography.labelMedium,
                                color = MoltenGold
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                Text(
                    text = strings.roundCompletedHero,
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                    color = MoltenGold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = strings.greatJobSubtitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = StarlightWhite,
                    textAlign = TextAlign.Center
                )

                if (summary?.unlockedNewLevel == true || (summary?.newlyUnlockedBadgeIds?.isNotEmpty() == true)) {
                    Spacer(Modifier.height(12.dp))
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (summary.unlockedNewLevel) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = EmeraldCorrect.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, EmeraldCorrect.copy(alpha = 0.65f)),
                                modifier = Modifier.testTag("results_level_unlocked_pill")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bolt,
                                        contentDescription = null,
                                        tint = EmeraldCorrect,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = strings.levelUnlockedBanner(summary.newPlayerLevel),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = EmeraldCorrect
                                    )
                                }
                            }
                        }
                        if (summary.newlyUnlockedBadgeIds.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MoltenGold.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.7f)),
                                modifier = Modifier.testTag("results_achievement_unlocked_pill")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MilitaryTech,
                                        contentDescription = null,
                                        tint = MoltenGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = strings.achievementUnlockedBanner(summary.newlyUnlockedBadgeIds.size),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MoltenGold
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Glass Victory Breakdown Card
                GlassSurfaceCard(
                    cornerRadius = 22.dp,
                    borderColor = MoltenGold.copy(alpha = 0.45f),
                    glowAccent = MoltenGold,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ResultStatRow(
                            icon = Icons.Rounded.Star,
                            iconTint = MoltenGold,
                            label = strings.scoreRowLabel,
                            value = "+$animatedScore",
                            valueColor = MoltenGold
                        )
                        HorizontalDivider(color = SlateBorder.copy(alpha = 0.6f))
                        ResultStatRow(
                            icon = Icons.Rounded.Bolt,
                            iconTint = CyanLogic,
                            label = strings.xpEarnedRowLabel,
                            value = "+${summary?.xpEarned ?: 0} XP",
                            valueColor = CyanLogic
                        )
                        HorizontalDivider(color = SlateBorder.copy(alpha = 0.6f))
                        ResultStatRow(
                            icon = Icons.Rounded.CheckCircle,
                            iconTint = EmeraldCorrect,
                            label = strings.correctRowLabel,
                            value = "$correct / $total",
                            valueColor = StarlightWhite
                        )
                        HorizontalDivider(color = SlateBorder.copy(alpha = 0.6f))
                        ResultStatRow(
                            icon = Icons.Rounded.MyLocation,
                            iconTint = CyanLogic,
                            label = strings.accuracyRowLabel,
                            value = "$accuracy%",
                            valueColor = StarlightWhite
                        )
                        if ((summary?.dailyBonusAwarded ?: 0) > 0) {
                            HorizontalDivider(color = SlateBorder.copy(alpha = 0.6f))
                            ResultStatRow(
                                icon = Icons.Rounded.CardGiftcard,
                                iconTint = EmberOrange,
                                label = strings.dailyBonusRowLabel,
                                value = "+${summary!!.dailyBonusAwarded}",
                                valueColor = EmberOrange
                            )
                        }
                        if ((summary?.dailyCoinsAwarded ?: 0L) > 0L) {
                            HorizontalDivider(color = SlateBorder.copy(alpha = 0.6f))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("results_daily_coins_row")
                            ) {
                                BrainGoldCoin(
                                    size = 24.dp,
                                    showGlow = false,
                                    contentDescription = strings.coins.coinIconDesc
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = strings.coins.dailyCoinRewardRowLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StarlightWhite,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "+${summary!!.dailyCoinsAwarded}",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MoltenGold
                                )
                            }
                        }
                        if ((summary?.roundCoinsAwarded ?: 0L) > 0L) {
                            HorizontalDivider(color = SlateBorder.copy(alpha = 0.6f))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("results_round_coins_row")
                            ) {
                                BrainGoldCoin(
                                    size = 24.dp,
                                    showGlow = false,
                                    contentDescription = strings.coins.coinIconDesc
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = strings.coins.roundCoinRewardRowLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StarlightWhite,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "+${summary!!.roundCoinsAwarded}",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MoltenGold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Next Round Badge & Escalating Difficulty Preview
                Text(
                    text = strings.nextRoundHeader,
                    style = MaterialTheme.typography.titleMedium,
                    color = MistSilver
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = CircleShape,
                    color = EmberContainer,
                    border = BorderStroke(2.dp, MoltenGold),
                    modifier = Modifier.size(62.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.background(
                            Brush.radialGradient(
                                colors = listOf(EmberOrange.copy(alpha = 0.45f), Color.Transparent)
                            )
                        )
                    ) {
                        Text(
                            text = "$nextRound",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = StarlightWhite
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = strings.nextRoundDifficultyLine(nextDifficultyName),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = EmeraldCorrect
                )

                Spacer(Modifier.height(22.dp))

                GlowActionButton(
                    text = strings.nextRoundButtonSimple,
                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                    hapticsEnabled = hapticsEnabled,
                    onClick = onPlayNextRound,
                    testTag = "results_next_round_button"
                )

                Spacer(Modifier.height(12.dp))

                ObsidianSecondaryButton(
                    text = strings.backToHomeButton,
                    icon = Icons.Rounded.Home,
                    accentColor = MistSilver,
                    hapticsEnabled = hapticsEnabled,
                    onClick = onBackHome,
                    testTag = "results_home_button"
                )

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun ResultStatRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = StarlightWhite,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = valueColor
        )
    }
}

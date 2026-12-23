package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.DifficultyTier
import com.example.model.QuestionCategory
import com.example.ui.AppOverviewState
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.GlowActionButton
import com.example.ui.components.GlowingBrainEmblem
import com.example.ui.components.GoldCoinBalancePill
import com.example.ui.components.LanguageToggleButton
import com.example.ui.components.LocalGameHaptics
import com.example.ui.components.LocalGameSound
import com.example.ui.components.CountryFlagInline
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.localization.AppStrings
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberContainer
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.EmeraldCorrect
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KnowledgePurple
import com.example.ui.theme.LogicRedOrange
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.RiddlesLightPurple
import com.example.ui.theme.ScienceBrightBlue
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite

fun difficultyLabelForRound(roundNumber: Int, strings: AppStrings): String =
    when (DifficultyTier.forRound(roundNumber)) {
        DifficultyTier.APPRENTICE -> strings.difficultyVeryEasy
        DifficultyTier.SEEKER -> strings.difficultyEasy
        DifficultyTier.TACTICIAN -> strings.difficultyMedium
        DifficultyTier.ORACLE -> strings.difficultyHard
        DifficultyTier.GRANDMASTER -> strings.difficultyExpert
    }

@Composable
fun HomeScreen(
    overview: AppOverviewState,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
    onPlayClick: () -> Unit,
    onContinueClick: () -> Unit,
    onCategoryClick: (QuestionCategory) -> Unit,
    onDailyChallengeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onToggleLanguage: () -> Unit,
    onShopClick: () -> Unit = {},
    onMissionsClick: () -> Unit = {}
) {
    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current
    val gameSound = LocalGameSound.current
    val gameHaptics = LocalGameHaptics.current
    val profile = overview.activeProfile
    val currentRound = profile?.currentRoundNumber ?: 1
    val difficultyLabel = difficultyLabelForRound(currentRound, strings)
    val activeRound = overview.activeRound
    val hapticsEnabled = overview.settings.hapticsEnabled

    val totalQuestions = overview.totalQuestions.coerceAtLeast(1)
    val seenCount = overview.seenQuestionCount.coerceIn(0, totalQuestions)
    val progressFraction = (seenCount.toFloat() / totalQuestions.toFloat()).coerceIn(0f, 1f)
    val progressPercent = ((seenCount * 100) / totalQuestions).coerceIn(0, 100)

    val playerLabel = when {
        profile == null || profile.isGuest -> strings.guestDefaultName
        else -> profile.displayName
    }

    ObsidianBackdrop {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottomPadding)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                // Top Bar: Settings button + Gold Coin Balance Pill + Language Pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MidnightSurface.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (hapticsEnabled) gameHaptics.vibrateMenuNav()
                                gameSound.playMenuNav()
                                onSettingsClick()
                            }
                            .testTag("home_settings_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = strings.settingsButton,
                                tint = MistSilver
                            )
                        }
                    }

                    GoldCoinBalancePill(
                        wallet = overview.coinWallet,
                        testTag = "home_coin_balance_pill",
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                if (hapticsEnabled) gameHaptics.vibrateMenuNav()
                                gameSound.playMenuNav()
                                onShopClick()
                            }
                    )

                    LanguageToggleButton(
                        hapticsEnabled = hapticsEnabled,
                        onToggle = onToggleLanguage,
                        testTag = "home_language_toggle"
                    )
                }

                // Hero Brain Emblem & Brand Title
                GlowingBrainEmblem(size = 98.dp)

                Spacer(Modifier.height(4.dp))

                val brandedTitle = buildAnnotatedString {
                    if (language == AppLanguage.ARABIC) {
                        withStyle(SpanStyle(color = StarlightWhite, fontWeight = FontWeight.Bold)) {
                            append("تحدي ")
                        }
                        withStyle(SpanStyle(color = MoltenGold, fontWeight = FontWeight.Bold)) {
                            append("العقول")
                        }
                    } else {
                        withStyle(SpanStyle(color = StarlightWhite, fontWeight = FontWeight.Bold)) {
                            append("Brain ")
                        }
                        withStyle(SpanStyle(color = MoltenGold, fontWeight = FontWeight.Bold)) {
                            append("Challenge")
                        }
                    }
                }
                Text(
                    text = brandedTitle,
                    style = MaterialTheme.typography.displayMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (!profile?.countryCode.isNullOrBlank()) {
                        CountryFlagInline(
                            countryCode = profile?.countryCode,
                            sizeSp = 15,
                            modifier = Modifier.testTag("home_player_country_flag")
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = "${strings.welcomePlayer(playerLabel)} • ${strings.heroSubtitle}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistSilver,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(16.dp))

                // Primary Glowing Start Challenge Button
                GlowActionButton(
                    text = strings.startChallengeButton,
                    icon = Icons.Rounded.PlayArrow,
                    hapticsEnabled = hapticsEnabled,
                    onClick = onPlayClick,
                    testTag = "home_play_button"
                )

                if (activeRound != null) {
                    Spacer(Modifier.height(10.dp))
                    GlassSurfaceCard(
                        cornerRadius = 50.dp,
                        borderColor = MoltenGold.copy(alpha = 0.55f),
                        glowAccent = MoltenGold,
                        onClick = onContinueClick,
                        testTag = "home_continue_button",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FastForward,
                                contentDescription = null,
                                tint = MoltenGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = strings.resumeRoundPill(
                                    activeRound.roundNumber,
                                    activeRound.currentIndex + 1,
                                    10
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = StarlightWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Current Round & Difficulty Card
                GlassSurfaceCard(
                    cornerRadius = 20.dp,
                    borderColor = EmberOrange.copy(alpha = 0.45f),
                    glowAccent = EmberOrange,
                    onClick = if (activeRound != null) onContinueClick else onPlayClick,
                    testTag = "home_round_card",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = EmberContainer,
                            border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.6f)),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = null,
                                    tint = MoltenGold,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.roundLabel(currentRound),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = StarlightWhite
                            )
                            Text(
                                text = difficultyLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = EmeraldCorrect
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MistSilver
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Points & Progress Bar Strip
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = strings.totalPtsLabel,
                        tint = MoltenGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "${profile?.totalScore ?: 0}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = StarlightWhite
                    )
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(ElevatedSlate)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction.coerceAtLeast(0.02f))
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(EmberOrange, MoltenGold)
                                    )
                                )
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "$progressPercent%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MistSilver
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Interactive Category Grid matching Official Icon Colors:
                // Logic (Red-Orange), Math (Golden Yellow), Science (Bright Blue), Riddles (Light Purple), General Knowledge (Purple)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CategoryTileCard(
                        title = strings.categoryLogicShort,
                        icon = Icons.Rounded.Extension,
                        accent = LogicRedOrange,
                        onClick = { onCategoryClick(QuestionCategory.LOGIC) },
                        modifier = Modifier.weight(1f),
                        testTag = "category_logic"
                    )
                    CategoryTileCard(
                        title = strings.categoryMathShort,
                        icon = Icons.Rounded.Calculate,
                        accent = MoltenGold,
                        onClick = { onCategoryClick(QuestionCategory.MATHEMATICS) },
                        modifier = Modifier.weight(1f),
                        testTag = "category_math"
                    )
                    CategoryTileCard(
                        title = strings.categoryScienceShort,
                        icon = Icons.Rounded.Science,
                        accent = ScienceBrightBlue,
                        onClick = { onCategoryClick(QuestionCategory.SCIENCE) },
                        modifier = Modifier.weight(1f),
                        testTag = "category_science"
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CategoryTileCard(
                        title = strings.categoryRiddlesShort,
                        icon = Icons.Rounded.Psychology,
                        accent = RiddlesLightPurple,
                        onClick = { onCategoryClick(QuestionCategory.PUZZLES) },
                        modifier = Modifier.weight(1f),
                        testTag = "category_riddles"
                    )
                    CategoryTileCard(
                        title = strings.categoryGeneralShort,
                        icon = Icons.Rounded.Public,
                        accent = KnowledgePurple,
                        onClick = { onCategoryClick(QuestionCategory.GENERAL_KNOWLEDGE) },
                        modifier = Modifier.weight(1f),
                        testTag = "category_general"
                    )
                }

                Spacer(Modifier.height(12.dp))

                // Daily Challenge Button Card
                val dailyDone = overview.isDailyChallengeCompletedToday
                val dailyAnswered = overview.dailyChallengeProgress.answeredCount.coerceIn(0, 10)
                val dailyInProgress = !dailyDone && dailyAnswered in 1..9
                val dailyAccent = when {
                    dailyDone -> EmeraldCorrect
                    dailyInProgress -> EmberOrange
                    else -> MoltenGold
                }
                GlassSurfaceCard(
                    cornerRadius = 20.dp,
                    borderColor = dailyAccent.copy(alpha = 0.65f),
                    glowAccent = dailyAccent,
                    onClick = onDailyChallengeClick,
                    testTag = "home_daily_challenge_card",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (dailyDone) EmeraldCorrect.copy(alpha = 0.16f) else EmberContainer,
                            border = BorderStroke(1.dp, dailyAccent.copy(alpha = 0.55f)),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (dailyDone) Icons.Rounded.CheckCircle else Icons.Rounded.CalendarMonth,
                                    contentDescription = strings.dailyChallengeTitle,
                                    tint = dailyAccent,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = strings.dailyChallengeTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = StarlightWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = dailyAccent.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, dailyAccent.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = when {
                                            dailyDone -> strings.dailyStatusCompleted
                                            dailyInProgress -> "$dailyAnswered/10"
                                            else -> strings.dailyShortBadge
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = dailyAccent,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = when {
                                    dailyDone -> strings.dailyChallengeCompletedSubtitle
                                    dailyInProgress -> strings.dailyProgressInProgressNote(
                                        overview.dailyChallengeProgress.correctCount,
                                        dailyAnswered
                                    )
                                    else -> strings.dailyChallengeAvailableSubtitle
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = when {
                                    dailyDone -> EmeraldCorrect
                                    dailyInProgress -> MoltenGold
                                    else -> MistSilver
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = dailyAccent
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Gold Coin Shop Entry Card
                val shopStrings = strings.coins.shop
                GlassSurfaceCard(
                    cornerRadius = 20.dp,
                    borderColor = MoltenGold.copy(alpha = 0.55f),
                    glowAccent = MoltenGold,
                    onClick = onShopClick,
                    testTag = "home_shop_card",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmberContainer,
                            border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.55f)),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Storefront,
                                    contentDescription = shopStrings.homeCardTitle,
                                    tint = MoltenGold,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = shopStrings.homeCardTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = StarlightWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = shopStrings.homeCardSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistSilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MoltenGold
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Daily & Weekly Missions Entry Card
                val missionStrings = strings.missions
                val missionsOverview = overview.missionsOverview
                val missionsReady = missionsOverview.totalReadyToClaimCount
                val missionsAccent = if (missionsReady > 0) EmeraldCorrect else MoltenGold
                GlassSurfaceCard(
                    cornerRadius = 20.dp,
                    borderColor = missionsAccent.copy(alpha = if (missionsReady > 0) 0.75f else 0.5f),
                    glowAccent = missionsAccent,
                    onClick = onMissionsClick,
                    testTag = "home_missions_card",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (missionsReady > 0) EmeraldCorrect.copy(alpha = 0.16f) else EmberContainer,
                            border = BorderStroke(1.dp, missionsAccent.copy(alpha = 0.55f)),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.TaskAlt,
                                    contentDescription = missionStrings.homeCardTitle,
                                    tint = missionsAccent,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = missionStrings.homeCardTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = StarlightWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = missionsAccent.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, missionsAccent.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = if (missionsReady > 0) {
                                            missionStrings.readyBadge(missionsReady)
                                        } else {
                                            missionStrings.claimedSummaryBadge(
                                                missionsOverview.totalClaimedCount,
                                                missionsOverview.totalMissionCount
                                            )
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = missionsAccent,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = missionStrings.homeCardSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistSilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = missionsAccent
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun CategoryTileCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    GlassSurfaceCard(
        cornerRadius = 18.dp,
        borderColor = SlateBorder.copy(alpha = 0.9f),
        glowAccent = accent,
        onClick = onClick,
        testTag = testTag,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = StarlightWhite,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

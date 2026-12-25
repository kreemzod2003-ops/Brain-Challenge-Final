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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.remote.onGoogleSignInClicked
import com.example.model.AchievementKey
import com.example.model.LeaderboardPeriod
import com.example.model.LeaderboardPeriods
import com.example.model.LeaderboardPlayerRow
import com.example.ui.components.EmailLinkSignInDialog
import com.example.model.LeaderboardSnapshot
import com.example.model.LeaderboardUiState
import com.example.ui.components.BrainTopBar
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.GoogleGLogo
import com.example.ui.components.LocalGameHaptics
import com.example.ui.components.LocalGameSound
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.ObsidianSecondaryButton
import com.example.ui.components.CountryFlagInline
import com.example.ui.components.PlayerAvatar
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CrimsonWrong
import com.example.ui.theme.CyanLogic
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberContainer
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite
import com.google.firebase.auth.FirebaseUser

private val SilverRankColor = Color(0xFFD7E2F0)
private val BronzeRankColor = Color(0xFFCD7F32)

@Composable
fun LeaderboardScreen(
    leaderboardState: LeaderboardUiState,
    selectedPeriod: LeaderboardPeriod,
    currentProfileName: String,
    currentProfilePhotoUrl: String?,
    currentProfileLevel: Int,
    currentProfileXp: Int,
    currentProfileCountryCode: String? = null,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
    onSelectPeriod: (LeaderboardPeriod) -> Unit,
    onRetry: () -> Unit,
    onGoogleSignInSuccess: (FirebaseUser) -> Unit,
    onEmailLinkVerified: (FirebaseUser) -> Unit = {},
    pendingEmailLinkAddress: String = "",
    incomingEmailSignInLink: String? = null,
    onSavePendingEmailLink: (String) -> Unit = {},
    onConsumeIncomingEmailLink: () -> Unit = {},
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val strings = LocalAppStrings.current
    val gameSound = LocalGameSound.current
    val gameHaptics = LocalGameHaptics.current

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
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
            ) {
                BrainTopBar(
                    title = strings.leaderboardTitle,
                    onBack = onBack,
                    trailing = {
                        Surface(
                            shape = CircleShape,
                            color = MidnightSurface.copy(alpha = 0.9f),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    gameSound.playMenuNav()
                                    gameHaptics.vibrateMenuNav()
                                    onOpenSettings()
                                }
                                .testTag("leaderboard_settings_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = strings.settingsTitle,
                                    tint = MistSilver
                                )
                            }
                        }
                    }
                )

                // Segmented Ranking Category Tabs: All-Time | Weekly | Monthly
                PeriodSelectorTabs(
                    selectedPeriod = selectedPeriod,
                    onSelectPeriod = onSelectPeriod,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )

                Spacer(Modifier.height(8.dp))

                // Period info & reset cadence banner
                val resetInfoText = when (selectedPeriod) {
                    LeaderboardPeriod.ALL_TIME -> strings.leaderboardAllTimeInfo
                    LeaderboardPeriod.WEEKLY -> strings.leaderboardWeeklyResetInfo(
                        LeaderboardPeriods.daysRemainingInWeek()
                    )
                    LeaderboardPeriod.MONTHLY -> strings.leaderboardMonthlyResetInfo(
                        LeaderboardPeriods.daysRemainingInMonth()
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Icon(
                        imageVector = if (selectedPeriod == LeaderboardPeriod.ALL_TIME) {
                            Icons.Rounded.Public
                        } else {
                            Icons.Rounded.Schedule
                        },
                        contentDescription = null,
                        tint = MoltenGold.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = resetInfoText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MistSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(10.dp))

                when (leaderboardState) {
                    is LeaderboardUiState.Loading -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            CircularProgressIndicator(color = EmberOrange)
                        }
                    }

                    is LeaderboardUiState.AuthRequired -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                        ) {
                            LeaderboardAuthCard(
                                onGoogleSignInSuccess = onGoogleSignInSuccess,
                                onEmailLinkVerified = onEmailLinkVerified,
                                pendingEmailLinkAddress = pendingEmailLinkAddress,
                                incomingEmailSignInLink = incomingEmailSignInLink,
                                onSavePendingEmailLink = onSavePendingEmailLink,
                                onConsumeIncomingEmailLink = onConsumeIncomingEmailLink
                            )
                        }
                    }

                    is LeaderboardUiState.Error -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                        ) {
                            GlassSurfaceCard(
                                cornerRadius = 22.dp,
                                borderColor = CrimsonWrong.copy(alpha = 0.5f),
                                glowAccent = CrimsonWrong,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(22.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudOff,
                                        contentDescription = null,
                                        tint = CrimsonWrong,
                                        modifier = Modifier.size(38.dp)
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = leaderboardState.message,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = StarlightWhite,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(16.dp))
                                    ObsidianSecondaryButton(
                                        text = strings.leaderboardRetryButton,
                                        icon = Icons.Rounded.Refresh,
                                        accentColor = EmberOrange,
                                        onClick = onRetry,
                                        testTag = "leaderboard_retry_button"
                                    )
                                }
                            }
                        }
                    }

                    is LeaderboardUiState.Success -> {
                        val snapshot = leaderboardState.snapshot
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            if (snapshot.topPlayers.isEmpty()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 20.dp)
                                ) {
                                    GlassSurfaceCard(
                                        cornerRadius = 22.dp,
                                        borderColor = MoltenGold.copy(alpha = 0.45f),
                                        glowAccent = MoltenGold,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.EmojiEvents,
                                                contentDescription = null,
                                                tint = MoltenGold,
                                                modifier = Modifier.size(44.dp)
                                            )
                                            Spacer(Modifier.height(12.dp))
                                            Text(
                                                text = strings.leaderboardEmptyTitle,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = StarlightWhite,
                                                textAlign = TextAlign.Center
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = strings.leaderboardEmptyBody,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MistSilver,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            } else {
                                val topThree = snapshot.topPlayers.take(3)
                                val restPlayers = snapshot.topPlayers.drop(3)

                                LazyColumn(
                                    contentPadding = PaddingValues(
                                        start = 20.dp,
                                        end = 20.dp,
                                        top = 6.dp,
                                        bottom = 16.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("leaderboard_list")
                                ) {
                                    item(key = "podium_header") {
                                        TopThreePodium(
                                            topThree = topThree,
                                            modifier = Modifier.padding(bottom = 8.dp)
                                        )
                                    }

                                    items(
                                        items = restPlayers,
                                        key = { it.userId }
                                    ) { player ->
                                        LeaderboardPlayerCard(player = player)
                                    }
                                }
                            }
                        }

                        // Sticky Current Player Rank Footer Card (always shows exact rank, even > #100)
                        CurrentPlayerRankFooter(
                            snapshot = snapshot,
                            fallbackName = currentProfileName,
                            fallbackPhotoUrl = currentProfilePhotoUrl,
                            fallbackLevel = currentProfileLevel,
                            fallbackXp = currentProfileXp,
                            fallbackCountryCode = currentProfileCountryCode,
                            modifier = Modifier.padding(
                                start = 20.dp,
                                end = 20.dp,
                                top = 8.dp,
                                bottom = 10.dp
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodSelectorTabs(
    selectedPeriod: LeaderboardPeriod,
    onSelectPeriod: (LeaderboardPeriod) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val tabs = listOf(
        LeaderboardPeriod.ALL_TIME to strings.leaderboardAllTimeTab,
        LeaderboardPeriod.WEEKLY to strings.leaderboardWeeklyTab,
        LeaderboardPeriod.MONTHLY to strings.leaderboardMonthlyTab
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MidnightSurface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp)
        ) {
            tabs.forEach { (period, label) ->
                val isSelected = selectedPeriod == period
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isSelected) {
                                Brush.horizontalGradient(listOf(EmberOrange, MoltenGold))
                            } else {
                                Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        )
                        .clickable { onSelectPeriod(period) }
                        .padding(vertical = 10.dp, horizontal = 6.dp)
                        .testTag("leaderboard_tab_${period.name.lowercase()}")
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) ObsidianVoid else MistSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TopThreePodium(
    topThree: List<LeaderboardPlayerRow>,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val first = topThree.getOrNull(0)
    val second = topThree.getOrNull(1)
    val third = topThree.getOrNull(2)

    GlassSurfaceCard(
        cornerRadius = 24.dp,
        borderColor = MoltenGold.copy(alpha = 0.5f),
        glowAccent = MoltenGold,
        modifier = modifier
            .fillMaxWidth()
            .testTag("leaderboard_podium")
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 16.dp)
        ) {
            if (second != null) {
                PodiumSlot(
                    player = second,
                    rankAccent = SilverRankColor,
                    medalLabel = strings.rankSilverLabel,
                    isFirstPlace = false,
                    pedestalHeight = 72,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }

            if (first != null) {
                PodiumSlot(
                    player = first,
                    rankAccent = MoltenGold,
                    medalLabel = strings.rankGoldLabel,
                    isFirstPlace = true,
                    pedestalHeight = 92,
                    modifier = Modifier.weight(1.16f)
                )
            }

            if (third != null) {
                PodiumSlot(
                    player = third,
                    rankAccent = BronzeRankColor,
                    medalLabel = strings.rankBronzeLabel,
                    isFirstPlace = false,
                    pedestalHeight = 62,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PodiumSlot(
    player: LeaderboardPlayerRow,
    rankAccent: Color,
    medalLabel: String,
    isFirstPlace: Boolean,
    pedestalHeight: Int,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Icon(
            imageVector = if (isFirstPlace) Icons.Rounded.WorkspacePremium else Icons.Rounded.MilitaryTech,
            contentDescription = medalLabel,
            tint = rankAccent,
            modifier = Modifier.size(if (isFirstPlace) 28.dp else 20.dp)
        )
        Spacer(Modifier.height(2.dp))

        Box(contentAlignment = Alignment.BottomCenter) {
            PlayerAvatar(
                displayName = player.displayName,
                photoUrl = player.photoUrl,
                borderColor = rankAccent,
                size = if (isFirstPlace) 70.dp else 54.dp,
                borderWidth = if (isFirstPlace) 2.8.dp else 2.2.dp
            )
            Surface(
                shape = CircleShape,
                color = rankAccent,
                border = BorderStroke(1.5.dp, ObsidianVoid),
                modifier = Modifier.size(22.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "${player.rank}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = ObsidianVoid
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 2.dp)
        ) {
            if (!player.countryCode.isNullOrBlank()) {
                CountryFlagInline(countryCode = player.countryCode, sizeSp = 12)
                Spacer(Modifier.width(3.dp))
            }
            Text(
                text = player.displayName,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (player.isCurrentUser || isFirstPlace) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = if (player.isCurrentUser) MoltenGold else StarlightWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        Text(
            text = strings.leaderboardShortLevelXp(player.level, player.xp),
            style = MaterialTheme.typography.labelSmall,
            color = MistSilver,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(6.dp))

        // Metallic Gold / Silver / Bronze Gradient Pedestal Base
        Surface(
            shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 10.dp, bottomEnd = 10.dp),
            color = Color.Transparent,
            border = BorderStroke(
                width = if (player.isCurrentUser) 1.8.dp else 1.2.dp,
                color = if (player.isCurrentUser) EmberOrange else rankAccent.copy(alpha = 0.78f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(pedestalHeight.dp)
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 10.dp, bottomEnd = 10.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            rankAccent.copy(alpha = if (isFirstPlace) 0.34f else 0.24f),
                            rankAccent.copy(alpha = 0.08f)
                        )
                    )
                )
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Text(
                    text = medalLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = rankAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${player.score}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = StarlightWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = strings.leaderboardRankNumber(player.rank),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = rankAccent.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
private fun LeaderboardPlayerCard(
    player: LeaderboardPlayerRow
) {
    val strings = LocalAppStrings.current
    val highlight = player.isCurrentUser
    val hasPodiumBadge = AchievementKey.PODIUM_CHAMPION.id in player.badgeIds
    val hasTop10Badge = AchievementKey.ELITE_TOP_10.id in player.badgeIds

    GlassSurfaceCard(
        cornerRadius = 18.dp,
        borderColor = if (highlight) EmberOrange else SlateBorder,
        glowAccent = if (highlight) EmberOrange else null,
        testTag = "leaderboard_row_${player.rank}",
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (highlight) EmberContainer else ElevatedSlate,
                border = BorderStroke(
                    1.dp,
                    if (highlight) EmberOrange.copy(alpha = 0.7f) else SlateBorder
                ),
                modifier = Modifier.widthIn(min = 38.dp)
            ) {
                Text(
                    text = "${player.rank}",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (highlight) MoltenGold else StarlightWhite,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            Spacer(Modifier.width(10.dp))

            PlayerAvatar(
                displayName = player.displayName,
                photoUrl = player.photoUrl,
                borderColor = if (highlight) EmberOrange else CyanLogic.copy(alpha = 0.65f),
                size = 42.dp,
                borderWidth = 1.5.dp
            )

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!player.countryCode.isNullOrBlank()) {
                        CountryFlagInline(
                            countryCode = player.countryCode,
                            sizeSp = 15,
                            modifier = Modifier.testTag("leaderboard_row_flag_${player.rank}")
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = player.displayName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (highlight) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        color = if (highlight) MoltenGold else StarlightWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (hasPodiumBadge || hasTop10Badge) {
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            imageVector = if (hasPodiumBadge) Icons.Rounded.WorkspacePremium else Icons.Rounded.MilitaryTech,
                            contentDescription = null,
                            tint = if (hasPodiumBadge) MoltenGold else CyanLogic,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = strings.leaderboardShortLevelXp(player.level, player.xp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MistSilver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = MoltenGold,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "${player.score}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MoltenGold
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrentPlayerRankFooter(
    snapshot: LeaderboardSnapshot,
    fallbackName: String,
    fallbackPhotoUrl: String?,
    fallbackLevel: Int,
    fallbackXp: Int,
    fallbackCountryCode: String? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val row = snapshot.currentUserRow
    val exactRank = snapshot.currentUserExactRank
    val outsideTop100 = exactRank != null && exactRank > 100
    val footerCountry = row?.countryCode ?: fallbackCountryCode

    GlassSurfaceCard(
        cornerRadius = 20.dp,
        borderColor = EmberOrange.copy(alpha = 0.85f),
        glowAccent = EmberOrange,
        testTag = "leaderboard_your_rank_card",
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = EmberContainer,
                border = BorderStroke(1.5.dp, MoltenGold),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = MoltenGold,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            PlayerAvatar(
                displayName = row?.displayName ?: fallbackName,
                photoUrl = row?.photoUrl ?: fallbackPhotoUrl,
                borderColor = MoltenGold,
                size = 40.dp,
                borderWidth = 1.6.dp
            )

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        exactRank != null && exactRank > 100 -> strings.leaderboardOutsideTop100(exactRank)
                        exactRank != null -> "${strings.leaderboardYourRankTitle} ${strings.leaderboardRankNumber(exactRank)}"
                        else -> strings.leaderboardYourRankTitle
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MoltenGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!footerCountry.isNullOrBlank()) {
                        CountryFlagInline(countryCode = footerCountry, sizeSp = 13)
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = if (row != null) {
                            "${row.displayName} • ${strings.leaderboardShortLevelXp(row.level, row.xp)}"
                        } else {
                            "${strings.leaderboardUnrankedBody} • ${strings.leaderboardShortLevelXp(fallbackLevel, fallbackXp)}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MistSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Text(
                text = "${row?.score ?: 0}",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = StarlightWhite
            )
        }
    }
}

@Composable
private fun LeaderboardAuthCard(
    onGoogleSignInSuccess: (FirebaseUser) -> Unit,
    onEmailLinkVerified: (FirebaseUser) -> Unit,
    pendingEmailLinkAddress: String,
    incomingEmailSignInLink: String?,
    onSavePendingEmailLink: (String) -> Unit,
    onConsumeIncomingEmailLink: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isGoogleLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showEmailVerifyDialog by remember(incomingEmailSignInLink) {
        mutableStateOf(!incomingEmailSignInLink.isNullOrBlank())
    }

    GlassSurfaceCard(
        cornerRadius = 24.dp,
        borderColor = MoltenGold.copy(alpha = 0.55f),
        glowAccent = EmberOrange,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = EmberContainer,
                border = BorderStroke(1.5.dp, MoltenGold),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MoltenGold,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = strings.leaderboardAuthTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = StarlightWhite,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = strings.leaderboardAuthBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MistSilver,
                textAlign = TextAlign.Center
            )

            val startGoogleSignIn = {
                if (!isGoogleLoading) {
                    errorMsg = null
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
                            errorMsg = msg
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

            if (errorMsg != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = errorMsg!!,
                    style = MaterialTheme.typography.labelMedium,
                    color = CrimsonWrong,
                    textAlign = TextAlign.Center
                )
                androidx.compose.material3.TextButton(
                    onClick = startGoogleSignIn,
                    enabled = !isGoogleLoading,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("leaderboard_google_retry_button")
                ) {
                    Text(
                        text = strings.googleSignInRetryButton,
                        color = MoltenGold,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Button(
                onClick = startGoogleSignIn,
                enabled = !isGoogleLoading,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StarlightWhite,
                    contentColor = ObsidianVoid
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("leaderboard_google_signin_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(vertical = 6.dp)
                ) {
                    if (isGoogleLoading) {
                        CircularProgressIndicator(
                            color = EmberOrange,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = strings.googleSigningInLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    } else {
                        GoogleGLogo(size = 20.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = strings.googleSignInButton,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedButton(
                onClick = { showEmailVerifyDialog = true },
                enabled = !isGoogleLoading,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.2.dp, CyanLogic.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("leaderboard_email_signin_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Email,
                        contentDescription = null,
                        tint = CyanLogic,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = strings.leaderboardEmailSignInButton,
                        color = StarlightWhite,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }

    if (showEmailVerifyDialog) {
        EmailLinkSignInDialog(
            initialEmail = pendingEmailLinkAddress,
            initialVerificationLink = incomingEmailSignInLink,
            onSavePendingEmail = onSavePendingEmailLink,
            onVerified = { user ->
                showEmailVerifyDialog = false
                onConsumeIncomingEmailLink()
                onEmailLinkVerified(user)
            },
            onDismiss = {
                showEmailVerifyDialog = false
                if (!incomingEmailSignInLink.isNullOrBlank()) {
                    onConsumeIncomingEmailLink()
                }
            }
        )
    }
}

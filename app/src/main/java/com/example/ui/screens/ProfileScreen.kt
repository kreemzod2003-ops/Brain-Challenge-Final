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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AchievementEvaluator
import com.example.model.AchievementKey
import com.example.model.CosmeticSlot
import com.example.model.CountryCatalog
import com.example.model.NameChangeResult
import com.example.model.ShopCatalog
import com.example.model.ShopItemType
import com.example.ui.AchievementClaimCelebration
import com.example.ui.AppOverviewState
import com.example.ui.StreakClaimCelebration
import com.example.ui.components.AchievementsSystemSection
import com.example.ui.components.BrainTopBar
import com.example.ui.components.CountryFlagChip
import com.example.ui.components.CountryFlagInline
import com.example.ui.components.DailyStreakCalendarCard
import com.example.ui.components.EditProfileSheet
import com.example.ui.components.EquippedPlayerAvatar
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.GoldCoinBalanceCard
import com.example.ui.components.LocalGameHaptics
import com.example.ui.components.LocalGameSound
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.PlayerTitleBadge
import com.example.ui.components.ProfileBannerArtwork
import com.example.ui.components.ProfileCoverArtwork
import com.example.ui.components.StatTile
import com.example.ui.components.resolveBannerBorderColor
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CyanLogic
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberContainer
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.EmeraldCorrect
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite

private data class AchievementBadge(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color,
    val isUnlocked: Boolean,
    val progressText: String
)

@Composable
fun ProfileScreen(
    overview: AppOverviewState,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onUpdateDisplayName: (String) -> Unit,
    onClaimDailyLoginStreak: () -> Unit = {},
    streakClaimCelebration: StreakClaimCelebration? = null,
    onConsumeStreakClaimCelebration: () -> Unit = {},
    onOpenShopClick: () -> Unit = {},
    isNameChanging: Boolean = false,
    nameChangeResult: NameChangeResult? = null,
    onChangeNamePaid: (String) -> Unit = onUpdateDisplayName,
    onClearNameFeedback: () -> Unit = {},
    onEquipCosmetic: (CosmeticSlot, String?) -> Unit = { _, _ -> },
    onSelectCover: (coverId: String?, customCoverUri: String?) -> Unit = { _, _ -> },
    onSelectCustomAvatar: (customAvatarUri: String?) -> Unit = {},
    onChangeCountry: (String) -> Unit = {},
    achievementClaimCelebration: AchievementClaimCelebration? = null,
    onClaimAchievementReward: (String) -> Unit = {},
    onConsumeAchievementClaimCelebration: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val gameSound = LocalGameSound.current
    val gameHaptics = LocalGameHaptics.current
    val profile = overview.activeProfile
    val playerName = when {
        profile == null || profile.isGuest -> strings.guestDefaultName
        else -> profile.displayName
    }
    val completedRounds = profile?.completedRounds ?: 0
    val totalScore = profile?.totalScore ?: 0
    val bestStreak = profile?.bestStreak ?: 0
    val totalCorrect = profile?.totalCorrect ?: 0
    val totalWrong = profile?.totalWrong ?: 0
    val totalAttempted = totalCorrect + totalWrong
    val accuracy = if (totalAttempted > 0) (totalCorrect * 100) / totalAttempted else 0
    val seenCount = overview.seenQuestionCount
    val totalXp = profile?.xp ?: 0
    val bestRank = profile?.bestGlobalRank ?: 0

    val levelProgress = AchievementEvaluator.levelProgressForXp(totalXp)
    val level = maxOf(profile?.level ?: 1, levelProgress.level)
    val progressInLevel = levelProgress.progressFraction
    val progressPercent = ((progressInLevel * 100).toInt()).coerceIn(0, 100)

    val storedBadgeIds = remember(profile?.unlockedBadgeIdsCsv) {
        profile?.unlockedBadgeIdsCsv.orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()
    }
    val unlockedIds = AchievementEvaluator.evaluateUnlockedIds(
        completedRounds = completedRounds,
        bestStreak = bestStreak,
        totalCorrect = totalCorrect,
        totalWrong = totalWrong,
        seenQuestionCount = seenCount,
        totalScore = totalScore,
        totalXp = totalXp,
        bestGlobalRank = bestRank
    ) + storedBadgeIds

    val badges = listOf(
        AchievementBadge(
            id = AchievementKey.FIRST_SPARK.id,
            title = strings.badgeFirstSparkTitle,
            description = strings.badgeFirstSparkDesc,
            icon = Icons.Rounded.Star,
            accent = MoltenGold,
            isUnlocked = AchievementKey.FIRST_SPARK.id in unlockedIds,
            progressText = "${completedRounds.coerceAtMost(1)}/1"
        ),
        AchievementBadge(
            id = AchievementKey.TACTICIAN.id,
            title = strings.badgeTacticianTitle,
            description = strings.badgeTacticianDesc,
            icon = Icons.Rounded.WorkspacePremium,
            accent = EmberOrange,
            isUnlocked = AchievementKey.TACTICIAN.id in unlockedIds,
            progressText = "${completedRounds.coerceAtMost(5)}/5"
        ),
        AchievementBadge(
            id = AchievementKey.STREAK_MASTER.id,
            title = strings.badgeStreakTitle,
            description = strings.badgeStreakDesc,
            icon = Icons.Rounded.EmojiEvents,
            accent = MoltenGold,
            isUnlocked = AchievementKey.STREAK_MASTER.id in unlockedIds,
            progressText = "${bestStreak.coerceAtMost(5)}/5"
        ),
        AchievementBadge(
            id = AchievementKey.SHARP_MIND.id,
            title = strings.badgeSharpMindTitle,
            description = strings.badgeSharpMindDesc,
            icon = Icons.Rounded.Shield,
            accent = CyanLogic,
            isUnlocked = AchievementKey.SHARP_MIND.id in unlockedIds,
            progressText = "$accuracy%"
        ),
        AchievementBadge(
            id = AchievementKey.VAULT_SCHOLAR.id,
            title = strings.badgeScholarTitle,
            description = strings.badgeScholarDesc,
            icon = Icons.Rounded.School,
            accent = EmeraldCorrect,
            isUnlocked = AchievementKey.VAULT_SCHOLAR.id in unlockedIds,
            progressText = "${seenCount.coerceAtMost(100)}/100"
        ),
        AchievementBadge(
            id = AchievementKey.VAULT_LEGEND.id,
            title = strings.badgeLegendTitle,
            description = strings.badgeLegendDesc,
            icon = Icons.Rounded.MilitaryTech,
            accent = EmberOrange,
            isUnlocked = AchievementKey.VAULT_LEGEND.id in unlockedIds,
            progressText = "${totalScore.coerceAtMost(5000)}/5000"
        ),
        AchievementBadge(
            id = AchievementKey.XP_VANGUARD.id,
            title = strings.badgeXpVanguardTitle,
            description = strings.badgeXpVanguardDesc,
            icon = Icons.Rounded.Bolt,
            accent = MoltenGold,
            isUnlocked = AchievementKey.XP_VANGUARD.id in unlockedIds,
            progressText = "${totalXp.coerceAtMost(2500)}/2500 XP"
        ),
        AchievementBadge(
            id = AchievementKey.GLOBAL_TOP_100.id,
            title = strings.badgeTop100Title,
            description = strings.badgeTop100Desc,
            icon = Icons.Rounded.AutoAwesome,
            accent = CyanLogic,
            isUnlocked = AchievementKey.GLOBAL_TOP_100.id in unlockedIds,
            progressText = if (bestRank > 0) "#$bestRank" else "-"
        ),
        AchievementBadge(
            id = AchievementKey.ELITE_TOP_10.id,
            title = strings.badgeTop10Title,
            description = strings.badgeTop10Desc,
            icon = Icons.Rounded.EmojiEvents,
            accent = EmberOrange,
            isUnlocked = AchievementKey.ELITE_TOP_10.id in unlockedIds,
            progressText = if (bestRank > 0) "#$bestRank" else "-"
        ),
        AchievementBadge(
            id = AchievementKey.PODIUM_CHAMPION.id,
            title = strings.badgePodiumTitle,
            description = strings.badgePodiumDesc,
            icon = Icons.Rounded.WorkspacePremium,
            accent = MoltenGold,
            isUnlocked = AchievementKey.PODIUM_CHAMPION.id in unlockedIds,
            progressText = if (bestRank > 0) "#$bestRank" else "-"
        )
    )

    var showEditProfileSheet by remember { mutableStateOf(false) }
    var showBadgesDialog by remember { mutableStateOf(false) }
    var selectedBadge by remember { mutableStateOf<AchievementBadge?>(null) }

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
                    title = strings.myProfileTitle,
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
                                .testTag("profile_settings_shortcut")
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

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    val equippedBannerItem = overview.shopInventory.equippedBannerId
                        ?.let { ShopCatalog.findById(it) }
                        ?.takeIf { it.type == ShopItemType.BANNER }
                    val equippedTitleItem = overview.shopInventory.equippedTitleItem()
                    val playerCountry = remember(profile?.countryCode) {
                        CountryCatalog.findByCode(profile?.countryCode)
                    }
                    val customStrings = strings.profileCustomization

                    // Modern Gaming Hero Card: Full-width Cover + Overlapping Avatar/Frame + Name/Flag + Title + Edit Profile
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = MidnightSurface.copy(alpha = 0.92f),
                        border = BorderStroke(
                            1.dp,
                            equippedBannerItem?.let { resolveBannerBorderColor(it.id).copy(alpha = 0.55f) }
                                ?: MoltenGold.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_hero_card")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(176.dp)
                            ) {
                                // Custom or built-in cover artwork
                                ProfileCoverArtwork(
                                    coverId = profile?.coverId,
                                    customCoverUri = profile?.customCoverUri,
                                    contentDescription = customStrings.coverImageSectionTitle,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(132.dp)
                                        .align(Alignment.TopCenter)
                                        .testTag("profile_cover_image")
                                )

                                // Top-end Edit Profile pill button
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MidnightSurface.copy(alpha = 0.86f),
                                    border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(12.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            gameSound.playTap()
                                            gameHaptics.vibrateButtonClick()
                                            onClearNameFeedback()
                                            showEditProfileSheet = true
                                        }
                                        .testTag("profile_edit_profile_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = null,
                                            tint = MoltenGold,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = customStrings.editProfileButton,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MoltenGold,
                                            maxLines = 1
                                        )
                                    }
                                }

                                // Overlapping Avatar with Equipped Frame
                                Box(
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                ) {
                                    EquippedPlayerAvatar(
                                        displayName = playerName,
                                        photoUrl = profile?.photoUrl,
                                        equippedAvatarId = overview.shopInventory.equippedAvatarId,
                                        equippedFrameId = overview.shopInventory.equippedFrameId,
                                        customAvatarUri = profile?.customAvatarUri,
                                        size = 98.dp,
                                        defaultBorderColor = MoltenGold,
                                        defaultBorderWidth = 2.6.dp,
                                        modifier = Modifier.testTag("profile_equipped_avatar")
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            // Player Name + Country Flag
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                if (playerCountry != null) {
                                    CountryFlagInline(
                                        countryCode = playerCountry.code,
                                        sizeSp = 22,
                                        modifier = Modifier.testTag("profile_country_flag_inline")
                                    )
                                    Spacer(Modifier.width(7.dp))
                                }
                                Text(
                                    text = playerName,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = StarlightWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("profile_player_name")
                                )
                            }

                            // Equipped Player Title
                            if (equippedTitleItem != null) {
                                Spacer(Modifier.height(6.dp))
                                PlayerTitleBadge(
                                    titleItem = equippedTitleItem,
                                    language = language,
                                    testTag = "profile_equipped_title_badge"
                                )
                            }

                            // Country chip + account badge row
                            Spacer(Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                if (playerCountry != null) {
                                    CountryFlagChip(
                                        countryCode = playerCountry.code,
                                        language = language,
                                        showName = true,
                                        modifier = Modifier.testTag("profile_country_chip")
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.White.copy(alpha = 0.06f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (profile?.isGoogleAccount == true) Icons.Rounded.CloudDone else Icons.Rounded.Bolt,
                                            contentDescription = null,
                                            tint = if (profile?.isGoogleAccount == true) CyanLogic else MoltenGold,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (profile?.isGoogleAccount == true) strings.googleSyncBadge else strings.localAccountBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StarlightWhite.copy(alpha = 0.85f),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            // Prominent Equipped Profile Banner Showcase
                            if (equippedBannerItem != null) {
                                Spacer(Modifier.height(14.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp)
                                        .height(68.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .testTag("profile_equipped_banner")
                                ) {
                                    ProfileBannerArtwork(
                                        bannerId = equippedBannerItem.id,
                                        cornerRadius = 16.dp,
                                        showBorder = true,
                                        showScrim = true,
                                        scrimAlpha = 0.34f,
                                        modifier = Modifier.matchParentSize()
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp)
                                    ) {
                                        Column {
                                            Text(
                                                text = customStrings.equippedBannerLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StarlightWhite.copy(alpha = 0.8f)
                                            )
                                            Text(
                                                text = equippedBannerItem.localizedName(language),
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = StarlightWhite
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.WorkspacePremium,
                                            contentDescription = null,
                                            tint = resolveBannerBorderColor(equippedBannerItem.id),
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(14.dp))
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Primary Stats Grid (Level, Leaderboard Points, Total Correctly Answered, Rounds / Best Streak)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StatTile(
                            label = customStrings.levelStatLabel,
                            value = "$level",
                            accent = CyanLogic,
                            icon = Icons.Rounded.Bolt,
                            modifier = Modifier.weight(1f).testTag("profile_stat_level")
                        )
                        StatTile(
                            label = customStrings.leaderboardPointsStatLabel,
                            value = "$totalScore",
                            accent = MoltenGold,
                            icon = Icons.Rounded.Star,
                            modifier = Modifier.weight(1f).testTag("profile_stat_points")
                        )
                        StatTile(
                            label = customStrings.totalCorrectStatLabel,
                            value = "$totalCorrect",
                            accent = EmeraldCorrect,
                            icon = Icons.Rounded.Psychology,
                            modifier = Modifier.weight(1f).testTag("profile_stat_correct")
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StatTile(
                            label = strings.roundsLabel,
                            value = "$completedRounds",
                            accent = EmberOrange,
                            icon = Icons.Rounded.EmojiEvents,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = strings.bestStreakLabel,
                            value = "$bestStreak",
                            accent = MoltenGold,
                            icon = Icons.Rounded.LocalFireDepartment,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = strings.accuracyLabel,
                            value = "$accuracy%",
                            accent = CyanLogic,
                            icon = Icons.Rounded.Shield,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    // Dedicated Gold Coin Currency Balance Card (separate from Points & XP)
                    GoldCoinBalanceCard(
                        wallet = overview.coinWallet,
                        testTag = "profile_coin_balance_card"
                    )

                    Spacer(Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = EmberContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                gameSound.playMenuNav()
                                gameHaptics.vibrateMenuNav()
                                onOpenShopClick()
                            }
                            .testTag("profile_open_shop_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storefront,
                                contentDescription = null,
                                tint = MoltenGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = strings.coins.shop.openShopButton,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MoltenGold
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // 7-Day Daily Login Streak Reward Calendar (separate Gold Coin rewards)
                    DailyStreakCalendarCard(
                        streakState = overview.dailyLoginStreak,
                        onClaimClick = onClaimDailyLoginStreak,
                        celebration = streakClaimCelebration,
                        onConsumeCelebration = onConsumeStreakClaimCelebration,
                        testTag = "profile_streak_card"
                    )

                    Spacer(Modifier.height(18.dp))

                    // Milestone Achievements System (6 correct-answer achievements with coin rewards)
                    AchievementsSystemSection(
                        overview = overview.achievementsOverview,
                        celebration = achievementClaimCelebration,
                        onClaimReward = { achId ->
                            gameSound.playTap()
                            gameHaptics.vibrateButtonClick()
                            onClaimAchievementReward(achId)
                        },
                        onConsumeCelebration = onConsumeAchievementClaimCelebration,
                        onViewMoreBadges = {
                            gameSound.playTap()
                            gameHaptics.vibrateButtonClick()
                            showBadgesDialog = true
                        }
                    )

                    Spacer(Modifier.height(14.dp))

                    // Legacy Achievements Preview Row (preserved for existing badges)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        badges.take(4).forEach { badge ->
                            GlassSurfaceCard(
                                cornerRadius = 16.dp,
                                borderColor = if (badge.isUnlocked) badge.accent.copy(alpha = 0.7f) else SlateBorder,
                                glowAccent = if (badge.isUnlocked) badge.accent else null,
                                onClick = { selectedBadge = badge },
                                testTag = "badge_${badge.id}",
                                modifier = Modifier
                                    .weight(1f)
                                    .alpha(if (badge.isUnlocked) 1f else 0.55f)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (badge.isUnlocked) badge.accent.copy(alpha = 0.18f) else ElevatedSlate,
                                        border = BorderStroke(
                                            1.2.dp,
                                            if (badge.isUnlocked) badge.accent else SlateBorder
                                        ),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (badge.isUnlocked) badge.icon else Icons.Rounded.Lock,
                                                contentDescription = badge.title,
                                                tint = if (badge.isUnlocked) badge.accent else MistSilver,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    // Progress Level Glass Card
                    GlassSurfaceCard(
                        cornerRadius = 20.dp,
                        borderColor = EmberOrange.copy(alpha = 0.45f),
                        glowAccent = EmberOrange,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = strings.progressTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StarlightWhite
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = MoltenGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = strings.levelLabel(level),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MoltenGold
                                    )
                                }
                            }

                            Spacer(Modifier.height(12.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(ElevatedSlate)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progressInLevel.coerceAtLeast(0.06f))
                                            .height(10.dp)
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
                                    color = StarlightWhite
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = strings.xpProgressLabel(
                                    levelProgress.xpIntoCurrentLevel,
                                    levelProgress.xpNeededForNextLevel,
                                    totalXp
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MoltenGold
                            )
                            if (bestRank > 0) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = strings.bestRankLabel(bestRank),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyanLogic
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = strings.uniqueSolvedCount(seenCount, overview.totalQuestions),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistSilver
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    if (showEditProfileSheet && profile != null) {
        EditProfileSheet(
            profile = profile,
            inventory = overview.shopInventory,
            coinBalance = overview.coinWallet.balance,
            isNameChanging = isNameChanging,
            nameChangeResult = nameChangeResult,
            onDismiss = {
                showEditProfileSheet = false
                onClearNameFeedback()
            },
            onEquipCosmetic = onEquipCosmetic,
            onSelectCover = onSelectCover,
            onSelectCustomAvatar = onSelectCustomAvatar,
            onChangeNamePaid = onChangeNamePaid,
            onClearNameFeedback = onClearNameFeedback,
            onChangeCountry = onChangeCountry,
            onOpenShop = onOpenShopClick
        )
    }

    if (showBadgesDialog) {
        AlertDialog(
            onDismissRequest = { showBadgesDialog = false },
            containerColor = ElevatedSlate,
            titleContentColor = StarlightWhite,
            textContentColor = MistSilver,
            title = { Text(strings.achievementsTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    badges.forEach { b ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = if (b.isUnlocked) b.icon else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (b.isUnlocked) b.accent else MistSilver,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = b.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (b.isUnlocked) StarlightWhite else MistSilver
                                )
                                Text(
                                    text = b.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MistSilver
                                )
                            }
                            Text(
                                text = if (b.isUnlocked) strings.badgeUnlockedLabel else b.progressText,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (b.isUnlocked) EmeraldCorrect else MoltenGold
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBadgesDialog = false }) {
                    Text(strings.closeAction, color = MoltenGold)
                }
            }
        )
    }

    if (selectedBadge != null) {
        val badge = selectedBadge!!
        AlertDialog(
            onDismissRequest = { selectedBadge = null },
            containerColor = ElevatedSlate,
            titleContentColor = StarlightWhite,
            textContentColor = MistSilver,
            icon = {
                Icon(
                    imageVector = if (badge.isUnlocked) badge.icon else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (badge.isUnlocked) badge.accent else MistSilver,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text(badge.title) },
            text = {
                Text(
                    text = "${badge.description} (${badge.progressText})",
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                TextButton(onClick = { selectedBadge = null }) {
                    Text(strings.closeAction, color = MoltenGold)
                }
            }
        )
    }
}

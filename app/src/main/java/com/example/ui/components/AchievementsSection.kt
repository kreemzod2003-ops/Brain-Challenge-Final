package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AchievementStatus
import com.example.model.AchievementsOverviewState
import com.example.model.AppLanguage
import com.example.model.MilestoneAchievementItemState
import com.example.model.MilestoneBadgeStyle
import com.example.ui.AchievementClaimCelebration
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CyanLogic
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.EmeraldCorrect
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

private enum class AchievementFilter {
    ALL,
    UNLOCKED,
    CLAIMED,
    LOCKED
}

private data class BadgeVisualSpec(
    val icon: ImageVector,
    val primaryColor: Color,
    val secondaryColor: Color
)

private fun badgeVisualFor(style: MilestoneBadgeStyle): BadgeVisualSpec = when (style) {
    MilestoneBadgeStyle.BRONZE_SPARK -> BadgeVisualSpec(
        icon = Icons.Rounded.Lightbulb,
        primaryColor = Color(0xFFFFA94D),
        secondaryColor = Color(0xFFD96B27)
    )
    MilestoneBadgeStyle.SAPPHIRE_HUNTER -> BadgeVisualSpec(
        icon = Icons.Rounded.Explore,
        primaryColor = CyanLogic,
        secondaryColor = Color(0xFF2D7FF9)
    )
    MilestoneBadgeStyle.EMERALD_MIND -> BadgeVisualSpec(
        icon = Icons.Rounded.Psychology,
        primaryColor = EmeraldCorrect,
        secondaryColor = Color(0xFF0E9F6E)
    )
    MilestoneBadgeStyle.CRIMSON_LEGEND -> BadgeVisualSpec(
        icon = Icons.Rounded.EmojiEvents,
        primaryColor = Color(0xFFFF6B6B),
        secondaryColor = Color(0xFFD9385A)
    )
    MilestoneBadgeStyle.ROYAL_GOLD -> BadgeVisualSpec(
        icon = Icons.Rounded.WorkspacePremium,
        primaryColor = MoltenGold,
        secondaryColor = EmberOrange
    )
    MilestoneBadgeStyle.COSMIC_APEX -> BadgeVisualSpec(
        icon = Icons.Rounded.Diamond,
        primaryColor = Color(0xFFC084FC),
        secondaryColor = Color(0xFF6366F1)
    )
}

private fun formatCount(value: Number): String =
    NumberFormat.getIntegerInstance(Locale.US).format(value.toLong())

@Composable
fun AchievementsSystemSection(
    overview: AchievementsOverviewState,
    celebration: AchievementClaimCelebration?,
    onClaimReward: (String) -> Unit,
    onConsumeCelebration: () -> Unit,
    onViewMoreBadges: () -> Unit,
    modifier: Modifier = Modifier
) {
    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current.achievementsSystem
    var selectedFilter by remember { mutableStateOf(AchievementFilter.ALL) }

    LaunchedEffect(celebration?.eventId) {
        if (celebration != null) {
            delay(3200L)
            onConsumeCelebration()
        }
    }

    val filteredItems = remember(overview.items, selectedFilter) {
        when (selectedFilter) {
            AchievementFilter.ALL -> overview.items
            AchievementFilter.UNLOCKED -> overview.items.filter { it.status == AchievementStatus.UNLOCKED }
            AchievementFilter.CLAIMED -> overview.items.filter { it.status == AchievementStatus.CLAIMED }
            AchievementFilter.LOCKED -> overview.items.filter { it.status == AchievementStatus.LOCKED }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("achievements_system_section")
    ) {
        // Section Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.sectionTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = StarlightWhite
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = strings.summaryEarned(overview.totalEarnedCount, overview.totalCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MistSilver
                )
            }
            TextButton(
                onClick = onViewMoreBadges,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("profile_view_all_badges")
            ) {
                Text(
                    text = strings.moreBadgesButton,
                    style = MaterialTheme.typography.labelLarge,
                    color = MoltenGold
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Summary KPI pills
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (overview.unlockedUnclaimedCount > 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MoltenGold.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.7f)),
                    modifier = Modifier.testTag("achievements_ready_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MoltenGold,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = strings.readyToClaimBadge(overview.unlockedUnclaimedCount),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MoltenGold
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MidnightSurface,
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.testTag("achievements_claimed_coins_pill")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    BrainGoldCoin(size = 15.dp)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = strings.claimedCoinsTotal(formatCount(overview.totalClaimedCoins)),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = StarlightWhite
                    )
                }
            }
        }

        // Claim Celebration Banner
        AnimatedVisibility(
            visible = celebration != null,
            enter = expandVertically() + fadeIn() + scaleIn(initialScale = 0.94f),
            exit = shrinkVertically() + fadeOut()
        ) {
            if (celebration != null) {
                val title = if (language == AppLanguage.ARABIC) celebration.titleAr else celebration.titleEn
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = EmeraldCorrect.copy(alpha = 0.16f),
                    border = BorderStroke(1.5.dp, EmeraldCorrect.copy(alpha = 0.8f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .testTag("achievement_claim_celebration_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        BrainGoldCoin(size = 24.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = strings.rewardClaimedToast(title, formatCount(celebration.coinsAwarded)),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = StarlightWhite,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Next Achievement Highlight Card
        NextAchievementCard(
            next = overview.nextAchievement,
            language = language
        )

        // Earned Achievements Mini-Row
        val earnedItems = remember(overview.items) {
            overview.items.filter { it.status != AchievementStatus.LOCKED }
        }
        if (earnedItems.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("earned_achievements_row")
            ) {
                earnedItems.forEach { item ->
                    val visual = badgeVisualFor(item.definition.style)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = visual.primaryColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, visual.primaryColor.copy(alpha = 0.65f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = visual.icon,
                                contentDescription = item.definition.localizedTitle(language),
                                tint = visual.primaryColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = item.definition.localizedTitle(language),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = StarlightWhite,
                                maxLines = 1
                            )
                            if (item.status == AchievementStatus.CLAIMED) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = strings.statusClaimed,
                                    tint = EmeraldCorrect,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Filter Chips (48dp touch targets)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            AchievementFilterChip(
                label = "${strings.filterAll} (${overview.totalCount})",
                selected = selectedFilter == AchievementFilter.ALL,
                onClick = { selectedFilter = AchievementFilter.ALL },
                tag = "ach_filter_all"
            )
            AchievementFilterChip(
                label = "${strings.filterUnlocked} (${overview.unlockedUnclaimedCount})",
                selected = selectedFilter == AchievementFilter.UNLOCKED,
                accentColor = MoltenGold,
                onClick = { selectedFilter = AchievementFilter.UNLOCKED },
                tag = "ach_filter_unlocked"
            )
            AchievementFilterChip(
                label = "${strings.filterClaimed} (${overview.claimedCount})",
                selected = selectedFilter == AchievementFilter.CLAIMED,
                accentColor = EmeraldCorrect,
                onClick = { selectedFilter = AchievementFilter.CLAIMED },
                tag = "ach_filter_claimed"
            )
            AchievementFilterChip(
                label = "${strings.filterLocked} (${overview.totalCount - overview.totalEarnedCount})",
                selected = selectedFilter == AchievementFilter.LOCKED,
                accentColor = MistSilver,
                onClick = { selectedFilter = AchievementFilter.LOCKED },
                tag = "ach_filter_locked"
            )
        }

        Spacer(Modifier.height(10.dp))

        // Cards List
        if (filteredItems.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MidnightSurface,
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.emptyFilterMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MistSilver,
                    modifier = Modifier.padding(18.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredItems.forEach { item ->
                    MilestoneAchievementCard(
                        item = item,
                        language = language,
                        onClaim = { onClaimReward(item.definition.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AchievementFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    accentColor: Color = CyanLogic
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) accentColor.copy(alpha = 0.2f) else MidnightSurface,
        border = BorderStroke(1.dp, if (selected) accentColor else SlateBorder),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .heightIn(min = 36.dp)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) StarlightWhite else MistSilver,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun NextAchievementCard(
    next: MilestoneAchievementItemState?,
    language: AppLanguage
) {
    val strings = LocalAppStrings.current.achievementsSystem
    if (next == null) {
        GlassSurfaceCard(
            cornerRadius = 18.dp,
            borderColor = MoltenGold.copy(alpha = 0.65f),
            glowAccent = MoltenGold,
            testTag = "achievements_all_completed_card",
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MoltenGold.copy(alpha = 0.2f),
                    border = BorderStroke(1.5.dp, MoltenGold),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Diamond,
                            contentDescription = null,
                            tint = MoltenGold,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.allAchievementsCompletedTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MoltenGold
                    )
                    Text(
                        text = strings.allAchievementsCompletedBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MistSilver
                    )
                }
            }
        }
        return
    }

    val visual = badgeVisualFor(next.definition.style)
    GlassSurfaceCard(
        cornerRadius = 18.dp,
        borderColor = visual.primaryColor.copy(alpha = 0.5f),
        glowAccent = visual.primaryColor,
        testTag = "next_achievement_card",
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.nextAchievementLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = visual.primaryColor
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MoltenGold.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.45f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        BrainGoldCoin(size = 13.dp)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = formatCount(next.definition.rewardCoins),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MoltenGold
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = visual.primaryColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.5.dp, visual.primaryColor.copy(alpha = 0.7f)),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = visual.icon,
                            contentDescription = null,
                            tint = visual.primaryColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = next.definition.localizedTitle(language),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = StarlightWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = strings.remainingQuestionsLabel(formatCount(next.remainingCorrect)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MistSilver
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(9.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ElevatedSlate)
                ) {
                    if (next.progressFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(next.progressFraction.coerceAtLeast(0.03f))
                                .height(9.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(visual.secondaryColor, visual.primaryColor)
                                    )
                                )
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = strings.progressLabel(
                        formatCount(next.clampedCurrent),
                        formatCount(next.definition.requiredCorrectAnswers)
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = StarlightWhite
                )
            }
        }
    }
}

@Composable
private fun MilestoneAchievementCard(
    item: MilestoneAchievementItemState,
    language: AppLanguage,
    onClaim: () -> Unit
) {
    val strings = LocalAppStrings.current.achievementsSystem
    val def = item.definition
    val visual = badgeVisualFor(def.style)
    val isLocked = item.status == AchievementStatus.LOCKED
    val isUnlocked = item.status == AchievementStatus.UNLOCKED
    val isClaimed = item.status == AchievementStatus.CLAIMED

    val borderColor = when (item.status) {
        AchievementStatus.UNLOCKED -> MoltenGold.copy(alpha = 0.85f)
        AchievementStatus.CLAIMED -> EmeraldCorrect.copy(alpha = 0.55f)
        AchievementStatus.LOCKED -> SlateBorder
    }

    val statusText = when (item.status) {
        AchievementStatus.LOCKED -> strings.statusLocked
        AchievementStatus.UNLOCKED -> strings.statusUnlocked
        AchievementStatus.CLAIMED -> strings.statusClaimed
    }

    val statusColor = when (item.status) {
        AchievementStatus.LOCKED -> MistSilver
        AchievementStatus.UNLOCKED -> MoltenGold
        AchievementStatus.CLAIMED -> EmeraldCorrect
    }

    GlassSurfaceCard(
        cornerRadius = 18.dp,
        borderColor = borderColor,
        glowAccent = if (isUnlocked) MoltenGold else if (isClaimed) visual.primaryColor else null,
        testTag = "achievement_card_${def.id}",
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isLocked) 0.82f else 1f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Medallion Icon
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(54.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isLocked) ElevatedSlate else visual.primaryColor.copy(alpha = 0.18f),
                        border = BorderStroke(
                            width = if (isUnlocked) 2.dp else 1.5.dp,
                            color = if (isLocked) SlateBorder else visual.primaryColor
                        ),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.background(
                                if (isLocked) {
                                    Brush.radialGradient(listOf(ElevatedSlate, ObsidianVoid))
                                } else {
                                    Brush.radialGradient(
                                        listOf(
                                            visual.primaryColor.copy(alpha = 0.30f),
                                            visual.secondaryColor.copy(alpha = 0.08f)
                                        )
                                    )
                                }
                            )
                        ) {
                            Icon(
                                imageVector = visual.icon,
                                contentDescription = def.localizedTitle(language),
                                tint = if (isLocked) MistSilver.copy(alpha = 0.65f) else visual.primaryColor,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    if (isLocked) {
                        Surface(
                            shape = CircleShape,
                            color = ObsidianVoid,
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier
                                .size(20.dp)
                                .align(Alignment.BottomEnd)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = strings.statusLocked,
                                    tint = MistSilver,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    } else if (isClaimed) {
                        Surface(
                            shape = CircleShape,
                            color = EmeraldCorrect,
                            border = BorderStroke(1.dp, ObsidianVoid),
                            modifier = Modifier
                                .size(20.dp)
                                .align(Alignment.BottomEnd)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = strings.statusClaimed,
                                    tint = ObsidianVoid,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = def.localizedTitle(language),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isLocked) StarlightWhite.copy(alpha = 0.85f) else StarlightWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusColor.copy(alpha = 0.16f),
                            border = BorderStroke(0.8.dp, statusColor.copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("achievement_status_${def.id}")
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = def.localizedDescription(language),
                        style = MaterialTheme.typography.bodySmall,
                        color = MistSilver,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Progress bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ElevatedSlate)
                ) {
                    if (item.progressFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(item.progressFraction.coerceAtLeast(0.03f))
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = when {
                                            isClaimed -> listOf(EmeraldCorrect, visual.primaryColor)
                                            isUnlocked -> listOf(EmberOrange, MoltenGold)
                                            else -> listOf(visual.secondaryColor.copy(alpha = 0.7f), visual.primaryColor.copy(alpha = 0.85f))
                                        }
                                    )
                                )
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = strings.progressLabel(
                        formatCount(item.clampedCurrent),
                        formatCount(def.requiredCorrectAnswers)
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isLocked) MistSilver else StarlightWhite
                )
            }

            Spacer(Modifier.height(10.dp))

            // Reward + Action Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MoltenGold.copy(alpha = if (isLocked) 0.08f else 0.14f),
                    border = BorderStroke(1.dp, MoltenGold.copy(alpha = if (isLocked) 0.25f else 0.5f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        BrainGoldCoin(size = 15.dp)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = strings.rewardCoinsPill(formatCount(def.rewardCoins)),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MoltenGold
                        )
                    }
                }

                when (item.status) {
                    AchievementStatus.UNLOCKED -> {
                        Button(
                            onClick = onClaim,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MoltenGold,
                                contentColor = ObsidianVoid
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("claim_achievement_${def.id}")
                        ) {
                            BrainGoldCoin(size = 16.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = strings.claimRewardButton(formatCount(def.rewardCoins)),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                            )
                        }
                    }
                    AchievementStatus.CLAIMED -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .testTag("claimed_achievement_badge_${def.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldCorrect,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = strings.alreadyClaimedLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = EmeraldCorrect
                            )
                        }
                    }
                    AchievementStatus.LOCKED -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MistSilver.copy(alpha = 0.7f),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "${(item.progressFraction * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MistSilver
                            )
                        }
                    }
                }
            }
        }
    }
}

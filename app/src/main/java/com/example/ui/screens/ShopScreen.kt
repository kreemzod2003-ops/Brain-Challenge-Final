package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Filter2
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.Panorama
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.CoinWallet
import com.example.model.PlayerShopInventory
import com.example.model.ShopAccentStyle
import com.example.model.ShopCatalog
import com.example.model.ShopCategory
import com.example.model.ShopItem
import com.example.model.ShopItemType
import com.example.ui.AppOverviewState
import com.example.ui.ShopFeedbackEvent
import com.example.ui.components.BrainGoldCoin
import com.example.ui.components.BrainTopBar
import com.example.ui.components.EquippedPlayerAvatar
import com.example.ui.components.FramePreviewRing
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.GoldCoinBalancePill
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.PlayerTitleBadge
import com.example.ui.components.ProfileBannerArtwork
import com.example.ui.components.resolveBannerBorderColor
import com.example.ui.components.avatarZoomScale
import com.example.ui.components.resolveAvatarDrawable
import com.example.ui.components.shopAccentColor
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonWrong
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberContainer
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldCorrect
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

private fun formatCount(value: Number): String =
    NumberFormat.getIntegerInstance(Locale.US).format(value)

@Composable
fun ShopScreen(
    overview: AppOverviewState,
    feedbackEvent: ShopFeedbackEvent? = null,
    onBuyItem: (String) -> Unit,
    onToggleEquipItem: (ShopItem) -> Unit,
    onConsumeFeedback: () -> Unit = {},
    onBack: () -> Unit,
    onToggleLanguage: () -> Unit = {}
) {
    BackHandler { onBack() }

    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val shopStrings = strings.coins.shop
    val profile = overview.activeProfile
    val wallet = overview.coinWallet
    val inventory = overview.shopInventory
    val totalCorrectAnswers = (profile?.totalCorrect ?: 0).coerceAtLeast(0)

    var selectedCategory by remember { mutableStateOf(ShopCategory.POWER_UPS) }
    val visibleItems = remember(selectedCategory) { ShopCatalog.itemsForCategory(selectedCategory) }

    LaunchedEffect(feedbackEvent?.eventId) {
        if (feedbackEvent != null) {
            delay(3200L)
            onConsumeFeedback()
        }
    }

    ObsidianBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize()
            ) {
                BrainTopBar(
                    title = shopStrings.screenTitle,
                    onBack = onBack,
                    trailing = {
                        GoldCoinBalancePill(
                            wallet = wallet,
                            testTag = "shop_coin_balance_pill"
                        )
                    }
                )

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .testTag("shop_lazy_list")
                ) {
                    item(key = "shop_subtitle") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storefront,
                                contentDescription = null,
                                tint = MoltenGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = shopStrings.screenSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistSilver
                            )
                        }
                    }

                    item(key = "shop_preview_card") {
                        ShopLivePreviewCard(
                            displayName = profile?.displayName ?: strings.guestDefaultName,
                            photoUrl = profile?.photoUrl,
                            inventory = inventory,
                            language = language
                        )
                    }

                    item(key = "shop_category_tabs") {
                        ShopCategoryTabRow(
                            selectedCategory = selectedCategory,
                            onSelectCategory = { selectedCategory = it }
                        )
                    }

                    items(items = visibleItems, key = { it.id }) { item ->
                        ShopItemCard(
                            item = item,
                            wallet = wallet,
                            inventory = inventory,
                            totalCorrectAnswers = totalCorrectAnswers,
                            language = language,
                            onBuy = { onBuyItem(item.id) },
                            onToggleEquip = { onToggleEquipItem(item) }
                        )
                    }

                    item(key = "shop_earned_only_footer") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MidnightSurface.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .testTag("shop_earned_only_notice")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MoltenGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = shopStrings.earnedOnlyNotice,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MistSilver
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = feedbackEvent != null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                val event = feedbackEvent
                if (event != null) {
                    ShopFeedbackBanner(event = event, language = language)
                }
            }
        }
    }
}

@Composable
private fun ShopLivePreviewCard(
    displayName: String,
    photoUrl: String?,
    inventory: PlayerShopInventory,
    language: AppLanguage
) {
    val shopStrings = LocalAppStrings.current.coins.shop
    val equippedTitle = inventory.equippedTitleItem()
    val equippedBannerId = inventory.equippedBannerId?.takeIf { ShopCatalog.findById(it)?.type == ShopItemType.BANNER }
    val cardBorder = if (equippedBannerId != null) {
        resolveBannerBorderColor(equippedBannerId)
    } else {
        MoltenGold.copy(alpha = 0.48f)
    }

    GlassSurfaceCard(
        cornerRadius = 22.dp,
        borderColor = cardBorder,
        glowAccent = MoltenGold,
        testTag = "shop_preview_card",
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (equippedBannerId != null) {
                ProfileBannerArtwork(
                    bannerId = equippedBannerId,
                    cornerRadius = 22.dp,
                    showBorder = false,
                    showScrim = true,
                    scrimAlpha = 0.46f,
                    modifier = Modifier
                        .matchParentSize()
                        .testTag("shop_preview_banner_bg")
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                EquippedPlayerAvatar(
                    displayName = displayName,
                    photoUrl = photoUrl,
                    equippedAvatarId = inventory.equippedAvatarId,
                    equippedFrameId = inventory.equippedFrameId,
                    size = 64.dp,
                    modifier = Modifier.testTag("shop_preview_avatar")
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = shopStrings.previewHeader,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MoltenGold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = StarlightWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(5.dp))
                    if (equippedTitle != null) {
                        PlayerTitleBadge(
                            titleItem = equippedTitle,
                            language = language,
                            testTag = "shop_preview_title_badge"
                        )
                    } else {
                        Text(
                            text = shopStrings.defaultTitlePlaceholder,
                            style = MaterialTheme.typography.labelSmall,
                            color = MistSilver.copy(alpha = 0.72f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                InventoryCountChip(
                    icon = Icons.Rounded.Lightbulb,
                    label = shopStrings.stockHintsShort(inventory.hintCount),
                    accent = MoltenGold,
                    testTag = "shop_stock_hints"
                )
                InventoryCountChip(
                    icon = Icons.Rounded.Filter2,
                    label = shopStrings.stockRemoveTwoShort(inventory.removeTwoCount),
                    accent = shopAccentColor(ShopAccentStyle.CYAN),
                    testTag = "shop_stock_remove_two"
                )
                if (inventory.extraTimeCount > 0) {
                    InventoryCountChip(
                        icon = Icons.Rounded.MoreTime,
                        label = shopStrings.stockExtraTimeShort(inventory.extraTimeCount),
                        accent = EmeraldCorrect,
                        testTag = "shop_stock_extra_time"
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun InventoryCountChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MidnightNavy.copy(alpha = 0.85f),
        border = BorderStroke(0.9.dp, accent.copy(alpha = 0.42f)),
        modifier = Modifier
            .semantics(mergeDescendants = true) {}
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold
                ),
                color = StarlightWhite,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ShopCategoryTabRow(
    selectedCategory: ShopCategory,
    onSelectCategory: (ShopCategory) -> Unit
) {
    val shopStrings = LocalAppStrings.current.coins.shop
    val tabs = listOf(
        Triple(ShopCategory.POWER_UPS, shopStrings.tabPowerUps, Icons.Rounded.Bolt),
        Triple(ShopCategory.AVATARS, shopStrings.tabAvatars, Icons.Rounded.Person),
        Triple(ShopCategory.FRAMES, shopStrings.tabFrames, Icons.Rounded.Shield),
        Triple(ShopCategory.TITLES, shopStrings.tabTitles, Icons.Rounded.AutoAwesome),
        Triple(ShopCategory.BANNERS, shopStrings.tabBanners, Icons.Rounded.Panorama)
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 2.dp)
    ) {
        tabs.forEach { (category, label, icon) ->
            val selected = selectedCategory == category
            Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) MoltenGold else MidnightSurface.copy(alpha = 0.90f),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) MoltenGold else SlateBorder
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable { onSelectCategory(category) }
                    .testTag("shop_tab_${category.name.lowercase()}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) ObsidianVoid else MoltenGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (selected) ObsidianVoid else StarlightWhite,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ShopItemCard(
    item: ShopItem,
    wallet: CoinWallet,
    inventory: PlayerShopInventory,
    totalCorrectAnswers: Int,
    language: AppLanguage,
    onBuy: () -> Unit,
    onToggleEquip: () -> Unit
) {
    val shopStrings = LocalAppStrings.current.coins.shop
    val accent = shopAccentColor(item.accentStyle)
    val isOwnedUnique = item.isUnique && inventory.isOwned(item.id)
    val isEquipped = isOwnedUnique && inventory.isEquipped(item.id)
    val consumableCount = if (!item.isUnique) inventory.countFor(item.type) else 0
    val isUnlocked = item.isUnlockedFor(totalCorrectAnswers)
    val canAfford = wallet.balance >= item.priceCoins
    val canBuy = isUnlocked && canAfford
    val formattedPrice = formatCount(item.priceCoins)
    val badge = item.localizedBadge(language)

    GlassSurfaceCard(
        cornerRadius = 20.dp,
        borderColor = when {
            isEquipped -> MoltenGold.copy(alpha = 0.85f)
            isOwnedUnique -> EmeraldCorrect.copy(alpha = 0.55f)
            !isUnlocked -> SlateBorder.copy(alpha = 0.85f)
            else -> accent.copy(alpha = 0.35f)
        },
        glowAccent = if (isEquipped) MoltenGold else accent.copy(alpha = if (isUnlocked) 0.5f else 0.16f),
        testTag = "shop_item_${item.id}",
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            if (item.type == ShopItemType.BANNER) {
                ProfileBannerArtwork(
                    bannerId = item.id,
                    cornerRadius = 14.dp,
                    showBorder = true,
                    showScrim = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .testTag("shop_banner_preview_${item.id}")
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.localizedName(language),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = StarlightWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isOwnedUnique) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = EmeraldContainer,
                            border = BorderStroke(0.8.dp, EmeraldCorrect.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = shopStrings.ownedBadge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = EmeraldCorrect,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.localizedDescription(language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MistSilver,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ShopItemVisual(item = item, accent = accent, language = language)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.localizedName(language),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = StarlightWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (badge != null && !isOwnedUnique) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accent.copy(alpha = 0.18f),
                                border = BorderStroke(0.8.dp, accent.copy(alpha = 0.65f))
                            ) {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }
                        } else if (isOwnedUnique) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = EmeraldContainer,
                                border = BorderStroke(0.8.dp, EmeraldCorrect.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = shopStrings.ownedBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = EmeraldCorrect,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.localizedDescription(language),
                        style = MaterialTheme.typography.bodySmall,
                        color = MistSilver,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!item.isUnique && consumableCount > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = shopStrings.ownedCountLabel(consumableCount),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MoltenGold,
                            modifier = Modifier.testTag("shop_owned_count_${item.id}")
                        )
                    }
                }
            }
            }

            if (!isOwnedUnique && item.hasUnlockRequirement) {
                val required = item.requiredCorrectAnswers
                val clampedCurrent = totalCorrectAnswers.coerceIn(0, required)
                val progressFraction = (clampedCurrent.toFloat() / required.toFloat()).coerceIn(0f, 1f)
                val formattedCurrent = formatCount(clampedCurrent)
                val formattedRequired = formatCount(required)

                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isUnlocked) {
                        EmeraldContainer.copy(alpha = 0.55f)
                    } else {
                        MidnightNavy.copy(alpha = 0.82f)
                    },
                    border = BorderStroke(
                        0.9.dp,
                        if (isUnlocked) EmeraldCorrect.copy(alpha = 0.5f) else SlateBorder.copy(alpha = 0.9f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shop_unlock_${item.id}")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = if (isUnlocked) EmeraldCorrect else MoltenGold,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isUnlocked) {
                                        shopStrings.unlockedReadyLabel
                                    } else {
                                        shopStrings.unlockRequirementShort(formattedRequired)
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isUnlocked) EmeraldCorrect else StarlightWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = shopStrings.unlockProgressLabel(formattedCurrent, formattedRequired),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (isUnlocked) EmeraldCorrect else MistSilver,
                                maxLines = 1
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            color = if (isUnlocked) EmeraldCorrect else MoltenGold,
                            trackColor = ElevatedSlate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (!isOwnedUnique) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(MidnightNavy.copy(alpha = 0.78f), RoundedCornerShape(50))
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                            .semantics(mergeDescendants = true) {}
                            .testTag("shop_price_${item.id}")
                    ) {
                        BrainGoldCoin(size = 20.dp, showGlow = false)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = formattedPrice,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = when {
                                !isUnlocked -> MistSilver
                                canAfford -> MoltenGold
                                else -> CrimsonWrong
                            }
                        )
                    }

                    Button(
                        onClick = onBuy,
                        enabled = isUnlocked,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (canBuy) MoltenGold else ElevatedSlate,
                            contentColor = if (canBuy) ObsidianVoid else MistSilver,
                            disabledContainerColor = ElevatedSlate.copy(alpha = 0.72f),
                            disabledContentColor = MistSilver.copy(alpha = 0.78f)
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("shop_action_${item.id}")
                    ) {
                        if (!isUnlocked) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = shopStrings.lockedButton,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                        } else {
                            Text(
                                text = shopStrings.buyButton(item.priceCoins).replace(
                                    item.priceCoins.toString(),
                                    formattedPrice
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (isEquipped) shopStrings.unequipHint else shopStrings.alreadyOwnedLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isEquipped) MoltenGold else EmeraldCorrect
                    )

                    if (isEquipped) {
                        OutlinedButton(
                            onClick = onToggleEquip,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.2.dp, MoltenGold),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = EmberContainer.copy(alpha = 0.55f),
                                contentColor = MoltenGold
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("shop_action_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = shopStrings.equippedButton,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    } else {
                        Button(
                            onClick = onToggleEquip,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldCorrect,
                                contentColor = ObsidianVoid
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("shop_action_${item.id}")
                        ) {
                            Text(
                                text = shopStrings.equipButton,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopItemVisual(
    item: ShopItem,
    accent: Color,
    language: AppLanguage
) {
    when (item.type) {
        ShopItemType.AVATAR -> {
            val resId = resolveAvatarDrawable(item.id)
            val zoom = avatarZoomScale(item.id)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(MidnightSurface)
            ) {
                if (resId != null) {
                    Image(
                        painter = painterResource(id = resId),
                        contentDescription = item.localizedName(language),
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
            }
        }
        ShopItemType.FRAME -> {
            FramePreviewRing(frameId = item.id, size = 58.dp)
        }
        ShopItemType.TITLE -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = accent.copy(alpha = 0.16f),
                border = BorderStroke(1.2.dp, accent.copy(alpha = 0.65f)),
                modifier = Modifier.size(58.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
        else -> {
            val icon = when (item.type) {
                ShopItemType.CONSUMABLE_HINT,
                ShopItemType.CONSUMABLE_HINT_BUNDLE -> Icons.Rounded.Lightbulb
                ShopItemType.CONSUMABLE_REMOVE_TWO -> Icons.Rounded.Filter2
                ShopItemType.CONSUMABLE_EXTRA_TIME -> Icons.Rounded.MoreTime
                ShopItemType.AVATAR,
                ShopItemType.FRAME,
                ShopItemType.TITLE,
                ShopItemType.BANNER -> Icons.Rounded.Bolt
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = accent.copy(alpha = 0.16f),
                border = BorderStroke(1.2.dp, accent.copy(alpha = 0.55f)),
                modifier = Modifier.size(58.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.background(
                        Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.25f), Color.Transparent)
                        )
                    )
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ShopFeedbackBanner(
    event: ShopFeedbackEvent,
    language: AppLanguage
) {
    val shopStrings = LocalAppStrings.current.coins.shop
    val (bg, border, icon, text) = when (event) {
        is ShopFeedbackEvent.Purchased -> Quad(
            EmeraldContainer,
            EmeraldCorrect,
            Icons.Rounded.CheckCircle,
            shopStrings.purchasedBanner(event.item.localizedName(language))
        )
        is ShopFeedbackEvent.Equipped -> Quad(
            EmberContainer,
            MoltenGold,
            Icons.Rounded.AutoAwesome,
            if (event.equipped) {
                shopStrings.equippedBanner(event.item.localizedName(language))
            } else {
                shopStrings.unequippedBanner(event.item.localizedName(language))
            }
        )
        is ShopFeedbackEvent.AlreadyOwned -> Quad(
            MidnightSurface,
            MoltenGold,
            Icons.Rounded.Info,
            shopStrings.alreadyOwnedLabel
        )
        is ShopFeedbackEvent.InsufficientCoins -> {
            val needed = (event.item.priceCoins - event.balance).coerceAtLeast(1L)
            Quad(
                CrimsonContainer,
                CrimsonWrong,
                Icons.Rounded.WarningAmber,
                shopStrings.insufficientCoinsBanner(needed).replace(needed.toString(), formatCount(needed))
            )
        }
        is ShopFeedbackEvent.Locked -> {
            val remaining = (event.requiredCorrectAnswers - event.currentCorrectAnswers).coerceAtLeast(1)
            Quad(
                MidnightSurface,
                MoltenGold,
                Icons.Rounded.Lock,
                shopStrings.lockedBanner(formatCount(event.requiredCorrectAnswers), formatCount(remaining))
            )
        }
        is ShopFeedbackEvent.Error -> Quad(
            CrimsonContainer,
            CrimsonWrong,
            Icons.Rounded.WarningAmber,
            shopStrings.genericErrorBanner
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg.copy(alpha = 0.96f),
        border = BorderStroke(1.2.dp, border.copy(alpha = 0.85f)),
        shadowElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .testTag("shop_feedback_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = border,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = StarlightWhite,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

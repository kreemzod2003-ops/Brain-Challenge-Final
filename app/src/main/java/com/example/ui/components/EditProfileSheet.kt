package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.PlayerProfileEntity
import com.example.model.CosmeticSlot
import com.example.model.CountryCatalog
import com.example.model.NameChangeResult
import com.example.model.NameValidationResult
import com.example.model.PlayerNameValidator
import com.example.model.PlayerShopInventory
import com.example.model.ProfileCoverCatalog
import com.example.model.ShopCatalog
import com.example.model.ShopCategory
import com.example.model.ShopItem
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileSheet(
    profile: PlayerProfileEntity,
    inventory: PlayerShopInventory,
    coinBalance: Long,
    isNameChanging: Boolean,
    nameChangeResult: NameChangeResult?,
    onDismiss: () -> Unit,
    onEquipCosmetic: (CosmeticSlot, String?) -> Unit,
    onSelectCover: (coverId: String?, customCoverUri: String?) -> Unit,
    onSelectCustomAvatar: (customAvatarUri: String?) -> Unit,
    onChangeNamePaid: (String) -> Unit,
    onClearNameFeedback: () -> Unit,
    onChangeCountry: (String) -> Unit,
    onOpenShop: () -> Unit
) {
    val language = LocalAppLanguage.current
    val appStrings = LocalAppStrings.current
    val strings = appStrings.profileCustomization
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Appearance, 1=Inventory, 2=Identity
    var showCountryPicker by remember { mutableStateOf(false) }
    var nameDraft by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var mediaMessage by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = ProfileMediaStorage.savePickedImage(context, uri, profile.playerId, "avatar")
                saved.onSuccess { path ->
                    onSelectCustomAvatar(path)
                    mediaMessage = strings.mediaSavedBanner to true
                }.onFailure {
                    mediaMessage = strings.mediaErrorBanner to false
                }
            }
        }
    }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = ProfileMediaStorage.savePickedImage(context, uri, profile.playerId, "cover")
                saved.onSuccess { path ->
                    onSelectCover(profile.coverId, path)
                    mediaMessage = strings.mediaSavedBanner to true
                }.onFailure {
                    mediaMessage = strings.mediaErrorBanner to false
                }
            }
        }
    }

    val ownedAvatars = remember(inventory.ownedItemIds) {
        ShopCatalog.itemsForCategory(ShopCategory.AVATARS).filter { it.id in inventory.ownedItemIds }
    }
    val ownedFrames = remember(inventory.ownedItemIds) {
        ShopCatalog.itemsForCategory(ShopCategory.FRAMES).filter { it.id in inventory.ownedItemIds }
    }
    val ownedTitles = remember(inventory.ownedItemIds) {
        ShopCatalog.itemsForCategory(ShopCategory.TITLES).filter { it.id in inventory.ownedItemIds }
    }
    val ownedBanners = remember(inventory.ownedItemIds) {
        ShopCatalog.itemsForCategory(ShopCategory.BANNERS).filter { it.id in inventory.ownedItemIds }
    }
    val totalOwnedCount = ownedAvatars.size + ownedFrames.size + ownedTitles.size + ownedBanners.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MidnightSurface,
        dragHandle = null,
        modifier = Modifier.testTag("edit_profile_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.editProfileTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = StarlightWhite,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("edit_profile_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = appStrings.closeAction,
                        tint = MistSilver
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // 3 Tabs: Appearance / Inventory / Name & Country
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetTabPill(
                    label = strings.tabAppearance,
                    icon = Icons.Rounded.Palette,
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f).testTag("edit_tab_appearance")
                )
                SheetTabPill(
                    label = strings.tabInventory,
                    icon = Icons.Rounded.Inventory2,
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f).testTag("edit_tab_inventory")
                )
                SheetTabPill(
                    label = strings.tabIdentity,
                    icon = Icons.Rounded.Edit,
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    modifier = Modifier.weight(1f).testTag("edit_tab_identity")
                )
            }

            Spacer(Modifier.height(12.dp))

            mediaMessage?.let { (msg, isOk) ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = (if (isOk) EmeraldCorrect else CrimsonWrong).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, (if (isOk) EmeraldCorrect else CrimsonWrong).copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                ) {
                    Text(
                        text = msg,
                        color = if (isOk) EmeraldCorrect else CrimsonWrong,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (selectedTab) {
                    0 -> AppearanceTabContent(
                        profile = profile,
                        inventory = inventory,
                        ownedAvatars = ownedAvatars,
                        ownedFrames = ownedFrames,
                        ownedTitles = ownedTitles,
                        ownedBanners = ownedBanners,
                        onUploadCover = {
                            coverPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onSelectBuiltInCover = { id -> onSelectCover(id, null) },
                        onUploadAvatar = {
                            avatarPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onResetAvatar = { onSelectCustomAvatar(null) },
                        onEquipCosmetic = onEquipCosmetic,
                        onOpenShop = {
                            onDismiss()
                            onOpenShop()
                        }
                    )
                    1 -> InventoryTabContent(
                        inventory = inventory,
                        ownedAvatars = ownedAvatars,
                        ownedFrames = ownedFrames,
                        ownedTitles = ownedTitles,
                        ownedBanners = ownedBanners,
                        totalOwnedCount = totalOwnedCount,
                        onEquipCosmetic = onEquipCosmetic,
                        onOpenShop = {
                            onDismiss()
                            onOpenShop()
                        }
                    )
                    else -> IdentityTabContent(
                        profile = profile,
                        coinBalance = coinBalance,
                        nameDraft = nameDraft,
                        onNameDraftChange = {
                            nameDraft = it.take(PlayerNameValidator.MAX_NAME_LENGTH)
                            onClearNameFeedback()
                        },
                        isNameChanging = isNameChanging,
                        nameChangeResult = nameChangeResult,
                        onSubmitNameChange = { onChangeNamePaid(nameDraft) },
                        onOpenCountryPicker = { showCountryPicker = true }
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showCountryPicker) {
        CountryPickerDialog(
            selectedCountryCode = profile.countryCode,
            onSelect = { country ->
                onChangeCountry(country.code)
                showCountryPicker = false
            },
            onDismiss = { showCountryPicker = false }
        )
    }
}

@Composable
private fun SheetTabPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MoltenGold.copy(alpha = 0.2f) else ElevatedSlate,
        border = BorderStroke(
            1.dp,
            if (selected) MoltenGold.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.10f)
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MoltenGold else MistSilver,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (selected) MoltenGold else StarlightWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AppearanceTabContent(
    profile: PlayerProfileEntity,
    inventory: PlayerShopInventory,
    ownedAvatars: List<ShopItem>,
    ownedFrames: List<ShopItem>,
    ownedTitles: List<ShopItem>,
    ownedBanners: List<ShopItem>,
    onUploadCover: () -> Unit,
    onSelectBuiltInCover: (String) -> Unit,
    onUploadAvatar: () -> Unit,
    onResetAvatar: () -> Unit,
    onEquipCosmetic: (CosmeticSlot, String?) -> Unit,
    onOpenShop: () -> Unit
) {
    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current.profileCustomization

    // Cover Image section
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = strings.coverImageSectionTitle,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = StarlightWhite
        )
        ProfileCoverArtwork(
            coverId = profile.coverId,
            customCoverUri = profile.customCoverUri,
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, MoltenGold.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onUploadCover,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.6f)),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("upload_cover_button")
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, null, tint = MoltenGold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.uploadCoverButton, color = MoltenGold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!profile.customCoverUri.isNullOrBlank()) {
                OutlinedButton(
                    onClick = { onSelectBuiltInCover(profile.coverId ?: ProfileCoverCatalog.DEFAULT_COVER_ID) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, null, tint = MistSilver, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.resetCoverButton, color = MistSilver, maxLines = 1)
                }
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ProfileCoverCatalog.allCovers, key = { it.id }) { cover ->
                val selected = profile.customCoverUri.isNullOrBlank() &&
                    (profile.coverId ?: ProfileCoverCatalog.DEFAULT_COVER_ID) == cover.id
                Box(
                    modifier = Modifier
                        .width(104.dp)
                        .height(58.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) MoltenGold else Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectBuiltInCover(cover.id) }
                        .testTag("cover_option_${cover.id}")
                ) {
                    ProfileCoverArtwork(coverId = cover.id, modifier = Modifier.matchParentSize())
                    Text(
                        text = cover.localizedTitle(language),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = StarlightWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MoltenGold,
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(16.dp)
                        )
                    }
                }
            }
        }
    }

    // Profile Picture section
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = strings.profilePictureSectionTitle,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = StarlightWhite
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EquippedPlayerAvatar(
                displayName = profile.displayName,
                photoUrl = profile.photoUrl,
                equippedAvatarId = inventory.equippedAvatarId,
                equippedFrameId = inventory.equippedFrameId,
                customAvatarUri = profile.customAvatarUri,
                size = 56.dp
            )
            OutlinedButton(
                onClick = onUploadAvatar,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.6f)),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("upload_avatar_button")
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, null, tint = MoltenGold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.uploadPhotoButton, color = MoltenGold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!profile.customAvatarUri.isNullOrBlank()) {
                IconButton(onClick = onResetAvatar, modifier = Modifier.testTag("reset_avatar_button")) {
                    Icon(Icons.Rounded.Refresh, contentDescription = strings.resetPhotoButton, tint = MistSilver)
                }
            }
        }
        OwnedSlotRow(
            title = strings.ownedAvatarsTitle,
            items = ownedAvatars,
            equippedId = inventory.equippedAvatarId,
            slot = CosmeticSlot.AVATAR,
            onEquip = onEquipCosmetic,
            onOpenShop = onOpenShop
        )
    }

    // Owned Banners, Frames, Titles
    OwnedSlotRow(
        title = strings.ownedBannersTitle,
        items = ownedBanners,
        equippedId = inventory.equippedBannerId,
        slot = CosmeticSlot.BANNER,
        onEquip = onEquipCosmetic,
        onOpenShop = onOpenShop
    )
    OwnedSlotRow(
        title = strings.ownedFramesTitle,
        items = ownedFrames,
        equippedId = inventory.equippedFrameId,
        slot = CosmeticSlot.FRAME,
        onEquip = onEquipCosmetic,
        onOpenShop = onOpenShop
    )
    OwnedSlotRow(
        title = strings.ownedTitlesTitle,
        items = ownedTitles,
        equippedId = inventory.equippedTitleId,
        slot = CosmeticSlot.TITLE,
        onEquip = onEquipCosmetic,
        onOpenShop = onOpenShop
    )
}

@Composable
private fun OwnedSlotRow(
    title: String,
    items: List<ShopItem>,
    equippedId: String?,
    slot: CosmeticSlot,
    onEquip: (CosmeticSlot, String?) -> Unit,
    onOpenShop: () -> Unit
) {
    val language = LocalAppLanguage.current
    val appStrings = LocalAppStrings.current
    val strings = appStrings.profileCustomization
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = StarlightWhite
        )
        if (items.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ElevatedSlate.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenShop)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Storefront, null, tint = MoltenGold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${strings.noOwnedItemsYet} • ${strings.openShopToUnlock}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MistSilver
                    )
                }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.id }) { item ->
                    val isEquipped = equippedId == item.id
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isEquipped) MoltenGold.copy(alpha = 0.18f) else ElevatedSlate,
                        border = BorderStroke(
                            if (isEquipped) 1.5.dp else 1.dp,
                            if (isEquipped) MoltenGold else Color.White.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable {
                                onEquip(slot, if (isEquipped) null else item.id)
                            }
                            .testTag("edit_equip_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when (slot) {
                                CosmeticSlot.FRAME -> FramePreviewRing(frameId = item.id, size = 30.dp)
                                CosmeticSlot.AVATAR -> EquippedPlayerAvatar(
                                    displayName = "",
                                    photoUrl = null,
                                    equippedAvatarId = item.id,
                                    size = 30.dp
                                )
                                CosmeticSlot.BANNER -> Box(
                                    modifier = Modifier
                                        .width(56.dp)
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                ) {
                                    ProfileBannerArtwork(
                                        bannerId = item.id,
                                        cornerRadius = 6.dp,
                                        showBorder = true,
                                        modifier = Modifier.matchParentSize()
                                    )
                                }
                                CosmeticSlot.TITLE -> Unit
                            }
                            Column {
                                Text(
                                    text = item.localizedName(language),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (isEquipped) MoltenGold else StarlightWhite,
                                    maxLines = 1
                                )
                                Text(
                                    text = if (isEquipped) appStrings.coins.shop.equippedButton else appStrings.coins.shop.equipButton,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isEquipped) EmeraldCorrect else MistSilver
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InventoryTabContent(
    inventory: PlayerShopInventory,
    ownedAvatars: List<ShopItem>,
    ownedFrames: List<ShopItem>,
    ownedTitles: List<ShopItem>,
    ownedBanners: List<ShopItem>,
    totalOwnedCount: Int,
    onEquipCosmetic: (CosmeticSlot, String?) -> Unit,
    onOpenShop: () -> Unit
) {
    val shopStrings = LocalAppStrings.current.coins.shop
    val strings = LocalAppStrings.current.profileCustomization

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ElevatedSlate,
        border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth().testTag("inventory_summary_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = strings.inventorySummaryLabel(totalOwnedCount),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MoltenGold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(shape = RoundedCornerShape(10.dp), color = ObsidianVoid.copy(alpha = 0.6f), modifier = Modifier.weight(1f)) {
                    Text(
                        text = shopStrings.stockHintsShort(inventory.hintCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = StarlightWhite,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(10.dp), color = ObsidianVoid.copy(alpha = 0.6f), modifier = Modifier.weight(1f)) {
                    Text(
                        text = shopStrings.stockRemoveTwoShort(inventory.removeTwoCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = StarlightWhite,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }

    OwnedSlotRow(strings.ownedBannersTitle, ownedBanners, inventory.equippedBannerId, CosmeticSlot.BANNER, onEquipCosmetic, onOpenShop)
    OwnedSlotRow(strings.ownedAvatarsTitle, ownedAvatars, inventory.equippedAvatarId, CosmeticSlot.AVATAR, onEquipCosmetic, onOpenShop)
    OwnedSlotRow(strings.ownedFramesTitle, ownedFrames, inventory.equippedFrameId, CosmeticSlot.FRAME, onEquipCosmetic, onOpenShop)
    OwnedSlotRow(strings.ownedTitlesTitle, ownedTitles, inventory.equippedTitleId, CosmeticSlot.TITLE, onEquipCosmetic, onOpenShop)
}

@Composable
private fun IdentityTabContent(
    profile: PlayerProfileEntity,
    coinBalance: Long,
    nameDraft: String,
    onNameDraftChange: (String) -> Unit,
    isNameChanging: Boolean,
    nameChangeResult: NameChangeResult?,
    onSubmitNameChange: () -> Unit,
    onOpenCountryPicker: () -> Unit
) {
    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current.profileCustomization
    val cost = PlayerNameValidator.NAME_CHANGE_COST_COINS
    val country = remember(profile.countryCode) { CountryCatalog.findByCode(profile.countryCode) }

    // Paid Change Name card (125 gold coins)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ElevatedSlate,
        border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.30f)),
        modifier = Modifier.fillMaxWidth().testTag("change_name_section")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = strings.changeNameTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = StarlightWhite,
                    modifier = Modifier.weight(1f)
                )
                Surface(shape = RoundedCornerShape(999.dp), color = MoltenGold.copy(alpha = 0.18f)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BrainGoldCoin(size = 14.dp)
                        Text(
                            text = strings.changeNameCostBadge(cost),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MoltenGold
                        )
                    }
                }
            }
            Text(
                text = strings.changeNameSubtitle(cost),
                style = MaterialTheme.typography.bodySmall,
                color = MistSilver
            )
            OutlinedTextField(
                value = nameDraft,
                onValueChange = onNameDraftChange,
                label = { Text(strings.newNameFieldLabel) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MoltenGold,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                    focusedContainerColor = ObsidianVoid.copy(alpha = 0.6f),
                    unfocusedContainerColor = ObsidianVoid.copy(alpha = 0.45f),
                    focusedTextColor = StarlightWhite,
                    unfocusedTextColor = StarlightWhite
                ),
                modifier = Modifier.fillMaxWidth().testTag("change_name_input")
            )

            nameChangeResult?.let { result ->
                val (msg, isOk) = when (result) {
                    is NameChangeResult.Success -> strings.nameChangedSuccess(result.newName) to true
                    is NameChangeResult.InvalidName -> when (result.reason) {
                        NameValidationResult.TooShort -> strings.nameTooShortError
                        NameValidationResult.TooLong -> strings.nameTooLongError
                        NameValidationResult.InvalidCharacters -> strings.nameInvalidCharsError
                        NameValidationResult.Inappropriate -> strings.nameInappropriateError
                        is NameValidationResult.Valid -> ""
                    } to false
                    NameChangeResult.SameName -> strings.nameSameError to false
                    NameChangeResult.NameTaken -> strings.nameTakenError to false
                    is NameChangeResult.InsufficientCoins -> strings.nameInsufficientCoinsError(
                        (result.requiredCoins - result.currentCoins).coerceAtLeast(0L),
                        result.requiredCoins
                    ) to false
                    is NameChangeResult.Error -> result.message to false
                }
                if (msg.isNotBlank()) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isOk) EmeraldCorrect else CrimsonWrong,
                        modifier = Modifier.testTag("change_name_feedback_text")
                    )
                }
            }

            Button(
                onClick = onSubmitNameChange,
                enabled = !isNameChanging,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MoltenGold,
                    contentColor = ObsidianVoid
                ),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("change_name_save_button")
            ) {
                if (isNameChanging) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ObsidianVoid)
                } else {
                    Text(
                        text = strings.saveNameButton(cost),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
            Text(
                text = "${LocalAppStrings.current.coins.balanceLabel}: $coinBalance",
                style = MaterialTheme.typography.labelSmall,
                color = MistSilver
            )
        }
    }

    // Country & Flag selector
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ElevatedSlate,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenCountryPicker)
                .padding(14.dp)
                .testTag("edit_country_button"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (country != null) {
                Text(text = country.flagEmoji, fontSize = 26.sp)
            } else {
                Icon(Icons.Rounded.Public, contentDescription = null, tint = MoltenGold, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.countrySectionTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MistSilver
                )
                Text(
                    text = country?.localizedName(language) ?: strings.countryNotSelected,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = StarlightWhite
                )
            }
            Text(
                text = strings.changeCountryButton,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MoltenGold
            )
        }
    }
}

package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.model.CosmeticSlot
import com.example.model.ShopItem
import com.example.model.ShopItemType
import kotlinx.coroutines.flow.Flow

sealed interface DaoPurchaseOutcome {
    data class Success(
        val wallet: CoinWalletEntity,
        val inventory: PlayerInventoryEntity
    ) : DaoPurchaseOutcome

    data object AlreadyOwned : DaoPurchaseOutcome
    data class InsufficientCoins(val balance: Long) : DaoPurchaseOutcome
    data class Locked(
        val requiredCorrectAnswers: Int,
        val currentCorrectAnswers: Int
    ) : DaoPurchaseOutcome
    data object Invalid : DaoPurchaseOutcome
}

sealed interface DaoNameChangeOutcome {
    data class Success(val wallet: CoinWalletEntity, val profile: PlayerProfileEntity) : DaoNameChangeOutcome
    data object ProfileMissing : DaoNameChangeOutcome
    data object SameName : DaoNameChangeOutcome
    data object NameTaken : DaoNameChangeOutcome
    data class InsufficientCoins(val balance: Long) : DaoNameChangeOutcome
}

@Dao
interface ShopDao {

    @Query("SELECT * FROM player_inventory WHERE playerId = :playerId LIMIT 1")
    fun observeInventory(playerId: String): Flow<PlayerInventoryEntity?>

    @Query("SELECT * FROM player_inventory WHERE playerId = :playerId LIMIT 1")
    suspend fun getInventory(playerId: String): PlayerInventoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInventory(inventory: PlayerInventoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPurchaseIgnore(purchase: ShopPurchaseEntity): Long

    @Query("SELECT * FROM shop_purchases WHERE playerId = :playerId ORDER BY purchasedAt DESC")
    suspend fun getPurchases(playerId: String): List<ShopPurchaseEntity>

    @Query("SELECT * FROM coin_wallets WHERE playerId = :playerId LIMIT 1")
    suspend fun getWalletInternal(playerId: String): CoinWalletEntity?

    @Query("SELECT totalCorrect FROM player_profiles WHERE playerId = :playerId LIMIT 1")
    suspend fun getTotalCorrectInternal(playerId: String): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWalletInternal(wallet: CoinWalletEntity)

    @Query("SELECT * FROM player_profiles WHERE playerId = :playerId LIMIT 1")
    suspend fun getProfileInternal(playerId: String): PlayerProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfileInternal(profile: PlayerProfileEntity)

    @Query(
        """
        SELECT COUNT(*) FROM player_profiles
        WHERE LOWER(TRIM(displayName)) = :normalizedName
          AND playerId != :excludePlayerId
        """
    )
    suspend fun countOtherProfilesWithName(normalizedName: String, excludePlayerId: String): Int

    @Transaction
    suspend fun changeDisplayNameAtomically(
        playerId: String,
        newName: String,
        costCoins: Long,
        nowMs: Long
    ): DaoNameChangeOutcome {
        val profile = getProfileInternal(playerId) ?: return DaoNameChangeOutcome.ProfileMissing
        val cleanNew = newName.trim()
        val normalizedNew = cleanNew.lowercase(java.util.Locale.ROOT)
        val normalizedOld = profile.displayName.trim().lowercase(java.util.Locale.ROOT)
        if (normalizedNew == normalizedOld) {
            return DaoNameChangeOutcome.SameName
        }
        if (countOtherProfilesWithName(normalizedNew, playerId) > 0) {
            return DaoNameChangeOutcome.NameTaken
        }
        val wallet = getWalletInternal(playerId) ?: CoinWalletEntity(playerId = playerId)
        val currentBalance = wallet.balance.coerceAtLeast(0L)
        if (currentBalance < costCoins) {
            return DaoNameChangeOutcome.InsufficientCoins(currentBalance)
        }
        val updatedWallet = wallet.copy(
            balance = currentBalance - costCoins,
            lifetimeSpent = wallet.lifetimeSpent.coerceAtLeast(0L) + costCoins,
            updatedAt = nowMs
        )
        upsertWalletInternal(updatedWallet)
        val updatedProfile = profile.copy(
            displayName = cleanNew,
            lastPlayedAt = nowMs
        )
        upsertProfileInternal(updatedProfile)
        return DaoNameChangeOutcome.Success(updatedWallet, updatedProfile)
    }

    @Transaction
    suspend fun recordSyncedNameChange(
        playerId: String,
        newName: String,
        remainingBalance: Long,
        lifetimeSpent: Long,
        nowMs: Long
    ) {
        val profile = getProfileInternal(playerId) ?: return
        upsertProfileInternal(profile.copy(displayName = newName.trim(), lastPlayedAt = nowMs))
        val wallet = getWalletInternal(playerId) ?: CoinWalletEntity(playerId = playerId)
        upsertWalletInternal(
            wallet.copy(
                balance = remainingBalance.coerceAtLeast(0L),
                lifetimeSpent = maxOf(wallet.lifetimeSpent, lifetimeSpent),
                updatedAt = nowMs
            )
        )
    }

    @Transaction
    suspend fun purchaseItemAtomically(
        playerId: String,
        item: ShopItem,
        purchaseId: String,
        nowMs: Long
    ): DaoPurchaseOutcome {
        if (playerId.isBlank() || purchaseId.isBlank() || item.priceCoins <= 0L) {
            return DaoPurchaseOutcome.Invalid
        }

        val currentInv = getInventory(playerId) ?: PlayerInventoryEntity(playerId = playerId)
        val ownedSet = parseOwnedIds(currentInv.ownedItemIdsCsv).toMutableSet()

        if (item.isUnique && item.id in ownedSet) {
            return DaoPurchaseOutcome.AlreadyOwned
        }

        if (item.hasUnlockRequirement) {
            val currentCorrect = (getTotalCorrectInternal(playerId) ?: 0).coerceAtLeast(0)
            if (currentCorrect < item.requiredCorrectAnswers) {
                return DaoPurchaseOutcome.Locked(
                    requiredCorrectAnswers = item.requiredCorrectAnswers,
                    currentCorrectAnswers = currentCorrect
                )
            }
        }

        val wallet = getWalletInternal(playerId) ?: CoinWalletEntity(playerId = playerId)
        val currentBalance = wallet.balance.coerceAtLeast(0L)
        if (currentBalance < item.priceCoins) {
            return DaoPurchaseOutcome.InsufficientCoins(currentBalance)
        }

        val inserted = insertPurchaseIgnore(
            ShopPurchaseEntity(
                purchaseId = purchaseId,
                playerId = playerId,
                itemId = item.id,
                pricePaid = item.priceCoins,
                quantity = item.quantityGranted.coerceAtLeast(1),
                purchasedAt = nowMs
            )
        )
        if (inserted == -1L) {
            return DaoPurchaseOutcome.Invalid
        }

        val updatedWallet = wallet.copy(
            balance = currentBalance - item.priceCoins,
            lifetimeSpent = wallet.lifetimeSpent.coerceAtLeast(0L) + item.priceCoins,
            updatedAt = nowMs
        )
        upsertWalletInternal(updatedWallet)

        val updatedInv = when (item.type) {
            ShopItemType.CONSUMABLE_HINT,
            ShopItemType.CONSUMABLE_HINT_BUNDLE -> currentInv.copy(
                hintCount = currentInv.hintCount.coerceAtLeast(0) + item.quantityGranted.coerceAtLeast(1),
                updatedAt = nowMs
            )
            ShopItemType.CONSUMABLE_REMOVE_TWO -> currentInv.copy(
                removeTwoCount = currentInv.removeTwoCount.coerceAtLeast(0) + item.quantityGranted.coerceAtLeast(1),
                updatedAt = nowMs
            )
            ShopItemType.CONSUMABLE_EXTRA_TIME -> currentInv.copy(
                extraTimeCount = currentInv.extraTimeCount.coerceAtLeast(0) + item.quantityGranted.coerceAtLeast(1),
                updatedAt = nowMs
            )
            ShopItemType.AVATAR -> {
                ownedSet.add(item.id)
                currentInv.copy(
                    ownedItemIdsCsv = ownedSet.sorted().joinToString(","),
                    equippedAvatarId = currentInv.equippedAvatarId ?: item.id,
                    updatedAt = nowMs
                )
            }
            ShopItemType.FRAME -> {
                ownedSet.add(item.id)
                currentInv.copy(
                    ownedItemIdsCsv = ownedSet.sorted().joinToString(","),
                    equippedFrameId = currentInv.equippedFrameId ?: item.id,
                    updatedAt = nowMs
                )
            }
            ShopItemType.TITLE -> {
                ownedSet.add(item.id)
                currentInv.copy(
                    ownedItemIdsCsv = ownedSet.sorted().joinToString(","),
                    equippedTitleId = currentInv.equippedTitleId ?: item.id,
                    updatedAt = nowMs
                )
            }
            ShopItemType.BANNER -> {
                ownedSet.add(item.id)
                currentInv.copy(
                    ownedItemIdsCsv = ownedSet.sorted().joinToString(","),
                    equippedBannerId = currentInv.equippedBannerId ?: item.id,
                    updatedAt = nowMs
                )
            }
        }
        upsertInventory(updatedInv)
        return DaoPurchaseOutcome.Success(updatedWallet, updatedInv)
    }

    @Transaction
    suspend fun consumePowerUpAtomically(
        playerId: String,
        type: ShopItemType,
        nowMs: Long
    ): Boolean {
        if (playerId.isBlank()) return false
        val inv = getInventory(playerId) ?: return false
        val updated = when (type) {
            ShopItemType.CONSUMABLE_HINT,
            ShopItemType.CONSUMABLE_HINT_BUNDLE -> {
                if (inv.hintCount <= 0) return false
                inv.copy(hintCount = inv.hintCount - 1, updatedAt = nowMs)
            }
            ShopItemType.CONSUMABLE_REMOVE_TWO -> {
                if (inv.removeTwoCount <= 0) return false
                inv.copy(removeTwoCount = inv.removeTwoCount - 1, updatedAt = nowMs)
            }
            ShopItemType.CONSUMABLE_EXTRA_TIME -> {
                if (inv.extraTimeCount <= 0) return false
                inv.copy(extraTimeCount = inv.extraTimeCount - 1, updatedAt = nowMs)
            }
            else -> return false
        }
        upsertInventory(updated)
        return true
    }

    @Transaction
    suspend fun setEquippedCosmeticAtomically(
        playerId: String,
        slot: CosmeticSlot,
        itemIdOrNull: String?,
        nowMs: Long
    ): Boolean {
        if (playerId.isBlank()) return false
        val inv = getInventory(playerId) ?: return false
        if (itemIdOrNull != null && itemIdOrNull !in parseOwnedIds(inv.ownedItemIdsCsv)) {
            return false
        }
        val updated = when (slot) {
            CosmeticSlot.AVATAR -> inv.copy(equippedAvatarId = itemIdOrNull, updatedAt = nowMs)
            CosmeticSlot.FRAME -> inv.copy(equippedFrameId = itemIdOrNull, updatedAt = nowMs)
            CosmeticSlot.TITLE -> inv.copy(equippedTitleId = itemIdOrNull, updatedAt = nowMs)
            CosmeticSlot.BANNER -> inv.copy(equippedBannerId = itemIdOrNull, updatedAt = nowMs)
        }
        upsertInventory(updated)
        return true
    }

    @Transaction
    suspend fun mergeRemoteInventory(
        playerId: String,
        remoteHintCount: Int,
        remoteRemoveTwoCount: Int,
        remoteExtraTimeCount: Int,
        remoteOwnedIds: Set<String>,
        remoteEquippedAvatarId: String?,
        remoteEquippedFrameId: String?,
        remoteEquippedTitleId: String?,
        remoteEquippedBannerId: String? = null,
        remoteUpdatedAtMs: Long
    ) {
        if (playerId.isBlank()) return
        val local = getInventory(playerId)
        val mergedOwned = (parseOwnedIds(local?.ownedItemIdsCsv.orEmpty()) + remoteOwnedIds)
            .filter { it.isNotBlank() }
            .toSet()

        val preferRemote = local == null || remoteUpdatedAtMs >= local.updatedAt
        val chosenAvatar = (if (preferRemote) remoteEquippedAvatarId else local.equippedAvatarId)
            ?.takeIf { it in mergedOwned }
            ?: local?.equippedAvatarId?.takeIf { it in mergedOwned }
            ?: remoteEquippedAvatarId?.takeIf { it in mergedOwned }
        val chosenFrame = (if (preferRemote) remoteEquippedFrameId else local.equippedFrameId)
            ?.takeIf { it in mergedOwned }
            ?: local?.equippedFrameId?.takeIf { it in mergedOwned }
            ?: remoteEquippedFrameId?.takeIf { it in mergedOwned }
        val chosenTitle = (if (preferRemote) remoteEquippedTitleId else local.equippedTitleId)
            ?.takeIf { it in mergedOwned }
            ?: local?.equippedTitleId?.takeIf { it in mergedOwned }
            ?: remoteEquippedTitleId?.takeIf { it in mergedOwned }
        val chosenBanner = (if (preferRemote) remoteEquippedBannerId else local.equippedBannerId)
            ?.takeIf { it in mergedOwned }
            ?: local?.equippedBannerId?.takeIf { it in mergedOwned }
            ?: remoteEquippedBannerId?.takeIf { it in mergedOwned }

        val merged = PlayerInventoryEntity(
            playerId = playerId,
            hintCount = if (preferRemote) remoteHintCount.coerceAtLeast(0) else maxOf(local.hintCount, remoteHintCount.coerceAtLeast(0)),
            removeTwoCount = if (preferRemote) remoteRemoveTwoCount.coerceAtLeast(0) else maxOf(local.removeTwoCount, remoteRemoveTwoCount.coerceAtLeast(0)),
            extraTimeCount = if (preferRemote) remoteExtraTimeCount.coerceAtLeast(0) else maxOf(local.extraTimeCount, remoteExtraTimeCount.coerceAtLeast(0)),
            ownedItemIdsCsv = mergedOwned.sorted().joinToString(","),
            equippedAvatarId = chosenAvatar,
            equippedFrameId = chosenFrame,
            equippedTitleId = chosenTitle,
            equippedBannerId = chosenBanner,
            updatedAt = maxOf(local?.updatedAt ?: 0L, remoteUpdatedAtMs)
        )
        upsertInventory(merged)
    }

    companion object {
        fun parseOwnedIds(csv: String): Set<String> =
            csv.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }
}

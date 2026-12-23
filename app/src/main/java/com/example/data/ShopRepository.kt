package com.example.data

import com.example.data.local.CoinWalletEntity
import com.example.data.local.DaoNameChangeOutcome
import com.example.data.local.DaoPurchaseOutcome
import com.example.data.local.PlayerInventoryEntity
import com.example.data.local.ShopDao
import com.example.model.CoinWallet
import com.example.model.CosmeticSlot
import com.example.model.NameChangeResult
import com.example.model.PlayerNameValidator
import com.example.model.PlayerShopInventory
import com.example.model.ShopCatalog
import com.example.model.ShopItem
import com.example.model.ShopItemType
import com.example.model.ShopPurchaseResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Manages purchases using earned gold coins, consumable power-up stock,
 * and equipping unique avatars, gold/silver frames, and exclusive titles.
 * Completely separate from leaderboard points, XP, and reward earning rates.
 */
class ShopRepository(
    private val shopDao: ShopDao?,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val purchaseMutex = Mutex()
    private val fallbackInventories = MutableStateFlow<Map<String, PlayerShopInventory>>(emptyMap())

    fun observeInventory(playerId: String): Flow<PlayerShopInventory> {
        if (playerId.isBlank()) return flowOf(PlayerShopInventory.emptyFor(""))
        if (shopDao != null) {
            return shopDao.observeInventory(playerId).map { entity ->
                entity?.toDomain() ?: PlayerShopInventory.emptyFor(playerId)
            }
        }
        return fallbackInventories.map { it[playerId] ?: PlayerShopInventory.emptyFor(playerId) }
    }

    suspend fun getInventory(playerId: String): PlayerShopInventory {
        if (playerId.isBlank()) return PlayerShopInventory.emptyFor("")
        return shopDao?.getInventory(playerId)?.toDomain()
            ?: fallbackInventories.value[playerId]
            ?: PlayerShopInventory.emptyFor(playerId)
    }

    suspend fun purchaseItem(
        playerId: String,
        itemId: String,
        purchaseId: String = "buy_${UUID.randomUUID().toString().replace("-", "").take(20)}"
    ): ShopPurchaseResult = purchaseMutex.withLock {
        if (playerId.isBlank()) {
            return@withLock ShopPurchaseResult.Rejected("Missing player ID.")
        }
        val item = ShopCatalog.findById(itemId)
            ?: return@withLock ShopPurchaseResult.Rejected("Unknown shop item.")
        val now = clockMs()

        if (shopDao != null) {
            return@withLock when (
                val outcome = shopDao.purchaseItemAtomically(
                    playerId = playerId,
                    item = item,
                    purchaseId = purchaseId,
                    nowMs = now
                )
            ) {
                is DaoPurchaseOutcome.Success -> ShopPurchaseResult.Success(
                    item = item,
                    wallet = outcome.wallet.toDomain(),
                    inventory = outcome.inventory.toDomain(),
                    purchaseId = purchaseId
                )
                is DaoPurchaseOutcome.AlreadyOwned -> ShopPurchaseResult.AlreadyOwned(item)
                is DaoPurchaseOutcome.InsufficientCoins -> ShopPurchaseResult.InsufficientCoins(
                    item = item,
                    currentBalance = outcome.balance
                )
                is DaoPurchaseOutcome.Locked -> ShopPurchaseResult.Locked(
                    item = item,
                    requiredCorrectAnswers = outcome.requiredCorrectAnswers,
                    currentCorrectAnswers = outcome.currentCorrectAnswers
                )
                is DaoPurchaseOutcome.Invalid -> ShopPurchaseResult.Rejected("Purchase could not be completed.")
            }
        }

        ShopPurchaseResult.Rejected("Shop database is unavailable.")
    }

    suspend fun consumePowerUp(playerId: String, type: ShopItemType): Boolean = purchaseMutex.withLock {
        if (playerId.isBlank()) return@withLock false
        if (shopDao != null) {
            return@withLock shopDao.consumePowerUpAtomically(playerId, type, clockMs())
        }
        val current = fallbackInventories.value[playerId] ?: return@withLock false
        val updated = when (type) {
            ShopItemType.CONSUMABLE_HINT,
            ShopItemType.CONSUMABLE_HINT_BUNDLE -> {
                if (current.hintCount <= 0) return@withLock false
                current.copy(hintCount = current.hintCount - 1)
            }
            ShopItemType.CONSUMABLE_REMOVE_TWO -> {
                if (current.removeTwoCount <= 0) return@withLock false
                current.copy(removeTwoCount = current.removeTwoCount - 1)
            }
            ShopItemType.CONSUMABLE_EXTRA_TIME -> {
                if (current.extraTimeCount <= 0) return@withLock false
                current.copy(extraTimeCount = current.extraTimeCount - 1)
            }
            else -> return@withLock false
        }
        fallbackInventories.value = fallbackInventories.value + (playerId to updated)
        true
    }

    suspend fun equipCosmetic(
        playerId: String,
        slot: CosmeticSlot,
        itemIdOrNull: String?
    ): Boolean = purchaseMutex.withLock {
        if (playerId.isBlank()) return@withLock false
        if (itemIdOrNull != null) {
            val item = ShopCatalog.findById(itemIdOrNull) ?: return@withLock false
            if (item.cosmeticSlot != slot) return@withLock false
        }
        if (shopDao != null) {
            return@withLock shopDao.setEquippedCosmeticAtomically(playerId, slot, itemIdOrNull, clockMs())
        }
        val current = fallbackInventories.value[playerId] ?: return@withLock false
        if (itemIdOrNull != null && itemIdOrNull !in current.ownedItemIds) return@withLock false
        val updated = when (slot) {
            CosmeticSlot.AVATAR -> current.copy(equippedAvatarId = itemIdOrNull)
            CosmeticSlot.FRAME -> current.copy(equippedFrameId = itemIdOrNull)
            CosmeticSlot.TITLE -> current.copy(equippedTitleId = itemIdOrNull)
            CosmeticSlot.BANNER -> current.copy(equippedBannerId = itemIdOrNull)
        }
        fallbackInventories.value = fallbackInventories.value + (playerId to updated)
        true
    }

    suspend fun mergeRemoteInventory(playerId: String, remote: PlayerShopInventory) = purchaseMutex.withLock {
        if (playerId.isBlank()) return@withLock
        if (shopDao != null) {
            shopDao.mergeRemoteInventory(
                playerId = playerId,
                remoteHintCount = remote.hintCount,
                remoteRemoveTwoCount = remote.removeTwoCount,
                remoteExtraTimeCount = remote.extraTimeCount,
                remoteOwnedIds = remote.ownedItemIds,
                remoteEquippedAvatarId = remote.equippedAvatarId,
                remoteEquippedFrameId = remote.equippedFrameId,
                remoteEquippedTitleId = remote.equippedTitleId,
                remoteEquippedBannerId = remote.equippedBannerId,
                remoteUpdatedAtMs = remote.updatedAtMs
            )
        } else {
            fallbackInventories.value = fallbackInventories.value + (playerId to remote)
        }
    }

    suspend fun changeDisplayNamePaid(
        playerId: String,
        sanitizedNewName: String,
        costCoins: Long = PlayerNameValidator.NAME_CHANGE_COST_COINS
    ): NameChangeResult = purchaseMutex.withLock {
        if (playerId.isBlank()) return@withLock NameChangeResult.Error("Missing player ID.")
        val dao = shopDao ?: return@withLock NameChangeResult.Error("Database is unavailable.")
        when (val outcome = dao.changeDisplayNameAtomically(playerId, sanitizedNewName, costCoins, clockMs())) {
            is DaoNameChangeOutcome.Success -> NameChangeResult.Success(
                newName = outcome.profile.displayName,
                remainingCoins = outcome.wallet.balance
            )
            is DaoNameChangeOutcome.ProfileMissing -> NameChangeResult.Error("Player profile not found.")
            is DaoNameChangeOutcome.SameName -> NameChangeResult.SameName
            is DaoNameChangeOutcome.NameTaken -> NameChangeResult.NameTaken
            is DaoNameChangeOutcome.InsufficientCoins -> NameChangeResult.InsufficientCoins(
                currentCoins = outcome.balance,
                requiredCoins = costCoins
            )
        }
    }

    suspend fun recordSyncedNameChange(
        playerId: String,
        newName: String,
        remainingCoins: Long,
        lifetimeSpent: Long
    ) = purchaseMutex.withLock {
        shopDao?.recordSyncedNameChange(playerId, newName, remainingCoins, lifetimeSpent, clockMs())
    }

    private fun PlayerInventoryEntity.toDomain(): PlayerShopInventory = PlayerShopInventory(
        playerId = playerId,
        hintCount = hintCount.coerceAtLeast(0),
        removeTwoCount = removeTwoCount.coerceAtLeast(0),
        extraTimeCount = extraTimeCount.coerceAtLeast(0),
        ownedItemIds = ShopDao.parseOwnedIds(ownedItemIdsCsv),
        equippedAvatarId = equippedAvatarId?.takeIf { it.isNotBlank() },
        equippedFrameId = equippedFrameId?.takeIf { it.isNotBlank() },
        equippedTitleId = equippedTitleId?.takeIf { it.isNotBlank() },
        equippedBannerId = equippedBannerId?.takeIf { it.isNotBlank() },
        updatedAtMs = updatedAt.coerceAtLeast(0L)
    )

    private fun CoinWalletEntity.toDomain(): CoinWallet = CoinWallet(
        playerId = playerId,
        balance = balance.coerceAtLeast(0L),
        lifetimeEarned = lifetimeEarned.coerceAtLeast(0L),
        lifetimeSpent = lifetimeSpent.coerceAtLeast(0L),
        lastUpdatedMs = updatedAt.coerceAtLeast(0L)
    )
}

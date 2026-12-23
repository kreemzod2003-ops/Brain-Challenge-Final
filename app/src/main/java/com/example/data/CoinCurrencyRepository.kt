package com.example.data

import com.example.data.local.CoinDao
import com.example.data.local.CoinWalletEntity
import com.example.data.local.UserSettings
import com.example.data.local.UserSettingsStore
import com.example.model.CoinOperationResult
import com.example.model.CoinTransaction
import com.example.model.CoinTransactionType
import com.example.model.CoinWallet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

sealed interface DailyCoinClaimResult {
    data class Awarded(
        val wallet: CoinWallet,
        val coinsAwarded: Long,
        val dateIso: String
    ) : DailyCoinClaimResult

    data class AlreadyClaimed(
        val wallet: CoinWallet,
        val dateIso: String
    ) : DailyCoinClaimResult

    data class Rejected(
        val reason: String
    ) : DailyCoinClaimResult
}

sealed interface RoundCoinClaimResult {
    data class Awarded(
        val wallet: CoinWallet,
        val coinsAwarded: Long,
        val roundNumber: Int
    ) : RoundCoinClaimResult

    data class AlreadyClaimed(
        val wallet: CoinWallet,
        val roundNumber: Int
    ) : RoundCoinClaimResult

    data class Rejected(
        val reason: String
    ) : RoundCoinClaimResult
}

interface CoinWalletStorage {
    fun observeWallet(playerId: String): Flow<CoinWallet>
    suspend fun getWallet(playerId: String): CoinWallet
    suspend fun hasClaimedDailyReward(playerId: String, dateIso: String): Boolean
    suspend fun claimDailyRewardAtomically(playerId: String, dateIso: String, nowMs: Long): Boolean
    suspend fun hasClaimedRoundReward(playerId: String, roundNumber: Int): Boolean
    suspend fun claimNormalRoundRewardAtomically(
        playerId: String,
        roundNumber: Int,
        submissionId: String,
        nowMs: Long
    ): Boolean
    suspend fun mergeRemoteState(
        playerId: String,
        wallet: CoinWallet,
        claimedDates: Set<String>,
        claimedRoundNumbers: Set<Int> = emptySet(),
        nowMs: Long
    )
    suspend fun spendCoinsAtomically(playerId: String, amount: Long, nowMs: Long): CoinWallet?
}

class RoomCoinWalletStorage(
    private val coinDao: CoinDao
) : CoinWalletStorage {

    override fun observeWallet(playerId: String): Flow<CoinWallet> =
        coinDao.observeWallet(playerId).map { entity ->
            entity?.toDomain() ?: CoinWallet.emptyFor(playerId)
        }

    override suspend fun getWallet(playerId: String): CoinWallet =
        coinDao.getWallet(playerId)?.toDomain() ?: CoinWallet.emptyFor(playerId)

    override suspend fun hasClaimedDailyReward(playerId: String, dateIso: String): Boolean =
        coinDao.hasClaimedDateCount(playerId, dateIso) > 0

    override suspend fun claimDailyRewardAtomically(
        playerId: String,
        dateIso: String,
        nowMs: Long
    ): Boolean = coinDao.claimDailyChallengeCoinsAtomically(
        playerId = playerId,
        dateIso = dateIso,
        rewardAmount = CoinCurrencyRepository.DAILY_CHALLENGE_COIN_REWARD,
        nowMs = nowMs
    )

    override suspend fun hasClaimedRoundReward(playerId: String, roundNumber: Int): Boolean =
        coinDao.hasClaimedRoundCount(playerId, roundNumber) > 0

    override suspend fun claimNormalRoundRewardAtomically(
        playerId: String,
        roundNumber: Int,
        submissionId: String,
        nowMs: Long
    ): Boolean = coinDao.claimNormalRoundCoinsAtomically(
        playerId = playerId,
        roundNumber = roundNumber,
        submissionId = submissionId,
        rewardAmount = CoinCurrencyRepository.NORMAL_ROUND_COIN_REWARD,
        nowMs = nowMs
    )

    override suspend fun mergeRemoteState(
        playerId: String,
        wallet: CoinWallet,
        claimedDates: Set<String>,
        claimedRoundNumbers: Set<Int>,
        nowMs: Long
    ) {
        coinDao.mergeRemoteWalletAndClaims(
            playerId = playerId,
            remoteBalance = wallet.balance,
            remoteLifetimeEarned = wallet.lifetimeEarned,
            remoteLifetimeSpent = wallet.lifetimeSpent,
            remoteClaimDates = claimedDates,
            remoteClaimRoundNumbers = claimedRoundNumbers,
            nowMs = nowMs
        )
    }

    override suspend fun spendCoinsAtomically(
        playerId: String,
        amount: Long,
        nowMs: Long
    ): CoinWallet? = coinDao.spendCoinsAtomically(playerId, amount, nowMs)?.toDomain()

    private fun CoinWalletEntity.toDomain(): CoinWallet = CoinWallet(
        playerId = playerId,
        balance = balance.coerceAtLeast(0L),
        lifetimeEarned = lifetimeEarned.coerceAtLeast(0L),
        lifetimeSpent = lifetimeSpent.coerceAtLeast(0L),
        lastUpdatedMs = updatedAt.coerceAtLeast(0L)
    )
}

/**
 * Legacy DataStore fallback kept strictly for unit tests or pre-migration read safety.
 * Production app instances always pass RoomCoinWalletStorage backed by BrainDatabase v5.
 */
class SettingsBackedCoinWalletStorage(
    private val settingsStore: UserSettingsStore
) : CoinWalletStorage {
    private val mutex = Mutex()
    private val claimedDatesByPlayer = mutableMapOf<String, MutableSet<String>>()

    private val claimedRoundsByPlayer = mutableMapOf<String, MutableSet<Int>>()

    override fun observeWallet(playerId: String): Flow<CoinWallet> =
        settingsStore.settingsFlow.map { settings -> decodeWallet(settings, playerId) }

    override suspend fun getWallet(playerId: String): CoinWallet =
        decodeWallet(settingsStore.settingsFlow.first(), playerId)

    override suspend fun hasClaimedDailyReward(playerId: String, dateIso: String): Boolean =
        mutex.withLock {
            claimedDatesByPlayer[playerId]?.contains(dateIso) == true
        }

    override suspend fun claimDailyRewardAtomically(
        playerId: String,
        dateIso: String,
        nowMs: Long
    ): Boolean = mutex.withLock {
        val claimed = claimedDatesByPlayer.getOrPut(playerId) { mutableSetOf() }
        if (!claimed.add(dateIso)) return@withLock false
        val current = decodeWallet(settingsStore.settingsFlow.first(), playerId)
        val reward = CoinCurrencyRepository.DAILY_CHALLENGE_COIN_REWARD
        val updated = current.copy(
            playerId = playerId,
            balance = current.balance + reward,
            lifetimeEarned = current.lifetimeEarned + reward,
            lastUpdatedMs = nowMs
        )
        settingsStore.setCoinWallet(playerId, updated.encode())
        true
    }

    override suspend fun hasClaimedRoundReward(playerId: String, roundNumber: Int): Boolean =
        mutex.withLock {
            claimedRoundsByPlayer[playerId]?.contains(roundNumber) == true
        }

    override suspend fun claimNormalRoundRewardAtomically(
        playerId: String,
        roundNumber: Int,
        submissionId: String,
        nowMs: Long
    ): Boolean = mutex.withLock {
        if (roundNumber < 1) return@withLock false
        val claimed = claimedRoundsByPlayer.getOrPut(playerId) { mutableSetOf() }
        if (!claimed.add(roundNumber)) return@withLock false
        val current = decodeWallet(settingsStore.settingsFlow.first(), playerId)
        val reward = CoinCurrencyRepository.NORMAL_ROUND_COIN_REWARD
        val updated = current.copy(
            playerId = playerId,
            balance = current.balance + reward,
            lifetimeEarned = current.lifetimeEarned + reward,
            lastUpdatedMs = nowMs
        )
        settingsStore.setCoinWallet(playerId, updated.encode())
        true
    }

    override suspend fun mergeRemoteState(
        playerId: String,
        wallet: CoinWallet,
        claimedDates: Set<String>,
        claimedRoundNumbers: Set<Int>,
        nowMs: Long
    ) = mutex.withLock {
        claimedDatesByPlayer.getOrPut(playerId) { mutableSetOf() }.addAll(claimedDates)
        claimedRoundsByPlayer.getOrPut(playerId) { mutableSetOf() }.addAll(claimedRoundNumbers.filter { it >= 1 })
        val current = decodeWallet(settingsStore.settingsFlow.first(), playerId)
        val nextEarned = maxOf(current.lifetimeEarned, wallet.lifetimeEarned)
        val nextSpent = maxOf(current.lifetimeSpent, wallet.lifetimeSpent)
        val nextBalance = (nextEarned - nextSpent).coerceAtLeast(maxOf(current.balance, wallet.balance))
        val merged = CoinWallet(
            playerId = playerId,
            balance = nextBalance,
            lifetimeEarned = nextEarned,
            lifetimeSpent = nextSpent,
            lastUpdatedMs = maxOf(current.lastUpdatedMs, nowMs)
        )
        settingsStore.setCoinWallet(playerId, merged.encode())
    }

    override suspend fun spendCoinsAtomically(
        playerId: String,
        amount: Long,
        nowMs: Long
    ): CoinWallet? = mutex.withLock {
        if (amount <= 0L) return@withLock null
        val current = decodeWallet(settingsStore.settingsFlow.first(), playerId)
        if (!current.canAfford(amount)) return@withLock null
        val updated = current.copy(
            playerId = playerId,
            balance = current.balance - amount,
            lifetimeSpent = current.lifetimeSpent + amount,
            lastUpdatedMs = nowMs
        )
        settingsStore.setCoinWallet(playerId, updated.encode())
        updated
    }

    private fun decodeWallet(settings: UserSettings, playerId: String): CoinWallet {
        if (playerId.isBlank()) return CoinWallet.emptyFor("")
        val safeKey = CoinCurrencyRepository.sanitizePlayerKey(playerId)
        val raw = settings.coinWalletsByPlayer[safeKey] ?: settings.coinWalletsByPlayer[playerId]
        val decoded = CoinWallet.decode(raw)
        return if (decoded != null && (decoded.playerId == playerId || decoded.playerId == safeKey)) {
            decoded.copy(playerId = playerId)
        } else {
            CoinWallet.emptyFor(playerId)
        }
    }
}

/**
 * Dedicated repository for the Gold Coin currency.
 * Kept strictly separate from leaderboard points, XP, levels, and the 200-point daily bonus.
 * Enforces exact once-per-day 5-coin daily challenge rewards with atomic persistence.
 */
class CoinCurrencyRepository(
    private val storage: CoinWalletStorage,
    private val settingsStore: UserSettingsStore? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    constructor(
        settingsStore: UserSettingsStore,
        clockMs: () -> Long = { System.currentTimeMillis() }
    ) : this(
        storage = SettingsBackedCoinWalletStorage(settingsStore),
        settingsStore = settingsStore,
        clockMs = clockMs
    )

    private val mutationMutex = Mutex()

    fun observeWallet(playerId: String): Flow<CoinWallet> =
        storage.observeWallet(playerId)

    suspend fun getWallet(playerId: String): CoinWallet =
        storage.getWallet(playerId)

    suspend fun hasClaimedDailyReward(playerId: String, dateIso: String): Boolean {
        if (playerId.isBlank() || !ISO_DATE_REGEX.matches(dateIso)) return false
        return storage.hasClaimedDailyReward(playerId, dateIso)
    }

    /**
     * Awards strictly 5 gold coins upon completing all 10 daily challenge questions.
     * Guaranteed idempotent per (playerId, dateIso) via Room PRIMARY KEY + @Transaction.
     */
    suspend fun claimDailyChallengeReward(
        playerId: String,
        dateIso: String
    ): DailyCoinClaimResult = mutationMutex.withLock {
        if (playerId.isBlank()) {
            return@withLock DailyCoinClaimResult.Rejected("Missing player ID.")
        }
        if (!ISO_DATE_REGEX.matches(dateIso)) {
            return@withLock DailyCoinClaimResult.Rejected("Invalid daily challenge date.")
        }
        val now = clockMs()
        val awarded = storage.claimDailyRewardAtomically(playerId, dateIso, now)
        val wallet = storage.getWallet(playerId)
        mirrorSnapshotToLegacySettings(playerId, wallet)

        if (awarded) {
            DailyCoinClaimResult.Awarded(
                wallet = wallet,
                coinsAwarded = DAILY_CHALLENGE_COIN_REWARD,
                dateIso = dateIso
            )
        } else {
            DailyCoinClaimResult.AlreadyClaimed(
                wallet = wallet,
                dateIso = dateIso
            )
        }
    }

    suspend fun hasClaimedRoundReward(playerId: String, roundNumber: Int): Boolean {
        if (playerId.isBlank() || roundNumber < 1) return false
        return storage.hasClaimedRoundReward(playerId, roundNumber)
    }

    /**
     * Awards strictly 2 gold coins upon completing a normal 10-question round.
     * Guaranteed idempotent per (playerId, roundNumber) via Room PRIMARY KEY + @Transaction.
     */
    suspend fun claimNormalRoundReward(
        playerId: String,
        roundNumber: Int,
        submissionId: String
    ): RoundCoinClaimResult = mutationMutex.withLock {
        if (playerId.isBlank()) {
            return@withLock RoundCoinClaimResult.Rejected("Missing player ID.")
        }
        if (roundNumber !in 1..MAX_ROUND_NUMBER) {
            return@withLock RoundCoinClaimResult.Rejected("Invalid round number.")
        }
        val cleanSubmissionId = submissionId.trim().takeIf { it.isNotBlank() && it.length <= 128 }
            ?: "round_${roundNumber}_${UUID.randomUUID()}"
        val now = clockMs()
        val awarded = storage.claimNormalRoundRewardAtomically(
            playerId = playerId,
            roundNumber = roundNumber,
            submissionId = cleanSubmissionId,
            nowMs = now
        )
        val wallet = storage.getWallet(playerId)
        mirrorSnapshotToLegacySettings(playerId, wallet)

        if (awarded) {
            RoundCoinClaimResult.Awarded(
                wallet = wallet,
                coinsAwarded = NORMAL_ROUND_COIN_REWARD,
                roundNumber = roundNumber
            )
        } else {
            RoundCoinClaimResult.AlreadyClaimed(
                wallet = wallet,
                roundNumber = roundNumber
            )
        }
    }

    suspend fun mergeRemoteWalletSnapshot(
        playerId: String,
        wallet: CoinWallet,
        claimedDates: Set<String>,
        claimedRoundNumbers: Set<Int> = emptySet()
    ): CoinWallet = mutationMutex.withLock {
        if (playerId.isBlank()) return@withLock CoinWallet.emptyFor("")
        val safeDates = claimedDates.filter { ISO_DATE_REGEX.matches(it) }.toSet()
        val safeRounds = claimedRoundNumbers.filter { it in 1..MAX_ROUND_NUMBER }.toSet()
        storage.mergeRemoteState(playerId, wallet, safeDates, safeRounds, clockMs())
        val merged = storage.getWallet(playerId)
        mirrorSnapshotToLegacySettings(playerId, merged)
        merged
    }

    suspend fun spendCoins(
        playerId: String,
        amount: Long,
        reason: String
    ): CoinOperationResult = mutationMutex.withLock {
        if (amount <= 0L || playerId.isBlank()) {
            return@withLock CoinOperationResult.InvalidAmount(amount)
        }
        val now = clockMs()
        val updated = storage.spendCoinsAtomically(playerId, amount, now)
            ?: return@withLock CoinOperationResult.InsufficientBalance(
                currentBalance = storage.getWallet(playerId).balance,
                requiredAmount = amount
            )
        mirrorSnapshotToLegacySettings(playerId, updated)
        CoinOperationResult.Success(
            wallet = updated,
            transaction = CoinTransaction(
                id = UUID.randomUUID().toString(),
                type = CoinTransactionType.DEBIT,
                amount = amount,
                reason = reason,
                timestampMs = now
            )
        )
    }

    private suspend fun mirrorSnapshotToLegacySettings(playerId: String, wallet: CoinWallet) {
        if (storage !is SettingsBackedCoinWalletStorage) {
            settingsStore?.setCoinWallet(playerId, wallet.encode())
        }
    }

    companion object {
        const val DAILY_CHALLENGE_COIN_REWARD = 5L
        const val NORMAL_ROUND_COIN_REWARD = 2L
        const val MAX_ROUND_NUMBER = 999_999
        private val ISO_DATE_REGEX = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")

        fun sanitizePlayerKey(playerId: String): String =
            playerId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
    }
}

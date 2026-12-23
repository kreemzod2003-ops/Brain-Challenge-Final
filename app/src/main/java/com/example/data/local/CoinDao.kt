package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.model.DailyLoginStreakRules
import com.example.model.MilestoneAchievementCatalog
import kotlinx.coroutines.flow.Flow

@Dao
interface CoinDao {

    @Query("SELECT * FROM coin_wallets WHERE playerId = :playerId LIMIT 1")
    fun observeWallet(playerId: String): Flow<CoinWalletEntity?>

    @Query("SELECT * FROM coin_wallets WHERE playerId = :playerId LIMIT 1")
    suspend fun getWallet(playerId: String): CoinWalletEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWallet(wallet: CoinWalletEntity)

    @Query("SELECT * FROM daily_coin_claims WHERE playerId = :playerId ORDER BY dateIso DESC")
    fun observeDailyClaims(playerId: String): Flow<List<DailyCoinClaimEntity>>

    @Query("SELECT dateIso FROM daily_coin_claims WHERE playerId = :playerId")
    suspend fun getClaimedDates(playerId: String): List<String>

    @Query("SELECT COUNT(*) FROM daily_coin_claims WHERE playerId = :playerId AND dateIso = :dateIso")
    suspend fun hasClaimedDateCount(playerId: String, dateIso: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDailyClaimIgnore(claim: DailyCoinClaimEntity): Long

    /**
     * Atomically awards exactly 5 gold coins once per (playerId, dateIso).
     * Returns true only when a brand-new claim receipt was inserted and balance incremented.
     */
    @Transaction
    suspend fun claimDailyChallengeCoinsAtomically(
        playerId: String,
        dateIso: String,
        rewardAmount: Long,
        nowMs: Long
    ): Boolean {
        if (playerId.isBlank() || rewardAmount != DAILY_CHALLENGE_COIN_AMOUNT) return false
        val insertId = insertDailyClaimIgnore(
            DailyCoinClaimEntity(
                playerId = playerId,
                dateIso = dateIso,
                coinsAwarded = DAILY_CHALLENGE_COIN_AMOUNT,
                claimedAt = nowMs
            )
        )
        if (insertId == -1L) return false

        val existing = getWallet(playerId)
        val updated = if (existing == null) {
            CoinWalletEntity(
                playerId = playerId,
                balance = DAILY_CHALLENGE_COIN_AMOUNT,
                lifetimeEarned = DAILY_CHALLENGE_COIN_AMOUNT,
                lifetimeSpent = 0L,
                updatedAt = nowMs
            )
        } else {
            existing.copy(
                balance = existing.balance.coerceAtLeast(0L) + DAILY_CHALLENGE_COIN_AMOUNT,
                lifetimeEarned = existing.lifetimeEarned.coerceAtLeast(0L) + DAILY_CHALLENGE_COIN_AMOUNT,
                updatedAt = nowMs
            )
        }
        upsertWallet(updated)
        return true
    }

    @Query("SELECT * FROM round_coin_claims WHERE playerId = :playerId ORDER BY roundNumber DESC")
    fun observeRoundClaims(playerId: String): Flow<List<RoundCoinClaimEntity>>

    @Query("SELECT roundNumber FROM round_coin_claims WHERE playerId = :playerId")
    suspend fun getClaimedRoundNumbers(playerId: String): List<Int>

    @Query("SELECT COUNT(*) FROM round_coin_claims WHERE playerId = :playerId AND roundNumber = :roundNumber")
    suspend fun hasClaimedRoundCount(playerId: String, roundNumber: Int): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRoundClaimIgnore(claim: RoundCoinClaimEntity): Long

    /**
     * Atomically awards strictly 2 gold coins once per completed normal round (playerId, roundNumber).
     * Returns true only when a brand-new claim receipt was inserted and balance incremented.
     */
    @Transaction
    suspend fun claimNormalRoundCoinsAtomically(
        playerId: String,
        roundNumber: Int,
        submissionId: String,
        rewardAmount: Long,
        nowMs: Long
    ): Boolean {
        if (playerId.isBlank() || roundNumber < 1 || rewardAmount != NORMAL_ROUND_COIN_AMOUNT) return false
        val insertId = insertRoundClaimIgnore(
            RoundCoinClaimEntity(
                playerId = playerId,
                roundNumber = roundNumber,
                submissionId = submissionId,
                coinsAwarded = NORMAL_ROUND_COIN_AMOUNT,
                claimedAt = nowMs
            )
        )
        if (insertId == -1L) return false

        val existing = getWallet(playerId)
        val updated = if (existing == null) {
            CoinWalletEntity(
                playerId = playerId,
                balance = NORMAL_ROUND_COIN_AMOUNT,
                lifetimeEarned = NORMAL_ROUND_COIN_AMOUNT,
                lifetimeSpent = 0L,
                updatedAt = nowMs
            )
        } else {
            existing.copy(
                balance = existing.balance.coerceAtLeast(0L) + NORMAL_ROUND_COIN_AMOUNT,
                lifetimeEarned = existing.lifetimeEarned.coerceAtLeast(0L) + NORMAL_ROUND_COIN_AMOUNT,
                updatedAt = nowMs
            )
        }
        upsertWallet(updated)
        return true
    }

    /**
     * Merges a verified cloud wallet & claim history without double-counting duplicate dates or rounds.
     */
    @Transaction
    suspend fun mergeRemoteWalletAndClaims(
        playerId: String,
        remoteBalance: Long,
        remoteLifetimeEarned: Long,
        remoteLifetimeSpent: Long,
        remoteClaimDates: Set<String>,
        remoteClaimRoundNumbers: Set<Int> = emptySet(),
        nowMs: Long
    ) {
        if (playerId.isBlank()) return
        remoteClaimDates.forEach { dateIso ->
            insertDailyClaimIgnore(
                DailyCoinClaimEntity(
                    playerId = playerId,
                    dateIso = dateIso,
                    coinsAwarded = DAILY_CHALLENGE_COIN_AMOUNT,
                    claimedAt = nowMs
                )
            )
        }
        remoteClaimRoundNumbers.filter { it >= 1 }.forEach { roundNumber ->
            insertRoundClaimIgnore(
                RoundCoinClaimEntity(
                    playerId = playerId,
                    roundNumber = roundNumber,
                    submissionId = "remote_round_$roundNumber",
                    coinsAwarded = NORMAL_ROUND_COIN_AMOUNT,
                    claimedAt = nowMs
                )
            )
        }
        val local = getWallet(playerId)
        val safeRemoteBalance = remoteBalance.coerceAtLeast(0L)
        val safeRemoteEarned = remoteLifetimeEarned.coerceAtLeast(0L)
        val safeRemoteSpent = remoteLifetimeSpent.coerceAtLeast(0L)

        val merged = if (local == null) {
            CoinWalletEntity(
                playerId = playerId,
                balance = safeRemoteBalance,
                lifetimeEarned = safeRemoteEarned,
                lifetimeSpent = safeRemoteSpent,
                updatedAt = nowMs
            )
        } else {
            val nextEarned = maxOf(local.lifetimeEarned.coerceAtLeast(0L), safeRemoteEarned)
            val nextSpent = maxOf(local.lifetimeSpent.coerceAtLeast(0L), safeRemoteSpent)
            val nextBalance = (nextEarned - nextSpent).coerceAtLeast(maxOf(local.balance, safeRemoteBalance))
            CoinWalletEntity(
                playerId = playerId,
                balance = nextBalance,
                lifetimeEarned = nextEarned,
                lifetimeSpent = nextSpent,
                updatedAt = maxOf(local.updatedAt, nowMs)
            )
        }
        upsertWallet(merged)
    }

    /**
     * Atomically debits coins when the player has sufficient balance.
     * Prepared for future in-game purchases.
     */
    @Transaction
    suspend fun spendCoinsAtomically(
        playerId: String,
        amount: Long,
        nowMs: Long
    ): CoinWalletEntity? {
        if (playerId.isBlank() || amount <= 0L) return null
        val existing = getWallet(playerId) ?: return null
        if (existing.balance < amount) return null
        val updated = existing.copy(
            balance = existing.balance - amount,
            lifetimeSpent = existing.lifetimeSpent.coerceAtLeast(0L) + amount,
            updatedAt = nowMs
        )
        upsertWallet(updated)
        return updated
    }

    @Query("SELECT * FROM login_streaks WHERE playerId = :playerId LIMIT 1")
    fun observeLoginStreak(playerId: String): Flow<LoginStreakEntity?>

    @Query("SELECT * FROM login_streaks WHERE playerId = :playerId LIMIT 1")
    suspend fun getLoginStreak(playerId: String): LoginStreakEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLoginStreak(streak: LoginStreakEntity)

    @Query("SELECT dateIso FROM streak_coin_claims WHERE playerId = :playerId")
    suspend fun getClaimedStreakDates(playerId: String): List<String>

    @Query("SELECT COUNT(*) FROM streak_coin_claims WHERE playerId = :playerId AND dateIso = :dateIso")
    suspend fun hasClaimedStreakDateCount(playerId: String, dateIso: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertStreakClaimIgnore(claim: StreakCoinClaimEntity): Long

    /**
     * Atomically claims the daily login streak reward once per (playerId, dateIso),
     * resetting if a full calendar day was missed and awarding strictly 1..6 or 15 coins.
     */
    @Transaction
    suspend fun claimDailyLoginStreakAtomically(
        playerId: String,
        todayIso: String,
        nowMs: Long
    ): DailyLoginStreakRules.NextClaimPlan? {
        if (playerId.isBlank() || !DailyLoginStreakRules.ISO_DATE_REGEX.matches(todayIso)) return null
        if (hasClaimedStreakDateCount(playerId, todayIso) > 0) return null

        val existingStreak = getLoginStreak(playerId)
        val plan = DailyLoginStreakRules.computeNextClaimPlan(
            savedStreak = existingStreak?.currentStreak ?: 0,
            savedLongestStreak = existingStreak?.longestStreak ?: 0,
            lastClaimDate = existingStreak?.lastClaimDate,
            todayIso = todayIso
        ) ?: return null

        val insertId = insertStreakClaimIgnore(
            StreakCoinClaimEntity(
                playerId = playerId,
                dateIso = todayIso,
                streakDay = plan.rewardDay,
                coinsAwarded = plan.rewardCoins,
                claimedAt = nowMs
            )
        )
        if (insertId == -1L) return null

        upsertLoginStreak(
            LoginStreakEntity(
                playerId = playerId,
                currentStreak = plan.newStreak,
                longestStreak = plan.newLongestStreak,
                lastClaimDate = todayIso,
                lastClaimDay = plan.rewardDay,
                updatedAt = nowMs
            )
        )

        val existingWallet = getWallet(playerId)
        val updatedWallet = if (existingWallet == null) {
            CoinWalletEntity(
                playerId = playerId,
                balance = plan.rewardCoins,
                lifetimeEarned = plan.rewardCoins,
                lifetimeSpent = 0L,
                updatedAt = nowMs
            )
        } else {
            existingWallet.copy(
                balance = existingWallet.balance.coerceAtLeast(0L) + plan.rewardCoins,
                lifetimeEarned = existingWallet.lifetimeEarned.coerceAtLeast(0L) + plan.rewardCoins,
                updatedAt = nowMs
            )
        }
        upsertWallet(updatedWallet)
        return plan
    }

    /**
     * Merges remote login streak state and claim receipts across devices without double counting.
     */
    @Transaction
    suspend fun mergeRemoteStreakAndClaims(
        playerId: String,
        remoteCurrentStreak: Int,
        remoteLongestStreak: Int,
        remoteLastClaimDate: String?,
        remoteLastClaimDay: Int,
        remoteClaimDates: Map<String, Pair<Int, Long>>,
        nowMs: Long
    ) {
        if (playerId.isBlank()) return
        remoteClaimDates.forEach { (dateIso, dayAndCoins) ->
            if (DailyLoginStreakRules.ISO_DATE_REGEX.matches(dateIso)) {
                val (day, coins) = dayAndCoins
                val expected = DailyLoginStreakRules.rewardCoinsForDay(day)
                if (expected > 0L && coins == expected) {
                    insertStreakClaimIgnore(
                        StreakCoinClaimEntity(
                            playerId = playerId,
                            dateIso = dateIso,
                            streakDay = day,
                            coinsAwarded = expected,
                            claimedAt = nowMs
                        )
                    )
                }
            }
        }

        val local = getLoginStreak(playerId)
        val localDate = local?.lastClaimDate
        val validRemoteDate = remoteLastClaimDate?.takeIf { DailyLoginStreakRules.ISO_DATE_REGEX.matches(it) }
        val mergedLongest = maxOf(
            local?.longestStreak ?: 0,
            remoteLongestStreak.coerceAtLeast(0)
        )

        val merged = when {
            validRemoteDate == null && localDate == null -> null
            validRemoteDate == null -> local?.copy(longestStreak = mergedLongest)
            localDate == null -> LoginStreakEntity(
                playerId = playerId,
                currentStreak = remoteCurrentStreak.coerceAtLeast(1),
                longestStreak = maxOf(mergedLongest, remoteCurrentStreak.coerceAtLeast(1)),
                lastClaimDate = validRemoteDate,
                lastClaimDay = remoteLastClaimDay.coerceIn(1, DailyLoginStreakRules.CYCLE_LENGTH),
                updatedAt = nowMs
            )
            else -> {
                val diff = DailyLoginStreakRules.daysBetween(localDate, validRemoteDate) ?: 0
                when {
                    diff > 0 -> LoginStreakEntity(
                        playerId = playerId,
                        currentStreak = remoteCurrentStreak.coerceAtLeast(1),
                        longestStreak = maxOf(mergedLongest, remoteCurrentStreak.coerceAtLeast(1)),
                        lastClaimDate = validRemoteDate,
                        lastClaimDay = remoteLastClaimDay.coerceIn(1, DailyLoginStreakRules.CYCLE_LENGTH),
                        updatedAt = nowMs
                    )
                    diff == 0 -> {
                        val bestStreak = maxOf(local.currentStreak, remoteCurrentStreak)
                        LoginStreakEntity(
                            playerId = playerId,
                            currentStreak = bestStreak,
                            longestStreak = maxOf(mergedLongest, bestStreak),
                            lastClaimDate = localDate,
                            lastClaimDay = DailyLoginStreakRules.cycleDayForStreak(bestStreak.coerceAtLeast(1)),
                            updatedAt = maxOf(local.updatedAt, nowMs)
                        )
                    }
                    else -> local.copy(longestStreak = maxOf(mergedLongest, local.currentStreak))
                }
            }
        }
        if (merged != null) {
            upsertLoginStreak(merged)
        }
    }

    @Query("SELECT * FROM achievement_coin_claims WHERE playerId = :playerId ORDER BY requiredCorrect ASC")
    fun observeAchievementClaims(playerId: String): Flow<List<AchievementCoinClaimEntity>>

    @Query("SELECT * FROM achievement_coin_claims WHERE playerId = :playerId")
    suspend fun getAchievementClaims(playerId: String): List<AchievementCoinClaimEntity>

    @Query("SELECT COUNT(*) FROM achievement_coin_claims WHERE playerId = :playerId AND achievementId = :achievementId")
    suspend fun hasClaimedAchievementCount(playerId: String, achievementId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAchievementClaimIgnore(claim: AchievementCoinClaimEntity): Long

    /**
     * Atomically awards the exact milestone achievement coin reward strictly once per (playerId, achievementId),
     * verifying both the catalog reward amount and the player's earned totalCorrect count.
     */
    @Transaction
    suspend fun claimAchievementRewardAtomically(
        playerId: String,
        achievementId: String,
        currentTotalCorrect: Int,
        nowMs: Long
    ): CoinWalletEntity? {
        if (playerId.isBlank()) return null
        val def = MilestoneAchievementCatalog.findById(achievementId) ?: return null
        if (currentTotalCorrect < def.requiredCorrectAnswers) return null

        val insertId = insertAchievementClaimIgnore(
            AchievementCoinClaimEntity(
                playerId = playerId,
                achievementId = def.id,
                requiredCorrect = def.requiredCorrectAnswers,
                coinsAwarded = def.rewardCoins,
                claimedAt = nowMs
            )
        )
        if (insertId == -1L) return null

        val existing = getWallet(playerId)
        val updated = if (existing == null) {
            CoinWalletEntity(
                playerId = playerId,
                balance = def.rewardCoins,
                lifetimeEarned = def.rewardCoins,
                lifetimeSpent = 0L,
                updatedAt = nowMs
            )
        } else {
            existing.copy(
                balance = existing.balance.coerceAtLeast(0L) + def.rewardCoins,
                lifetimeEarned = existing.lifetimeEarned.coerceAtLeast(0L) + def.rewardCoins,
                updatedAt = nowMs
            )
        }
        upsertWallet(updated)
        return updated
    }

    /**
     * Merges verified remote achievement claim receipts from another device without double-crediting coins.
     */
    @Transaction
    suspend fun mergeRemoteAchievementClaims(
        playerId: String,
        remoteClaims: Map<String, Long>,
        nowMs: Long
    ) {
        if (playerId.isBlank()) return
        remoteClaims.forEach { (achievementId, claimedAtMs) ->
            val def = MilestoneAchievementCatalog.findById(achievementId) ?: return@forEach
            insertAchievementClaimIgnore(
                AchievementCoinClaimEntity(
                    playerId = playerId,
                    achievementId = def.id,
                    requiredCorrect = def.requiredCorrectAnswers,
                    coinsAwarded = def.rewardCoins,
                    claimedAt = claimedAtMs.takeIf { it > 0L } ?: nowMs
                )
            )
        }
    }

    companion object {
        const val DAILY_CHALLENGE_COIN_AMOUNT = 5L
        const val NORMAL_ROUND_COIN_AMOUNT = 2L
    }
}

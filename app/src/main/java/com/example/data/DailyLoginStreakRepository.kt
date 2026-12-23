package com.example.data

import com.example.data.local.CoinDao
import com.example.data.local.CoinWalletEntity
import com.example.data.local.LoginStreakEntity
import com.example.model.CoinWallet
import com.example.model.DailyLoginStreakRules
import com.example.model.DailyLoginStreakState
import com.example.model.DailyStreakClaimResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class RemoteStreakSnapshot(
    val currentStreak: Int,
    val longestStreak: Int,
    val lastClaimDate: String?,
    val lastClaimDay: Int,
    val claimedDates: Map<String, Pair<Int, Long>>
)

/**
 * Dedicated repository for the 7-day consecutive Daily Login Streak system.
 * Rewards strictly: Day 1=1, Day 2=2, Day 3=3, Day 4=4, Day 5=5, Day 6=6, Day 7=15 gold coins.
 * Kept strictly separate from leaderboard points, XP, daily challenge (+5 +200), and normal rounds (+2).
 */
class DailyLoginStreakRepository(
    private val coinDao: CoinDao?,
    private val todayDateProvider: () -> String = { GameRepository.todayIsoDate() },
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val claimMutex = Mutex()
    private val fallbackStreaks = mutableMapOf<String, LoginStreakEntity>()
    private val fallbackClaims = mutableMapOf<String, MutableSet<String>>()

    fun observeStreakState(
        playerId: String,
        todayIso: String = todayDateProvider()
    ): Flow<DailyLoginStreakState> {
        if (playerId.isBlank()) {
            return flowOf(
                DailyLoginStreakRules.evaluateState(
                    playerId = "",
                    savedStreak = 0,
                    savedLongestStreak = 0,
                    lastClaimDate = null,
                    todayIso = todayIso
                )
            )
        }
        if (coinDao != null) {
            return coinDao.observeLoginStreak(playerId).map { entity ->
                DailyLoginStreakRules.evaluateState(
                    playerId = playerId,
                    savedStreak = entity?.currentStreak ?: 0,
                    savedLongestStreak = entity?.longestStreak ?: 0,
                    lastClaimDate = entity?.lastClaimDate,
                    todayIso = todayIso
                )
            }
        }
        val entity = fallbackStreaks[playerId]
        return flowOf(
            DailyLoginStreakRules.evaluateState(
                playerId = playerId,
                savedStreak = entity?.currentStreak ?: 0,
                savedLongestStreak = entity?.longestStreak ?: 0,
                lastClaimDate = entity?.lastClaimDate,
                todayIso = todayIso
            )
        )
    }

    suspend fun getStreakState(
        playerId: String,
        todayIso: String = todayDateProvider()
    ): DailyLoginStreakState {
        if (playerId.isBlank()) {
            return DailyLoginStreakRules.evaluateState("", 0, 0, null, todayIso)
        }
        val entity = coinDao?.getLoginStreak(playerId) ?: fallbackStreaks[playerId]
        return DailyLoginStreakRules.evaluateState(
            playerId = playerId,
            savedStreak = entity?.currentStreak ?: 0,
            savedLongestStreak = entity?.longestStreak ?: 0,
            lastClaimDate = entity?.lastClaimDate,
            todayIso = todayIso
        )
    }

    suspend fun claimToday(
        playerId: String,
        todayIso: String = todayDateProvider()
    ): DailyStreakClaimResult = claimMutex.withLock {
        if (playerId.isBlank()) {
            return@withLock DailyStreakClaimResult.Rejected("Missing player ID.")
        }
        if (!DailyLoginStreakRules.ISO_DATE_REGEX.matches(todayIso)) {
            return@withLock DailyStreakClaimResult.Rejected("Invalid calendar date.")
        }
        val now = clockMs()

        if (coinDao != null) {
            val plan = coinDao.claimDailyLoginStreakAtomically(
                playerId = playerId,
                todayIso = todayIso,
                nowMs = now
            )
            val state = getStreakState(playerId, todayIso)
            val wallet = coinDao.getWallet(playerId)?.toDomain() ?: CoinWallet.emptyFor(playerId)
            return@withLock if (plan != null) {
                DailyStreakClaimResult.Awarded(
                    state = state,
                    wallet = wallet,
                    streakDay = plan.rewardDay,
                    coinsAwarded = plan.rewardCoins,
                    dateIso = todayIso
                )
            } else {
                val alreadyClaimedToday = state.isClaimedToday || coinDao.hasClaimedStreakDateCount(playerId, todayIso) > 0
                if (alreadyClaimedToday) {
                    DailyStreakClaimResult.AlreadyClaimed(state = state, wallet = wallet, dateIso = todayIso)
                } else {
                    DailyStreakClaimResult.Rejected("Unable to claim daily streak reward.")
                }
            }
        }

        // In-memory fallback for non-Room unit tests
        val claims = fallbackClaims.getOrPut(playerId) { mutableSetOf() }
        if (todayIso in claims) {
            val state = getStreakState(playerId, todayIso)
            return@withLock DailyStreakClaimResult.AlreadyClaimed(
                state = state,
                wallet = CoinWallet.emptyFor(playerId),
                dateIso = todayIso
            )
        }
        val existing = fallbackStreaks[playerId]
        val plan = DailyLoginStreakRules.computeNextClaimPlan(
            savedStreak = existing?.currentStreak ?: 0,
            savedLongestStreak = existing?.longestStreak ?: 0,
            lastClaimDate = existing?.lastClaimDate,
            todayIso = todayIso
        ) ?: return@withLock DailyStreakClaimResult.AlreadyClaimed(
            state = getStreakState(playerId, todayIso),
            wallet = CoinWallet.emptyFor(playerId),
            dateIso = todayIso
        )
        claims.add(todayIso)
        fallbackStreaks[playerId] = LoginStreakEntity(
            playerId = playerId,
            currentStreak = plan.newStreak,
            longestStreak = plan.newLongestStreak,
            lastClaimDate = todayIso,
            lastClaimDay = plan.rewardDay,
            updatedAt = now
        )
        DailyStreakClaimResult.Awarded(
            state = getStreakState(playerId, todayIso),
            wallet = CoinWallet.emptyFor(playerId),
            streakDay = plan.rewardDay,
            coinsAwarded = plan.rewardCoins,
            dateIso = todayIso
        )
    }

    suspend fun mergeRemoteSnapshot(
        playerId: String,
        snapshot: RemoteStreakSnapshot
    ) = claimMutex.withLock {
        if (playerId.isBlank()) return@withLock
        if (coinDao != null) {
            coinDao.mergeRemoteStreakAndClaims(
                playerId = playerId,
                remoteCurrentStreak = snapshot.currentStreak,
                remoteLongestStreak = snapshot.longestStreak,
                remoteLastClaimDate = snapshot.lastClaimDate,
                remoteLastClaimDay = snapshot.lastClaimDay,
                remoteClaimDates = snapshot.claimedDates,
                nowMs = clockMs()
            )
        }
    }

    private fun CoinWalletEntity.toDomain(): CoinWallet = CoinWallet(
        playerId = playerId,
        balance = balance.coerceAtLeast(0L),
        lifetimeEarned = lifetimeEarned.coerceAtLeast(0L),
        lifetimeSpent = lifetimeSpent.coerceAtLeast(0L),
        lastUpdatedMs = updatedAt.coerceAtLeast(0L)
    )
}

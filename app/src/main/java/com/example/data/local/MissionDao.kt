package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.model.MissionCatalog
import com.example.model.MissionPeriods
import com.example.model.MissionProgressSnapshot
import kotlinx.coroutines.flow.Flow

@Dao
interface MissionDao {

    @Query("SELECT * FROM mission_progress WHERE playerId = :playerId AND periodId = :periodId LIMIT 1")
    fun observeProgress(playerId: String, periodId: String): Flow<MissionProgressEntity?>

    @Query("SELECT * FROM mission_progress WHERE playerId = :playerId AND periodId = :periodId LIMIT 1")
    suspend fun getProgress(playerId: String, periodId: String): MissionProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(entity: MissionProgressEntity)

    @Query("SELECT * FROM mission_coin_claims WHERE playerId = :playerId AND periodId = :periodId")
    fun observeClaims(playerId: String, periodId: String): Flow<List<MissionCoinClaimEntity>>

    @Query("SELECT * FROM mission_coin_claims WHERE playerId = :playerId AND periodId = :periodId")
    suspend fun getClaims(playerId: String, periodId: String): List<MissionCoinClaimEntity>

    @Query("SELECT COUNT(*) FROM mission_coin_claims WHERE playerId = :playerId AND periodId = :periodId AND missionId = :missionId")
    suspend fun hasClaimedCount(playerId: String, periodId: String, missionId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertClaimIgnore(claim: MissionCoinClaimEntity): Long

    @Query("SELECT * FROM coin_wallets WHERE playerId = :playerId LIMIT 1")
    suspend fun getWalletForMission(playerId: String): CoinWalletEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWalletForMission(wallet: CoinWalletEntity)

    @Transaction
    suspend fun recordEventAtomically(
        playerId: String,
        periodId: String,
        correctDelta: Int,
        streakCandidate: Int,
        categoryName: String?,
        roundCompletedDelta: Int,
        dailyChallengeDelta: Int,
        nowMs: Long
    ): MissionProgressEntity {
        val existing = getProgress(playerId, periodId)
        val categories = existing?.categoriesCsv.orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toMutableSet()
        if (!categoryName.isNullOrBlank()) {
            categories.add(categoryName.trim())
        }
        val updated = MissionProgressEntity(
            playerId = playerId,
            periodId = periodId,
            correctAnswers = ((existing?.correctAnswers ?: 0) + correctDelta.coerceAtLeast(0)).coerceAtLeast(0),
            completedRounds = ((existing?.completedRounds ?: 0) + roundCompletedDelta.coerceAtLeast(0)).coerceAtLeast(0),
            bestStreak = maxOf(existing?.bestStreak ?: 0, streakCandidate.coerceAtLeast(0)),
            dailyChallengesCompleted = ((existing?.dailyChallengesCompleted ?: 0) + dailyChallengeDelta.coerceAtLeast(0)).coerceAtLeast(0),
            categoriesCsv = categories.sorted().joinToString(","),
            updatedAt = nowMs
        )
        upsertProgress(updated)
        return updated
    }

    /**
     * Merges remote mission progress monotonically (max counters + union of categories).
     */
    @Transaction
    suspend fun mergeRemoteProgress(
        playerId: String,
        remote: MissionProgressSnapshot,
        nowMs: Long
    ): MissionProgressEntity? {
        if (playerId.isBlank() || !MissionPeriods.isValidPeriodId(remote.periodId)) return null
        val local = getProgress(playerId, remote.periodId)
        val mergedCategories = buildSet {
            local?.categoriesCsv.orEmpty().split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach { add(it) }
            remote.answeredCategories.map { it.trim() }.filter { it.isNotBlank() }.forEach { add(it) }
        }.sorted().joinToString(",")
        val merged = MissionProgressEntity(
            playerId = playerId,
            periodId = remote.periodId,
            correctAnswers = maxOf(local?.correctAnswers ?: 0, remote.correctAnswers.coerceAtLeast(0)),
            completedRounds = maxOf(local?.completedRounds ?: 0, remote.completedRounds.coerceAtLeast(0)),
            bestStreak = maxOf(local?.bestStreak ?: 0, remote.bestStreak.coerceAtLeast(0)),
            dailyChallengesCompleted = maxOf(local?.dailyChallengesCompleted ?: 0, remote.dailyChallengesCompleted.coerceAtLeast(0)),
            categoriesCsv = mergedCategories,
            updatedAt = maxOf(local?.updatedAt ?: 0L, nowMs)
        )
        upsertProgress(merged)
        return merged
    }

    /**
     * Merges verified remote mission claims without double-crediting coins.
     */
    @Transaction
    suspend fun mergeRemoteClaims(
        playerId: String,
        claims: List<Triple<String, String, Long>>, // (periodId, missionId, claimedAtMs)
        nowMs: Long
    ) {
        if (playerId.isBlank()) return
        claims.forEach { (periodId, missionId, claimedAtMs) ->
            val def = MissionCatalog.findById(missionId) ?: return@forEach
            if (!MissionPeriods.matchesPeriodType(periodId, def.periodType)) return@forEach
            insertClaimIgnore(
                MissionCoinClaimEntity(
                    playerId = playerId,
                    periodId = periodId,
                    missionId = def.id,
                    coinsAwarded = def.rewardCoins,
                    claimedAt = claimedAtMs.takeIf { it > 0L } ?: nowMs
                )
            )
        }
    }

    /**
     * Atomically verifies completion and awards the exact mission gold coin reward strictly once.
     */
    @Transaction
    suspend fun claimMissionRewardAtomically(
        playerId: String,
        periodId: String,
        missionId: String,
        nowMs: Long
    ): CoinWalletEntity? {
        if (playerId.isBlank()) return null
        val def = MissionCatalog.findById(missionId) ?: return null
        if (!MissionPeriods.matchesPeriodType(periodId, def.periodType)) return null

        val progress = getProgress(playerId, periodId)?.toDomain() ?: return null
        if (progress.valueFor(def.metricType) < def.target) return null

        val insertId = insertClaimIgnore(
            MissionCoinClaimEntity(
                playerId = playerId,
                periodId = periodId,
                missionId = def.id,
                coinsAwarded = def.rewardCoins,
                claimedAt = nowMs
            )
        )
        if (insertId == -1L) return null

        val existing = getWalletForMission(playerId)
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
        upsertWalletForMission(updated)
        return updated
    }
}

fun MissionProgressEntity.toDomain(): MissionProgressSnapshot = MissionProgressSnapshot(
    periodId = periodId,
    correctAnswers = correctAnswers.coerceAtLeast(0),
    completedRounds = completedRounds.coerceAtLeast(0),
    bestStreak = bestStreak.coerceAtLeast(0),
    dailyChallengesCompleted = dailyChallengesCompleted.coerceAtLeast(0),
    answeredCategories = categoriesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
)

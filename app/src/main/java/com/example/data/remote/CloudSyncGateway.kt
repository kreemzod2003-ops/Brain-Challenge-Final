package com.example.data.remote

import com.example.data.RemoteStreakSnapshot
import com.example.data.local.ActiveRoundEntity
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.RoundHistoryEntity
import com.example.model.CoinWallet
import com.example.model.LeaderboardPeriod
import com.example.model.LeaderboardSnapshot
import com.example.model.MissionProgressSnapshot
import com.example.model.NameChangeResult
import com.example.model.PlayerShopInventory
import com.example.model.PlayerStatisticsSnapshot
import com.example.model.ShopItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

data class RemoteCoinSnapshot(
    val wallet: CoinWallet?,
    val claimedDates: Set<String>,
    val claimedRoundNumbers: Set<Int> = emptySet(),
    val streak: RemoteStreakSnapshot? = null,
    val inventory: PlayerShopInventory? = null,
    val claimedAchievements: Map<String, Long> = emptyMap(),
    val missionProgress: List<MissionProgressSnapshot> = emptyList(),
    val claimedMissions: List<Triple<String, String, Long>> = emptyList()
)

data class RemotePlayerSnapshot(
    val profile: PlayerProfileEntity?,
    val shownQuestionIds: Set<Int>,
    val answeredQuestionIds: Set<Int>,
    val activeRound: ActiveRoundEntity?,
    val roundHistory: List<RoundHistoryEntity>
)

data class RoundLeaderboardSubmission(
    val submissionId: String,
    val roundNumber: Int,
    val playMode: String,
    val scoreDelta: Int,
    val xpDelta: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val durationMs: Long,
    val updatedProfile: PlayerProfileEntity,
    val badgeIds: List<String>
)

interface CloudSyncGateway {
    fun currentAuthenticatedUid(): String?
    fun isCurrentUserEmailVerified(): Boolean = currentAuthenticatedUid() != null
    suspend fun pullPlayerSnapshot(uid: String): Result<RemotePlayerSnapshot>
    suspend fun pullCoinSnapshot(uid: String): Result<RemoteCoinSnapshot>
    suspend fun claimDailyChallengeCoins(uid: String, dateIso: String): Result<Boolean>
    suspend fun claimNormalRoundCoins(uid: String, roundNumber: Int, submissionId: String): Result<Boolean>
    suspend fun claimDailyLoginStreak(
        uid: String,
        dateIso: String,
        streakDay: Int,
        newStreak: Int,
        longestStreak: Int
    ): Result<Boolean>
    suspend fun claimAchievementReward(
        uid: String,
        achievementId: String,
        requiredCorrect: Int,
        rewardCoins: Long
    ): Result<Boolean>
    suspend fun pushMissionProgress(
        uid: String,
        snapshot: MissionProgressSnapshot
    ): Result<Unit>
    suspend fun claimMissionReward(
        uid: String,
        periodId: String,
        missionId: String
    ): Result<Boolean>
    suspend fun purchaseShopItem(
        uid: String,
        purchaseId: String,
        item: ShopItem,
        updatedInventory: PlayerShopInventory
    ): Result<Boolean>
    suspend fun pushShopInventory(
        uid: String,
        inventory: PlayerShopInventory
    ): Result<Unit>
    suspend fun pullPlayerStatistics(uid: String): Result<PlayerStatisticsSnapshot?>
    suspend fun pushPlayerStatistics(
        uid: String,
        snapshot: PlayerStatisticsSnapshot
    ): Result<Unit>
    suspend fun isUsernameAvailable(nameKey: String, currentUid: String): Result<Boolean>
    suspend fun reserveInitialUsername(
        uid: String,
        displayName: String,
        nameKey: String,
        countryCode: String?
    ): Result<Boolean>
    suspend fun changeDisplayNameWithCoins(
        uid: String,
        changeId: String,
        oldName: String,
        oldNameKey: String,
        newName: String,
        newNameKey: String
    ): Result<NameChangeResult>
    suspend fun pushProfile(uid: String, profile: PlayerProfileEntity): Result<Unit>
    suspend fun pushQuestionHistory(uid: String, shownIds: Set<Int>, answeredIds: Set<Int>): Result<Unit>
    suspend fun pushActiveRound(uid: String, activeRound: ActiveRoundEntity?): Result<Unit>
    suspend fun pushRoundHistoryItem(uid: String, item: RoundHistoryEntity): Result<Unit>
    suspend fun submitRoundAndUpdateLeaderboards(uid: String, submission: RoundLeaderboardSubmission): Result<Boolean>
    suspend fun syncLeaderboardIdentity(uid: String, profile: PlayerProfileEntity, badgeIds: List<String>): Result<Unit>
    fun observeLeaderboard(period: LeaderboardPeriod, currentUid: String?): Flow<LeaderboardSnapshot>
    suspend fun resetRemoteProgress(uid: String, cleanProfile: PlayerProfileEntity): Result<Unit>
}

object NoOpCloudSyncGateway : CloudSyncGateway {
    override fun currentAuthenticatedUid(): String? = null
    override fun isCurrentUserEmailVerified(): Boolean = false
    override suspend fun pullPlayerSnapshot(uid: String): Result<RemotePlayerSnapshot> =
        Result.success(
            RemotePlayerSnapshot(
                profile = null,
                shownQuestionIds = emptySet(),
                answeredQuestionIds = emptySet(),
                activeRound = null,
                roundHistory = emptyList()
            )
        )
    override suspend fun pullCoinSnapshot(uid: String): Result<RemoteCoinSnapshot> =
        Result.success(RemoteCoinSnapshot(wallet = null, claimedDates = emptySet()))
    override suspend fun claimDailyChallengeCoins(uid: String, dateIso: String): Result<Boolean> =
        Result.success(true)
    override suspend fun claimNormalRoundCoins(uid: String, roundNumber: Int, submissionId: String): Result<Boolean> =
        Result.success(true)
    override suspend fun claimDailyLoginStreak(
        uid: String,
        dateIso: String,
        streakDay: Int,
        newStreak: Int,
        longestStreak: Int
    ): Result<Boolean> = Result.success(true)
    override suspend fun claimAchievementReward(
        uid: String,
        achievementId: String,
        requiredCorrect: Int,
        rewardCoins: Long
    ): Result<Boolean> = Result.success(true)
    override suspend fun pushMissionProgress(
        uid: String,
        snapshot: MissionProgressSnapshot
    ): Result<Unit> = Result.success(Unit)
    override suspend fun claimMissionReward(
        uid: String,
        periodId: String,
        missionId: String
    ): Result<Boolean> = Result.success(true)
    override suspend fun purchaseShopItem(
        uid: String,
        purchaseId: String,
        item: ShopItem,
        updatedInventory: PlayerShopInventory
    ): Result<Boolean> = Result.success(true)
    override suspend fun pushShopInventory(
        uid: String,
        inventory: PlayerShopInventory
    ): Result<Unit> = Result.success(Unit)
    override suspend fun pullPlayerStatistics(uid: String): Result<PlayerStatisticsSnapshot?> =
        Result.success(null)
    override suspend fun pushPlayerStatistics(
        uid: String,
        snapshot: PlayerStatisticsSnapshot
    ): Result<Unit> = Result.success(Unit)
    override suspend fun isUsernameAvailable(nameKey: String, currentUid: String): Result<Boolean> =
        Result.success(true)
    override suspend fun reserveInitialUsername(
        uid: String,
        displayName: String,
        nameKey: String,
        countryCode: String?
    ): Result<Boolean> = Result.success(true)
    override suspend fun changeDisplayNameWithCoins(
        uid: String,
        changeId: String,
        oldName: String,
        oldNameKey: String,
        newName: String,
        newNameKey: String
    ): Result<NameChangeResult> = Result.success(NameChangeResult.Success(newName, 0L))
    override suspend fun pushProfile(uid: String, profile: PlayerProfileEntity): Result<Unit> = Result.success(Unit)
    override suspend fun pushQuestionHistory(uid: String, shownIds: Set<Int>, answeredIds: Set<Int>): Result<Unit> = Result.success(Unit)
    override suspend fun pushActiveRound(uid: String, activeRound: ActiveRoundEntity?): Result<Unit> = Result.success(Unit)
    override suspend fun pushRoundHistoryItem(uid: String, item: RoundHistoryEntity): Result<Unit> = Result.success(Unit)
    override suspend fun submitRoundAndUpdateLeaderboards(uid: String, submission: RoundLeaderboardSubmission): Result<Boolean> = Result.success(true)
    override suspend fun syncLeaderboardIdentity(uid: String, profile: PlayerProfileEntity, badgeIds: List<String>): Result<Unit> = Result.success(Unit)
    override fun observeLeaderboard(period: LeaderboardPeriod, currentUid: String?): Flow<LeaderboardSnapshot> = emptyFlow()
    override suspend fun resetRemoteProgress(uid: String, cleanProfile: PlayerProfileEntity): Result<Unit> = Result.success(Unit)
}

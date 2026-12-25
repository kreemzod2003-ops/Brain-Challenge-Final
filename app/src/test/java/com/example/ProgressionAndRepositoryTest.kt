package com.example

import com.example.data.GameRepository
import com.example.data.RoundLaunchResult
import com.example.data.RoundPlayMode
import com.example.data.local.AchievementCoinClaimEntity
import com.example.data.local.ActiveRoundEntity
import com.example.data.local.AnsweredQuestionEntity
import com.example.data.local.BrainDao
import com.example.data.local.CategoryStatsEntity
import com.example.data.local.CoinDao
import com.example.data.local.CoinWalletEntity
import com.example.data.local.DailyCoinClaimEntity
import com.example.data.local.DaoNameChangeOutcome
import com.example.data.local.DaoPurchaseOutcome
import com.example.data.local.LoginStreakEntity
import com.example.data.local.MissionCoinClaimEntity
import com.example.data.local.MissionDao
import com.example.data.local.MissionProgressEntity
import com.example.data.local.PlayerInventoryEntity
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.PlayerStatsDao
import com.example.data.local.PlayerStatsEntity
import com.example.data.local.RoundCoinClaimEntity
import com.example.data.local.RoundHistoryEntity
import com.example.data.local.ShopDao
import com.example.data.local.ShopPurchaseEntity
import com.example.data.local.ShownQuestionEntity
import com.example.data.local.StreakCoinClaimEntity
import com.example.data.local.UserSettings
import com.example.data.local.UserSettingsStore
import com.example.data.local.buildSnapshot
import com.example.data.questions.QuestionBank
import com.example.data.RemoteStreakSnapshot
import com.example.data.remote.CloudSyncGateway
import com.example.data.remote.EmailLinkAuthHelper
import com.example.data.remote.RemoteCoinSnapshot
import com.example.data.remote.RemotePlayerSnapshot
import com.example.data.remote.RoundLeaderboardSubmission
import com.example.model.AchievementEvaluator
import com.example.model.AchievementKey
import com.example.model.AppLanguage
import com.example.model.CoinWallet
import com.example.model.DailyLoginStreakRules
import com.example.model.LeaderboardPeriod
import com.example.model.LeaderboardPeriods
import com.example.model.LeaderboardPlayerRow
import com.example.model.LeaderboardSnapshot
import com.example.model.MissionProgressSnapshot
import com.example.model.NameChangeResult
import com.example.model.PlayerNameValidator
import com.example.model.PlayerShopInventory
import com.example.model.PlayerStatisticsSnapshot
import com.example.model.QuestionCategory
import com.example.model.ShopItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionAndRepositoryTest {

    private class FakeSettingsStore : UserSettingsStore {
        private val state = MutableStateFlow(UserSettings())
        override val settingsFlow: Flow<UserSettings> = state
        override suspend fun setActivePlayerId(playerId: String) {
            state.value = state.value.copy(activePlayerId = playerId)
        }
        override suspend fun setSoundEnabled(enabled: Boolean) {
            state.value = state.value.copy(soundEnabled = enabled)
        }
        override suspend fun setHapticsEnabled(enabled: Boolean) {
            state.value = state.value.copy(hapticsEnabled = enabled)
        }
        override suspend fun setTimerSeconds(seconds: Int) {
            state.value = state.value.copy(timerSeconds = seconds)
        }
        override suspend fun setLanguage(language: AppLanguage) {
            state.value = state.value.copy(language = language)
        }
        override suspend fun setSoundVolume(volume: Float) {
            state.value = state.value.copy(soundVolume = volume.coerceIn(0f, 1f))
        }
        override suspend fun setMusicEnabled(enabled: Boolean) {
            state.value = state.value.copy(musicEnabled = enabled)
        }
        override suspend fun setMusicVolume(volume: Float) {
            state.value = state.value.copy(musicVolume = volume.coerceIn(0f, 1f))
        }
        override suspend fun setLastDailyChallengeDate(dateIso: String) {
            state.value = state.value.copy(lastDailyChallengeDate = dateIso)
        }
        override suspend fun setDailyChallengeProgress(playerId: String, encodedProgress: String) {
            val safeKey = playerId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val updated = state.value.dailyChallengeProgressByPlayer.toMutableMap()
            if (encodedProgress.isBlank()) updated.remove(safeKey) else updated[safeKey] = encodedProgress
            state.value = state.value.copy(dailyChallengeProgressByPlayer = updated)
        }
        override suspend fun setCoinWallet(playerId: String, encodedWallet: String) {
            val safeKey = playerId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val updated = state.value.coinWalletsByPlayer.toMutableMap()
            if (encodedWallet.isBlank()) updated.remove(safeKey) else updated[safeKey] = encodedWallet
            state.value = state.value.copy(coinWalletsByPlayer = updated)
        }
        override suspend fun setUserSignedOut(signedOut: Boolean) {
            state.value = state.value.copy(userSignedOut = signedOut)
        }
    }

    private class FakeBrainDao : BrainDao {
        private val profiles = MutableStateFlow<Map<String, PlayerProfileEntity>>(emptyMap())
        private val shown = MutableStateFlow<List<ShownQuestionEntity>>(emptyList())
        private val answered = MutableStateFlow<List<AnsweredQuestionEntity>>(emptyList())
        private val activeRounds = MutableStateFlow<Map<String, ActiveRoundEntity>>(emptyMap())
        private val history = MutableStateFlow<List<RoundHistoryEntity>>(emptyList())
        private var nextHistoryId = 1L

        override fun observeProfile(playerId: String): Flow<PlayerProfileEntity?> =
            profiles.map { it[playerId] }

        override suspend fun getProfile(playerId: String): PlayerProfileEntity? =
            profiles.value[playerId]

        override fun observeAllProfiles(): Flow<List<PlayerProfileEntity>> =
            profiles.map { it.values.sortedByDescending { p -> p.lastPlayedAt } }

        override suspend fun upsertProfile(profile: PlayerProfileEntity) {
            profiles.value = profiles.value + (profile.playerId to profile)
        }

        override suspend fun countOtherProfilesWithName(normalizedName: String, excludePlayerId: String): Int =
            profiles.value.values.count {
                it.playerId != excludePlayerId && it.displayName.trim().lowercase() == normalizedName.trim().lowercase()
            }

        override fun observeShownQuestionIds(playerId: String): Flow<List<Int>> =
            shown.map { list -> list.filter { it.playerId == playerId }.map { it.questionId } }

        override suspend fun getShownQuestionIds(playerId: String): List<Int> =
            shown.value.filter { it.playerId == playerId }.map { it.questionId }

        override suspend fun insertShownQuestion(entry: ShownQuestionEntity) {
            if (shown.value.none { it.playerId == entry.playerId && it.questionId == entry.questionId }) {
                shown.value = shown.value + entry
            }
        }

        override suspend fun insertShownQuestions(entries: List<ShownQuestionEntity>) {
            entries.forEach { insertShownQuestion(it) }
        }

        override suspend fun clearShownQuestions(playerId: String) {
            shown.value = shown.value.filterNot { it.playerId == playerId }
        }

        override fun observeAnsweredQuestionIds(playerId: String): Flow<List<Int>> =
            answered.map { list -> list.filter { it.playerId == playerId }.map { it.questionId } }

        override suspend fun getAnsweredQuestionIds(playerId: String): List<Int> =
            answered.value.filter { it.playerId == playerId }.map { it.questionId }

        override suspend fun insertAnsweredQuestion(entry: AnsweredQuestionEntity) {
            if (answered.value.none { it.playerId == entry.playerId && it.questionId == entry.questionId }) {
                answered.value = answered.value + entry
            }
        }

        override suspend fun insertAnsweredQuestions(entries: List<AnsweredQuestionEntity>) {
            entries.forEach { insertAnsweredQuestion(it) }
        }

        override suspend fun clearAnsweredQuestions(playerId: String) {
            answered.value = answered.value.filterNot { it.playerId == playerId }
        }

        override fun observeActiveRound(playerId: String): Flow<ActiveRoundEntity?> =
            activeRounds.map { it[playerId] }

        override suspend fun getActiveRound(playerId: String): ActiveRoundEntity? =
            activeRounds.value[playerId]

        override suspend fun upsertActiveRound(round: ActiveRoundEntity) {
            activeRounds.value = activeRounds.value + (round.playerId to round)
        }

        override suspend fun clearActiveRound(playerId: String) {
            activeRounds.value = activeRounds.value - playerId
        }

        override fun observeRoundHistory(playerId: String): Flow<List<RoundHistoryEntity>> =
            history.map { list -> list.filter { it.playerId == playerId }.sortedByDescending { it.completedAt } }

        override suspend fun getRoundHistory(playerId: String): List<RoundHistoryEntity> =
            history.value.filter { it.playerId == playerId }.sortedByDescending { it.roundNumber }

        override suspend fun insertRoundHistory(history: RoundHistoryEntity) {
            this.history.value = this.history.value + history.copy(id = nextHistoryId++)
        }

        override suspend fun clearRoundHistory(playerId: String) {
            history.value = history.value.filterNot { it.playerId == playerId }
        }
    }

    private class FakeCloudSyncGateway : CloudSyncGateway {
        var signedInUid: String? = null
        var emailVerified: Boolean = true
        val profiles = mutableMapOf<String, PlayerProfileEntity>()
        val shownByUid = mutableMapOf<String, MutableSet<Int>>()
        val answeredByUid = mutableMapOf<String, MutableSet<Int>>()
        val activeRounds = mutableMapOf<String, ActiveRoundEntity>()
        val roundHistories = mutableMapOf<String, MutableMap<Int, RoundHistoryEntity>>()

        override fun currentAuthenticatedUid(): String? = signedInUid

        override fun isCurrentUserEmailVerified(): Boolean = emailVerified && signedInUid != null

        override suspend fun pullPlayerSnapshot(uid: String): Result<RemotePlayerSnapshot> {
            return Result.success(
                RemotePlayerSnapshot(
                    profile = profiles[uid],
                    shownQuestionIds = shownByUid[uid]?.toSet() ?: emptySet(),
                    answeredQuestionIds = answeredByUid[uid]?.toSet() ?: emptySet(),
                    activeRound = activeRounds[uid],
                    roundHistory = roundHistories[uid]?.values?.toList() ?: emptyList()
                )
            )
        }

        val coinWallets = mutableMapOf<String, CoinWallet>()
        val claimedDailyCoinDates = mutableMapOf<String, MutableSet<String>>()
        val claimedRoundCoinNumbers = mutableMapOf<String, MutableSet<Int>>()

        override suspend fun pullCoinSnapshot(uid: String): Result<RemoteCoinSnapshot> {
            return Result.success(
                RemoteCoinSnapshot(
                    wallet = coinWallets[uid],
                    claimedDates = claimedDailyCoinDates[uid]?.toSet() ?: emptySet(),
                    claimedRoundNumbers = claimedRoundCoinNumbers[uid]?.toSet() ?: emptySet()
                )
            )
        }

        override suspend fun claimDailyChallengeCoins(uid: String, dateIso: String): Result<Boolean> {
            val dates = claimedDailyCoinDates.getOrPut(uid) { mutableSetOf() }
            if (!dates.add(dateIso)) return Result.success(false)
            val prev = coinWallets[uid] ?: CoinWallet.emptyFor(uid)
            coinWallets[uid] = prev.copy(
                balance = prev.balance + 5L,
                lifetimeEarned = prev.lifetimeEarned + 5L
            )
            return Result.success(true)
        }

        val streaksByUid = mutableMapOf<String, RemoteStreakSnapshot>()
        val claimedStreakDatesByUid = mutableMapOf<String, MutableMap<String, Pair<Int, Long>>>()

        override suspend fun claimDailyLoginStreak(
            uid: String,
            dateIso: String,
            streakDay: Int,
            newStreak: Int,
            longestStreak: Int
        ): Result<Boolean> {
            val expectedCoins = DailyLoginStreakRules.rewardCoinsForDay(streakDay)
            if (expectedCoins <= 0L) return Result.success(false)
            val claims = claimedStreakDatesByUid.getOrPut(uid) { mutableMapOf() }
            if (claims.containsKey(dateIso)) return Result.success(false)
            claims[dateIso] = streakDay to expectedCoins
            val prev = coinWallets[uid] ?: CoinWallet.emptyFor(uid)
            coinWallets[uid] = prev.copy(
                balance = prev.balance + expectedCoins,
                lifetimeEarned = prev.lifetimeEarned + expectedCoins
            )
            streaksByUid[uid] = RemoteStreakSnapshot(
                currentStreak = newStreak,
                longestStreak = longestStreak,
                lastClaimDate = dateIso,
                lastClaimDay = streakDay,
                claimedDates = claims.toMap()
            )
            return Result.success(true)
        }

        val shopInventoriesByUid = mutableMapOf<String, PlayerShopInventory>()
        val shopPurchaseIdsByUid = mutableMapOf<String, MutableSet<String>>()

        override suspend fun purchaseShopItem(
            uid: String,
            purchaseId: String,
            item: ShopItem,
            updatedInventory: PlayerShopInventory
        ): Result<Boolean> {
            val purchases = shopPurchaseIdsByUid.getOrPut(uid) { mutableSetOf() }
            if (!purchases.add(purchaseId)) return Result.success(false)
            val prev = coinWallets[uid] ?: CoinWallet.emptyFor(uid)
            if (prev.balance < item.priceCoins) return Result.success(false)
            coinWallets[uid] = prev.copy(
                balance = prev.balance - item.priceCoins,
                lifetimeSpent = prev.lifetimeSpent + item.priceCoins
            )
            shopInventoriesByUid[uid] = updatedInventory
            return Result.success(true)
        }

        override suspend fun pushShopInventory(
            uid: String,
            inventory: PlayerShopInventory
        ): Result<Unit> {
            shopInventoriesByUid[uid] = inventory
            return Result.success(Unit)
        }

        override suspend fun claimNormalRoundCoins(
            uid: String,
            roundNumber: Int,
            submissionId: String
        ): Result<Boolean> {
            val rounds = claimedRoundCoinNumbers.getOrPut(uid) { mutableSetOf() }
            if (!rounds.add(roundNumber)) return Result.success(false)
            val prev = coinWallets[uid] ?: CoinWallet.emptyFor(uid)
            coinWallets[uid] = prev.copy(
                balance = prev.balance + 2L,
                lifetimeEarned = prev.lifetimeEarned + 2L
            )
            return Result.success(true)
        }

        override suspend fun pushProfile(uid: String, profile: PlayerProfileEntity): Result<Unit> {
            profiles[uid] = profile
            return Result.success(Unit)
        }

        override suspend fun pushQuestionHistory(
            uid: String,
            shownIds: Set<Int>,
            answeredIds: Set<Int>
        ): Result<Unit> {
            shownByUid.getOrPut(uid) { mutableSetOf() }.apply {
                addAll(shownIds)
                addAll(answeredIds)
            }
            answeredByUid.getOrPut(uid) { mutableSetOf() }.addAll(answeredIds)
            return Result.success(Unit)
        }

        override suspend fun pushActiveRound(uid: String, activeRound: ActiveRoundEntity?): Result<Unit> {
            if (activeRound == null) activeRounds.remove(uid) else activeRounds[uid] = activeRound
            return Result.success(Unit)
        }

        override suspend fun pushRoundHistoryItem(uid: String, item: RoundHistoryEntity): Result<Unit> {
            roundHistories.getOrPut(uid) { mutableMapOf() }[item.roundNumber] = item
            return Result.success(Unit)
        }

        val statsByUid = mutableMapOf<String, PlayerStatisticsSnapshot>()

        override suspend fun pullPlayerStatistics(uid: String): Result<PlayerStatisticsSnapshot?> =
            Result.success(statsByUid[uid])

        override suspend fun pushPlayerStatistics(
            uid: String,
            snapshot: PlayerStatisticsSnapshot
        ): Result<Unit> {
            statsByUid[uid] = snapshot
            return Result.success(Unit)
        }

        val submittedRoundIds = mutableSetOf<String>()
        val leaderboardPeriods = mutableMapOf<String, MutableMap<String, LeaderboardPlayerRow>>()
        private val leaderboardFlows = mutableMapOf<Pair<String, String?>, MutableStateFlow<LeaderboardSnapshot>>()

        override suspend fun submitRoundAndUpdateLeaderboards(
            uid: String,
            submission: RoundLeaderboardSubmission
        ): Result<Boolean> {
            if (!submittedRoundIds.add(submission.submissionId)) {
                return Result.success(false)
            }
            val periodIds = listOf(
                LeaderboardPeriods.ALL_TIME_ID,
                LeaderboardPeriods.currentWeeklyPeriodId(),
                LeaderboardPeriods.currentMonthlyPeriodId()
            )
            periodIds.forEach { periodId ->
                val entries = leaderboardPeriods.getOrPut(periodId) { mutableMapOf() }
                val existing = entries[uid]
                val nextScore = (existing?.score ?: 0) + submission.scoreDelta
                val nextXp = (existing?.xp ?: 0) + submission.xpDelta
                val nextRounds = (existing?.completedRounds ?: 0) + 1
                entries[uid] = LeaderboardPlayerRow(
                    userId = uid,
                    rank = 1,
                    displayName = submission.updatedProfile.displayName,
                    photoUrl = submission.updatedProfile.photoUrl,
                    score = nextScore,
                    xp = nextXp,
                    level = submission.updatedProfile.level,
                    completedRounds = nextRounds,
                    bestStreak = submission.updatedProfile.bestStreak,
                    badgeIds = submission.badgeIds,
                    isCurrentUser = true
                )
            }
            emitAllLeaderboardFlows(uid)
            return Result.success(true)
        }

        override suspend fun syncLeaderboardIdentity(
            uid: String,
            profile: PlayerProfileEntity,
            badgeIds: List<String>
        ): Result<Unit> {
            val entries = leaderboardPeriods.getOrPut(LeaderboardPeriods.ALL_TIME_ID) { mutableMapOf() }
            val existing = entries[uid]
            entries[uid] = LeaderboardPlayerRow(
                userId = uid,
                rank = 1,
                displayName = profile.displayName,
                photoUrl = profile.photoUrl,
                score = existing?.score ?: profile.totalScore,
                xp = existing?.xp ?: profile.xp,
                level = maxOf(existing?.level ?: 1, profile.level),
                completedRounds = existing?.completedRounds ?: profile.completedRounds,
                bestStreak = maxOf(existing?.bestStreak ?: 0, profile.bestStreak),
                badgeIds = badgeIds,
                isCurrentUser = true
            )
            emitAllLeaderboardFlows(uid)
            return Result.success(Unit)
        }

        override fun observeLeaderboard(
            period: LeaderboardPeriod,
            currentUid: String?
        ): Flow<LeaderboardSnapshot> {
            val periodId = LeaderboardPeriods.periodIdFor(period)
            return leaderboardFlows.getOrPut(periodId to currentUid) {
                MutableStateFlow(buildSnapshot(period, periodId, currentUid))
            }
        }

        private fun buildSnapshot(
            period: LeaderboardPeriod,
            periodId: String,
            currentUid: String?
        ): LeaderboardSnapshot {
            val sorted = leaderboardPeriods[periodId].orEmpty().values
                .sortedByDescending { it.score }
                .mapIndexed { idx, row ->
                    row.copy(rank = idx + 1, isCurrentUser = row.userId == currentUid)
                }
            val currentRow = sorted.firstOrNull { it.userId == currentUid }
            return LeaderboardSnapshot(
                period = period,
                periodId = periodId,
                topPlayers = sorted.take(100),
                currentUserRow = currentRow,
                currentUserExactRank = currentRow?.rank,
                totalParticipants = sorted.size
            )
        }

        private fun emitAllLeaderboardFlows(currentUid: String?) {
            leaderboardFlows.forEach { (key, flow) ->
                val (periodId, flowUid) = key
                val period = when {
                    periodId == LeaderboardPeriods.ALL_TIME_ID -> LeaderboardPeriod.ALL_TIME
                    periodId.startsWith("weekly_") -> LeaderboardPeriod.WEEKLY
                    else -> LeaderboardPeriod.MONTHLY
                }
                flow.value = buildSnapshot(period, periodId, flowUid ?: currentUid)
            }
        }

        override suspend fun resetRemoteProgress(uid: String, cleanProfile: PlayerProfileEntity): Result<Unit> {
            shownByUid.remove(uid)
            answeredByUid.remove(uid)
            activeRounds.remove(uid)
            roundHistories.remove(uid)
            profiles[uid] = cleanProfile
            return Result.success(Unit)
        }

        private val usernameOwners = mutableMapOf<String, String>()

        override suspend fun isUsernameAvailable(nameKey: String, currentUid: String): Result<Boolean> {
            val owner = usernameOwners[nameKey]
            return Result.success(owner == null || owner == currentUid)
        }

        override suspend fun reserveInitialUsername(
            uid: String,
            displayName: String,
            nameKey: String,
            countryCode: String?
        ): Result<Boolean> {
            val owner = usernameOwners[nameKey]
            if (owner != null && owner != uid) return Result.success(false)
            usernameOwners[nameKey] = uid
            profiles[uid]?.let {
                profiles[uid] = it.copy(
                    displayName = displayName,
                    countryCode = countryCode ?: it.countryCode,
                    profileSetupCompleted = true
                )
            }
            return Result.success(true)
        }

        override suspend fun changeDisplayNameWithCoins(
            uid: String,
            changeId: String,
            oldName: String,
            oldNameKey: String,
            newName: String,
            newNameKey: String
        ): Result<NameChangeResult> {
            val owner = usernameOwners[newNameKey]
            if (owner != null && owner != uid) return Result.success(NameChangeResult.NameTaken)
            val wallet = coinWallets[uid] ?: CoinWallet.emptyFor(uid)
            val cost = PlayerNameValidator.NAME_CHANGE_COST_COINS
            if (wallet.balance < cost) {
                return Result.success(NameChangeResult.InsufficientCoins(requiredCoins = cost, currentCoins = wallet.balance))
            }
            if (oldNameKey != newNameKey && usernameOwners[oldNameKey] == uid) {
                usernameOwners.remove(oldNameKey)
            }
            usernameOwners[newNameKey] = uid
            val updatedWallet = wallet.copy(balance = wallet.balance - cost)
            coinWallets[uid] = updatedWallet
            profiles[uid]?.let { profiles[uid] = it.copy(displayName = newName) }
            return Result.success(NameChangeResult.Success(newName = newName, remainingCoins = updatedWallet.balance))
        }

        val claimedAchievementsByUid = mutableMapOf<String, MutableMap<String, Long>>()

        override suspend fun claimAchievementReward(
            uid: String,
            achievementId: String,
            requiredCorrect: Int,
            rewardCoins: Long
        ): Result<Boolean> {
            val map = claimedAchievementsByUid.getOrPut(uid) { mutableMapOf() }
            if (map.containsKey(achievementId)) return Result.success(false)
            map[achievementId] = System.currentTimeMillis()
            return Result.success(true)
        }

        val missionProgressByUid = mutableMapOf<String, MutableMap<String, MissionProgressSnapshot>>()
        val claimedMissionsByUid = mutableMapOf<String, MutableSet<String>>()

        override suspend fun pushMissionProgress(
            uid: String,
            snapshot: MissionProgressSnapshot
        ): Result<Unit> {
            missionProgressByUid.getOrPut(uid) { mutableMapOf() }[snapshot.periodId] = snapshot
            return Result.success(Unit)
        }

        override suspend fun claimMissionReward(
            uid: String,
            periodId: String,
            missionId: String
        ): Result<Boolean> {
            val key = "${periodId}__${missionId}"
            val set = claimedMissionsByUid.getOrPut(uid) { mutableSetOf() }
            if (!set.add(key)) return Result.success(false)
            return Result.success(true)
        }
    }

    @Test
    fun completingRoundAutoUnlocksNextRoundAndNeverRepeatsShownQuestions() = runTest {
        val dao = FakeBrainDao()
        val settings = FakeSettingsStore()
        val cloud = FakeCloudSyncGateway().apply { signedInUid = "google_uid_1" }
        val repo = GameRepository(dao, settings, cloud)

        val player = repo.signInWithGoogleAccount("google_uid_1", "Alex", "alex@example.com")
        assertEquals(1, player.currentRoundNumber)

        val launch1 = repo.startNewRound(player.playerId) as RoundLaunchResult.Ready
        assertEquals(1, launch1.roundNumber)
        assertEquals(10, launch1.questions.size)

        // First question was immediately tracked in shown_questions (both local & cloud)
        assertTrue(launch1.questions.first().id in dao.getShownQuestionIds(player.playerId))
        assertTrue(launch1.questions.first().id in cloud.shownByUid[player.playerId].orEmpty())

        // Play through all 10 questions of Round 1
        var runningScore = 0
        var correctCount = 0
        var wrongCount = 0
        var streak = 0
        var maxStreak = 0

        launch1.questions.forEachIndexed { idx, q ->
            if (idx > 0) repo.markQuestionShown(player.playerId, q.id)
            val isCorrect = idx % 2 == 0
            val pts = if (isCorrect) 150 else 0
            runningScore += pts
            if (isCorrect) {
                correctCount++
                streak++
                maxStreak = maxOf(maxStreak, streak)
            } else {
                wrongCount++
                streak = 0
            }
            val summary = repo.recordAnswer(
                playerId = player.playerId,
                question = q,
                isCorrect = isCorrect,
                earnedPoints = pts,
                roundQuestions = launch1.questions,
                currentIndex = idx,
                newCorrectCount = correctCount,
                newWrongCount = wrongCount,
                newRoundScore = runningScore,
                newStreak = streak,
                newMaxStreak = maxStreak,
                roundNumber = 1
            )
            if (idx < 9) {
                assertEquals(null, summary)
            } else {
                assertNotNull(summary)
                assertEquals(1, summary!!.roundNumber)
                assertEquals(runningScore, summary.roundScore)
            }
        }

        // Verify Round 2 unlocked automatically and progress persisted locally + in cloud
        val updated = dao.getProfile(player.playerId)!!
        assertEquals(2, updated.currentRoundNumber)
        assertEquals(1, updated.completedRounds)
        assertEquals(runningScore, updated.highestRoundScore)
        assertEquals(2, cloud.profiles[player.playerId]?.currentRoundNumber)

        // Sign out and sign back in: history MUST NOT reset
        repo.signOut()
        cloud.signedInUid = null
        assertEquals(null, repo.activeProfile.first())

        cloud.signedInUid = "google_uid_1"
        val restored = repo.signInWithGoogleAccount("google_uid_1", "Alex", "alex@example.com")
        assertEquals(2, restored.currentRoundNumber)

        val launch2 = repo.startNewRound(restored.playerId) as RoundLaunchResult.Ready
        assertEquals(2, launch2.roundNumber)
        assertEquals(10, launch2.questions.size)

        val round1Ids = launch1.questions.map { it.id }.toSet()
        val round2Ids = launch2.questions.map { it.id }.toSet()
        assertTrue("Round 2 must contain zero Round 1 questions", (round1Ids intersect round2Ids).isEmpty())
        assertTrue(
            "Round 2 avg difficulty must exceed Round 1",
            launch2.questions.map { it.difficulty }.average() > launch1.questions.map { it.difficulty }.average()
        )
    }

    @Test
    fun unfinishedRoundResumesAtExactIndexAndShownUnansweredQuestionNeverRepeatsInNewRound() = runTest {
        val dao = FakeBrainDao()
        val settings = FakeSettingsStore()
        val repo = GameRepository(dao, settings)

        val guest = repo.signInAsGuest()
        val launch = repo.startNewRound(guest.playerId) as RoundLaunchResult.Ready
        // Answer questions 0 and 1, then display question 2 without answering it
        for (i in 0..1) {
            if (i > 0) repo.markQuestionShown(guest.playerId, launch.questions[i].id)
            repo.recordAnswer(
                playerId = guest.playerId,
                question = launch.questions[i],
                isCorrect = true,
                earnedPoints = 120,
                roundQuestions = launch.questions,
                currentIndex = i,
                newCorrectCount = i + 1,
                newWrongCount = 0,
                newRoundScore = (i + 1) * 120,
                newStreak = i + 1,
                newMaxStreak = i + 1,
                roundNumber = 1
            )
        }
        val questionAtIndex2 = launch.questions[2]
        repo.markQuestionShown(guest.playerId, questionAtIndex2.id)

        // Continuing should resume at exact index 2 with preserved score 240
        val resumed = repo.continueSavedOrNextRound(guest.playerId) as RoundLaunchResult.Ready
        assertEquals(1, resumed.roundNumber)
        assertEquals(2, resumed.startIndex)
        assertEquals(240, resumed.roundScore)
        assertEquals(questionAtIndex2.id, resumed.questions[resumed.startIndex].id)

        // Starting a fresh new round later must NEVER show questionAtIndex2 again either
        val fresh = repo.startNewRound(guest.playerId) as RoundLaunchResult.Ready
        val freshIds = fresh.questions.map { it.id }.toSet()
        assertFalse(questionAtIndex2.id in freshIds)
        assertFalse(launch.questions[0].id in freshIds)
        assertFalse(launch.questions[1].id in freshIds)
    }

    @Test
    fun differentPlayersHaveIndependentHistoriesAndCloudSyncMergesDevices() = runTest {
        val dao = FakeBrainDao()
        val settings = FakeSettingsStore()
        val cloud = FakeCloudSyncGateway()
        val repo = GameRepository(dao, settings, cloud)

        // Cloud already holds progress from Device A for Player A
        val remoteAIds = QuestionBank.allQuestions.take(20).map { it.id }.toSet()
        cloud.profiles["uid_A"] = PlayerProfileEntity(
            playerId = "uid_A",
            displayName = "Player A",
            email = "a@example.com",
            isGuest = false,
            isGoogleAccount = true,
            currentRoundNumber = 3,
            completedRounds = 2,
            highestRoundScore = 1800,
            totalScore = 3400
        )
        cloud.shownByUid["uid_A"] = remoteAIds.toMutableSet()
        cloud.answeredByUid["uid_A"] = remoteAIds.toMutableSet()

        // Sign in as Player A on Device B -> merges remote history & round 3 unlock
        cloud.signedInUid = "uid_A"
        val profileA = repo.signInWithGoogleAccount("uid_A", "Player A", "a@example.com")
        assertEquals(3, profileA.currentRoundNumber)
        val launchA = repo.startNewRound("uid_A") as RoundLaunchResult.Ready
        assertEquals(3, launchA.roundNumber)
        assertTrue(launchA.questions.none { it.id in remoteAIds })

        // Switch to Player B -> starts cleanly at Round 1 with independent history
        cloud.signedInUid = "uid_B"
        val profileB = repo.signInWithGoogleAccount("uid_B", "Player B", "b@example.com")
        assertEquals(1, profileB.currentRoundNumber)
        val launchB = repo.startNewRound("uid_B") as RoundLaunchResult.Ready
        assertEquals(1, launchB.roundNumber)
        assertEquals(1.0, launchB.questions.map { it.difficulty }.average(), 0.001)
    }

    @Test
    fun fewerThanTenUnseenReturnsNotEnoughUnseenQuestions() = runTest {
        val dao = FakeBrainDao()
        val settings = FakeSettingsStore()
        val repo = GameRepository(dao, settings)

        val guest = repo.signInAsGuest()
        val markSeen = QuestionBank.allQuestions.dropLast(5).map {
            ShownQuestionEntity(playerId = guest.playerId, questionId = it.id)
        }
        dao.insertShownQuestions(markSeen)

        val result = repo.startNewRound(guest.playerId)
        assertTrue(result is RoundLaunchResult.NotEnoughUnseenQuestions)
        val info = result as RoundLaunchResult.NotEnoughUnseenQuestions
        assertEquals(5, info.remainingUnseen)
        assertEquals(10, info.requiredPerRound)
    }

    @Test
    fun categoryFocusSelectsCategoryOnlyAndNeverRepeatsShownQuestions() = runTest {
        val dao = FakeBrainDao()
        val settings = FakeSettingsStore()
        val repo = GameRepository(dao, settings)

        val guest = repo.signInAsGuest()
        val categoryMode = RoundPlayMode.CategoryFocus(QuestionCategory.LOGIC)
        val launch1 = repo.startNewRound(guest.playerId, categoryMode) as RoundLaunchResult.Ready
        assertEquals(10, launch1.questions.size)
        assertTrue(launch1.questions.all { it.category == QuestionCategory.LOGIC })

        launch1.questions.forEachIndexed { idx, q ->
            if (idx > 0) repo.markQuestionShown(guest.playerId, q.id)
            repo.recordAnswer(
                playerId = guest.playerId,
                question = q,
                isCorrect = true,
                earnedPoints = 100,
                roundQuestions = launch1.questions,
                currentIndex = idx,
                newCorrectCount = idx + 1,
                newWrongCount = 0,
                newRoundScore = (idx + 1) * 100,
                newStreak = idx + 1,
                newMaxStreak = idx + 1,
                roundNumber = launch1.roundNumber,
                playMode = categoryMode
            )
        }

        // Standard round counter stays at 1 (focus mode didn't skip Standard progression)
        val profileAfter = dao.getProfile(guest.playerId)!!
        assertEquals(1, profileAfter.currentRoundNumber)
        assertEquals(1, profileAfter.completedRounds)

        val launch2 = repo.startNewRound(guest.playerId, categoryMode) as RoundLaunchResult.Ready
        val ids1 = launch1.questions.map { it.id }.toSet()
        val ids2 = launch2.questions.map { it.id }.toSet()
        assertTrue((ids1 intersect ids2).isEmpty())
    }

    @Test
    fun dailyChallengeAwardsBonusMarksDateAndUpdateDisplayNamePersists() = runTest {
        val dao = FakeBrainDao()
        val settings = FakeSettingsStore()
        val cloud = FakeCloudSyncGateway().apply { signedInUid = "uid_daily" }
        val repo = GameRepository(dao, settings, cloud)

        val player = repo.signInWithGoogleAccount("uid_daily", "Old Name", "daily@example.com")
        repo.updateDisplayName(player.playerId, "Master Mind")
        assertEquals("Master Mind", dao.getProfile(player.playerId)?.displayName)
        assertEquals("Master Mind", cloud.profiles[player.playerId]?.displayName)

        val launch = repo.startNewRound(player.playerId, RoundPlayMode.DailyChallenge) as RoundLaunchResult.Ready
        var summary = null as com.example.data.RoundSummary?
        launch.questions.forEachIndexed { idx, q ->
            if (idx > 0) repo.markQuestionShown(player.playerId, q.id)
            summary = repo.recordAnswer(
                playerId = player.playerId,
                question = q,
                isCorrect = true,
                earnedPoints = 100,
                roundQuestions = launch.questions,
                currentIndex = idx,
                newCorrectCount = idx + 1,
                newWrongCount = 0,
                newRoundScore = (idx + 1) * 100,
                newStreak = idx + 1,
                newMaxStreak = idx + 1,
                roundNumber = launch.roundNumber,
                playMode = RoundPlayMode.DailyChallenge
            )
        }

        val finalized = requireNotNull(summary)
        assertEquals(GameRepository.DAILY_CHALLENGE_BONUS, finalized.dailyBonusAwarded)
        assertEquals(1000 + GameRepository.DAILY_CHALLENGE_BONUS, finalized.roundScore)
        assertEquals(GameRepository.todayIsoDate(), settings.settingsFlow.first().lastDailyChallengeDate)
        assertEquals(1, dao.getProfile(player.playerId)?.currentRoundNumber)
    }

    @Test
    fun dailyChallengeSharedPoolSavesProgressResumesAndRotatesNextDay() = runTest {
        var currentDay = "2026-12-19"
        val dao = FakeBrainDao()
        val settings = FakeSettingsStore()
        val repo = GameRepository(dao, settings, todayDateProvider = { currentDay })

        val playerA = repo.signInAsGuest()
        val playerB = repo.signInWithLocalEmail("Player B", "b@example.com")

        // Give Player A prior seen history to verify daily pool is STILL identical for both players
        val seenByA = QuestionBank.allQuestions.take(150).map {
            ShownQuestionEntity(playerId = playerA.playerId, questionId = it.id)
        }
        dao.insertShownQuestions(seenByA)

        val launchA = repo.startNewRound(playerA.playerId, RoundPlayMode.DailyChallenge) as RoundLaunchResult.Ready
        val launchB = repo.startNewRound(playerB.playerId, RoundPlayMode.DailyChallenge) as RoundLaunchResult.Ready
        val idsA = launchA.questions.map { it.id }
        val idsB = launchB.questions.map { it.id }

        assertEquals(10, idsA.size)
        assertEquals(10, idsA.distinct().size)
        assertEquals("All players must get the exact same daily questions on the same day", idsA, idsB)

        // Check balanced 5 categories (2 each) and 4 Easy / 4 Medium / 2 Hard mix
        val catCounts = launchA.questions.groupingBy { it.category }.eachCount()
        assertEquals(
            setOf(
                QuestionCategory.PUZZLES,
                QuestionCategory.LOGIC,
                QuestionCategory.MATHEMATICS,
                QuestionCategory.SCIENCE,
                QuestionCategory.GENERAL_KNOWLEDGE
            ),
            catCounts.keys
        )
        assertTrue(catCounts.values.all { it == 2 })
        val levelCounts = launchA.questions.groupingBy { it.difficultyLevel }.eachCount()
        assertEquals(4, levelCounts[com.example.model.DifficultyLevel.EASY])
        assertEquals(4, levelCounts[com.example.model.DifficultyLevel.MEDIUM])
        assertEquals(2, levelCounts[com.example.model.DifficultyLevel.HARD])

        // Answer first 3 questions (2 correct, 1 wrong) for Player A
        for (idx in 0..2) {
            val q = launchA.questions[idx]
            val correct = idx != 1
            val chosen = if (correct) q.correctIndex else (q.correctIndex + 1) % 4
            repo.recordAnswer(
                playerId = playerA.playerId,
                question = q,
                isCorrect = correct,
                earnedPoints = if (correct) 120 else 0,
                roundQuestions = launchA.questions,
                currentIndex = idx,
                newCorrectCount = if (idx == 0) 1 else if (idx == 1) 1 else 2,
                newWrongCount = if (idx == 0) 0 else 1,
                newRoundScore = if (idx == 0) 120 else if (idx == 1) 120 else 240,
                newStreak = if (correct) 1 else 0,
                newMaxStreak = 1,
                roundNumber = launchA.roundNumber,
                playMode = RoundPlayMode.DailyChallenge,
                selectedChoiceIndex = chosen
            )
        }

        val savedMid = repo.getDailyChallengeProgress(playerA.playerId)
        assertEquals(3, savedMid.answeredCount)
        assertEquals(2, savedMid.correctCount)
        assertEquals(1, savedMid.wrongCount)
        assertTrue(savedMid.isInProgress)
        assertEquals(false, savedMid.isCompleted)
        assertEquals((launchA.questions[1].correctIndex + 1) % 4, savedMid.answerFor(launchA.questions[1].id)?.selectedChoiceIndex)

        // Resuming picks up exactly at index 3 with saved counts/score
        val resumed = repo.startNewRound(playerA.playerId, RoundPlayMode.DailyChallenge) as RoundLaunchResult.Ready
        assertEquals(3, resumed.startIndex)
        assertEquals(2, resumed.correctCount)
        assertEquals(1, resumed.wrongCount)
        assertEquals(240, resumed.roundScore)

        // Player B's daily progress remains completely independent at 0/10
        val progressB = repo.getDailyChallengeProgress(playerB.playerId)
        assertEquals(0, progressB.answeredCount)

        // Advance calendar day -> automatically fresh 10-question challenge at 0/10
        currentDay = "2026-12-20"
        val nextDayLaunch = repo.startNewRound(playerA.playerId, RoundPlayMode.DailyChallenge) as RoundLaunchResult.Ready
        val nextDayIds = nextDayLaunch.questions.map { it.id }
        assertEquals(0, nextDayLaunch.startIndex)
        assertEquals(10, nextDayIds.distinct().size)
        assertTrue("Next day must generate a new daily challenge set", nextDayIds != idsA)
    }

    @Test
    fun xpSpeedCalculationAndLevelProgressScaleWithAccuracyAndSpeed() {
        val fastPerfectXp = AchievementEvaluator.calculateRoundXp(
            correctCount = 10,
            totalQuestions = 10,
            timerSecondsPerQuestion = 25,
            durationMs = 25_000L,
            difficultyLevel = 3,
            maxStreak = 10,
            isDailyChallenge = true
        )
        val slowPartialXp = AchievementEvaluator.calculateRoundXp(
            correctCount = 5,
            totalQuestions = 10,
            timerSecondsPerQuestion = 25,
            durationMs = 220_000L,
            difficultyLevel = 1,
            maxStreak = 2,
            isDailyChallenge = false
        )
        assertTrue("Fast accurate round must earn more XP", fastPerfectXp > slowPartialXp)

        val level1 = AchievementEvaluator.levelProgressForXp(0)
        assertEquals(1, level1.level)
        assertEquals(250, level1.xpNeededForNextLevel)

        val level3 = AchievementEvaluator.levelProgressForXp(650)
        assertEquals(3, level3.level)
        assertEquals(50, level3.xpIntoCurrentLevel)
    }

    @Test
    fun duplicateSubmissionIdIsRejectedAndLeaderboardTracksPeriodsAndBadges() = runTest {
        val dao = FakeBrainDao()
        val settings = FakeSettingsStore()
        val cloud = FakeCloudSyncGateway().apply { signedInUid = "uid_leader" }
        val repo = GameRepository(dao, settings, cloud)

        val player = repo.signInWithGoogleAccount(
            uid = "uid_leader",
            displayName = "Champion",
            email = "champ@example.com",
            photoUrl = "https://lh3.googleusercontent.com/a/champ"
        )
        val launch = repo.startNewRound(player.playerId) as RoundLaunchResult.Ready

        var summary: com.example.data.RoundSummary? = null
        launch.questions.forEachIndexed { idx, q ->
            if (idx > 0) repo.markQuestionShown(player.playerId, q.id)
            summary = repo.recordAnswer(
                playerId = player.playerId,
                question = q,
                isCorrect = true,
                earnedPoints = 150,
                roundQuestions = launch.questions,
                currentIndex = idx,
                newCorrectCount = idx + 1,
                newWrongCount = 0,
                newRoundScore = (idx + 1) * 150,
                newStreak = idx + 1,
                newMaxStreak = idx + 1,
                roundNumber = launch.roundNumber,
                submissionId = launch.submissionId,
                startedAtMs = launch.startedAtMs - 35_000L
            )
        }

        val firstSummary = requireNotNull(summary)
        assertTrue(firstSummary.xpEarned > 0)
        val scoreAfterFirst = dao.getProfile(player.playerId)!!.totalScore
        val xpAfterFirst = dao.getProfile(player.playerId)!!.xp

        // Attempting to submit the exact same final answer + submissionId a second time MUST be ignored
        val duplicateSummary = repo.recordAnswer(
            playerId = player.playerId,
            question = launch.questions.last(),
            isCorrect = true,
            earnedPoints = 150,
            roundQuestions = launch.questions,
            currentIndex = 9,
            newCorrectCount = 10,
            newWrongCount = 0,
            newRoundScore = 1500,
            newStreak = 10,
            newMaxStreak = 10,
            roundNumber = launch.roundNumber,
            submissionId = launch.submissionId,
            startedAtMs = launch.startedAtMs - 35_000L
        )
        assertEquals(null, duplicateSummary)
        assertEquals(scoreAfterFirst, dao.getProfile(player.playerId)!!.totalScore)
        assertEquals(xpAfterFirst, dao.getProfile(player.playerId)!!.xp)

        // All three leaderboard periods (All-Time, Weekly, Monthly) received the exact score once
        val allTimeSnap = repo.observeLeaderboard(LeaderboardPeriod.ALL_TIME, player.playerId).first()
        val weeklySnap = repo.observeLeaderboard(LeaderboardPeriod.WEEKLY, player.playerId).first()
        val monthlySnap = repo.observeLeaderboard(LeaderboardPeriod.MONTHLY, player.playerId).first()
        assertEquals(1500, allTimeSnap.currentUserRow?.score)
        assertEquals(1500, weeklySnap.currentUserRow?.score)
        assertEquals(1500, monthlySnap.currentUserRow?.score)
        assertEquals("https://lh3.googleusercontent.com/a/champ", allTimeSnap.currentUserRow?.photoUrl)

        // Discovering Top 3 rank unlocks global_top_100, elite_top_10, and podium_champion badges
        repo.recordDiscoveredGlobalRank(player.playerId, 2)
        val syncedBadges = cloud.leaderboardPeriods[LeaderboardPeriods.ALL_TIME_ID]?.get(player.playerId)?.badgeIds.orEmpty()
        assertTrue(AchievementKey.GLOBAL_TOP_100.id in syncedBadges)
        assertTrue(AchievementKey.ELITE_TOP_10.id in syncedBadges)
        assertTrue(AchievementKey.PODIUM_CHAMPION.id in syncedBadges)
        // Badges and bestGlobalRank are persisted directly on the user profile too
        val savedProfile = cloud.profiles[player.playerId]!!
        assertEquals(2, savedProfile.bestGlobalRank)
        assertTrue(savedProfile.unlockedBadgeIdsCsv.contains(AchievementKey.PODIUM_CHAMPION.id))
    }

    @Test
    fun guestProgressTransfersIdempotentlyToGoogleAccountAndUpdatesLeaderboards() = runTest {
        val dao = FakeBrainDao()
        val settings = FakeSettingsStore()
        val cloud = FakeCloudSyncGateway()
        val repo = GameRepository(dao, settings, cloud)

        // 1. Play immediately as Guest (1 full round = 1500 pts + XP + badges + 10 shown/answered IDs)
        val guest = repo.signInAsGuest()
        assertFalse(settings.settingsFlow.first().userSignedOut)
        val guestLaunch = repo.startNewRound(guest.playerId) as RoundLaunchResult.Ready
        guestLaunch.questions.forEachIndexed { idx, q ->
            if (idx > 0) repo.markQuestionShown(guest.playerId, q.id)
            repo.recordAnswer(
                playerId = guest.playerId,
                question = q,
                isCorrect = true,
                earnedPoints = 150,
                roundQuestions = guestLaunch.questions,
                currentIndex = idx,
                newCorrectCount = idx + 1,
                newWrongCount = 0,
                newRoundScore = (idx + 1) * 150,
                newStreak = idx + 1,
                newMaxStreak = idx + 1,
                roundNumber = 1,
                submissionId = guestLaunch.submissionId,
                startedAtMs = guestLaunch.startedAtMs - 30_000L
            )
        }

        val transferOffer = repo.getGuestTransferSummary()
        assertNotNull("Guest progress must be detected for transfer", transferOffer)
        assertEquals(1, transferOffer!!.completedRounds)
        assertEquals(1500, transferOffer.totalScore)
        assertTrue(transferOffer.xp > 0)

        // 2. Sign in with Google and transfer Guest progress
        cloud.signedInUid = "google_transfer_uid"
        val googleUser = repo.signInWithGoogleAccount(
            uid = "google_transfer_uid",
            displayName = "Ali Cloud",
            email = "ali@example.com",
            photoUrl = "https://lh3.googleusercontent.com/a/ali"
        )
        val transferResult = repo.transferGuestProgressToGoogle(googleUser.playerId)
        assertTrue(transferResult.isSuccess)
        assertEquals(1, transferResult.getOrNull())

        val afterTransfer = dao.getProfile(googleUser.playerId)!!
        assertEquals(1500, afterTransfer.totalScore)
        assertEquals(transferOffer.xp, afterTransfer.xp)
        assertEquals(1, afterTransfer.completedRounds)
        assertEquals(2, afterTransfer.currentRoundNumber)
        assertTrue(afterTransfer.unlockedBadgeIdsCsv.contains(AchievementKey.FIRST_SPARK.id))
        assertTrue(afterTransfer.unlockedBadgeIdsCsv.contains(AchievementKey.STREAK_MASTER.id))

        // Cloud leaderboards (All-Time, Weekly, Monthly) received transferred score once
        assertEquals(1500, cloud.leaderboardPeriods[LeaderboardPeriods.ALL_TIME_ID]?.get(googleUser.playerId)?.score)
        assertEquals(1500, cloud.leaderboardPeriods[LeaderboardPeriods.currentWeeklyPeriodId()]?.get(googleUser.playerId)?.score)
        assertEquals(1500, cloud.leaderboardPeriods[LeaderboardPeriods.currentMonthlyPeriodId()]?.get(googleUser.playerId)?.score)

        // Guest question history transferred so Google account never repeats those 10 questions
        val nextGoogleRound = repo.startNewRound(googleUser.playerId) as RoundLaunchResult.Ready
        val guestQIds = guestLaunch.questions.map { it.id }.toSet()
        assertTrue(nextGoogleRound.questions.none { it.id in guestQIds })

        // Guest profile cleared -> second transfer call is a safe no-op with zero double counting
        assertEquals(null, repo.getGuestTransferSummary())
        val repeatResult = repo.transferGuestProgressToGoogle(googleUser.playerId)
        assertEquals(0, repeatResult.getOrNull())
        assertEquals(1500, dao.getProfile(googleUser.playerId)!!.totalScore)
        assertEquals(1500, cloud.leaderboardPeriods[LeaderboardPeriods.ALL_TIME_ID]?.get(googleUser.playerId)?.score)
    }

    @Test
    fun crossDeviceSyncPreservesCloudDisplayNameBadgesAndRankAndSignOutSetsFlag() = runTest {
        val dao = FakeBrainDao()
        val settings = FakeSettingsStore()
        val cloud = FakeCloudSyncGateway()
        val repo = GameRepository(dao, settings, cloud)

        // Remote profile edited on Device A with custom name, rank #7, and badges
        cloud.profiles["uid_sync"] = PlayerProfileEntity(
            playerId = "uid_sync",
            displayName = "QuantumMaster",
            email = "q@example.com",
            photoUrl = "https://lh3.googleusercontent.com/a/q",
            isGuest = false,
            isGoogleAccount = true,
            highestRoundScore = 1900,
            totalScore = 5400,
            xp = 1200,
            level = 4,
            bestGlobalRank = 7,
            unlockedBadgeIdsCsv = "spark,streak,top_100,top_10",
            completedRounds = 4,
            currentRoundNumber = 5,
            totalCorrect = 36,
            totalWrong = 4,
            bestStreak = 9,
            lastPlayedAt = System.currentTimeMillis() + 5_000L
        )

        cloud.signedInUid = "uid_sync"
        val synced = repo.signInWithGoogleAccount(
            uid = "uid_sync",
            displayName = "Default Google Name",
            email = "q@example.com"
        )
        assertEquals("QuantumMaster", synced.displayName)
        assertEquals(7, synced.bestGlobalRank)
        assertEquals(4, synced.level)
        assertTrue(synced.unlockedBadgeIdsCsv.contains("top_10"))
        assertFalse(settings.settingsFlow.first().userSignedOut)

        repo.signOut()
        assertTrue(settings.settingsFlow.first().userSignedOut)
    }

    private class FakeCoinDao : CoinDao {
        private val wallets = MutableStateFlow<Map<String, CoinWalletEntity>>(emptyMap())
        private val dailyClaims = mutableMapOf<String, MutableSet<DailyCoinClaimEntity>>()
        private val roundClaims = mutableMapOf<String, MutableSet<RoundCoinClaimEntity>>()
        private val streaks = MutableStateFlow<Map<String, LoginStreakEntity>>(emptyMap())
        private val streakClaims = mutableMapOf<String, MutableSet<StreakCoinClaimEntity>>()
        private val achClaims = MutableStateFlow<Map<String, List<AchievementCoinClaimEntity>>>(emptyMap())

        override fun observeWallet(playerId: String): Flow<CoinWalletEntity?> = wallets.map { it[playerId] }
        override suspend fun getWallet(playerId: String): CoinWalletEntity? = wallets.value[playerId]
        override suspend fun upsertWallet(wallet: CoinWalletEntity) { wallets.value = wallets.value + (wallet.playerId to wallet) }
        override fun observeDailyClaims(playerId: String): Flow<List<DailyCoinClaimEntity>> = MutableStateFlow(dailyClaims[playerId]?.toList().orEmpty())
        override suspend fun getClaimedDates(playerId: String): List<String> = dailyClaims[playerId]?.map { it.dateIso }.orEmpty()
        override suspend fun hasClaimedDateCount(playerId: String, dateIso: String): Int = dailyClaims[playerId]?.count { it.dateIso == dateIso } ?: 0
        override suspend fun insertDailyClaimIgnore(claim: DailyCoinClaimEntity): Long {
            val set = dailyClaims.getOrPut(claim.playerId) { mutableSetOf() }
            if (set.any { it.dateIso == claim.dateIso }) return -1L
            set.add(claim); return 1L
        }
        override fun observeRoundClaims(playerId: String): Flow<List<RoundCoinClaimEntity>> = MutableStateFlow(roundClaims[playerId]?.toList().orEmpty())
        override suspend fun getClaimedRoundNumbers(playerId: String): List<Int> = roundClaims[playerId]?.map { it.roundNumber }.orEmpty()
        override suspend fun hasClaimedRoundCount(playerId: String, roundNumber: Int): Int = roundClaims[playerId]?.count { it.roundNumber == roundNumber } ?: 0
        override suspend fun insertRoundClaimIgnore(claim: RoundCoinClaimEntity): Long {
            val set = roundClaims.getOrPut(claim.playerId) { mutableSetOf() }
            if (set.any { it.roundNumber == claim.roundNumber }) return -1L
            set.add(claim); return 1L
        }
        override fun observeLoginStreak(playerId: String): Flow<LoginStreakEntity?> = streaks.map { it[playerId] }
        override suspend fun getLoginStreak(playerId: String): LoginStreakEntity? = streaks.value[playerId]
        override suspend fun upsertLoginStreak(streak: LoginStreakEntity) { streaks.value = streaks.value + (streak.playerId to streak) }
        override suspend fun getClaimedStreakDates(playerId: String): List<String> = streakClaims[playerId]?.map { it.dateIso }.orEmpty()
        override suspend fun hasClaimedStreakDateCount(playerId: String, dateIso: String): Int = streakClaims[playerId]?.count { it.dateIso == dateIso } ?: 0
        override suspend fun insertStreakClaimIgnore(claim: StreakCoinClaimEntity): Long {
            val set = streakClaims.getOrPut(claim.playerId) { mutableSetOf() }
            if (set.any { it.dateIso == claim.dateIso }) return -1L
            set.add(claim); return 1L
        }
        override fun observeAchievementClaims(playerId: String): Flow<List<AchievementCoinClaimEntity>> = achClaims.map { it[playerId].orEmpty() }
        override suspend fun getAchievementClaims(playerId: String): List<AchievementCoinClaimEntity> = achClaims.value[playerId].orEmpty()
        override suspend fun hasClaimedAchievementCount(playerId: String, achievementId: String): Int = achClaims.value[playerId]?.count { it.achievementId == achievementId } ?: 0
        override suspend fun insertAchievementClaimIgnore(claim: AchievementCoinClaimEntity): Long {
            val list = achClaims.value[claim.playerId].orEmpty()
            if (list.any { it.achievementId == claim.achievementId }) return -1L
            achClaims.value = achClaims.value + (claim.playerId to (list + claim))
            return 1L
        }
    }

    private class FakeShopDao : ShopDao {
        private val inventories = MutableStateFlow<Map<String, PlayerInventoryEntity>>(emptyMap())
        private val purchases = mutableMapOf<String, ShopPurchaseEntity>()
        override fun observeInventory(playerId: String): Flow<PlayerInventoryEntity?> = inventories.map { it[playerId] }
        override suspend fun getInventory(playerId: String): PlayerInventoryEntity? = inventories.value[playerId]
        override suspend fun upsertInventory(inventory: PlayerInventoryEntity) { inventories.value = inventories.value + (inventory.playerId to inventory) }
        override suspend fun insertPurchaseIgnore(purchase: ShopPurchaseEntity): Long {
            if (purchases.containsKey(purchase.purchaseId)) return -1L
            purchases[purchase.purchaseId] = purchase; return 1L
        }
        override suspend fun getPurchases(playerId: String): List<ShopPurchaseEntity> = purchases.values.filter { it.playerId == playerId }
        override suspend fun getWalletInternal(playerId: String): CoinWalletEntity? = null
        override suspend fun getTotalCorrectInternal(playerId: String): Int? = null
        override suspend fun upsertWalletInternal(wallet: CoinWalletEntity) = Unit
        override suspend fun getProfileInternal(playerId: String): PlayerProfileEntity? = null
        override suspend fun upsertProfileInternal(profile: PlayerProfileEntity) = Unit
        override suspend fun countOtherProfilesWithName(normalizedName: String, excludePlayerId: String): Int = 0
    }

    private class FakeMissionDao : MissionDao {
        private val progress = MutableStateFlow<Map<Pair<String, String>, MissionProgressEntity>>(emptyMap())
        private val claims = MutableStateFlow<Map<Pair<String, String>, List<MissionCoinClaimEntity>>>(emptyMap())
        override fun observeProgress(playerId: String, periodId: String): Flow<MissionProgressEntity?> = progress.map { it[playerId to periodId] }
        override suspend fun getProgress(playerId: String, periodId: String): MissionProgressEntity? = progress.value[playerId to periodId]
        override suspend fun upsertProgress(entity: MissionProgressEntity) { progress.value = progress.value + ((entity.playerId to entity.periodId) to entity) }
        override fun observeClaims(playerId: String, periodId: String): Flow<List<MissionCoinClaimEntity>> = claims.map { it[playerId to periodId].orEmpty() }
        override suspend fun getClaims(playerId: String, periodId: String): List<MissionCoinClaimEntity> = claims.value[playerId to periodId].orEmpty()
        override suspend fun hasClaimedCount(playerId: String, periodId: String, missionId: String): Int = claims.value[playerId to periodId]?.count { it.missionId == missionId } ?: 0
        override suspend fun insertClaimIgnore(claim: MissionCoinClaimEntity): Long {
            val key = claim.playerId to claim.periodId
            val list = claims.value[key].orEmpty()
            if (list.any { it.missionId == claim.missionId }) return -1L
            claims.value = claims.value + (key to (list + claim))
            return 1L
        }
        override suspend fun getWalletForMission(playerId: String): CoinWalletEntity? = null
        override suspend fun upsertWalletForMission(wallet: CoinWalletEntity) = Unit
    }

    private class FakePlayerStatsDao : PlayerStatsDao {
        private val stats = MutableStateFlow<Map<String, PlayerStatsEntity>>(emptyMap())
        private val catStats = MutableStateFlow<Map<Pair<String, String>, CategoryStatsEntity>>(emptyMap())
        override fun observePlayerStats(playerId: String): Flow<PlayerStatsEntity?> = stats.map { it[playerId] }
        override suspend fun getPlayerStats(playerId: String): PlayerStatsEntity? = stats.value[playerId]
        override suspend fun upsertPlayerStats(entity: PlayerStatsEntity) { stats.value = stats.value + (entity.playerId to entity) }
        override fun observeCategoryStats(playerId: String): Flow<List<CategoryStatsEntity>> = catStats.map { m -> m.values.filter { it.playerId == playerId } }
        override suspend fun getCategoryStats(playerId: String): List<CategoryStatsEntity> = catStats.value.values.filter { it.playerId == playerId }
        override suspend fun getCategoryStat(playerId: String, categoryKey: String): CategoryStatsEntity? = catStats.value[playerId to categoryKey]
        override suspend fun upsertCategoryStat(entity: CategoryStatsEntity) { catStats.value = catStats.value + ((entity.playerId to entity.categoryKey) to entity) }
        override suspend fun getAnsweredQuestionsForBackfill(playerId: String): List<AnsweredQuestionEntity> = emptyList()
        override suspend fun getTotalRoundDurationMs(playerId: String): Long = 0L
    }

    @Test
    fun emailLinkValidationRejectsInvalidEmailsAndNonHttpsLinks() {
        assertEquals("player@example.com", EmailLinkAuthHelper.normalizeEmail("  Player@Example.COM "))
        assertTrue(EmailLinkAuthHelper.isValidEmailAddress("player.one+tag@example.com"))
        assertFalse(EmailLinkAuthHelper.isValidEmailAddress(""))
        assertFalse(EmailLinkAuthHelper.isValidEmailAddress("not-an-email"))
        assertFalse(EmailLinkAuthHelper.isValidEmailAddress("missing@domain"))
        assertFalse(EmailLinkAuthHelper.isValidEmailAddress("bad space@example.com"))

        // Non-https and blank links are rejected before touching FirebaseAuth
        assertFalse(EmailLinkAuthHelper.isSignInEmailLink(""))
        assertFalse(EmailLinkAuthHelper.isSignInEmailLink("   "))
        assertFalse(EmailLinkAuthHelper.isSignInEmailLink("http://example.com/email-signin?oobCode=abc"))
        assertFalse(EmailLinkAuthHelper.isSignInEmailLink("brainchallenge://email-signin"))
    }

    @Test
    fun unverifiedEmailCannotActivateCloudOrEnterLeaderboards() = runTest {
        val dao = FakeBrainDao()
        val settings = FakeSettingsStore()
        val cloud = FakeCloudSyncGateway().apply {
            signedInUid = "unverified_uid"
            emailVerified = false
        }
        val repo = GameRepository(dao, settings, cloud)

        assertFalse(repo.isCurrentUserEmailVerified())
        val unverified = repo.signInWithGoogleAccount(
            uid = "unverified_uid",
            displayName = "Unverified Player",
            email = "unverified@example.com"
        )
        val launch = repo.startNewRound(unverified.playerId) as RoundLaunchResult.Ready
        launch.questions.forEachIndexed { idx, q ->
            if (idx > 0) repo.markQuestionShown(unverified.playerId, q.id)
            repo.recordAnswer(
                playerId = unverified.playerId,
                question = q,
                isCorrect = true,
                earnedPoints = 100,
                roundQuestions = launch.questions,
                currentIndex = idx,
                newCorrectCount = idx + 1,
                newWrongCount = 0,
                newRoundScore = (idx + 1) * 100,
                newStreak = idx + 1,
                newMaxStreak = idx + 1,
                roundNumber = 1,
                submissionId = launch.submissionId,
                startedAtMs = launch.startedAtMs - 20_000L
            )
        }

        // Neither profile sync nor any leaderboard period may receive writes while email is unverified
        assertTrue(cloud.profiles.isEmpty())
        assertTrue(cloud.leaderboardPeriods.isEmpty())
        assertTrue(cloud.submittedRoundIds.isEmpty())
    }

    @Test
    fun fullGuestProgressTransfersIdempotentlyToVerifiedEmailAccount() = runTest {
        val dao = FakeBrainDao()
        val settings = FakeSettingsStore()
        val cloud = FakeCloudSyncGateway()
        val coinDao = FakeCoinDao()
        val shopDao = FakeShopDao()
        val missionDao = FakeMissionDao()
        val statsDao = FakePlayerStatsDao()
        val today = "2026-12-25"
        val weeklyPeriod = "weekly_2026_W52"
        val dailyPeriod = "daily_$today"
        val repo = GameRepository(
            dao = dao,
            settingsStore = settings,
            cloudSync = cloud,
            todayDateProvider = { today },
            coinDao = coinDao,
            shopDao = shopDao,
            missionDao = missionDao,
            weeklyPeriodProvider = { weeklyPeriod },
            playerStatsDao = statsDao
        )

        // Populate rich Guest state: profile name, country, completed round, coins, streak, shop item, achievement, mission, stats
        val guest = repo.signInAsGuest()
        dao.upsertProfile(guest.copy(displayName = "DesertFox", countryCode = "EG", coverId = "cover_aurora_peaks"))
        val guestLaunch = repo.startNewRound(guest.playerId) as RoundLaunchResult.Ready
        guestLaunch.questions.forEachIndexed { idx, q ->
            if (idx > 0) repo.markQuestionShown(guest.playerId, q.id)
            repo.recordAnswer(
                playerId = guest.playerId,
                question = q,
                isCorrect = true,
                earnedPoints = 150,
                roundQuestions = guestLaunch.questions,
                currentIndex = idx,
                newCorrectCount = idx + 1,
                newWrongCount = 0,
                newRoundScore = (idx + 1) * 150,
                newStreak = idx + 1,
                newMaxStreak = idx + 1,
                roundNumber = 1,
                submissionId = guestLaunch.submissionId,
                startedAtMs = guestLaunch.startedAtMs - 30_000L
            )
        }
        coinDao.upsertWallet(CoinWalletEntity(guest.playerId, balance = 450L, lifetimeEarned = 750L, lifetimeSpent = 300L, updatedAt = 1000L))
        coinDao.upsertLoginStreak(LoginStreakEntity(guest.playerId, currentStreak = 4, longestStreak = 6, lastClaimDate = today, lastClaimDay = 4, updatedAt = 1000L))
        coinDao.insertAchievementClaimIgnore(AchievementCoinClaimEntity(guest.playerId, "ach_correct_100", 100, 50L, 1000L))
        shopDao.upsertInventory(
            PlayerInventoryEntity(
                playerId = guest.playerId,
                hintCount = 3,
                removeTwoCount = 1,
                extraTimeCount = 2,
                ownedItemIdsCsv = "title_puzzle_master",
                equippedTitleId = "title_puzzle_master",
                updatedAt = 1000L
            )
        )
        shopDao.insertPurchaseIgnore(ShopPurchaseEntity("p1", guest.playerId, "title_puzzle_master", 300L, 1, 1000L))
        missionDao.upsertProgress(MissionProgressEntity(guest.playerId, dailyPeriod, correctAnswers = 10, completedRounds = 1, bestStreak = 10, categoriesCsv = "LOGIC", updatedAt = 1000L))
        statsDao.upsertPlayerStats(PlayerStatsEntity(guest.playerId, totalPlayTimeMs = 30_000L, liveCorrectCount = 10, liveWrongCount = 0, updatedAt = 1000L))
        statsDao.upsertCategoryStat(CategoryStatsEntity(guest.playerId, "LOGIC", correctCount = 6, wrongCount = 0, updatedAt = 1000L))

        // Sign in with verified Email-Link user (generic email-prefix name should adopt Guest custom name)
        val emailUid = "email_verified_uid_1"
        cloud.signedInUid = emailUid
        cloud.emailVerified = true
        repo.signInWithGoogleAccount(emailUid, "player", "player@example.com", photoUrl = null)

        val transferred = repo.transferGuestProgressToGoogle(emailUid)
        assertTrue(transferred.isSuccess)
        assertEquals(1, transferred.getOrNull())

        val target = dao.getProfile(emailUid)!!
        assertEquals("DesertFox", target.displayName)
        assertEquals("EG", target.countryCode)
        assertEquals("cover_aurora_peaks", target.coverId)
        assertEquals(1500, target.totalScore)
        assertTrue(target.xp > 0)
        assertEquals(1, target.completedRounds)
        assertEquals(2, target.currentRoundNumber)

        val targetWallet = coinDao.getWallet(emailUid)!!
        assertEquals(450L, targetWallet.balance)
        assertEquals(750L, targetWallet.lifetimeEarned)
        assertEquals(300L, targetWallet.lifetimeSpent)

        val targetStreak = coinDao.getLoginStreak(emailUid)!!
        assertEquals(4, targetStreak.currentStreak)
        assertEquals(6, targetStreak.longestStreak)
        assertEquals(today, targetStreak.lastClaimDate)

        assertEquals(1, coinDao.getAchievementClaims(emailUid).size)
        val targetInv = shopDao.getInventory(emailUid)!!
        assertEquals(3, targetInv.hintCount)
        assertEquals(1, targetInv.removeTwoCount)
        assertEquals(2, targetInv.extraTimeCount)
        assertEquals("title_puzzle_master", targetInv.equippedTitleId)
        assertEquals(1, shopDao.getPurchases(emailUid).size)
        assertTrue(cloud.shopInventoriesByUid[emailUid]?.ownedItemIds?.contains("title_puzzle_master") == true)

        assertEquals(10, missionDao.getProgress(emailUid, dailyPeriod)?.correctAnswers)
        assertEquals(30_000L, statsDao.getPlayerStats(emailUid)?.totalPlayTimeMs)
        assertEquals(6, statsDao.getCategoryStat(emailUid, "LOGIC")?.correctCount)
        assertEquals(30_000L, cloud.statsByUid[emailUid]?.totalPlayTimeMs)

        // All three leaderboards received the transferred entry under the single verified UID
        assertEquals(1500, cloud.leaderboardPeriods[LeaderboardPeriods.ALL_TIME_ID]?.get(emailUid)?.score)
        assertEquals(1500, cloud.leaderboardPeriods[LeaderboardPeriods.currentWeeklyPeriodId()]?.get(emailUid)?.score)
        assertEquals(1500, cloud.leaderboardPeriods[LeaderboardPeriods.currentMonthlyPeriodId()]?.get(emailUid)?.score)

        // Repeat transfer call must NEVER double-count coins, score, rounds, inventory, or stats
        val repeat = repo.transferGuestProgressToGoogle(emailUid)
        assertEquals(0, repeat.getOrNull())
        assertEquals(1500, dao.getProfile(emailUid)!!.totalScore)
        assertEquals(450L, coinDao.getWallet(emailUid)!!.balance)
        assertEquals(3, shopDao.getInventory(emailUid)!!.hintCount)
        assertEquals(30_000L, statsDao.getPlayerStats(emailUid)!!.totalPlayTimeMs)
        assertEquals(1, shopDao.getPurchases(emailUid).size)
    }
}

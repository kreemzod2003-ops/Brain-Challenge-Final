package com.example.data

import com.example.data.local.ActiveRoundEntity
import com.example.data.local.AchievementCoinClaimEntity
import com.example.data.local.AnsweredQuestionEntity
import com.example.data.local.BrainDao
import com.example.data.local.CategoryStatsEntity
import com.example.data.local.CoinDao
import com.example.data.local.CoinWalletEntity
import com.example.data.local.DailyCoinClaimEntity
import com.example.data.local.LoginStreakEntity
import com.example.data.local.MissionDao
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
import com.example.data.local.buildSnapshot
import com.example.data.local.toDomain
import com.example.data.local.UserSettings
import com.example.data.local.UserSettingsStore
import com.example.data.questions.QuestionBank
import com.example.data.remote.CloudSyncGateway
import com.example.data.remote.NoOpCloudSyncGateway
import com.example.data.remote.RoundLeaderboardSubmission
import com.example.model.AchievementClaimResult
import com.example.model.AchievementEvaluator
import com.example.model.AppLanguage
import com.example.model.CoinWallet
import com.example.model.CosmeticSlot
import com.example.model.CountryCatalog
import com.example.model.MilestoneAchievementCatalog
import com.example.model.DailyAnswerRecord
import com.example.model.DailyChallengeProgress
import com.example.model.DailyLoginStreakRules
import com.example.model.DailyLoginStreakState
import com.example.model.DailyStreakClaimResult
import com.example.model.DifficultyTier
import com.example.model.LeaderboardPeriod
import com.example.model.LeaderboardSnapshot
import com.example.model.MissionCatalog
import com.example.model.MissionClaimResult
import com.example.model.MissionPeriods
import com.example.model.MissionProgressSnapshot
import com.example.model.MissionsOverviewState
import com.example.model.NameChangeResult
import com.example.model.NameValidationResult
import com.example.model.PlayerNameValidator
import com.example.model.PlayerShopInventory
import com.example.model.PlayerStatisticsSnapshot
import com.example.model.ProfileCoverCatalog
import com.example.model.Question
import com.example.model.QuestionCategory
import com.example.model.ShopItemType
import com.example.model.ShopPurchaseResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

sealed interface RoundPlayMode {
    data object Standard : RoundPlayMode
    data class CategoryFocus(val category: QuestionCategory) : RoundPlayMode
    data object DailyChallenge : RoundPlayMode

    fun analyticsKey(): String = when (this) {
        is Standard -> "STANDARD"
        is CategoryFocus -> "CATEGORY"
        is DailyChallenge -> "DAILY"
    }
}

data class GuestTransferSummary(
    val completedRounds: Int,
    val totalScore: Int,
    val xp: Int,
    val level: Int,
    val seenQuestions: Int,
    val bestStreak: Int,
    val hasActiveRound: Boolean
) {
    val hasTransferableProgress: Boolean
        get() = completedRounds > 0 || totalScore > 0 || xp > 0 || seenQuestions > 0 || hasActiveRound
}

data class RoundSummary(
    val roundNumber: Int,
    val difficultyTier: DifficultyTier,
    val playMode: RoundPlayMode = RoundPlayMode.Standard,
    val totalQuestions: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val roundScore: Int,
    val xpEarned: Int = 0,
    val totalPlayerXp: Int = 0,
    val durationMs: Long = 0L,
    val totalPlayerScore: Int,
    val highestRoundScore: Int,
    val isNewHighScore: Boolean,
    val maxStreak: Int,
    val dailyBonusAwarded: Int = 0,
    val dailyCoinsAwarded: Long = 0L,
    val roundCoinsAwarded: Long = 0L,
    val unlockedNewLevel: Boolean = false,
    val newPlayerLevel: Int = 1,
    val unlockedNewDifficultyTier: DifficultyTier? = null,
    val newlyUnlockedBadgeIds: List<String> = emptyList()
)

sealed interface RoundLaunchResult {
    data class Ready(
        val submissionId: String,
        val roundNumber: Int,
        val playMode: RoundPlayMode = RoundPlayMode.Standard,
        val questions: List<Question>,
        val startIndex: Int,
        val correctCount: Int,
        val wrongCount: Int,
        val roundScore: Int,
        val currentStreak: Int,
        val maxRoundStreak: Int,
        val startedAtMs: Long = System.currentTimeMillis()
    ) : RoundLaunchResult

    data class NotEnoughUnseenQuestions(
        val remainingUnseen: Int,
        val requiredPerRound: Int
    ) : RoundLaunchResult
}

@OptIn(ExperimentalCoroutinesApi::class)
class GameRepository(
    private val dao: BrainDao,
    private val settingsStore: UserSettingsStore,
    private val cloudSync: CloudSyncGateway = NoOpCloudSyncGateway,
    private val todayDateProvider: () -> String = { todayIsoDate() },
    private val coinDao: CoinDao? = null,
    private val shopDao: ShopDao? = null,
    private val missionDao: MissionDao? = null,
    private val weeklyPeriodProvider: () -> String = { MissionPeriods.weeklyPeriodIdFor() },
    private val playerStatsDao: PlayerStatsDao? = null
) {

    val settings: Flow<UserSettings> = settingsStore.settingsFlow

    val coinCurrency: CoinCurrencyRepository = if (coinDao != null) {
        CoinCurrencyRepository(
            storage = RoomCoinWalletStorage(coinDao),
            settingsStore = settingsStore
        )
    } else {
        CoinCurrencyRepository(settingsStore)
    }

    val dailyStreak: DailyLoginStreakRepository = DailyLoginStreakRepository(
        coinDao = coinDao,
        todayDateProvider = todayDateProvider
    )

    val shop: ShopRepository = ShopRepository(shopDao = shopDao)

    fun observeCoinWallet(playerId: String): Flow<CoinWallet> =
        if (playerId.isBlank()) flowOf(CoinWallet.emptyFor(""))
        else coinCurrency.observeWallet(playerId)

    fun observeShopInventory(playerId: String): Flow<PlayerShopInventory> =
        shop.observeInventory(playerId)

    fun observePlayerStatisticsSnapshot(playerId: String): Flow<PlayerStatisticsSnapshot> {
        val statsDao = playerStatsDao ?: return flowOf(PlayerStatisticsSnapshot())
        if (playerId.isBlank()) return flowOf(PlayerStatisticsSnapshot())
        return combine(
            statsDao.observePlayerStats(playerId),
            statsDao.observeCategoryStats(playerId)
        ) { stats, categories ->
            buildSnapshot(playerId, stats, categories)
        }
    }

    suspend fun backfillLegacyStatisticsIfNeeded(playerId: String) {
        val statsDao = playerStatsDao ?: return
        if (playerId.isBlank()) return
        val profile = dao.getProfile(playerId) ?: return
        val answered = statsDao.getAnsweredQuestionsForBackfill(playerId)
        val counts = HashMap<QuestionCategory, Pair<Int, Int>>()
        answered.forEach { record ->
            val category = QuestionBank.getQuestionById(record.questionId)?.category ?: return@forEach
            val prev = counts[category] ?: (0 to 0)
            counts[category] = if (record.wasCorrect) {
                (prev.first + 1) to prev.second
            } else {
                prev.first to (prev.second + 1)
            }
        }
        statsDao.backfillIfMissing(
            playerId = playerId,
            profileCorrect = profile.totalCorrect,
            profileWrong = profile.totalWrong,
            legacyCategoryCounts = counts,
            nowMs = System.currentTimeMillis()
        )
    }

    suspend fun purchaseShopItem(playerId: String, itemId: String): ShopPurchaseResult {
        val result = shop.purchaseItem(playerId, itemId)
        if (result is ShopPurchaseResult.Success) {
            val profile = dao.getProfile(playerId)
            if (profile != null && isCloudActive(profile)) {
                cloudSync.purchaseShopItem(
                    uid = playerId,
                    purchaseId = result.purchaseId,
                    item = result.item,
                    updatedInventory = result.inventory
                )
            }
        }
        return result
    }

    suspend fun equipCosmetic(playerId: String, slot: CosmeticSlot, itemIdOrNull: String?): Boolean {
        val updated = shop.equipCosmetic(playerId, slot, itemIdOrNull)
        if (updated) {
            val profile = dao.getProfile(playerId)
            if (slot == CosmeticSlot.AVATAR && itemIdOrNull != null && profile != null && !profile.customAvatarUri.isNullOrBlank()) {
                // Equipping a shop avatar switches away from a custom uploaded photo
                dao.upsertProfile(profile.copy(customAvatarUri = null, lastPlayedAt = System.currentTimeMillis()))
            }
            if (profile != null && isCloudActive(profile)) {
                cloudSync.pushShopInventory(playerId, shop.getInventory(playerId))
            }
        }
        return updated
    }

    suspend fun consumePowerUp(playerId: String, type: ShopItemType): Boolean {
        val consumed = shop.consumePowerUp(playerId, type)
        if (consumed) {
            val profile = dao.getProfile(playerId)
            if (profile != null && isCloudActive(profile)) {
                cloudSync.pushShopInventory(playerId, shop.getInventory(playerId))
            }
        }
        return consumed
    }

    fun observeDailyLoginStreak(
        playerId: String,
        todayIso: String = todayDateProvider()
    ): Flow<DailyLoginStreakState> = dailyStreak.observeStreakState(playerId, todayIso)

    suspend fun getDailyLoginStreak(
        playerId: String,
        todayIso: String = todayDateProvider()
    ): DailyLoginStreakState = dailyStreak.getStreakState(playerId, todayIso)

    suspend fun claimDailyLoginStreak(
        playerId: String,
        todayIso: String = todayDateProvider()
    ): DailyStreakClaimResult {
        val result = dailyStreak.claimToday(playerId, todayIso)
        if (result is DailyStreakClaimResult.Awarded) {
            val profile = dao.getProfile(playerId)
            if (profile != null && isCloudActive(profile)) {
                cloudSync.claimDailyLoginStreak(
                    uid = playerId,
                    dateIso = result.dateIso,
                    streakDay = result.streakDay,
                    newStreak = result.state.currentStreak,
                    longestStreak = result.state.longestStreak
                )
            }
        }
        return result
    }

    fun observeAchievementClaims(playerId: String): Flow<Map<String, Long>> =
        if (playerId.isBlank() || coinDao == null) {
            flowOf(emptyMap())
        } else {
            coinDao.observeAchievementClaims(playerId).combine(flowOf(Unit)) { claims, _ ->
                claims.associate { it.achievementId to it.claimedAt }
            }
        }

    suspend fun claimAchievementReward(
        playerId: String,
        achievementId: String
    ): AchievementClaimResult {
        val def = MilestoneAchievementCatalog.findById(achievementId)
            ?: return AchievementClaimResult.Error("Unknown achievement")
        val profile = dao.getProfile(playerId)
            ?: return AchievementClaimResult.Error("Profile not found")
        if (profile.totalCorrect < def.requiredCorrectAnswers) {
            return AchievementClaimResult.Locked(
                achievement = def,
                currentCorrect = profile.totalCorrect,
                requiredCorrect = def.requiredCorrectAnswers
            )
        }
        val activeCoinDao = coinDao
            ?: return AchievementClaimResult.Error("Wallet storage unavailable")
        if (activeCoinDao.hasClaimedAchievementCount(playerId, def.id) > 0) {
            return AchievementClaimResult.AlreadyClaimed(def)
        }
        val updatedWallet = activeCoinDao.claimAchievementRewardAtomically(
            playerId = playerId,
            achievementId = def.id,
            currentTotalCorrect = profile.totalCorrect,
            nowMs = System.currentTimeMillis()
        ) ?: return AchievementClaimResult.AlreadyClaimed(def)

        // Ensure unlocked badge ID is permanently persisted on the profile too
        val seenCount = getExcludedQuestionIds(playerId).size
        val nextBadges = mergedBadgeList(profile, "${profile.unlockedBadgeIdsCsv},${def.id}", seenCount)
        val updatedProfile = profile.copy(
            unlockedBadgeIdsCsv = nextBadges.joinToString(","),
            lastPlayedAt = System.currentTimeMillis()
        )
        dao.upsertProfile(updatedProfile)

        if (isCloudActive(updatedProfile)) {
            cloudSync.pushProfile(playerId, updatedProfile)
            cloudSync.claimAchievementReward(
                uid = playerId,
                achievementId = def.id,
                requiredCorrect = def.requiredCorrectAnswers,
                rewardCoins = def.rewardCoins
            )
        }
        return AchievementClaimResult.Awarded(
            achievement = def,
            coinsAwarded = def.rewardCoins,
            newBalance = updatedWallet.balance
        )
    }

    fun observeMissionsOverview(
        playerId: String,
        todayIso: String = todayDateProvider(),
        weeklyPeriodId: String = weeklyPeriodProvider()
    ): Flow<MissionsOverviewState> {
        val dailyPeriodId = MissionPeriods.dailyPeriodIdFor(todayIso)
        val activeMissionDao = missionDao
        if (playerId.isBlank() || activeMissionDao == null) {
            return flowOf(
                MissionsOverviewState(
                    dailyPeriodId = dailyPeriodId,
                    weeklyPeriodId = weeklyPeriodId,
                    dailyMissions = MissionCatalog.buildDailyOverview(dailyPeriodId, MissionProgressSnapshot(dailyPeriodId), emptyMap()),
                    weeklyMissions = MissionCatalog.buildWeeklyOverview(weeklyPeriodId, MissionProgressSnapshot(weeklyPeriodId), emptyMap())
                )
            )
        }
        return combine(
            activeMissionDao.observeProgress(playerId, dailyPeriodId),
            activeMissionDao.observeClaims(playerId, dailyPeriodId),
            activeMissionDao.observeProgress(playerId, weeklyPeriodId),
            activeMissionDao.observeClaims(playerId, weeklyPeriodId)
        ) { dailyProg, dailyClaims, weeklyProg, weeklyClaims ->
            val dailySnapshot = dailyProg?.toDomain() ?: MissionProgressSnapshot(periodId = dailyPeriodId)
            val weeklySnapshot = weeklyProg?.toDomain() ?: MissionProgressSnapshot(periodId = weeklyPeriodId)
            val dailyClaimMap = dailyClaims.associate { it.missionId to it.claimedAt }
            val weeklyClaimMap = weeklyClaims.associate { it.missionId to it.claimedAt }
            MissionsOverviewState(
                dailyPeriodId = dailyPeriodId,
                weeklyPeriodId = weeklyPeriodId,
                dailyMissions = MissionCatalog.buildDailyOverview(dailyPeriodId, dailySnapshot, dailyClaimMap),
                weeklyMissions = MissionCatalog.buildWeeklyOverview(weeklyPeriodId, weeklySnapshot, weeklyClaimMap),
                millisUntilDailyReset = MissionPeriods.millisUntilNextDailyReset(),
                millisUntilWeeklyReset = MissionPeriods.millisUntilNextWeeklyReset()
            )
        }
    }

    suspend fun claimMissionReward(
        playerId: String,
        periodId: String,
        missionId: String
    ): MissionClaimResult {
        val def = MissionCatalog.findById(missionId)
            ?: return MissionClaimResult.Error("Unknown mission")
        if (!MissionPeriods.matchesPeriodType(periodId, def.periodType)) {
            return MissionClaimResult.Error("Invalid mission period")
        }
        val activeMissionDao = missionDao
            ?: return MissionClaimResult.Error("Mission storage unavailable")
        if (activeMissionDao.hasClaimedCount(playerId, periodId, def.id) > 0) {
            return MissionClaimResult.AlreadyClaimed(def, periodId)
        }
        val progress = activeMissionDao.getProgress(playerId, periodId)?.toDomain()
            ?: MissionProgressSnapshot(periodId = periodId)
        val currentValue = progress.valueFor(def.metricType)
        if (currentValue < def.target) {
            return MissionClaimResult.NotCompleted(def, currentValue, def.target)
        }
        val updatedWallet = activeMissionDao.claimMissionRewardAtomically(
            playerId = playerId,
            periodId = periodId,
            missionId = def.id,
            nowMs = System.currentTimeMillis()
        ) ?: return MissionClaimResult.AlreadyClaimed(def, periodId)

        val profile = dao.getProfile(playerId)
        if (profile != null && isCloudActive(profile)) {
            cloudSync.pushMissionProgress(playerId, progress)
            cloudSync.claimMissionReward(playerId, periodId, def.id)
        }
        return MissionClaimResult.Awarded(
            mission = def,
            periodId = periodId,
            coinsAwarded = def.rewardCoins,
            newBalance = updatedWallet.balance
        )
    }

    private suspend fun recordMissionEvent(
        playerId: String,
        profile: PlayerProfileEntity?,
        isCorrect: Boolean,
        newStreak: Int,
        categoryName: String,
        isRoundComplete: Boolean,
        isDailyChallenge: Boolean
    ) {
        val activeMissionDao = missionDao ?: return
        val nowMs = System.currentTimeMillis()
        val dailyPeriodId = MissionPeriods.dailyPeriodIdFor(todayDateProvider())
        val weeklyPeriodId = weeklyPeriodProvider()
        val correctDelta = if (isCorrect) 1 else 0
        val streakCandidate = if (isCorrect) newStreak else 0
        val roundDelta = if (isRoundComplete) 1 else 0
        val dailyDelta = if (isRoundComplete && isDailyChallenge) 1 else 0

        val updatedDaily = activeMissionDao.recordEventAtomically(
            playerId = playerId,
            periodId = dailyPeriodId,
            correctDelta = correctDelta,
            streakCandidate = streakCandidate,
            categoryName = categoryName,
            roundCompletedDelta = roundDelta,
            dailyChallengeDelta = dailyDelta,
            nowMs = nowMs
        )
        val updatedWeekly = activeMissionDao.recordEventAtomically(
            playerId = playerId,
            periodId = weeklyPeriodId,
            correctDelta = correctDelta,
            streakCandidate = streakCandidate,
            categoryName = categoryName,
            roundCompletedDelta = roundDelta,
            dailyChallengeDelta = dailyDelta,
            nowMs = nowMs
        )
        if (profile != null && isCloudActive(profile)) {
            cloudSync.pushMissionProgress(playerId, updatedDaily.toDomain())
            cloudSync.pushMissionProgress(playerId, updatedWeekly.toDomain())
        }
    }

    suspend fun hasClaimedDailyCoins(playerId: String, dateIso: String = todayDateProvider()): Boolean =
        coinCurrency.hasClaimedDailyReward(playerId, dateIso)

    fun observeHasClaimedDailyCoins(playerId: String, dateIso: String = todayDateProvider()): Flow<Boolean> =
        if (playerId.isBlank()) {
            flowOf(false)
        } else if (coinDao != null) {
            coinDao.observeDailyClaims(playerId).combine(flowOf(dateIso)) { claims, target ->
                claims.any { it.dateIso == target }
            }
        } else {
            coinCurrency.observeWallet(playerId).combine(flowOf(dateIso)) { _, target ->
                coinCurrency.hasClaimedDailyReward(playerId, target)
            }
        }

    fun currentDateIso(): String = todayDateProvider()

    fun dailyProgressFromSettings(settings: UserSettings, playerId: String, dateIso: String = todayDateProvider()): DailyChallengeProgress {
        val raw = settings.dailyChallengeProgressByPlayer[sanitizeDailyKey(playerId)]
            ?: settings.dailyChallengeProgressByPlayer[playerId]
        val decoded = DailyChallengeProgress.decode(raw)
        val expectedIds = QuestionBank.selectDailyChallengeQuestions(dateIso, QUESTIONS_PER_ROUND).map { it.id }
        return if (decoded != null && decoded.dateIso == dateIso && decoded.questionIds == expectedIds) {
            decoded
        } else {
            DailyChallengeProgress.emptyFor(
                dateIso = dateIso,
                playerId = playerId,
                questionIds = expectedIds
            )
        }
    }

    suspend fun getDailyChallengeProgress(playerId: String, dateIso: String = todayDateProvider()): DailyChallengeProgress {
        val prefs = settingsStore.settingsFlow.first()
        return dailyProgressFromSettings(prefs, playerId, dateIso)
    }

    private fun sanitizeDailyKey(playerId: String): String =
        playerId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")

    val activeProfile: Flow<PlayerProfileEntity?> = settings.flatMapLatest { prefs ->
        if (prefs.activePlayerId.isBlank()) flowOf(null)
        else dao.observeProfile(prefs.activePlayerId)
    }

    val allProfiles: Flow<List<PlayerProfileEntity>> = dao.observeAllProfiles()

    val activeRound: Flow<ActiveRoundEntity?> = settings.flatMapLatest { prefs ->
        if (prefs.activePlayerId.isBlank()) flowOf(null)
        else dao.observeActiveRound(prefs.activePlayerId)
    }

    val seenQuestionCount: Flow<Int> = settings.flatMapLatest { prefs ->
        if (prefs.activePlayerId.isBlank()) flowOf(0)
        else combine(
            dao.observeShownQuestionIds(prefs.activePlayerId),
            dao.observeAnsweredQuestionIds(prefs.activePlayerId)
        ) { shown, answered ->
            (shown + answered).toSet().size
        }
    }

    val answeredCount: Flow<Int> = seenQuestionCount

    val roundHistory: Flow<List<RoundHistoryEntity>> = settings.flatMapLatest { prefs ->
        if (prefs.activePlayerId.isBlank()) flowOf(emptyList())
        else dao.observeRoundHistory(prefs.activePlayerId)
    }

    fun currentAuthenticatedUid(): String? = cloudSync.currentAuthenticatedUid()

    fun isCurrentUserEmailVerified(): Boolean = cloudSync.isCurrentUserEmailVerified()

    suspend fun setPendingEmailLinkAddress(email: String) =
        settingsStore.setPendingEmailLinkAddress(email)

    fun observeLeaderboard(period: LeaderboardPeriod, currentUid: String?): Flow<LeaderboardSnapshot> =
        cloudSync.observeLeaderboard(period, currentUid)

    suspend fun signInAsGuest(): PlayerProfileEntity {
        val guestId = GUEST_PLAYER_ID
        val existing = dao.getProfile(guestId)
        val profile = existing?.copy(lastPlayedAt = System.currentTimeMillis())
            ?: PlayerProfileEntity(
                playerId = guestId,
                displayName = "Guest Challenger",
                email = null,
                photoUrl = null,
                isGuest = true,
                isGoogleAccount = false
            )
        dao.upsertProfile(profile)
        settingsStore.setUserSignedOut(false)
        settingsStore.setActivePlayerId(guestId)
        return profile
    }

    suspend fun signInWithLocalEmail(displayName: String, email: String): PlayerProfileEntity {
        val normalizedEmail = email.trim().lowercase(Locale.US)
        val playerId = "email_${normalizedEmail.hashCode().toUInt()}"
        val cleanName = displayName.trim().ifBlank {
            normalizedEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
        }
        val existing = dao.getProfile(playerId)
        val profile = existing?.copy(
            displayName = cleanName,
            email = normalizedEmail,
            isGuest = false,
            isGoogleAccount = false,
            lastPlayedAt = System.currentTimeMillis()
        ) ?: PlayerProfileEntity(
            playerId = playerId,
            displayName = cleanName,
            email = normalizedEmail,
            isGuest = false,
            isGoogleAccount = false
        )
        dao.upsertProfile(profile)
        settingsStore.setUserSignedOut(false)
        settingsStore.setActivePlayerId(playerId)
        return profile
    }

    suspend fun signInWithGoogleAccount(
        uid: String,
        displayName: String?,
        email: String?,
        photoUrl: String? = null
    ): PlayerProfileEntity {
        val cleanName = displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "Challenger"
        val cleanEmail = email?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }
        val cleanPhoto = photoUrl?.trim()?.takeIf { it.startsWith("https://") && it.length <= 512 }

        val localProfile = dao.getProfile(uid)
        val baseProfile = localProfile?.copy(
            displayName = cleanName,
            email = cleanEmail ?: localProfile.email,
            photoUrl = cleanPhoto ?: localProfile.photoUrl,
            isGuest = false,
            isGoogleAccount = true,
            lastPlayedAt = System.currentTimeMillis()
        ) ?: PlayerProfileEntity(
            playerId = uid,
            displayName = cleanName,
            email = cleanEmail,
            photoUrl = cleanPhoto,
            isGuest = false,
            isGoogleAccount = true
        )
        dao.upsertProfile(baseProfile)
        settingsStore.setUserSignedOut(false)
        settingsStore.setActivePlayerId(uid)

        return syncGoogleAccount(uid, baseProfile)
    }

    suspend fun getGuestTransferSummary(): GuestTransferSummary? {
        val guest = dao.getProfile(GUEST_PLAYER_ID) ?: return null
        val seenCount = getExcludedQuestionIds(GUEST_PLAYER_ID).size
        val hasActive = dao.getActiveRound(GUEST_PLAYER_ID) != null
        val summary = GuestTransferSummary(
            completedRounds = guest.completedRounds,
            totalScore = guest.totalScore,
            xp = guest.xp,
            level = maxOf(guest.level, AchievementEvaluator.playerLevelForXp(guest.xp)),
            seenQuestions = seenCount,
            bestStreak = guest.bestStreak,
            hasActiveRound = hasActive
        )
        return summary.takeIf { it.hasTransferableProgress }
    }

    suspend fun transferGuestProgressToGoogle(uid: String): Result<Int> {
        val googleProfile = dao.getProfile(uid)?.takeIf { it.isGoogleAccount }
            ?: return Result.failure(IllegalStateException("Verified account profile not found for transfer."))
        val guestProfile = dao.getProfile(GUEST_PLAYER_ID)
            ?: return Result.success(0)

        val guestShown = dao.getShownQuestionIds(GUEST_PLAYER_ID).toSet()
        val guestAnswered = dao.getAnsweredQuestionIds(GUEST_PLAYER_ID).toSet()
        val guestHistory = dao.getRoundHistory(GUEST_PLAYER_ID).sortedBy { it.completedAt }
        val guestActive = dao.getActiveRound(GUEST_PLAYER_ID)
        val guestWallet = coinDao?.getWallet(GUEST_PLAYER_ID)
        val guestStreak = coinDao?.getLoginStreak(GUEST_PLAYER_ID)
        val guestInventory = shopDao?.getInventory(GUEST_PLAYER_ID)
        val guestStats = playerStatsDao?.getPlayerStats(GUEST_PLAYER_ID)
        val guestCategoryStats = playerStatsDao?.getCategoryStats(GUEST_PLAYER_ID).orEmpty()
        val guestAchClaims = coinDao?.getAchievementClaims(GUEST_PLAYER_ID).orEmpty()
        val guestDailyClaims = coinDao?.getClaimedDates(GUEST_PLAYER_ID).orEmpty()
        val guestRoundClaims = coinDao?.getClaimedRoundNumbers(GUEST_PLAYER_ID).orEmpty()
        val guestPurchases = shopDao?.getPurchases(GUEST_PLAYER_ID).orEmpty()
        val dailyPeriodId = MissionPeriods.dailyPeriodIdFor(todayDateProvider())
        val weeklyPeriodId = weeklyPeriodProvider()
        val guestDailyMissionProg = missionDao?.getProgress(GUEST_PLAYER_ID, dailyPeriodId)
        val guestWeeklyMissionProg = missionDao?.getProgress(GUEST_PLAYER_ID, weeklyPeriodId)
        val guestDailyMissionClaims = missionDao?.getClaims(GUEST_PLAYER_ID, dailyPeriodId).orEmpty()
        val guestWeeklyMissionClaims = missionDao?.getClaims(GUEST_PLAYER_ID, weeklyPeriodId).orEmpty()

        val hasAnyData = guestProfile.completedRounds > 0 ||
            guestProfile.totalScore > 0 ||
            guestProfile.xp > 0 ||
            guestShown.isNotEmpty() ||
            guestAnswered.isNotEmpty() ||
            guestHistory.isNotEmpty() ||
            guestActive != null ||
            (guestWallet != null && (guestWallet.balance > 0L || guestWallet.lifetimeEarned > 0L)) ||
            (guestStreak != null && (guestStreak.currentStreak > 0 || guestStreak.longestStreak > 0)) ||
            (guestInventory != null && (
                guestInventory.ownedItemIdsCsv.isNotBlank() ||
                    guestInventory.hintCount > 0 ||
                    guestInventory.removeTwoCount > 0 ||
                    guestInventory.extraTimeCount > 0
                )) ||
            guestAchClaims.isNotEmpty() ||
            (guestStats != null && (guestStats.totalPlayTimeMs > 0L || guestStats.liveCorrectCount > 0 || guestStats.liveWrongCount > 0)) ||
            guestCategoryStats.any { it.correctCount > 0 || it.wrongCount > 0 } ||
            guestDailyMissionProg != null ||
            guestWeeklyMissionProg != null
        if (!hasAnyData) return Result.success(0)

        // 1. Merge question history (union preserves strict zero-repeat guarantee)
        val existingGoogleShown = dao.getShownQuestionIds(uid).toSet()
        val existingGoogleAnswered = dao.getAnsweredQuestionIds(uid).toSet()
        val newShownForGoogle = (guestShown + guestAnswered) - existingGoogleShown
        val newAnsweredForGoogle = guestAnswered - existingGoogleAnswered

        if (newShownForGoogle.isNotEmpty()) {
            dao.insertShownQuestions(newShownForGoogle.map { ShownQuestionEntity(playerId = uid, questionId = it) })
        }
        if (newAnsweredForGoogle.isNotEmpty()) {
            dao.insertAnsweredQuestions(
                newAnsweredForGoogle.map { AnsweredQuestionEntity(playerId = uid, questionId = it, wasCorrect = true) }
            )
        }

        // 2. Deduplicate and merge completed rounds
        val existingGoogleHistory = dao.getRoundHistory(uid)
        val existingSubIds = existingGoogleHistory
            .map { it.submissionId }
            .filter { it.isNotBlank() }
            .toMutableSet()

        val roundsToTransfer = mutableListOf<RoundHistoryEntity>()
        var addedScore = 0
        var addedXp = 0
        var addedCorrect = 0
        var addedWrong = 0
        var addedRounds = 0

        guestHistory.forEachIndexed { idx, round ->
            val resolvedSubId = round.submissionId
                .trim()
                .takeIf { it.isNotBlank() && it.matches(SAFE_ID_REGEX) }
                ?: "guest_transfer_r${round.roundNumber}_${round.completedAt}_$idx"
            if (existingSubIds.add(resolvedSubId)) {
                val normalized = round.copy(
                    id = 0L,
                    playerId = uid,
                    submissionId = resolvedSubId,
                    score = round.score.coerceIn(0, MAX_ROUND_SCORE),
                    xpEarned = round.xpEarned.coerceIn(0, AchievementEvaluator.MAX_ROUND_XP),
                    durationMs = round.durationMs.coerceIn(1_000L, 3_600_000L)
                )
                roundsToTransfer.add(normalized)
                dao.insertRoundHistory(normalized)
                addedScore += normalized.score
                addedXp += normalized.xpEarned
                addedCorrect += normalized.correctCount
                addedWrong += normalized.wrongCount
                addedRounds++
            }
        }

        // Handle legacy guest stats that predated roundHistory entries
        val totalScoreDelta = if (roundsToTransfer.isNotEmpty()) addedScore else guestProfile.totalScore.coerceAtLeast(0)
        val totalXpDelta = if (roundsToTransfer.isNotEmpty()) addedXp else guestProfile.xp.coerceAtLeast(0)
        val totalCorrectDelta = if (roundsToTransfer.isNotEmpty()) addedCorrect else guestProfile.totalCorrect.coerceAtLeast(0)
        val totalWrongDelta = if (roundsToTransfer.isNotEmpty()) addedWrong else guestProfile.totalWrong.coerceAtLeast(0)
        val totalRoundsDelta = if (roundsToTransfer.isNotEmpty()) addedRounds else guestProfile.completedRounds.coerceAtLeast(0)

        val mergedTotalScore = googleProfile.totalScore + totalScoreDelta
        val mergedXp = googleProfile.xp + totalXpDelta
        val mergedLevel = maxOf(
            googleProfile.level,
            maxOf(guestProfile.level, AchievementEvaluator.playerLevelForXp(mergedXp))
        )
        val mergedHigh = maxOf(googleProfile.highestRoundScore, guestProfile.highestRoundScore)
        val mergedBestStreak = maxOf(googleProfile.bestStreak, guestProfile.bestStreak)
        val mergedCurrentRound = maxOf(googleProfile.currentRoundNumber, guestProfile.currentRoundNumber)
        val mergedCompletedRounds = googleProfile.completedRounds + totalRoundsDelta
        val mergedCorrect = googleProfile.totalCorrect + totalCorrectDelta
        val mergedWrong = googleProfile.totalWrong + totalWrongDelta

        val allSeenAfter = getExcludedQuestionIds(uid)
        val allAnsweredAfter = dao.getAnsweredQuestionIds(uid).toSet()

        val nowMs = System.currentTimeMillis()
        val emailPrefix = googleProfile.email?.substringBefore("@")?.trim().orEmpty()
        val isGenericTargetName = googleProfile.displayName.isBlank() ||
            googleProfile.displayName.equals("Challenger", ignoreCase = true) ||
            (emailPrefix.isNotBlank() && googleProfile.displayName.equals(emailPrefix, ignoreCase = true))
        val guestCustomName = guestProfile.displayName.trim().takeIf {
            it.isNotBlank() &&
                !it.equals("Guest Challenger", ignoreCase = true) &&
                it != "ضيف التحدي" &&
                it != "متحدٍ ضيف"
        }
        val mergedDisplayName = if (isGenericTargetName && guestCustomName != null) {
            guestCustomName
        } else {
            googleProfile.displayName
        }

        val tempMerged = googleProfile.copy(
            displayName = mergedDisplayName,
            highestRoundScore = mergedHigh,
            totalScore = mergedTotalScore,
            xp = mergedXp,
            level = mergedLevel,
            completedRounds = mergedCompletedRounds,
            currentRoundNumber = mergedCurrentRound,
            totalCorrect = mergedCorrect,
            totalWrong = mergedWrong,
            bestStreak = mergedBestStreak,
            lastPlayedAt = nowMs,
            countryCode = googleProfile.countryCode ?: guestProfile.countryCode,
            coverId = googleProfile.coverId ?: guestProfile.coverId,
            customAvatarUri = googleProfile.customAvatarUri ?: guestProfile.customAvatarUri,
            customCoverUri = googleProfile.customCoverUri ?: guestProfile.customCoverUri,
            profileSetupCompleted = googleProfile.profileSetupCompleted ||
                guestProfile.profileSetupCompleted ||
                !googleProfile.countryCode.isNullOrBlank() ||
                !guestProfile.countryCode.isNullOrBlank()
        )
        val mergedBadges = mergedBadgeList(
            profile = tempMerged,
            extraBadgeCsv = guestProfile.unlockedBadgeIdsCsv,
            seenQuestionCount = allSeenAfter.size
        )
        val finalProfile = tempMerged.copy(unlockedBadgeIdsCsv = mergedBadges.joinToString(","))
        dao.upsertProfile(finalProfile)

        // 3. Preserve active unfinished round if further along than target account's
        val googleActive = dao.getActiveRound(uid)
        val chosenActive = pickBestActiveRound(
            localActive = guestActive?.copy(playerId = uid),
            remoteActive = googleActive,
            minRoundNumber = finalProfile.currentRoundNumber
        )
        if (chosenActive != null) {
            dao.upsertActiveRound(chosenActive)
        }

        // 4. Transfer coins, streaks, achievements, purchases/inventory, missions, and statistics
        if (coinDao != null) {
            guestDailyClaims.forEach { dateIso ->
                coinDao.insertDailyClaimIgnore(
                    DailyCoinClaimEntity(
                        playerId = uid,
                        dateIso = dateIso,
                        coinsAwarded = CoinDao.DAILY_CHALLENGE_COIN_AMOUNT,
                        claimedAt = nowMs
                    )
                )
            }
            guestRoundClaims.filter { it >= 1 }.forEach { roundNum ->
                coinDao.insertRoundClaimIgnore(
                    RoundCoinClaimEntity(
                        playerId = uid,
                        roundNumber = roundNum,
                        submissionId = "guest_transfer_round_$roundNum",
                        coinsAwarded = CoinDao.NORMAL_ROUND_COIN_AMOUNT,
                        claimedAt = nowMs
                    )
                )
            }
            if (guestWallet != null && (guestWallet.balance > 0L || guestWallet.lifetimeEarned > 0L || guestWallet.lifetimeSpent > 0L)) {
                val existingWallet = coinDao.getWallet(uid) ?: CoinWalletEntity(playerId = uid)
                coinDao.upsertWallet(
                    CoinWalletEntity(
                        playerId = uid,
                        balance = existingWallet.balance.coerceAtLeast(0L) + guestWallet.balance.coerceAtLeast(0L),
                        lifetimeEarned = existingWallet.lifetimeEarned.coerceAtLeast(0L) + guestWallet.lifetimeEarned.coerceAtLeast(0L),
                        lifetimeSpent = existingWallet.lifetimeSpent.coerceAtLeast(0L) + guestWallet.lifetimeSpent.coerceAtLeast(0L),
                        updatedAt = nowMs
                    )
                )
                coinDao.upsertWallet(CoinWalletEntity(playerId = GUEST_PLAYER_ID, balance = 0L, lifetimeEarned = 0L, lifetimeSpent = 0L, updatedAt = nowMs))
            }
            if (guestStreak != null && (guestStreak.currentStreak > 0 || guestStreak.longestStreak > 0 || !guestStreak.lastClaimDate.isNullOrBlank())) {
                val existingStreak = coinDao.getLoginStreak(uid)
                val mergedLongest = maxOf(existingStreak?.longestStreak ?: 0, guestStreak.longestStreak)
                val localDate = existingStreak?.lastClaimDate
                val guestDate = guestStreak.lastClaimDate
                val pickGuestDate = when {
                    localDate.isNullOrBlank() && !guestDate.isNullOrBlank() -> true
                    !localDate.isNullOrBlank() && !guestDate.isNullOrBlank() -> (DailyLoginStreakRules.daysBetween(localDate, guestDate) ?: 0) > 0
                    else -> false
                }
                val mergedStreakEntity = if (pickGuestDate) {
                    LoginStreakEntity(
                        playerId = uid,
                        currentStreak = guestStreak.currentStreak,
                        longestStreak = maxOf(mergedLongest, guestStreak.currentStreak),
                        lastClaimDate = guestDate,
                        lastClaimDay = guestStreak.lastClaimDay,
                        updatedAt = nowMs
                    )
                } else {
                    val bestCurrent = maxOf(existingStreak?.currentStreak ?: 0, guestStreak.currentStreak)
                    LoginStreakEntity(
                        playerId = uid,
                        currentStreak = bestCurrent,
                        longestStreak = maxOf(mergedLongest, bestCurrent),
                        lastClaimDate = localDate ?: guestDate,
                        lastClaimDay = maxOf(existingStreak?.lastClaimDay ?: 0, guestStreak.lastClaimDay),
                        updatedAt = nowMs
                    )
                }
                coinDao.upsertLoginStreak(mergedStreakEntity)
                coinDao.upsertLoginStreak(LoginStreakEntity(playerId = GUEST_PLAYER_ID, updatedAt = nowMs))
            }
            guestAchClaims.forEach { claim ->
                coinDao.insertAchievementClaimIgnore(
                    AchievementCoinClaimEntity(
                        playerId = uid,
                        achievementId = claim.achievementId,
                        requiredCorrect = claim.requiredCorrect,
                        coinsAwarded = claim.coinsAwarded,
                        claimedAt = claim.claimedAt
                    )
                )
            }
        }

        var mergedInventoryDomain: PlayerShopInventory? = null
        if (shopDao != null && (guestInventory != null || guestPurchases.isNotEmpty())) {
            guestPurchases.forEach { purchase ->
                val transferredId = "guest_${uid}_${purchase.purchaseId}".take(128)
                shopDao.insertPurchaseIgnore(
                    ShopPurchaseEntity(
                        purchaseId = transferredId,
                        playerId = uid,
                        itemId = purchase.itemId,
                        pricePaid = purchase.pricePaid,
                        quantity = purchase.quantity,
                        purchasedAt = purchase.purchasedAt
                    )
                )
            }
            if (guestInventory != null) {
                val existingInv = shopDao.getInventory(uid) ?: PlayerInventoryEntity(playerId = uid)
                val mergedOwned = (
                    ShopDao.parseOwnedIds(existingInv.ownedItemIdsCsv) +
                        ShopDao.parseOwnedIds(guestInventory.ownedItemIdsCsv)
                    ).filter { it.isNotBlank() }.sorted()
                val mergedEntity = PlayerInventoryEntity(
                    playerId = uid,
                    hintCount = existingInv.hintCount.coerceAtLeast(0) + guestInventory.hintCount.coerceAtLeast(0),
                    removeTwoCount = existingInv.removeTwoCount.coerceAtLeast(0) + guestInventory.removeTwoCount.coerceAtLeast(0),
                    extraTimeCount = existingInv.extraTimeCount.coerceAtLeast(0) + guestInventory.extraTimeCount.coerceAtLeast(0),
                    ownedItemIdsCsv = mergedOwned.joinToString(","),
                    equippedAvatarId = existingInv.equippedAvatarId?.takeIf { it in mergedOwned }
                        ?: guestInventory.equippedAvatarId?.takeIf { it in mergedOwned },
                    equippedFrameId = existingInv.equippedFrameId?.takeIf { it in mergedOwned }
                        ?: guestInventory.equippedFrameId?.takeIf { it in mergedOwned },
                    equippedTitleId = existingInv.equippedTitleId?.takeIf { it in mergedOwned }
                        ?: guestInventory.equippedTitleId?.takeIf { it in mergedOwned },
                    equippedBannerId = existingInv.equippedBannerId?.takeIf { it in mergedOwned }
                        ?: guestInventory.equippedBannerId?.takeIf { it in mergedOwned },
                    updatedAt = nowMs
                )
                shopDao.upsertInventory(mergedEntity)
                shopDao.upsertInventory(PlayerInventoryEntity(playerId = GUEST_PLAYER_ID, updatedAt = nowMs))
                mergedInventoryDomain = PlayerShopInventory(
                    playerId = uid,
                    hintCount = mergedEntity.hintCount,
                    removeTwoCount = mergedEntity.removeTwoCount,
                    extraTimeCount = mergedEntity.extraTimeCount,
                    ownedItemIds = mergedOwned.toSet(),
                    equippedAvatarId = mergedEntity.equippedAvatarId,
                    equippedFrameId = mergedEntity.equippedFrameId,
                    equippedTitleId = mergedEntity.equippedTitleId,
                    equippedBannerId = mergedEntity.equippedBannerId,
                    updatedAtMs = mergedEntity.updatedAt
                )
            }
        }

        if (missionDao != null) {
            listOfNotNull(guestDailyMissionProg, guestWeeklyMissionProg).forEach { prog ->
                missionDao.mergeRemoteProgress(uid, prog.toDomain(), nowMs)
            }
            val claimsToMerge = (guestDailyMissionClaims + guestWeeklyMissionClaims).map {
                Triple(it.periodId, it.missionId, it.claimedAt)
            }
            if (claimsToMerge.isNotEmpty()) {
                missionDao.mergeRemoteClaims(uid, claimsToMerge, nowMs)
            }
        }

        var mergedStatsSnapshot: PlayerStatisticsSnapshot? = null
        if (playerStatsDao != null && (guestStats != null || guestCategoryStats.isNotEmpty())) {
            if (guestStats != null) {
                val existingStats = playerStatsDao.getPlayerStats(uid) ?: PlayerStatsEntity(playerId = uid)
                playerStatsDao.upsertPlayerStats(
                    PlayerStatsEntity(
                        playerId = uid,
                        totalPlayTimeMs = existingStats.totalPlayTimeMs.coerceAtLeast(0L) + guestStats.totalPlayTimeMs.coerceAtLeast(0L),
                        liveCorrectCount = existingStats.liveCorrectCount.coerceAtLeast(0) + guestStats.liveCorrectCount.coerceAtLeast(0),
                        liveWrongCount = existingStats.liveWrongCount.coerceAtLeast(0) + guestStats.liveWrongCount.coerceAtLeast(0),
                        updatedAt = nowMs
                    )
                )
                playerStatsDao.upsertPlayerStats(PlayerStatsEntity(playerId = GUEST_PLAYER_ID, updatedAt = nowMs))
            }
            guestCategoryStats.forEach { cat ->
                if (cat.correctCount > 0 || cat.wrongCount > 0) {
                    val existingCat = playerStatsDao.getCategoryStat(uid, cat.categoryKey)
                    playerStatsDao.upsertCategoryStat(
                        CategoryStatsEntity(
                            playerId = uid,
                            categoryKey = cat.categoryKey,
                            correctCount = (existingCat?.correctCount ?: 0) + cat.correctCount.coerceAtLeast(0),
                            wrongCount = (existingCat?.wrongCount ?: 0) + cat.wrongCount.coerceAtLeast(0),
                            updatedAt = nowMs
                        )
                    )
                    playerStatsDao.upsertCategoryStat(
                        CategoryStatsEntity(
                            playerId = GUEST_PLAYER_ID,
                            categoryKey = cat.categoryKey,
                            correctCount = 0,
                            wrongCount = 0,
                            updatedAt = nowMs
                        )
                    )
                }
            }
            mergedStatsSnapshot = playerStatsDao.getSnapshot(uid)
        }

        // 5. Push merged state to Cloud Firestore & leaderboards with write-once anti-cheat receipts
        if (isCloudActive(finalProfile)) {
            cloudSync.pushProfile(uid, finalProfile)
            if (allSeenAfter.isNotEmpty() || allAnsweredAfter.isNotEmpty()) {
                cloudSync.pushQuestionHistory(uid, allSeenAfter, allAnsweredAfter)
            }
            if (chosenActive != null) {
                cloudSync.pushActiveRound(uid, chosenActive)
            }
            roundsToTransfer.forEach { roundItem ->
                cloudSync.pushRoundHistoryItem(uid, roundItem)
                cloudSync.submitRoundAndUpdateLeaderboards(
                    uid = uid,
                    submission = RoundLeaderboardSubmission(
                        submissionId = roundItem.submissionId,
                        roundNumber = roundItem.roundNumber,
                        playMode = "STANDARD",
                        scoreDelta = roundItem.score,
                        xpDelta = roundItem.xpEarned,
                        correctCount = roundItem.correctCount,
                        wrongCount = roundItem.wrongCount,
                        durationMs = roundItem.durationMs,
                        updatedProfile = finalProfile,
                        badgeIds = mergedBadges
                    )
                )
            }
            mergedInventoryDomain?.let { cloudSync.pushShopInventory(uid, it) }
            mergedStatsSnapshot?.let { cloudSync.pushPlayerStatistics(uid, it) }
            cloudSync.syncLeaderboardIdentity(uid, finalProfile, mergedBadges)
        }

        // 6. Clear local guest progress after successful transfer so it can never be double-counted
        clearLocalProfileData(GUEST_PLAYER_ID)

        return Result.success(roundsToTransfer.size)
    }

    suspend fun clearGuestProgress() {
        clearLocalProfileData(GUEST_PLAYER_ID)
    }

    private suspend fun clearLocalProfileData(playerId: String) {
        val profile = dao.getProfile(playerId) ?: return
        dao.clearShownQuestions(playerId)
        dao.clearAnsweredQuestions(playerId)
        dao.clearActiveRound(playerId)
        dao.clearRoundHistory(playerId)
        dao.upsertProfile(
            profile.copy(
                highestRoundScore = 0,
                totalScore = 0,
                xp = 0,
                level = 1,
                bestGlobalRank = 0,
                unlockedBadgeIdsCsv = "",
                completedRounds = 0,
                currentRoundNumber = 1,
                totalCorrect = 0,
                totalWrong = 0,
                bestStreak = 0,
                lastPlayedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateDisplayName(playerId: String, newName: String) {
        val clean = newName.trim().take(80)
        if (clean.isBlank()) return
        val existing = dao.getProfile(playerId) ?: return
        val updated = existing.copy(
            displayName = clean,
            lastPlayedAt = System.currentTimeMillis()
        )
        dao.upsertProfile(updated)
        if (isCloudActive(updated)) {
            cloudSync.pushProfile(playerId, updated)
            val seenCount = getExcludedQuestionIds(playerId).size
            val badges = mergedBadgeList(updated, updated.unlockedBadgeIdsCsv, seenCount)
            cloudSync.syncLeaderboardIdentity(playerId, updated, badges)
        }
    }

    /**
     * Free one-time initial registration setup (player name + country & flag).
     */
    suspend fun completeInitialProfileSetup(
        playerId: String,
        displayName: String,
        countryCode: String
    ): NameChangeResult {
        val validation = PlayerNameValidator.validate(displayName)
        if (validation !is NameValidationResult.Valid) {
            return NameChangeResult.InvalidName(validation)
        }
        val normalizedCountry = CountryCatalog.normalizeCode(countryCode)
            ?: return NameChangeResult.Error("Please select a valid country.")
        val existing = dao.getProfile(playerId)
            ?: return NameChangeResult.Error("Profile not found.")

        val normalizedLocal = PlayerNameValidator.normalizedLower(validation.sanitizedName)
        if (dao.countOtherProfilesWithName(normalizedLocal, playerId) > 0) {
            return NameChangeResult.NameTaken
        }

        if (isCloudActive(existing)) {
            val reserveRes = cloudSync.reserveInitialUsername(
                uid = playerId,
                displayName = validation.sanitizedName,
                nameKey = validation.nameKey,
                countryCode = normalizedCountry
            )
            if (reserveRes.getOrNull() == false) {
                return NameChangeResult.NameTaken
            }
        }

        val updated = existing.copy(
            displayName = validation.sanitizedName,
            countryCode = normalizedCountry,
            coverId = existing.coverId ?: ProfileCoverCatalog.DEFAULT_COVER_ID,
            profileSetupCompleted = true,
            lastPlayedAt = System.currentTimeMillis()
        )
        dao.upsertProfile(updated)
        if (isCloudActive(updated)) {
            cloudSync.pushProfile(playerId, updated)
            val seenCount = getExcludedQuestionIds(playerId).size
            val badges = mergedBadgeList(updated, updated.unlockedBadgeIdsCsv, seenCount)
            cloudSync.syncLeaderboardIdentity(playerId, updated, badges)
        }
        val balance = coinCurrency.getWallet(playerId).balance
        return NameChangeResult.Success(validation.sanitizedName, balance)
    }

    /**
     * Paid name change: deducts exactly 125 gold coins ONLY after validation,
     * availability check, and successful persistence.
     */
    suspend fun changeDisplayNamePaid(playerId: String, newName: String): NameChangeResult {
        val existing = dao.getProfile(playerId)
            ?: return NameChangeResult.Error("Profile not found.")
        val validation = PlayerNameValidator.validate(newName)
        if (validation !is NameValidationResult.Valid) {
            return NameChangeResult.InvalidName(validation)
        }
        if (PlayerNameValidator.normalizedLower(validation.sanitizedName) ==
            PlayerNameValidator.normalizedLower(existing.displayName)
        ) {
            return NameChangeResult.SameName
        }

        if (dao.countOtherProfilesWithName(
                PlayerNameValidator.normalizedLower(validation.sanitizedName),
                playerId
            ) > 0
        ) {
            return NameChangeResult.NameTaken
        }

        val currentBalance = coinCurrency.getWallet(playerId).balance
        if (currentBalance < PlayerNameValidator.NAME_CHANGE_COST_COINS) {
            return NameChangeResult.InsufficientCoins(
                currentCoins = currentBalance,
                requiredCoins = PlayerNameValidator.NAME_CHANGE_COST_COINS
            )
        }

        val changeId = "name_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        if (isCloudActive(existing)) {
            val avail = cloudSync.isUsernameAvailable(validation.nameKey, playerId)
            if (avail.getOrNull() == false) {
                return NameChangeResult.NameTaken
            }
            val oldKey = PlayerNameValidator.normalizeKey(existing.displayName)
            val remoteRes = cloudSync.changeDisplayNameWithCoins(
                uid = playerId,
                changeId = changeId,
                oldName = existing.displayName,
                oldNameKey = oldKey,
                newName = validation.sanitizedName,
                newNameKey = validation.nameKey
            )
            val remoteOutcome = remoteRes.getOrNull()
            if (remoteOutcome != null) {
                return when (remoteOutcome) {
                    is NameChangeResult.Success -> {
                        val wallet = coinCurrency.getWallet(playerId)
                        shop.recordSyncedNameChange(
                            playerId = playerId,
                            newName = remoteOutcome.newName,
                            remainingCoins = remoteOutcome.remainingCoins,
                            lifetimeSpent = wallet.lifetimeSpent + PlayerNameValidator.NAME_CHANGE_COST_COINS
                        )
                        remoteOutcome
                    }
                    else -> remoteOutcome
                }
            }
            return NameChangeResult.Error(
                remoteRes.exceptionOrNull()?.localizedMessage ?: "Name change failed. No coins deducted."
            )
        }

        return shop.changeDisplayNamePaid(
            playerId = playerId,
            sanitizedNewName = validation.sanitizedName,
            costCoins = PlayerNameValidator.NAME_CHANGE_COST_COINS
        )
    }

    suspend fun updatePlayerCountry(playerId: String, countryCode: String): Boolean {
        val normalized = CountryCatalog.normalizeCode(countryCode) ?: return false
        val existing = dao.getProfile(playerId) ?: return false
        val updated = existing.copy(
            countryCode = normalized,
            profileSetupCompleted = true,
            lastPlayedAt = System.currentTimeMillis()
        )
        dao.upsertProfile(updated)
        if (isCloudActive(updated)) {
            cloudSync.pushProfile(playerId, updated)
            val seenCount = getExcludedQuestionIds(playerId).size
            val badges = mergedBadgeList(updated, updated.unlockedBadgeIdsCsv, seenCount)
            cloudSync.syncLeaderboardIdentity(playerId, updated, badges)
        }
        return true
    }

    suspend fun updateProfileCover(
        playerId: String,
        coverId: String?,
        customCoverUri: String?
    ) {
        val existing = dao.getProfile(playerId) ?: return
        val safeCoverId = coverId?.takeIf { ProfileCoverCatalog.isValidId(it) }
            ?: existing.coverId
            ?: ProfileCoverCatalog.DEFAULT_COVER_ID
        val updated = existing.copy(
            coverId = safeCoverId,
            customCoverUri = customCoverUri,
            lastPlayedAt = System.currentTimeMillis()
        )
        dao.upsertProfile(updated)
        if (isCloudActive(updated)) {
            cloudSync.pushProfile(playerId, updated)
        }
    }

    suspend fun updateCustomAvatar(playerId: String, customAvatarUri: String?) {
        val existing = dao.getProfile(playerId) ?: return
        val updated = existing.copy(
            customAvatarUri = customAvatarUri,
            lastPlayedAt = System.currentTimeMillis()
        )
        dao.upsertProfile(updated)
        if (!customAvatarUri.isNullOrBlank()) {
            // Setting a custom photo takes precedence over any equipped shop avatar
            val inv = shop.getInventory(playerId)
            if (inv.equippedAvatarId != null) {
                shop.equipCosmetic(playerId, CosmeticSlot.AVATAR, null)
                if (isCloudActive(updated)) {
                    cloudSync.pushShopInventory(playerId, shop.getInventory(playerId))
                }
            }
        }
    }

    suspend fun syncGoogleAccount(
        uid: String,
        fallbackProfile: PlayerProfileEntity? = null
    ): PlayerProfileEntity {
        val localProfile = fallbackProfile ?: dao.getProfile(uid) ?: PlayerProfileEntity(
            playerId = uid,
            displayName = "Challenger",
            email = null,
            photoUrl = null,
            isGuest = false,
            isGoogleAccount = true
        )
        if (cloudSync.currentAuthenticatedUid() != uid || !cloudSync.isCurrentUserEmailVerified()) {
            return localProfile
        }

        val remoteResult = cloudSync.pullPlayerSnapshot(uid)
        val remote = remoteResult.getOrNull() ?: return localProfile

        val localShown = dao.getShownQuestionIds(uid).toSet()
        val localAnswered = dao.getAnsweredQuestionIds(uid).toSet()

        val mergedAnswered = (localAnswered + remote.answeredQuestionIds)
        val mergedShown = (localShown + remote.shownQuestionIds + mergedAnswered)

        val missingLocalShown = mergedShown - localShown
        if (missingLocalShown.isNotEmpty()) {
            dao.insertShownQuestions(
                missingLocalShown.map { ShownQuestionEntity(playerId = uid, questionId = it) }
            )
        }
        val missingLocalAnswered = mergedAnswered - localAnswered
        if (missingLocalAnswered.isNotEmpty()) {
            dao.insertAnsweredQuestions(
                missingLocalAnswered.map {
                    AnsweredQuestionEntity(playerId = uid, questionId = it, wasCorrect = true)
                }
            )
        }

        val rp = remote.profile
        val mergedProfile = if (rp == null) {
            val xpLevel = AchievementEvaluator.playerLevelForXp(localProfile.xp)
            val initialBadges = mergedBadgeList(localProfile, localProfile.unlockedBadgeIdsCsv, mergedShown.size)
            localProfile.copy(
                isGuest = false,
                isGoogleAccount = true,
                level = maxOf(localProfile.level, xpLevel),
                unlockedBadgeIdsCsv = initialBadges.joinToString(",")
            )
        } else {
            val mergedXp = maxOf(localProfile.xp, rp.xp)
            val mergedLevel = maxOf(
                maxOf(localProfile.level, rp.level),
                AchievementEvaluator.playerLevelForXp(mergedXp)
            )
            // Preserve custom player name saved in cloud when returning on a new device
            val preferredName = when {
                rp.displayName.isNotBlank() && rp.lastPlayedAt >= localProfile.lastPlayedAt -> rp.displayName
                localProfile.displayName.isNotBlank() -> localProfile.displayName
                else -> rp.displayName
            }
            val baseMerged = localProfile.copy(
                displayName = preferredName,
                email = localProfile.email ?: rp.email,
                photoUrl = localProfile.photoUrl ?: rp.photoUrl,
                isGuest = false,
                isGoogleAccount = true,
                highestRoundScore = maxOf(localProfile.highestRoundScore, rp.highestRoundScore),
                totalScore = maxOf(localProfile.totalScore, rp.totalScore),
                xp = mergedXp,
                level = mergedLevel,
                bestGlobalRank = mergeBestRank(localProfile.bestGlobalRank, rp.bestGlobalRank),
                completedRounds = maxOf(localProfile.completedRounds, rp.completedRounds),
                currentRoundNumber = maxOf(localProfile.currentRoundNumber, rp.currentRoundNumber),
                totalCorrect = maxOf(localProfile.totalCorrect, rp.totalCorrect),
                totalWrong = maxOf(localProfile.totalWrong, rp.totalWrong),
                bestStreak = maxOf(localProfile.bestStreak, rp.bestStreak),
                lastPlayedAt = maxOf(localProfile.lastPlayedAt, rp.lastPlayedAt),
                countryCode = (if (rp.lastPlayedAt >= localProfile.lastPlayedAt) rp.countryCode else localProfile.countryCode)
                    ?: localProfile.countryCode ?: rp.countryCode,
                coverId = (if (rp.lastPlayedAt >= localProfile.lastPlayedAt) rp.coverId else localProfile.coverId)
                    ?: localProfile.coverId ?: rp.coverId,
                customAvatarUri = localProfile.customAvatarUri,
                customCoverUri = localProfile.customCoverUri,
                profileSetupCompleted = localProfile.profileSetupCompleted || rp.profileSetupCompleted ||
                    !localProfile.countryCode.isNullOrBlank() || !rp.countryCode.isNullOrBlank()
            )
            val mergedBadges = mergedBadgeList(
                profile = baseMerged,
                extraBadgeCsv = "${localProfile.unlockedBadgeIdsCsv},${rp.unlockedBadgeIdsCsv}",
                seenQuestionCount = mergedShown.size
            )
            baseMerged.copy(unlockedBadgeIdsCsv = mergedBadges.joinToString(","))
        }
        dao.upsertProfile(mergedProfile)

        val localHistory = dao.getRoundHistory(uid)
        val localRounds = localHistory.map { it.roundNumber }.toSet()
        val remoteRounds = remote.roundHistory.map { it.roundNumber }.toSet()
        remote.roundHistory
            .filter { it.roundNumber !in localRounds }
            .forEach { dao.insertRoundHistory(it.copy(id = 0L, playerId = uid)) }

        val localActive = dao.getActiveRound(uid)
        val remoteActive = remote.activeRound
        val chosenActive = pickBestActiveRound(
            localActive = localActive,
            remoteActive = remoteActive,
            minRoundNumber = mergedProfile.currentRoundNumber
        )
        if (chosenActive != null) {
            dao.upsertActiveRound(chosenActive)
        } else if (localActive != null && localActive.roundNumber < mergedProfile.currentRoundNumber) {
            dao.clearActiveRound(uid)
        }

        cloudSync.pushProfile(uid, mergedProfile)
        if (mergedShown.isNotEmpty() || mergedAnswered.isNotEmpty()) {
            cloudSync.pushQuestionHistory(uid, mergedShown, mergedAnswered)
        }
        if (chosenActive != null) {
            cloudSync.pushActiveRound(uid, chosenActive)
        }
        val badges = mergedBadgeList(mergedProfile, mergedProfile.unlockedBadgeIdsCsv, mergedShown.size)
        localHistory
            .filter { it.roundNumber !in remoteRounds }
            .forEach { cloudSync.pushRoundHistoryItem(uid, it) }

        cloudSync.syncLeaderboardIdentity(uid, mergedProfile, badges)

        cloudSync.pullCoinSnapshot(uid).getOrNull()?.let { remoteCoins ->
            val walletToMerge = remoteCoins.wallet ?: CoinWallet.emptyFor(uid)
            coinCurrency.mergeRemoteWalletSnapshot(
                playerId = uid,
                wallet = walletToMerge,
                claimedDates = remoteCoins.claimedDates,
                claimedRoundNumbers = remoteCoins.claimedRoundNumbers
            )
            remoteCoins.streak?.let { remoteStreak ->
                dailyStreak.mergeRemoteSnapshot(uid, remoteStreak)
            }
            remoteCoins.inventory?.let { remoteInventory ->
                shop.mergeRemoteInventory(uid, remoteInventory)
            }
            if (remoteCoins.claimedAchievements.isNotEmpty()) {
                coinDao?.mergeRemoteAchievementClaims(
                    playerId = uid,
                    remoteClaims = remoteCoins.claimedAchievements,
                    nowMs = System.currentTimeMillis()
                )
            }
            val nowMs = System.currentTimeMillis()
            remoteCoins.missionProgress.forEach { remoteMission ->
                missionDao?.mergeRemoteProgress(uid, remoteMission, nowMs)
            }
            if (remoteCoins.claimedMissions.isNotEmpty()) {
                missionDao?.mergeRemoteClaims(uid, remoteCoins.claimedMissions, nowMs)
            }
        }

        if (playerStatsDao != null) {
            backfillLegacyStatisticsIfNeeded(uid)
            val remoteStats = cloudSync.pullPlayerStatistics(uid).getOrNull()
            val mergedStats = if (remoteStats != null) {
                playerStatsDao.mergeRemoteSnapshot(uid, remoteStats, System.currentTimeMillis())
            } else {
                playerStatsDao.getSnapshot(uid)
            }
            val hasAnyStats = mergedStats.totalPlayTimeMs > 0L ||
                mergedStats.liveCorrectCount > 0 ||
                mergedStats.liveWrongCount > 0 ||
                mergedStats.categoryStats.isNotEmpty()
            if (hasAnyStats) {
                cloudSync.pushPlayerStatistics(uid, mergedStats)
            }
        }

        return mergedProfile
    }

    suspend fun recordDiscoveredGlobalRank(playerId: String, rank: Int) {
        if (rank <= 0) return
        val existing = dao.getProfile(playerId) ?: return
        val bestSoFar = existing.bestGlobalRank
        val isImproved = bestSoFar <= 0 || rank < bestSoFar
        if (!isImproved) return

        val seenCount = getExcludedQuestionIds(playerId).size
        val temp = existing.copy(bestGlobalRank = rank)
        val badges = mergedBadgeList(temp, existing.unlockedBadgeIdsCsv, seenCount)
        val updated = temp.copy(unlockedBadgeIdsCsv = badges.joinToString(","))
        dao.upsertProfile(updated)
        if (isCloudActive(updated)) {
            cloudSync.pushProfile(playerId, updated)
            cloudSync.syncLeaderboardIdentity(playerId, updated, badges)
        }
    }

    private fun mergeBestRank(a: Int, b: Int): Int = when {
        a <= 0 -> b.coerceAtLeast(0)
        b <= 0 -> a
        else -> minOf(a, b)
    }

    private fun pickBestActiveRound(
        localActive: ActiveRoundEntity?,
        remoteActive: ActiveRoundEntity?,
        minRoundNumber: Int
    ): ActiveRoundEntity? {
        val validLocal = localActive?.takeIf { it.roundNumber >= minRoundNumber }
        val validRemote = remoteActive?.takeIf { it.roundNumber >= minRoundNumber }
        return when {
            validLocal == null -> validRemote
            validRemote == null -> validLocal
            validRemote.roundNumber > validLocal.roundNumber -> validRemote
            validLocal.roundNumber > validRemote.roundNumber -> validLocal
            validRemote.currentIndex > validLocal.currentIndex -> validRemote
            validLocal.currentIndex > validRemote.currentIndex -> validLocal
            validRemote.updatedAt >= validLocal.updatedAt -> validRemote
            else -> validLocal
        }
    }

    suspend fun switchProfile(playerId: String) {
        val existing = dao.getProfile(playerId) ?: return
        dao.upsertProfile(existing.copy(lastPlayedAt = System.currentTimeMillis()))
        settingsStore.setUserSignedOut(false)
        settingsStore.setActivePlayerId(playerId)
        if (existing.isGoogleAccount && cloudSync.currentAuthenticatedUid() == playerId) {
            syncGoogleAccount(playerId, existing)
        }
    }

    suspend fun signOut() {
        settingsStore.setUserSignedOut(true)
        settingsStore.setActivePlayerId("")
    }

    suspend fun setSoundEnabled(enabled: Boolean) = settingsStore.setSoundEnabled(enabled)
    suspend fun setSoundVolume(volume: Float) = settingsStore.setSoundVolume(volume)
    suspend fun setMusicEnabled(enabled: Boolean) = settingsStore.setMusicEnabled(enabled)
    suspend fun setMusicVolume(volume: Float) = settingsStore.setMusicVolume(volume)
    suspend fun setHapticsEnabled(enabled: Boolean) = settingsStore.setHapticsEnabled(enabled)
    suspend fun setTimerSeconds(seconds: Int) = settingsStore.setTimerSeconds(seconds)
    suspend fun setLanguage(language: AppLanguage) = settingsStore.setLanguage(language)

    suspend fun getExcludedQuestionIds(playerId: String): Set<Int> {
        val shown = dao.getShownQuestionIds(playerId)
        val answered = dao.getAnsweredQuestionIds(playerId)
        return (shown + answered).toSet()
    }

    suspend fun markQuestionShown(playerId: String, questionId: Int) {
        dao.insertShownQuestion(
            ShownQuestionEntity(
                playerId = playerId,
                questionId = questionId
            )
        )
        syncQuestionIdsIfCloudUser(playerId, shown = setOf(questionId), answered = emptySet())
    }

    suspend fun startNewRound(
        playerId: String,
        playMode: RoundPlayMode = RoundPlayMode.Standard
    ): RoundLaunchResult {
        val profile = dao.getProfile(playerId) ?: signInAsGuest()
        val roundNum = profile.currentRoundNumber.coerceAtLeast(1)

        if (playMode is RoundPlayMode.DailyChallenge) {
            val todayDate = todayDateProvider()
            val selected = QuestionBank.selectDailyChallengeQuestions(
                dateIso = todayDate,
                count = QUESTIONS_PER_ROUND
            )
            if (selected.size < QUESTIONS_PER_ROUND) {
                return RoundLaunchResult.NotEnoughUnseenQuestions(
                    remainingUnseen = selected.size,
                    requiredPerRound = QUESTIONS_PER_ROUND
                )
            }

            val savedDaily = getDailyChallengeProgress(profile.playerId, todayDate)
            val resumeInProgress = savedDaily.isInProgress && savedDaily.questionIds == selected.map { it.id }

            val startIndex = if (resumeInProgress) savedDaily.answeredCount.coerceIn(0, selected.lastIndex) else 0
            val submissionId = if (resumeInProgress && savedDaily.submissionId.isNotBlank()) {
                savedDaily.submissionId
            } else {
                UUID.randomUUID().toString()
            }
            val startedAtMs = if (resumeInProgress && savedDaily.startedAtMs > 0L) {
                savedDaily.startedAtMs
            } else {
                System.currentTimeMillis()
            }

            val currentQ = selected[startIndex]
            dao.insertShownQuestion(
                ShownQuestionEntity(
                    playerId = profile.playerId,
                    questionId = currentQ.id
                )
            )

            val initialOrResumed = if (resumeInProgress) {
                savedDaily.copy(submissionId = submissionId, startedAtMs = startedAtMs)
            } else {
                DailyChallengeProgress(
                    dateIso = todayDate,
                    playerId = profile.playerId,
                    questionIds = selected.map { it.id },
                    answers = emptyList(),
                    score = 0,
                    correctCount = 0,
                    wrongCount = 0,
                    currentStreak = 0,
                    maxStreak = 0,
                    isCompleted = false,
                    submissionId = submissionId,
                    startedAtMs = startedAtMs
                )
            }
            settingsStore.setDailyChallengeProgress(profile.playerId, initialOrResumed.encode())
            if (isCloudActive(profile)) {
                cloudSync.pushQuestionHistory(profile.playerId, setOf(currentQ.id), emptySet())
            }

            return RoundLaunchResult.Ready(
                submissionId = submissionId,
                roundNumber = roundNum,
                playMode = playMode,
                questions = selected,
                startIndex = startIndex,
                correctCount = initialOrResumed.correctCount,
                wrongCount = initialOrResumed.wrongCount,
                roundScore = initialOrResumed.score,
                currentStreak = initialOrResumed.currentStreak,
                maxRoundStreak = initialOrResumed.maxStreak,
                startedAtMs = startedAtMs
            )
        }

        val excludedIds = getExcludedQuestionIds(profile.playerId)
        val categoryFilter = (playMode as? RoundPlayMode.CategoryFocus)?.category
        val selected = QuestionBank.selectRoundQuestions(
            roundNumber = roundNum,
            excludedIds = excludedIds,
            count = QUESTIONS_PER_ROUND,
            categoryFilter = categoryFilter,
            random = Random.Default
        )
        if (selected.size < QUESTIONS_PER_ROUND) {
            if (playMode is RoundPlayMode.Standard) {
                dao.clearActiveRound(profile.playerId)
                if (isCloudActive(profile)) {
                    cloudSync.pushActiveRound(profile.playerId, null)
                }
            }
            val poolCount = if (categoryFilter != null) {
                QuestionBank.countUnseenForCategory(categoryFilter, excludedIds)
            } else {
                (QuestionBank.totalQuestionCount() - excludedIds.size).coerceAtLeast(0)
            }
            return RoundLaunchResult.NotEnoughUnseenQuestions(
                remainingUnseen = poolCount,
                requiredPerRound = QUESTIONS_PER_ROUND
            )
        }

        val firstQuestion = selected.first()
        dao.insertShownQuestion(
            ShownQuestionEntity(
                playerId = profile.playerId,
                questionId = firstQuestion.id
            )
        )

        val submissionId = UUID.randomUUID().toString()
        val startedAtMs = System.currentTimeMillis()

        if (playMode is RoundPlayMode.Standard) {
            val activeEntity = ActiveRoundEntity(
                playerId = profile.playerId,
                submissionId = submissionId,
                roundNumber = roundNum,
                questionIdsCsv = selected.joinToString(",") { it.id.toString() },
                currentIndex = 0,
                correctCount = 0,
                wrongCount = 0,
                roundScore = 0,
                currentStreak = 0,
                maxRoundStreak = 0,
                startedAtMs = startedAtMs
            )
            dao.upsertActiveRound(activeEntity)
            if (isCloudActive(profile)) {
                cloudSync.pushQuestionHistory(profile.playerId, setOf(firstQuestion.id), emptySet())
                cloudSync.pushActiveRound(profile.playerId, activeEntity)
            }
        } else if (isCloudActive(profile)) {
            cloudSync.pushQuestionHistory(profile.playerId, setOf(firstQuestion.id), emptySet())
        }

        return RoundLaunchResult.Ready(
            submissionId = submissionId,
            roundNumber = roundNum,
            playMode = playMode,
            questions = selected,
            startIndex = 0,
            correctCount = 0,
            wrongCount = 0,
            roundScore = 0,
            currentStreak = 0,
            maxRoundStreak = 0,
            startedAtMs = startedAtMs
        )
    }

    suspend fun continueSavedOrNextRound(playerId: String): RoundLaunchResult {
        val saved = dao.getActiveRound(playerId)
        if (saved != null) {
            val answeredIds = dao.getAnsweredQuestionIds(playerId).toSet()
            val questions = saved.questionIdsCsv
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .mapNotNull { QuestionBank.getQuestionById(it) }

            if (questions.size == QUESTIONS_PER_ROUND &&
                saved.currentIndex in questions.indices &&
                questions[saved.currentIndex].id !in answeredIds
            ) {
                val currentQ = questions[saved.currentIndex]
                markQuestionShown(playerId, currentQ.id)
                val subId = saved.submissionId.ifBlank { UUID.randomUUID().toString() }
                val startedAt = if (saved.startedAtMs > 0L) saved.startedAtMs else System.currentTimeMillis()
                return RoundLaunchResult.Ready(
                    submissionId = subId,
                    roundNumber = saved.roundNumber,
                    playMode = RoundPlayMode.Standard,
                    questions = questions,
                    startIndex = saved.currentIndex,
                    correctCount = saved.correctCount,
                    wrongCount = saved.wrongCount,
                    roundScore = saved.roundScore,
                    currentStreak = saved.currentStreak,
                    maxRoundStreak = saved.maxRoundStreak,
                    startedAtMs = startedAt
                )
            }
        }
        return startNewRound(playerId, RoundPlayMode.Standard)
    }

    suspend fun recordAnswer(
        playerId: String,
        question: Question,
        isCorrect: Boolean,
        earnedPoints: Int,
        roundQuestions: List<Question>,
        currentIndex: Int,
        newCorrectCount: Int,
        newWrongCount: Int,
        newRoundScore: Int,
        newStreak: Int,
        newMaxStreak: Int,
        roundNumber: Int,
        playMode: RoundPlayMode = RoundPlayMode.Standard,
        submissionId: String = UUID.randomUUID().toString(),
        startedAtMs: Long = System.currentTimeMillis() - 10_000L,
        timerSecondsPerQuestion: Int = 25,
        selectedChoiceIndex: Int? = null,
        answerElapsedMs: Long = 0L
    ): RoundSummary? {
        dao.insertShownQuestion(
            ShownQuestionEntity(
                playerId = playerId,
                questionId = question.id
            )
        )
        dao.insertAnsweredQuestion(
            AnsweredQuestionEntity(
                playerId = playerId,
                questionId = question.id,
                wasCorrect = isCorrect
            )
        )

        val nextIndex = currentIndex + 1
        val isRoundComplete = nextIndex >= roundQuestions.size
        val profile = dao.getProfile(playerId)

        if (playMode is RoundPlayMode.DailyChallenge) {
            val todayDate = todayDateProvider()
            val existingDaily = getDailyChallengeProgress(playerId, todayDate)
            val updatedAnswers = existingDaily.answers
                .filterNot { it.questionId == question.id } +
                DailyAnswerRecord(
                    questionId = question.id,
                    selectedChoiceIndex = selectedChoiceIndex,
                    isCorrect = isCorrect
                )
            val savedDailyScore = if (isRoundComplete) {
                (newRoundScore + DAILY_CHALLENGE_BONUS).coerceIn(0, MAX_ROUND_SCORE)
            } else {
                newRoundScore
            }
            val updatedDaily = existingDaily.copy(
                dateIso = todayDate,
                playerId = playerId,
                questionIds = roundQuestions.map { it.id },
                answers = updatedAnswers,
                score = savedDailyScore,
                correctCount = newCorrectCount,
                wrongCount = newWrongCount,
                currentStreak = newStreak,
                maxStreak = newMaxStreak,
                isCompleted = isRoundComplete,
                submissionId = submissionId.ifBlank { existingDaily.submissionId },
                startedAtMs = if (startedAtMs > 0L) startedAtMs else existingDaily.startedAtMs
            )
            settingsStore.setDailyChallengeProgress(playerId, updatedDaily.encode())
        }

        if (!isRoundComplete) {
            if (playMode is RoundPlayMode.Standard) {
                val activeEntity = ActiveRoundEntity(
                    playerId = playerId,
                    submissionId = submissionId,
                    roundNumber = roundNumber,
                    questionIdsCsv = roundQuestions.joinToString(",") { it.id.toString() },
                    currentIndex = nextIndex,
                    correctCount = newCorrectCount,
                    wrongCount = newWrongCount,
                    roundScore = newRoundScore,
                    currentStreak = newStreak,
                    maxRoundStreak = newMaxStreak,
                    startedAtMs = startedAtMs
                )
                dao.upsertActiveRound(activeEntity)
                if (profile != null && isCloudActive(profile)) {
                    cloudSync.pushQuestionHistory(playerId, setOf(question.id), setOf(question.id))
                    cloudSync.pushActiveRound(playerId, activeEntity)
                }
            } else if (profile != null && isCloudActive(profile)) {
                cloudSync.pushQuestionHistory(playerId, setOf(question.id), setOf(question.id))
            }
            recordMissionEvent(
                playerId = playerId,
                profile = profile,
                isCorrect = isCorrect,
                newStreak = newStreak,
                categoryName = question.category.name,
                isRoundComplete = false,
                isDailyChallenge = playMode is RoundPlayMode.DailyChallenge
            )
            val liveSnapshot = playerStatsDao?.recordAnswerAtomically(
                playerId = playerId,
                categoryKey = question.category.name,
                isCorrect = isCorrect,
                elapsedMsDelta = answerElapsedMs,
                nowMs = System.currentTimeMillis()
            )
            if (liveSnapshot != null && profile != null && isCloudActive(profile)) {
                cloudSync.pushPlayerStatistics(playerId, liveSnapshot)
            }
            return null
        }

        val resolvedSubmissionId = submissionId.ifBlank { UUID.randomUUID().toString() }
        // Guard against duplicate local recording for the exact same round submissionId
        val existingHistory = dao.getRoundHistory(playerId)
        if (existingHistory.any { it.submissionId.isNotBlank() && it.submissionId == resolvedSubmissionId }) {
            return null
        }

        val finalStatsSnapshot = playerStatsDao?.recordAnswerAtomically(
            playerId = playerId,
            categoryKey = question.category.name,
            isCorrect = isCorrect,
            elapsedMsDelta = answerElapsedMs,
            nowMs = System.currentTimeMillis()
        )

        recordMissionEvent(
            playerId = playerId,
            profile = profile,
            isCorrect = isCorrect,
            newStreak = newStreak,
            categoryName = question.category.name,
            isRoundComplete = true,
            isDailyChallenge = playMode is RoundPlayMode.DailyChallenge
        )

        if (playMode is RoundPlayMode.Standard) {
            dao.clearActiveRound(playerId)
        }
        val currentProfile = profile ?: return null
        val dailyBonus = if (playMode is RoundPlayMode.DailyChallenge) DAILY_CHALLENGE_BONUS else 0
        val finalRoundScore = (newRoundScore + dailyBonus).coerceIn(0, MAX_ROUND_SCORE)
        val tier = DifficultyTier.forRound(roundNumber)
        val durationMs = (System.currentTimeMillis() - startedAtMs).coerceIn(1_000L, 3_600_000L)

        val effectiveTimerSeconds = runCatching {
            settingsStore.settingsFlow.first().timerSeconds
        }.getOrDefault(timerSecondsPerQuestion)

        val xpEarned = AchievementEvaluator.calculateRoundXp(
            correctCount = newCorrectCount,
            totalQuestions = roundQuestions.size,
            timerSecondsPerQuestion = effectiveTimerSeconds,
            durationMs = durationMs,
            difficultyLevel = tier.level,
            maxStreak = newMaxStreak,
            isDailyChallenge = playMode is RoundPlayMode.DailyChallenge
        )

        val isNewHigh = finalRoundScore > currentProfile.highestRoundScore
        val updatedHigh = maxOf(currentProfile.highestRoundScore, finalRoundScore)
        val updatedTotalScore = currentProfile.totalScore + finalRoundScore
        val updatedXp = currentProfile.xp + xpEarned
        val oldLevel = maxOf(
            currentProfile.level,
            AchievementEvaluator.playerLevelForXp(currentProfile.xp)
        )
        val newXpLevel = maxOf(oldLevel, AchievementEvaluator.playerLevelForXp(updatedXp))
        val updatedBestStreak = maxOf(currentProfile.bestStreak, newMaxStreak)

        val nextRoundNumber = if (playMode is RoundPlayMode.Standard) {
            maxOf(currentProfile.currentRoundNumber + 1, roundNumber + 1)
        } else {
            currentProfile.currentRoundNumber
        }

        val updatedProfile = currentProfile.copy(
            highestRoundScore = updatedHigh,
            totalScore = updatedTotalScore,
            xp = updatedXp,
            level = newXpLevel,
            completedRounds = currentProfile.completedRounds + 1,
            currentRoundNumber = nextRoundNumber,
            totalCorrect = currentProfile.totalCorrect + newCorrectCount,
            totalWrong = currentProfile.totalWrong + newWrongCount,
            bestStreak = updatedBestStreak,
            lastPlayedAt = System.currentTimeMillis()
        )
        dao.upsertProfile(updatedProfile)

        if (playMode is RoundPlayMode.DailyChallenge) {
            settingsStore.setLastDailyChallengeDate(todayDateProvider())
        }

        // Award strictly 5 gold coins once per completed 10-question daily challenge,
        // or strictly 2 gold coins once per completed normal 10-question round.
        // Completely separate from leaderboard points, the 200 daily bonus, XP, and level.
        val dailyChallengeDate = if (playMode is RoundPlayMode.DailyChallenge) todayDateProvider() else ""
        val dailyCoinsAwarded: Long = if (
            playMode is RoundPlayMode.DailyChallenge &&
            roundQuestions.size == QUESTIONS_PER_ROUND
        ) {
            when (val claim = coinCurrency.claimDailyChallengeReward(playerId, dailyChallengeDate)) {
                is DailyCoinClaimResult.Awarded -> claim.coinsAwarded
                is DailyCoinClaimResult.AlreadyClaimed,
                is DailyCoinClaimResult.Rejected -> 0L
            }
        } else {
            0L
        }
        val roundCoinsAwarded: Long = if (
            playMode is RoundPlayMode.Standard &&
            roundQuestions.size == QUESTIONS_PER_ROUND
        ) {
            when (
                val claim = coinCurrency.claimNormalRoundReward(
                    playerId = playerId,
                    roundNumber = roundNumber,
                    submissionId = resolvedSubmissionId
                )
            ) {
                is RoundCoinClaimResult.Awarded -> claim.coinsAwarded
                is RoundCoinClaimResult.AlreadyClaimed,
                is RoundCoinClaimResult.Rejected -> 0L
            }
        } else {
            0L
        }

        val historyItem = RoundHistoryEntity(
            playerId = playerId,
            roundNumber = roundNumber,
            score = finalRoundScore,
            xpEarned = xpEarned,
            durationMs = durationMs,
            submissionId = resolvedSubmissionId,
            correctCount = newCorrectCount,
            wrongCount = newWrongCount,
            maxStreak = newMaxStreak,
            difficultyLevel = tier.level
        )
        dao.insertRoundHistory(historyItem)

        val seenCountAfter = getExcludedQuestionIds(playerId).size
        val seenCountBefore = maxOf(0, seenCountAfter - roundQuestions.size)
        val badgesBefore = mergedBadgeList(currentProfile, currentProfile.unlockedBadgeIdsCsv, seenCountBefore).toSet()
        val badgesAfter = mergedBadgeList(updatedProfile, currentProfile.unlockedBadgeIdsCsv, seenCountAfter)
        val newlyUnlockedBadges = (badgesAfter.toSet() - badgesBefore).toList()

        val finalizedProfile = updatedProfile.copy(unlockedBadgeIdsCsv = badgesAfter.joinToString(","))
        dao.upsertProfile(finalizedProfile)

        if (isCloudActive(finalizedProfile)) {
            cloudSync.pushQuestionHistory(playerId, setOf(question.id), setOf(question.id))
            if (playMode is RoundPlayMode.Standard) {
                cloudSync.pushActiveRound(playerId, null)
            }
            cloudSync.pushProfile(playerId, finalizedProfile)
            cloudSync.pushRoundHistoryItem(playerId, historyItem)
            cloudSync.submitRoundAndUpdateLeaderboards(
                uid = playerId,
                submission = RoundLeaderboardSubmission(
                    submissionId = resolvedSubmissionId,
                    roundNumber = roundNumber,
                    playMode = playMode.analyticsKey(),
                    scoreDelta = finalRoundScore,
                    xpDelta = xpEarned,
                    correctCount = newCorrectCount,
                    wrongCount = newWrongCount,
                    durationMs = durationMs,
                    updatedProfile = finalizedProfile,
                    badgeIds = badgesAfter
                )
            )
            if (dailyCoinsAwarded > 0L && dailyChallengeDate.isNotBlank()) {
                cloudSync.claimDailyChallengeCoins(playerId, dailyChallengeDate)
            }
            if (roundCoinsAwarded > 0L) {
                cloudSync.claimNormalRoundCoins(playerId, roundNumber, resolvedSubmissionId)
            }
            if (finalStatsSnapshot != null) {
                cloudSync.pushPlayerStatistics(playerId, finalStatsSnapshot)
            }
        }

        val oldTier = DifficultyTier.forRound(currentProfile.currentRoundNumber)
        val newTier = DifficultyTier.forRound(nextRoundNumber)
        val unlockedDifficultyTier = if (newTier.level > oldTier.level) newTier else null
        val unlockedNewLevel = newXpLevel > oldLevel || unlockedDifficultyTier != null

        return RoundSummary(
            roundNumber = roundNumber,
            difficultyTier = tier,
            playMode = playMode,
            totalQuestions = roundQuestions.size,
            correctCount = newCorrectCount,
            wrongCount = newWrongCount,
            roundScore = finalRoundScore,
            xpEarned = xpEarned,
            totalPlayerXp = updatedXp,
            durationMs = durationMs,
            totalPlayerScore = updatedTotalScore,
            highestRoundScore = updatedHigh,
            isNewHighScore = isNewHigh,
            maxStreak = newMaxStreak,
            dailyBonusAwarded = dailyBonus,
            dailyCoinsAwarded = dailyCoinsAwarded,
            roundCoinsAwarded = roundCoinsAwarded,
            unlockedNewLevel = unlockedNewLevel,
            newPlayerLevel = newXpLevel,
            unlockedNewDifficultyTier = unlockedDifficultyTier,
            newlyUnlockedBadgeIds = newlyUnlockedBadges
        )
    }

    suspend fun resetPlayerProgress(playerId: String) {
        val profile = dao.getProfile(playerId) ?: return
        dao.clearShownQuestions(playerId)
        dao.clearAnsweredQuestions(playerId)
        dao.clearActiveRound(playerId)
        dao.clearRoundHistory(playerId)
        settingsStore.setLastDailyChallengeDate("")
        settingsStore.setDailyChallengeProgress(playerId, "")
        val cleanProfile = profile.copy(
            highestRoundScore = 0,
            totalScore = 0,
            xp = 0,
            level = 1,
            bestGlobalRank = 0,
            unlockedBadgeIdsCsv = "",
            completedRounds = 0,
            currentRoundNumber = 1,
            totalCorrect = 0,
            totalWrong = 0,
            bestStreak = 0,
            lastPlayedAt = System.currentTimeMillis()
        )
        dao.upsertProfile(cleanProfile)
        if (isCloudActive(cleanProfile)) {
            cloudSync.resetRemoteProgress(playerId, cleanProfile)
        }
    }

    private fun mergedBadgeList(
        profile: PlayerProfileEntity,
        extraBadgeCsv: String,
        seenQuestionCount: Int
    ): List<String> {
        val evaluated = AchievementEvaluator.evaluateUnlockedIds(
            completedRounds = profile.completedRounds,
            bestStreak = profile.bestStreak,
            totalCorrect = profile.totalCorrect,
            totalWrong = profile.totalWrong,
            seenQuestionCount = seenQuestionCount,
            totalScore = profile.totalScore,
            totalXp = profile.xp,
            bestGlobalRank = profile.bestGlobalRank
        )
        val stored = extraBadgeCsv.split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        return (evaluated + stored).distinct().take(20)
    }

    private suspend fun syncQuestionIdsIfCloudUser(
        playerId: String,
        shown: Set<Int>,
        answered: Set<Int>
    ) {
        val profile = dao.getProfile(playerId) ?: return
        if (isCloudActive(profile)) {
            cloudSync.pushQuestionHistory(playerId, shown, answered)
        }
    }

    private fun isCloudActive(profile: PlayerProfileEntity): Boolean =
        profile.isGoogleAccount &&
            cloudSync.currentAuthenticatedUid() == profile.playerId &&
            cloudSync.isCurrentUserEmailVerified()

    companion object {
        const val GUEST_PLAYER_ID = "guest_default"
        const val QUESTIONS_PER_ROUND = 10
        const val DAILY_CHALLENGE_BONUS = 200
        const val MAX_ROUND_SCORE = 15_000
        private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")

        fun todayIsoDate(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
}

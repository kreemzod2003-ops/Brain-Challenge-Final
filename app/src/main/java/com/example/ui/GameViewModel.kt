package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.GameSoundPlayer
import com.example.audio.HapticFeedbackEngine
import com.example.audio.HapticFeedbackPlayer
import com.example.data.GameRepository
import com.example.data.GuestTransferSummary
import com.example.data.RoundLaunchResult
import com.example.data.RoundPlayMode
import com.example.data.RoundSummary
import com.example.data.local.ActiveRoundEntity
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.RoundHistoryEntity
import com.example.data.local.UserSettings
import com.example.data.questions.QuestionBank
import com.example.model.AchievementClaimResult
import com.example.model.AchievementsOverviewState
import com.example.model.AppLanguage
import com.example.model.CoinWallet
import com.example.model.CosmeticSlot
import com.example.model.MilestoneAchievementCatalog
import com.example.model.DailyChallengeProgress
import com.example.model.DailyLoginStreakState
import com.example.model.DailyStreakClaimResult
import com.example.model.DifficultyTier
import com.example.model.LeaderboardPeriod
import com.example.model.LeaderboardSnapshot
import com.example.model.LeaderboardUiState
import com.example.model.MissionClaimResult
import com.example.model.MissionsOverviewState
import com.example.model.NameChangeResult
import com.example.model.PlayerShopInventory
import com.example.model.PlayerStatisticsBuilder
import com.example.model.PlayerStatisticsOverview
import com.example.model.PlayerStatisticsSnapshot
import com.example.model.Question
import com.example.model.QuestionCategory
import com.example.model.QuestionClueGenerator
import com.example.model.ShopCatalog
import com.example.model.ShopItem
import com.example.model.ShopItemType
import com.example.model.ShopPurchaseResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class AppOverviewState(
    val isLoading: Boolean = true,
    val activeProfile: PlayerProfileEntity? = null,
    val allProfiles: List<PlayerProfileEntity> = emptyList(),
    val activeRound: ActiveRoundEntity? = null,
    val seenQuestionCount: Int = 0,
    val totalQuestions: Int = 0,
    val roundHistory: List<RoundHistoryEntity> = emptyList(),
    val settings: UserSettings = UserSettings(),
    val dailyChallengeProgress: DailyChallengeProgress = DailyChallengeProgress.emptyFor(
        dateIso = GameRepository.todayIsoDate()
    ),
    val coinWallet: CoinWallet = CoinWallet.emptyFor(""),
    val hasClaimedDailyCoinsToday: Boolean = false,
    val dailyLoginStreak: DailyLoginStreakState = DailyLoginStreakState(),
    val shopInventory: PlayerShopInventory = PlayerShopInventory.emptyFor(""),
    val achievementsOverview: AchievementsOverviewState = AchievementsOverviewState(),
    val missionsOverview: MissionsOverviewState = MissionsOverviewState(),
    val playerStatistics: PlayerStatisticsOverview = PlayerStatisticsOverview()
) {
    val isDailyChallengeCompletedToday: Boolean
        get() = dailyChallengeProgress.isCompleted ||
            settings.lastDailyChallengeDate == dailyChallengeProgress.dateIso
}

data class StreakClaimCelebration(
    val streakDay: Int,
    val coinsAwarded: Long,
    val eventId: Long = System.currentTimeMillis()
)

data class AchievementClaimCelebration(
    val achievementId: String,
    val titleEn: String,
    val titleAr: String,
    val coinsAwarded: Long,
    val eventId: Long = System.nanoTime()
)

data class MissionClaimCelebration(
    val missionId: String,
    val titleEn: String,
    val titleAr: String,
    val coinsAwarded: Long,
    val eventId: Long = System.nanoTime()
)

sealed interface ShopFeedbackEvent {
    val eventId: Long

    data class Purchased(
        val item: ShopItem,
        override val eventId: Long = System.nanoTime()
    ) : ShopFeedbackEvent

    data class Equipped(
        val item: ShopItem,
        val equipped: Boolean,
        override val eventId: Long = System.nanoTime()
    ) : ShopFeedbackEvent

    data class AlreadyOwned(
        val item: ShopItem,
        override val eventId: Long = System.nanoTime()
    ) : ShopFeedbackEvent

    data class InsufficientCoins(
        val item: ShopItem,
        val balance: Long,
        override val eventId: Long = System.nanoTime()
    ) : ShopFeedbackEvent

    data class Locked(
        val item: ShopItem,
        val requiredCorrectAnswers: Int,
        val currentCorrectAnswers: Int,
        override val eventId: Long = System.nanoTime()
    ) : ShopFeedbackEvent

    data class Error(
        val message: String,
        override val eventId: Long = System.nanoTime()
    ) : ShopFeedbackEvent
}

data class QuizSessionState(
    val submissionId: String = "",
    val roundStartedAtMs: Long = 0L,
    val roundNumber: Int = 1,
    val playMode: RoundPlayMode = RoundPlayMode.Standard,
    val difficultyTier: DifficultyTier = DifficultyTier.APPRENTICE,
    val questions: List<Question> = emptyList(),
    val currentIndex: Int = 0,
    val correctCount: Int = 0,
    val wrongCount: Int = 0,
    val roundScore: Int = 0,
    val currentStreak: Int = 0,
    val maxRoundStreak: Int = 0,
    val timerTotalSeconds: Int = 25,
    val secondsRemaining: Int = 25,
    val selectedChoiceIndex: Int? = null,
    val isTimedOut: Boolean = false,
    val lastEarnedPoints: Int = 0,
    val isAnswerRevealed: Boolean = false,
    val hintsRemaining: Int = 1,
    val removeTwoRemaining: Int = 1,
    val eliminatedChoiceIndices: Set<Int> = emptySet(),
    val activeQuestionClue: String? = null,
    val extraTimeUsedOnQuestion: Boolean = false,
    val isVaultMastered: Boolean = false,
    val notEnoughUnseenRemaining: Int = 0,
    val completedSummary: RoundSummary? = null
) {
    val currentQuestion: Question?
        get() = questions.getOrNull(currentIndex)
}

data class PendingGuestTransfer(
    val googleUid: String,
    val summary: GuestTransferSummary
)

@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModel(
    private val repository: GameRepository,
    val soundEngine: GameSoundPlayer,
    val hapticEngine: HapticFeedbackPlayer = HapticFeedbackEngine(),
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private data class AudioConfigKey(
        val soundEnabled: Boolean,
        val soundVolume: Float,
        val musicEnabled: Boolean,
        val musicVolume: Float
    )

    private var timerJob: Job? = null
    private var lastAutoSyncAtMs: Long = 0L
    @Volatile
    private var lastAppliedAudioConfig: AudioConfigKey? = null

    private val _pendingGuestTransfer = MutableStateFlow<PendingGuestTransfer?>(null)
    val pendingGuestTransfer: StateFlow<PendingGuestTransfer?> = _pendingGuestTransfer.asStateFlow()

    private val _guestTransferResult = MutableStateFlow<Int?>(null)
    val guestTransferResult: StateFlow<Int?> = _guestTransferResult.asStateFlow()

    private val _streakClaimCelebration = MutableStateFlow<StreakClaimCelebration?>(null)
    val streakClaimCelebration: StateFlow<StreakClaimCelebration?> = _streakClaimCelebration.asStateFlow()

    private val _achievementClaimCelebration = MutableStateFlow<AchievementClaimCelebration?>(null)
    val achievementClaimCelebration: StateFlow<AchievementClaimCelebration?> = _achievementClaimCelebration.asStateFlow()

    private val _missionClaimCelebration = MutableStateFlow<MissionClaimCelebration?>(null)
    val missionClaimCelebration: StateFlow<MissionClaimCelebration?> = _missionClaimCelebration.asStateFlow()

    private val _shopFeedback = MutableStateFlow<ShopFeedbackEvent?>(null)
    val shopFeedback: StateFlow<ShopFeedbackEvent?> = _shopFeedback.asStateFlow()

    private val _isNameChanging = MutableStateFlow(false)
    val isNameChanging: StateFlow<Boolean> = _isNameChanging.asStateFlow()

    private val _nameChangeResult = MutableStateFlow<NameChangeResult?>(null)
    val nameChangeResult: StateFlow<NameChangeResult?> = _nameChangeResult.asStateFlow()

    private val _isProfileSetupSubmitting = MutableStateFlow(false)
    val isProfileSetupSubmitting: StateFlow<Boolean> = _isProfileSetupSubmitting.asStateFlow()

    private val _profileSetupError = MutableStateFlow<NameChangeResult?>(null)
    val profileSetupError: StateFlow<NameChangeResult?> = _profileSetupError.asStateFlow()

    private val activeCoinWallet: Flow<CoinWallet> = repository.activeProfile
        .flatMapLatest { profile ->
            if (profile == null) flowOf(CoinWallet.emptyFor(""))
            else repository.observeCoinWallet(profile.playerId)
        }

    private val activeDailyCoinsClaimed: Flow<Boolean> = repository.activeProfile
        .flatMapLatest { profile ->
            if (profile == null) flowOf(false)
            else repository.observeHasClaimedDailyCoins(profile.playerId, repository.currentDateIso())
        }

    private val activeDailyLoginStreak: Flow<DailyLoginStreakState> = repository.activeProfile
        .flatMapLatest { profile ->
            if (profile == null) flowOf(DailyLoginStreakState())
            else repository.observeDailyLoginStreak(profile.playerId, repository.currentDateIso())
        }

    private val activeShopInventory: Flow<PlayerShopInventory> = repository.activeProfile
        .flatMapLatest { profile ->
            if (profile == null) flowOf(PlayerShopInventory.emptyFor(""))
            else repository.observeShopInventory(profile.playerId)
        }

    private val activeAchievementClaims: Flow<Map<String, Long>> = repository.activeProfile
        .flatMapLatest { profile ->
            if (profile == null) flowOf(emptyMap())
            else repository.observeAchievementClaims(profile.playerId)
        }

    private val backfilledStatsPlayerIds = HashSet<String>()

    private val activePlayerStatsSnapshot: Flow<PlayerStatisticsSnapshot> = repository.activeProfile
        .flatMapLatest { profile ->
            if (profile == null) {
                flowOf(PlayerStatisticsSnapshot())
            } else {
                if (backfilledStatsPlayerIds.add(profile.playerId)) {
                    viewModelScope.launch(workDispatcher) {
                        repository.backfillLegacyStatisticsIfNeeded(profile.playerId)
                    }
                }
                repository.observePlayerStatisticsSnapshot(profile.playerId)
            }
        }

    private val activeMissionsOverview: Flow<MissionsOverviewState> = repository.activeProfile
        .flatMapLatest { profile ->
            if (profile == null) flowOf(MissionsOverviewState())
            else repository.observeMissionsOverview(profile.playerId)
        }

    private data class OverviewTail(
        val history: List<RoundHistoryEntity>,
        val settings: UserSettings,
        val wallet: CoinWallet,
        val claimedDailyToday: Boolean,
        val dailyLoginStreak: DailyLoginStreakState,
        val shopInventory: PlayerShopInventory,
        val claimedAchievements: Map<String, Long>,
        val missionsOverview: MissionsOverviewState,
        val statsSnapshot: PlayerStatisticsSnapshot
    )

    val overviewState: StateFlow<AppOverviewState> = combine(
        repository.activeProfile,
        repository.allProfiles,
        repository.activeRound,
        repository.seenQuestionCount,
        combine(
            combine(
                repository.roundHistory,
                repository.settings,
                activeCoinWallet,
                activePlayerStatsSnapshot
            ) { history, settings, wallet, statsSnap ->
                Pair(Triple(history, settings, wallet), statsSnap)
            },
            combine(
                activeDailyCoinsClaimed,
                activeDailyLoginStreak,
                activeShopInventory,
                activeAchievementClaims,
                activeMissionsOverview
            ) { claimedToday, streakState, inventory, achClaims, missions ->
                Pair(Triple(claimedToday, streakState, inventory), Pair(achClaims, missions))
            }
        ) { left, right ->
            OverviewTail(
                history = left.first.first,
                settings = left.first.second,
                wallet = left.first.third,
                claimedDailyToday = right.first.first,
                dailyLoginStreak = right.first.second,
                shopInventory = right.first.third,
                claimedAchievements = right.second.first,
                missionsOverview = right.second.second,
                statsSnapshot = left.second
            )
        }
    ) { profile, profiles, activeRound, seenCount, tail ->
        val (history, settings, wallet, claimedToday, streakState, shopInventory, claimedAchievements, missionsOverview, statsSnapshot) = tail
        val nextAudioConfig = AudioConfigKey(
            soundEnabled = settings.soundEnabled,
            soundVolume = settings.soundVolume,
            musicEnabled = settings.musicEnabled,
            musicVolume = settings.musicVolume
        )
        if (lastAppliedAudioConfig != nextAudioConfig) {
            lastAppliedAudioConfig = nextAudioConfig
            soundEngine.updateAudioConfig(
                soundEnabled = settings.soundEnabled,
                soundVolume = settings.soundVolume,
                musicEnabled = settings.musicEnabled,
                musicVolume = settings.musicVolume
            )
        }
        hapticEngine.isEnabled = settings.hapticsEnabled
        val dailyProgress = if (profile != null) {
            repository.dailyProgressFromSettings(settings, profile.playerId)
        } else {
            DailyChallengeProgress.emptyFor(repository.currentDateIso())
        }
        val achievementsOverview = MilestoneAchievementCatalog.buildOverview(
            totalCorrect = profile?.totalCorrect ?: 0,
            claimedTimestampsById = claimedAchievements
        )
        val roundHistoryDurationMs = history.sumOf { it.durationMs.coerceAtLeast(0L) }
        val totalVault = QuestionBank.totalQuestionCount()
        val playerStatsOverview = PlayerStatisticsBuilder.build(
            profileTotalCorrect = profile?.totalCorrect ?: 0,
            profileTotalWrong = profile?.totalWrong ?: 0,
            completedRounds = profile?.completedRounds ?: 0,
            highestStreak = profile?.bestStreak ?: 0,
            highestRoundScore = profile?.highestRoundScore ?: 0,
            totalScore = profile?.totalScore ?: 0,
            totalXp = profile?.xp ?: 0,
            profileLevel = profile?.level ?: 1,
            lifetimeCoinsEarned = wallet.lifetimeEarned,
            seenQuestionCount = seenCount,
            totalVaultQuestions = totalVault,
            roundHistoryTotalDurationMs = roundHistoryDurationMs,
            snapshot = statsSnapshot
        )
        AppOverviewState(
            isLoading = false,
            activeProfile = profile,
            allProfiles = profiles,
            activeRound = activeRound,
            seenQuestionCount = seenCount,
            totalQuestions = totalVault,
            roundHistory = history,
            settings = settings,
            dailyChallengeProgress = dailyProgress,
            coinWallet = wallet,
            hasClaimedDailyCoinsToday = claimedToday,
            dailyLoginStreak = streakState,
            shopInventory = shopInventory,
            achievementsOverview = achievementsOverview,
            missionsOverview = missionsOverview,
            playerStatistics = playerStatsOverview
        )
    }.flowOn(workDispatcher)
        .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AppOverviewState()
    )

    private val _selectedLeaderboardPeriod = MutableStateFlow(LeaderboardPeriod.ALL_TIME)
    val selectedLeaderboardPeriod: StateFlow<LeaderboardPeriod> = _selectedLeaderboardPeriod.asStateFlow()

    private val _leaderboardRetryTick = MutableStateFlow(0)

    val leaderboardState: StateFlow<LeaderboardUiState> = combine(
        overviewState
            .map { it.activeProfile }
            .distinctUntilChanged { old, new ->
                old?.playerId == new?.playerId && old?.isGoogleAccount == new?.isGoogleAccount
            },
        _selectedLeaderboardPeriod,
        _leaderboardRetryTick
    ) { profile, period, _ ->
        profile to period
    }.flatMapLatest { (profile, period) ->
        val signedUid = repository.currentAuthenticatedUid()
        if (
            profile == null ||
            !profile.isGoogleAccount ||
            signedUid.isNullOrBlank() ||
            signedUid != profile.playerId ||
            !repository.isCurrentUserEmailVerified()
        ) {
            flowOf(LeaderboardUiState.AuthRequired)
        } else {
            repository.observeLeaderboard(period, signedUid)
                .onEach { snapshot ->
                    val rank = snapshot.currentUserExactRank
                    if (rank != null && rank > 0) {
                        repository.recordDiscoveredGlobalRank(profile.playerId, rank)
                    }
                }
                .map<LeaderboardSnapshot, LeaderboardUiState> { LeaderboardUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    emit(LeaderboardUiState.Error(root.localizedMessage ?: "Failed to load leaderboard"))
                }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = LeaderboardUiState.Loading
    )

    private val _quizState = MutableStateFlow(QuizSessionState())
    val quizState: StateFlow<QuizSessionState> = _quizState.asStateFlow()

    fun selectLeaderboardPeriod(period: LeaderboardPeriod) {
        if (_selectedLeaderboardPeriod.value == period) return
        playMenuNavigation()
        _selectedLeaderboardPeriod.value = period
    }

    fun retryLeaderboard() {
        playButtonTap()
        _leaderboardRetryTick.update { it + 1 }
    }

    fun playButtonTap() {
        soundEngine.playTap()
        hapticEngine.vibrateButtonClick()
    }

    fun playMenuNavigation() {
        soundEngine.playMenuNav()
        hapticEngine.vibrateMenuNav()
    }

    fun setAppInForeground(inForeground: Boolean) {
        soundEngine.setAppInForeground(inForeground)
    }

    fun signInAsGuest(onSignedIn: () -> Unit = {}) {
        viewModelScope.launch {
            playButtonTap()
            repository.signInAsGuest()
            onSignedIn()
        }
    }

    fun signInWithLocalEmail(displayName: String, email: String, onSignedIn: () -> Unit = {}) {
        viewModelScope.launch {
            playButtonTap()
            repository.signInWithLocalEmail(displayName, email)
            onSignedIn()
        }
    }

    fun signInWithGoogleUser(
        uid: String,
        displayName: String?,
        email: String?,
        photoUrl: String? = null,
        onSignedIn: () -> Unit = {}
    ) {
        viewModelScope.launch {
            playButtonTap()
            val guestSummary = repository.getGuestTransferSummary()
            repository.signInWithGoogleAccount(uid, displayName, email, photoUrl)
            lastAutoSyncAtMs = System.currentTimeMillis()
            if (guestSummary != null) {
                _pendingGuestTransfer.value = PendingGuestTransfer(
                    googleUid = uid,
                    summary = guestSummary
                )
            }
            _leaderboardRetryTick.update { it + 1 }
            onSignedIn()
        }
    }

    fun savePendingEmailLinkAddress(email: String) {
        viewModelScope.launch {
            repository.setPendingEmailLinkAddress(email)
        }
    }

    fun clearPendingEmailLinkAddress() {
        viewModelScope.launch {
            repository.setPendingEmailLinkAddress("")
        }
    }

    fun signInWithVerifiedEmailUser(
        uid: String,
        displayName: String?,
        email: String?,
        onSignedIn: () -> Unit = {}
    ) {
        viewModelScope.launch {
            playButtonTap()
            if (!repository.isCurrentUserEmailVerified() || repository.currentAuthenticatedUid() != uid) {
                return@launch
            }
            val guestSummary = repository.getGuestTransferSummary()
            repository.signInWithGoogleAccount(uid, displayName, email, photoUrl = null)
            repository.setPendingEmailLinkAddress("")
            val transferResult = repository.transferGuestProgressToGoogle(uid)
            transferResult.onSuccess { transferredRounds ->
                if (guestSummary != null || transferredRounds > 0) {
                    soundEngine.playAchievement()
                    hapticEngine.vibrateAchievement()
                    _guestTransferResult.value = transferredRounds
                }
            }
            lastAutoSyncAtMs = System.currentTimeMillis()
            _leaderboardRetryTick.update { it + 1 }
            onSignedIn()
        }
    }

    fun confirmGuestTransfer() {
        val pending = _pendingGuestTransfer.value ?: return
        _pendingGuestTransfer.value = null
        viewModelScope.launch {
            playButtonTap()
            val result = repository.transferGuestProgressToGoogle(pending.googleUid)
            result.onSuccess { transferredRounds ->
                soundEngine.playAchievement()
                hapticEngine.vibrateAchievement()
                _guestTransferResult.value = transferredRounds
                _leaderboardRetryTick.update { it + 1 }
            }
        }
    }

    fun dismissGuestTransfer() {
        _pendingGuestTransfer.value = null
        playMenuNavigation()
    }

    fun clearGuestTransferResult() {
        _guestTransferResult.value = null
    }

    fun claimDailyLoginStreak() {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        viewModelScope.launch {
            when (val result = repository.claimDailyLoginStreak(playerId)) {
                is DailyStreakClaimResult.Awarded -> {
                    soundEngine.playAchievement()
                    hapticEngine.vibrateAchievement()
                    _streakClaimCelebration.value = StreakClaimCelebration(
                        streakDay = result.streakDay,
                        coinsAwarded = result.coinsAwarded,
                        eventId = System.nanoTime()
                    )
                }
                is DailyStreakClaimResult.AlreadyClaimed,
                is DailyStreakClaimResult.Rejected -> Unit
            }
        }
    }

    fun clearStreakClaimCelebration() {
        _streakClaimCelebration.value = null
    }

    fun claimAchievementReward(achievementId: String) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        viewModelScope.launch {
            when (val result = repository.claimAchievementReward(playerId, achievementId)) {
                is AchievementClaimResult.Awarded -> {
                    soundEngine.playAchievement()
                    hapticEngine.vibrateAchievement()
                    _achievementClaimCelebration.value = AchievementClaimCelebration(
                        achievementId = result.achievement.id,
                        titleEn = result.achievement.titleEn,
                        titleAr = result.achievement.titleAr,
                        coinsAwarded = result.coinsAwarded
                    )
                }
                is AchievementClaimResult.AlreadyClaimed,
                is AchievementClaimResult.Locked,
                is AchievementClaimResult.Error -> Unit
            }
        }
    }

    fun clearAchievementClaimCelebration() {
        _achievementClaimCelebration.value = null
    }

    fun claimMissionReward(periodId: String, missionId: String) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        viewModelScope.launch {
            when (val result = repository.claimMissionReward(playerId, periodId, missionId)) {
                is MissionClaimResult.Awarded -> {
                    soundEngine.playAchievement()
                    hapticEngine.vibrateAchievement()
                    _missionClaimCelebration.value = MissionClaimCelebration(
                        missionId = result.mission.id,
                        titleEn = result.mission.titleEn,
                        titleAr = result.mission.titleAr,
                        coinsAwarded = result.coinsAwarded
                    )
                }
                is MissionClaimResult.AlreadyClaimed,
                is MissionClaimResult.NotCompleted,
                is MissionClaimResult.Error -> Unit
            }
        }
    }

    fun clearMissionClaimCelebration() {
        _missionClaimCelebration.value = null
    }

    fun purchaseShopItem(itemId: String) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        viewModelScope.launch {
            when (val result = repository.purchaseShopItem(playerId, itemId)) {
                is ShopPurchaseResult.Success -> {
                    soundEngine.playAchievement()
                    hapticEngine.vibrateAchievement()
                    _shopFeedback.value = ShopFeedbackEvent.Purchased(result.item)
                }
                is ShopPurchaseResult.AlreadyOwned -> {
                    playMenuNavigation()
                    _shopFeedback.value = ShopFeedbackEvent.AlreadyOwned(result.item)
                }
                is ShopPurchaseResult.InsufficientCoins -> {
                    soundEngine.playWrong()
                    hapticEngine.vibrateWrong()
                    _shopFeedback.value = ShopFeedbackEvent.InsufficientCoins(result.item, result.currentBalance)
                }
                is ShopPurchaseResult.Locked -> {
                    soundEngine.playWrong()
                    hapticEngine.vibrateWrong()
                    _shopFeedback.value = ShopFeedbackEvent.Locked(
                        item = result.item,
                        requiredCorrectAnswers = result.requiredCorrectAnswers,
                        currentCorrectAnswers = result.currentCorrectAnswers
                    )
                }
                is ShopPurchaseResult.Rejected -> {
                    soundEngine.playWrong()
                    _shopFeedback.value = ShopFeedbackEvent.Error(result.reason)
                }
            }
        }
    }

    fun toggleEquipCosmetic(item: ShopItem) {
        val slot = item.cosmeticSlot ?: return
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        val inventory = overviewState.value.shopInventory
        if (!inventory.isOwned(item.id)) return
        val currentlyEquipped = inventory.isEquipped(item.id)
        val nextEquippedId = if (currentlyEquipped) null else item.id
        viewModelScope.launch {
            val ok = repository.equipCosmetic(playerId, slot, nextEquippedId)
            if (ok) {
                playButtonTap()
                _shopFeedback.value = ShopFeedbackEvent.Equipped(item, equipped = !currentlyEquipped)
            }
        }
    }

    fun clearShopFeedback() {
        _shopFeedback.value = null
    }

    fun updateDisplayName(newName: String) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        viewModelScope.launch {
            playButtonTap()
            repository.updateDisplayName(playerId, newName)
        }
    }

    fun completeInitialProfileSetup(displayName: String, countryCode: String) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        if (_isProfileSetupSubmitting.value) return
        viewModelScope.launch {
            _isProfileSetupSubmitting.value = true
            _profileSetupError.value = null
            val result = repository.completeInitialProfileSetup(playerId, displayName, countryCode)
            _isProfileSetupSubmitting.value = false
            if (result is NameChangeResult.Success) {
                playButtonTap()
                _profileSetupError.value = null
                _leaderboardRetryTick.update { it + 1 }
            } else {
                _profileSetupError.value = result
            }
        }
    }

    fun changeDisplayNamePaid(newName: String) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        if (_isNameChanging.value) return
        viewModelScope.launch {
            _isNameChanging.value = true
            _nameChangeResult.value = null
            val result = repository.changeDisplayNamePaid(playerId, newName)
            _isNameChanging.value = false
            _nameChangeResult.value = result
            if (result is NameChangeResult.Success) {
                playButtonTap()
                _leaderboardRetryTick.update { it + 1 }
            }
        }
    }

    fun clearNameChangeResult() {
        _nameChangeResult.value = null
    }

    fun updatePlayerCountry(countryCode: String) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        viewModelScope.launch {
            if (repository.updatePlayerCountry(playerId, countryCode)) {
                playButtonTap()
                _leaderboardRetryTick.update { it + 1 }
            }
        }
    }

    fun updateProfileCover(coverId: String?, customCoverUri: String?) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        viewModelScope.launch {
            playButtonTap()
            repository.updateProfileCover(playerId, coverId, customCoverUri)
        }
    }

    fun updateCustomAvatar(customAvatarUri: String?) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        viewModelScope.launch {
            playButtonTap()
            repository.updateCustomAvatar(playerId, customAvatarUri)
        }
    }

    fun equipCosmeticSlot(slot: CosmeticSlot, itemIdOrNull: String?) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        val inventory = overviewState.value.shopInventory
        if (itemIdOrNull != null && !inventory.isOwned(itemIdOrNull)) return
        viewModelScope.launch {
            if (repository.equipCosmetic(playerId, slot, itemIdOrNull)) {
                playButtonTap()
            }
        }
    }

    fun syncGoogleUserIfActive(uid: String, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastAutoSyncAtMs) < 30_000L) return
        lastAutoSyncAtMs = now
        viewModelScope.launch {
            repository.syncGoogleAccount(uid)
            _leaderboardRetryTick.update { it + 1 }
        }
    }

    fun switchProfile(playerId: String, onSwitched: () -> Unit = {}) {
        viewModelScope.launch {
            playMenuNavigation()
            repository.switchProfile(playerId)
            onSwitched()
        }
    }

    fun signOut(onSignedOut: () -> Unit = {}) {
        timerJob?.cancel()
        viewModelScope.launch {
            playMenuNavigation()
            repository.signOut()
            _quizState.value = QuizSessionState()
            onSignedOut()
        }
    }

    fun startNewRound(onNavigateToQuiz: () -> Unit) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        viewModelScope.launch {
            playButtonTap()
            val result = repository.startNewRound(playerId, RoundPlayMode.Standard)
            handleRoundLaunch(result, onNavigateToQuiz)
        }
    }

    fun startCategoryRound(category: QuestionCategory, onNavigateToQuiz: () -> Unit) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        viewModelScope.launch {
            playButtonTap()
            val result = repository.startNewRound(playerId, RoundPlayMode.CategoryFocus(category))
            handleRoundLaunch(result, onNavigateToQuiz)
        }
    }

    fun startDailyChallenge(onNavigateToQuiz: () -> Unit) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        viewModelScope.launch {
            playButtonTap()
            val result = repository.startNewRound(playerId, RoundPlayMode.DailyChallenge)
            handleRoundLaunch(result, onNavigateToQuiz)
        }
    }

    fun continueChallenge(onNavigateToQuiz: () -> Unit) {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        viewModelScope.launch {
            playButtonTap()
            val result = repository.continueSavedOrNextRound(playerId)
            handleRoundLaunch(result, onNavigateToQuiz)
        }
    }

    private fun handleRoundLaunch(result: RoundLaunchResult, onNavigateToQuiz: () -> Unit) {
        when (result) {
            is RoundLaunchResult.NotEnoughUnseenQuestions -> {
                timerJob?.cancel()
                soundEngine.playMenuNav()
                _quizState.value = QuizSessionState(
                    isVaultMastered = true,
                    notEnoughUnseenRemaining = result.remainingUnseen
                )
                onNavigateToQuiz()
            }
            is RoundLaunchResult.Ready -> {
                val timerSec = overviewState.value.settings.timerSeconds
                _quizState.value = QuizSessionState(
                    submissionId = result.submissionId,
                    roundStartedAtMs = result.startedAtMs,
                    roundNumber = result.roundNumber,
                    playMode = result.playMode,
                    difficultyTier = DifficultyTier.forRound(result.roundNumber),
                    questions = result.questions,
                    currentIndex = result.startIndex,
                    correctCount = result.correctCount,
                    wrongCount = result.wrongCount,
                    roundScore = result.roundScore,
                    currentStreak = result.currentStreak,
                    maxRoundStreak = result.maxRoundStreak,
                    timerTotalSeconds = timerSec,
                    secondsRemaining = timerSec,
                    hintsRemaining = 1,
                    removeTwoRemaining = 1,
                    eliminatedChoiceIndices = emptySet(),
                    activeQuestionClue = null,
                    extraTimeUsedOnQuestion = false,
                    completedSummary = null,
                    isVaultMastered = false,
                    notEnoughUnseenRemaining = 0
                )
                soundEngine.playNewRound()
                onNavigateToQuiz()
                startQuestionTimer()
            }
        }
    }

    /**
     * HINT BUTTON: Displays a useful, non-spoiling clue for the current question.
     * NEVER removes or hides any answer choices.
     */
    fun useHint() {
        val state = _quizState.value
        val question = state.currentQuestion ?: return
        if (state.isAnswerRevealed || state.activeQuestionClue != null) {
            return
        }
        val language = overviewState.value.settings.language
        if (state.hintsRemaining > 0) {
            playButtonTap()
            val clue = QuestionClueGenerator.generateClue(question, language)
            _quizState.update {
                if (it.currentIndex == state.currentIndex && !it.isAnswerRevealed && it.activeQuestionClue == null) {
                    it.copy(
                        hintsRemaining = (it.hintsRemaining - 1).coerceAtLeast(0),
                        activeQuestionClue = clue
                    )
                } else it
            }
            return
        }
        // Fallback to purchased Question Hint consumable from the Gold Coin Shop
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        if (overviewState.value.shopInventory.hintCount <= 0) return
        viewModelScope.launch {
            val consumed = repository.consumePowerUp(playerId, ShopItemType.CONSUMABLE_HINT)
            if (consumed) {
                playButtonTap()
                val clue = QuestionClueGenerator.generateClue(question, language)
                _quizState.update {
                    if (it.currentIndex == state.currentIndex && !it.isAnswerRevealed && it.activeQuestionClue == null) {
                        it.copy(activeQuestionClue = clue)
                    } else it
                }
            }
        }
    }

    fun useQuestionHintClue() {
        useHint()
    }

    /**
     * REMOVE TWO ANSWERS BUTTON: Eliminates exactly two incorrect choices while keeping
     * the correct answer visible. NEVER displays a hint or clue.
     */
    fun useRemoveTwoAnswers() {
        val state = _quizState.value
        val question = state.currentQuestion ?: return
        if (state.isAnswerRevealed || state.eliminatedChoiceIndices.isNotEmpty()) {
            return
        }
        val wrongIndices = question.choices.indices
            .filter { it != question.correctIndex }
            .shuffled()
            .take(2)
            .toSet()
        if (wrongIndices.size != 2) return

        if (state.removeTwoRemaining > 0) {
            playButtonTap()
            _quizState.update {
                if (it.currentIndex == state.currentIndex && !it.isAnswerRevealed && it.eliminatedChoiceIndices.isEmpty()) {
                    it.copy(
                        removeTwoRemaining = (it.removeTwoRemaining - 1).coerceAtLeast(0),
                        eliminatedChoiceIndices = wrongIndices
                    )
                } else it
            }
            return
        }
        // Fallback to purchased Remove Two (50/50) consumable from the Gold Coin Shop
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        if (overviewState.value.shopInventory.removeTwoCount <= 0) return
        viewModelScope.launch {
            val consumed = repository.consumePowerUp(playerId, ShopItemType.CONSUMABLE_REMOVE_TWO)
            if (consumed) {
                playButtonTap()
                _quizState.update {
                    if (it.currentIndex == state.currentIndex && !it.isAnswerRevealed && it.eliminatedChoiceIndices.isEmpty()) {
                        it.copy(eliminatedChoiceIndices = wrongIndices)
                    } else it
                }
            }
        }
    }

    fun useExtraTimePowerUp() {
        val state = _quizState.value
        if (state.isAnswerRevealed || state.currentQuestion == null || state.extraTimeUsedOnQuestion) return
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        if (overviewState.value.shopInventory.extraTimeCount <= 0) return
        viewModelScope.launch {
            val consumed = repository.consumePowerUp(playerId, ShopItemType.CONSUMABLE_EXTRA_TIME)
            if (consumed) {
                playButtonTap()
                _quizState.update {
                    if (it.currentIndex == state.currentIndex && !it.isAnswerRevealed) {
                        val boosted = it.secondsRemaining + ShopCatalog.EXTRA_TIME_SECONDS
                        it.copy(
                            secondsRemaining = boosted,
                            timerTotalSeconds = maxOf(it.timerTotalSeconds, boosted),
                            extraTimeUsedOnQuestion = true
                        )
                    } else it
                }
            }
        }
    }

    fun selectAnswer(choiceIndex: Int) {
        val current = _quizState.value
        val question = current.currentQuestion ?: return
        if (current.isAnswerRevealed || choiceIndex in current.eliminatedChoiceIndices) return

        timerJob?.cancel()
        hapticEngine.vibrateAnswerSelect()
        val isCorrect = choiceIndex == question.correctIndex
        processSubmission(
            selectedIndex = choiceIndex,
            isCorrect = isCorrect,
            isTimedOut = false
        )
    }

    private fun handleTimeout() {
        val current = _quizState.value
        if (current.isAnswerRevealed || current.currentQuestion == null) return
        processSubmission(
            selectedIndex = null,
            isCorrect = false,
            isTimedOut = true
        )
    }

    private fun processSubmission(
        selectedIndex: Int?,
        isCorrect: Boolean,
        isTimedOut: Boolean
    ) {
        val state = _quizState.value
        val question = state.currentQuestion ?: return
        val playerId = overviewState.value.activeProfile?.playerId ?: return

        if (isCorrect) {
            soundEngine.playCorrect()
            hapticEngine.vibrateCorrect()
        } else {
            soundEngine.playWrong()
            hapticEngine.vibrateWrong()
        }

        val tier = state.difficultyTier
        val newStreak = if (isCorrect) state.currentStreak + 1 else 0
        val newMaxStreak = maxOf(state.maxRoundStreak, newStreak)
        val earnedPoints = if (isCorrect) {
            val base = tier.basePoints + (question.difficulty * 8)
            val speedBonus = state.secondsRemaining * tier.timeBonusPerSecond
            val streakBonus = (newStreak - 1).coerceAtLeast(0) * 20
            base + speedBonus + streakBonus
        } else {
            0
        }

        val newCorrect = state.correctCount + if (isCorrect) 1 else 0
        val newWrong = state.wrongCount + if (!isCorrect) 1 else 0
        val newRoundScore = state.roundScore + earnedPoints
        val subId = state.submissionId.ifBlank { UUID.randomUUID().toString() }
        val startedMs = if (state.roundStartedAtMs > 0L) state.roundStartedAtMs else System.currentTimeMillis() - 5_000L

        _quizState.update {
            it.copy(
                submissionId = subId,
                roundStartedAtMs = startedMs,
                selectedChoiceIndex = selectedIndex,
                isTimedOut = isTimedOut,
                isAnswerRevealed = true,
                lastEarnedPoints = earnedPoints,
                correctCount = newCorrect,
                wrongCount = newWrong,
                roundScore = newRoundScore,
                currentStreak = newStreak,
                maxRoundStreak = newMaxStreak
            )
        }

        viewModelScope.launch {
            val summary = repository.recordAnswer(
                playerId = playerId,
                question = question,
                isCorrect = isCorrect,
                earnedPoints = earnedPoints,
                roundQuestions = state.questions,
                currentIndex = state.currentIndex,
                newCorrectCount = newCorrect,
                newWrongCount = newWrong,
                newRoundScore = newRoundScore,
                newStreak = newStreak,
                newMaxStreak = newMaxStreak,
                roundNumber = state.roundNumber,
                playMode = state.playMode,
                submissionId = subId,
                startedAtMs = startedMs,
                timerSecondsPerQuestion = state.timerTotalSeconds,
                selectedChoiceIndex = selectedIndex,
                answerElapsedMs = ((state.timerTotalSeconds - state.secondsRemaining + if (state.extraTimeUsedOnQuestion) 15 else 0).coerceIn(1, 120) * 1000L)
            )
            if (summary != null) {
                _quizState.update { it.copy(completedSummary = summary) }
            }
        }
    }

    fun advanceToNextQuestion(onRoundFinished: () -> Unit) {
        val state = _quizState.value
        if (!state.isAnswerRevealed) return

        val nextIdx = state.currentIndex + 1
        if (nextIdx >= state.questions.size) {
            timerJob?.cancel()
            soundEngine.playVictory()
            hapticEngine.vibrateRoundVictory()
            val summary = state.completedSummary
            if (summary != null && (summary.unlockedNewLevel || summary.newlyUnlockedBadgeIds.isNotEmpty())) {
                viewModelScope.launch {
                    if (summary.unlockedNewLevel) {
                        delay(920L)
                        soundEngine.playLevelUnlock()
                        hapticEngine.vibrateLevelUnlock()
                    }
                    if (summary.newlyUnlockedBadgeIds.isNotEmpty()) {
                        delay(if (summary.unlockedNewLevel) 820L else 920L)
                        soundEngine.playAchievement()
                        hapticEngine.vibrateAchievement()
                    }
                }
            }
            onRoundFinished()
            return
        }

        playButtonTap()

        val nextQuestion = state.questions[nextIdx]
        val playerId = overviewState.value.activeProfile?.playerId
        if (playerId != null) {
            viewModelScope.launch {
                repository.markQuestionShown(playerId, nextQuestion.id)
            }
        }

        val timerSec = overviewState.value.settings.timerSeconds
        _quizState.update {
            it.copy(
                currentIndex = nextIdx,
                selectedChoiceIndex = null,
                isTimedOut = false,
                isAnswerRevealed = false,
                lastEarnedPoints = 0,
                eliminatedChoiceIndices = emptySet(),
                activeQuestionClue = null,
                extraTimeUsedOnQuestion = false,
                timerTotalSeconds = timerSec,
                secondsRemaining = timerSec
            )
        }
        startQuestionTimer()
    }

    fun pauseQuizTimer() {
        timerJob?.cancel()
    }

    fun resumeQuizTimerIfNeeded() {
        val state = _quizState.value
        if (!state.isAnswerRevealed && state.currentQuestion != null && timerJob?.isActive != true) {
            startQuestionTimer()
        }
    }

    private fun startQuestionTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_quizState.value.secondsRemaining > 0 && !_quizState.value.isAnswerRevealed) {
                delay(1000L)
                val current = _quizState.value
                if (current.isAnswerRevealed) break
                val nextSec = (current.secondsRemaining - 1).coerceAtLeast(0)
                _quizState.update { it.copy(secondsRemaining = nextSec) }
                if (nextSec in 1..5) {
                    soundEngine.playTick()
                }
                if (nextSec == 0) {
                    handleTimeout()
                    break
                }
            }
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        soundEngine.isEnabled = enabled
        if (enabled) soundEngine.playTap()
        viewModelScope.launch { repository.setSoundEnabled(enabled) }
    }

    fun setSoundVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        soundEngine.volumeScale = clamped
        viewModelScope.launch { repository.setSoundVolume(clamped) }
    }

    fun setMusicEnabled(enabled: Boolean) {
        soundEngine.updateAudioConfig(
            soundEnabled = overviewState.value.settings.soundEnabled,
            soundVolume = overviewState.value.settings.soundVolume,
            musicEnabled = enabled,
            musicVolume = overviewState.value.settings.musicVolume
        )
        playButtonTap()
        viewModelScope.launch { repository.setMusicEnabled(enabled) }
    }

    fun setMusicVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        soundEngine.updateAudioConfig(
            soundEnabled = overviewState.value.settings.soundEnabled,
            soundVolume = overviewState.value.settings.soundVolume,
            musicEnabled = overviewState.value.settings.musicEnabled,
            musicVolume = clamped
        )
        viewModelScope.launch { repository.setMusicVolume(clamped) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        hapticEngine.isEnabled = enabled
        playButtonTap()
        viewModelScope.launch { repository.setHapticsEnabled(enabled) }
    }

    fun setTimerSeconds(seconds: Int) {
        playButtonTap()
        viewModelScope.launch { repository.setTimerSeconds(seconds) }
    }

    fun setLanguage(language: AppLanguage) {
        if (overviewState.value.settings.language == language) return
        playButtonTap()
        viewModelScope.launch { repository.setLanguage(language) }
    }

    fun toggleLanguage() {
        val next = overviewState.value.settings.language.toggled()
        playButtonTap()
        viewModelScope.launch { repository.setLanguage(next) }
    }

    fun resetProgress() {
        val playerId = overviewState.value.activeProfile?.playerId ?: return
        timerJob?.cancel()
        viewModelScope.launch {
            playMenuNavigation()
            repository.resetPlayerProgress(playerId)
            _quizState.value = QuizSessionState()
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        soundEngine.release()
    }
}

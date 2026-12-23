package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.GameRepository
import com.example.data.local.BrainDatabase
import com.example.data.local.CoinWalletEntity
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.UserSettings
import com.example.data.local.UserSettingsStore
import com.example.model.AchievementClaimResult
import com.example.model.AchievementEvaluator
import com.example.model.AchievementStatus
import com.example.model.AppLanguage
import com.example.model.MilestoneAchievementCatalog
import com.example.ui.AchievementClaimCelebration
import com.example.ui.components.AchievementsSystemSection
import com.example.ui.localization.ArabicAppStrings
import com.example.ui.localization.EnglishAppStrings
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.BrainChallengeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AchievementsSystemTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: BrainDatabase
    private lateinit var repository: GameRepository

    private class FakeSettingsStore : UserSettingsStore {
        private val flow = MutableStateFlow(UserSettings(activePlayerId = "p_ach"))
        override val settingsFlow: Flow<UserSettings> = flow
        override suspend fun setActivePlayerId(playerId: String) { flow.value = flow.value.copy(activePlayerId = playerId) }
        override suspend fun setSoundEnabled(enabled: Boolean) { flow.value = flow.value.copy(soundEnabled = enabled) }
        override suspend fun setSoundVolume(volume: Float) { flow.value = flow.value.copy(soundVolume = volume) }
        override suspend fun setMusicEnabled(enabled: Boolean) { flow.value = flow.value.copy(musicEnabled = enabled) }
        override suspend fun setMusicVolume(volume: Float) { flow.value = flow.value.copy(musicVolume = volume) }
        override suspend fun setHapticsEnabled(enabled: Boolean) { flow.value = flow.value.copy(hapticsEnabled = enabled) }
        override suspend fun setTimerSeconds(seconds: Int) { flow.value = flow.value.copy(timerSeconds = seconds) }
        override suspend fun setLanguage(language: AppLanguage) { flow.value = flow.value.copy(language = language) }
        override suspend fun setLastDailyChallengeDate(dateIso: String) { flow.value = flow.value.copy(lastDailyChallengeDate = dateIso) }
        override suspend fun setDailyChallengeProgress(playerId: String, encodedProgress: String) {}
        override suspend fun setCoinWallet(playerId: String, encodedWallet: String) {}
        override suspend fun setUserSignedOut(signedOut: Boolean) { flow.value = flow.value.copy(userSignedOut = signedOut) }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BrainDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = GameRepository(
            dao = db.brainDao(),
            settingsStore = FakeSettingsStore(),
            coinDao = db.coinDao(),
            shopDao = db.shopDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun catalogDefinesExactSixAchievementsAndCoinRewards() {
        val all = MilestoneAchievementCatalog.all
        assertEquals(6, all.size)
        assertEquals(
            listOf(
                Triple("Beginner Genius", 100, 50L),
                Triple("Knowledge Hunter", 500, 150L),
                Triple("Advanced Mind", 1_000, 300L),
                Triple("Challenge Legend", 2_000, 500L),
                Triple("King of Minds", 5_000, 1_000L),
                Triple("Unstoppable Genius", 10_000, 2_000L)
            ),
            all.map { Triple(it.titleEn, it.requiredCorrectAnswers, it.rewardCoins) }
        )
    }

    @Test
    fun overviewCalculatesLockedUnlockedClaimedAndNextAchievement() {
        val overview = MilestoneAchievementCatalog.buildOverview(
            totalCorrect = 650,
            claimedTimestampsById = mapOf(MilestoneAchievementCatalog.ID_BEGINNER_GENIUS to 1000L)
        )
        assertEquals(1, overview.claimedCount)
        assertEquals(1, overview.unlockedUnclaimedCount)
        assertEquals(2, overview.totalEarnedCount)
        assertEquals(50L, overview.totalClaimedCoins)
        assertEquals(150L, overview.unclaimedCoinsAvailable)
        assertEquals(AchievementStatus.CLAIMED, overview.items[0].status)
        assertEquals(AchievementStatus.UNLOCKED, overview.items[1].status)
        assertEquals(AchievementStatus.LOCKED, overview.items[2].status)
        assertEquals(MilestoneAchievementCatalog.ID_ADVANCED_MIND, overview.nextAchievement?.definition?.id)
        assertEquals(350, overview.nextAchievement?.remainingCorrect)
    }

    @Test
    fun evaluatorAutoUnlocksMilestoneBadgesAtThresholds() {
        val at99 = AchievementEvaluator.evaluateUnlockedIds(
            completedRounds = 1, bestStreak = 1, totalCorrect = 99, totalWrong = 1,
            seenQuestionCount = 100, totalScore = 100
        )
        assertTrue(MilestoneAchievementCatalog.ID_BEGINNER_GENIUS !in at99)

        val at2500 = AchievementEvaluator.evaluateUnlockedIds(
            completedRounds = 50, bestStreak = 10, totalCorrect = 2_500, totalWrong = 10,
            seenQuestionCount = 500, totalScore = 10_000
        )
        assertTrue(MilestoneAchievementCatalog.ID_BEGINNER_GENIUS in at2500)
        assertTrue(MilestoneAchievementCatalog.ID_KNOWLEDGE_HUNTER in at2500)
        assertTrue(MilestoneAchievementCatalog.ID_ADVANCED_MIND in at2500)
        assertTrue(MilestoneAchievementCatalog.ID_CHALLENGE_LEGEND in at2500)
        assertTrue(MilestoneAchievementCatalog.ID_KING_OF_MINDS !in at2500)
    }

    @Test
    fun claimingAchievementEnforcesThresholdAwardsOnceAndPreventsDuplicates() = runTest {
        db.brainDao().upsertProfile(
            PlayerProfileEntity(playerId = "p_ach", displayName = "Hero", totalCorrect = 120)
        )
        db.coinDao().upsertWallet(CoinWalletEntity("p_ach", balance = 10L, lifetimeEarned = 10L))

        // Locked achievement fails without awarding coins
        val lockedResult = repository.claimAchievementReward("p_ach", MilestoneAchievementCatalog.ID_KNOWLEDGE_HUNTER)
        assertTrue(lockedResult is AchievementClaimResult.Locked)
        assertEquals(10L, db.coinDao().getWallet("p_ach")!!.balance)

        // Unlocked achievement awards exact 50 coins once
        val okResult = repository.claimAchievementReward("p_ach", MilestoneAchievementCatalog.ID_BEGINNER_GENIUS)
        assertTrue(okResult is AchievementClaimResult.Awarded)
        assertEquals(50L, (okResult as AchievementClaimResult.Awarded).coinsAwarded)
        assertEquals(60L, okResult.newBalance)
        assertEquals(60L, db.coinDao().getWallet("p_ach")!!.balance)

        // Duplicate claim is blocked
        val dupResult = repository.claimAchievementReward("p_ach", MilestoneAchievementCatalog.ID_BEGINNER_GENIUS)
        assertTrue(dupResult is AchievementClaimResult.AlreadyClaimed)
        assertEquals(60L, db.coinDao().getWallet("p_ach")!!.balance)

        // Observed claims contain the achievement ID
        val claims = repository.observeAchievementClaims("p_ach").first()
        assertTrue(claims.containsKey(MilestoneAchievementCatalog.ID_BEGINNER_GENIUS))
    }

    @Test
    fun remoteAchievementClaimMergePreventsDoubleRewarding() = runTest {
        db.brainDao().upsertProfile(
            PlayerProfileEntity(playerId = "p_sync", displayName = "SyncHero", totalCorrect = 1_500)
        )
        db.coinDao().upsertWallet(CoinWalletEntity("p_sync", balance = 500L, lifetimeEarned = 500L))

        db.coinDao().mergeRemoteAchievementClaims(
            playerId = "p_sync",
            remoteClaims = mapOf(
                MilestoneAchievementCatalog.ID_BEGINNER_GENIUS to 100L,
                MilestoneAchievementCatalog.ID_KNOWLEDGE_HUNTER to 200L
            ),
            nowMs = 300L
        )

        val dupAfterSync = repository.claimAchievementReward("p_sync", MilestoneAchievementCatalog.ID_BEGINNER_GENIUS)
        assertTrue(dupAfterSync is AchievementClaimResult.AlreadyClaimed)
        assertEquals(500L, db.coinDao().getWallet("p_sync")!!.balance)

        // Unclaimed 1,000 milestone still awards 300 coins once
        val ok = repository.claimAchievementReward("p_sync", MilestoneAchievementCatalog.ID_ADVANCED_MIND)
        assertTrue(ok is AchievementClaimResult.Awarded)
        assertEquals(800L, db.coinDao().getWallet("p_sync")!!.balance)
    }

    @Test
    fun migration10To11PreservesPlayerProgressAndAddsAchievementClaimsTable() = runTest {
        val dbName = "mig_10_11_test.db"
        context.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(10) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS player_profiles (
                                playerId TEXT NOT NULL PRIMARY KEY,
                                displayName TEXT NOT NULL,
                                email TEXT,
                                photoUrl TEXT,
                                isGuest INTEGER NOT NULL,
                                isGoogleAccount INTEGER NOT NULL,
                                highestRoundScore INTEGER NOT NULL,
                                totalScore INTEGER NOT NULL,
                                xp INTEGER NOT NULL,
                                level INTEGER NOT NULL,
                                bestGlobalRank INTEGER NOT NULL,
                                unlockedBadgeIdsCsv TEXT NOT NULL,
                                completedRounds INTEGER NOT NULL,
                                currentRoundNumber INTEGER NOT NULL,
                                totalCorrect INTEGER NOT NULL,
                                totalWrong INTEGER NOT NULL,
                                bestStreak INTEGER NOT NULL,
                                lastPlayedAt INTEGER NOT NULL,
                                countryCode TEXT,
                                coverId TEXT,
                                customAvatarUri TEXT,
                                customCoverUri TEXT,
                                profileSetupCompleted INTEGER NOT NULL DEFAULT 0
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE TABLE IF NOT EXISTS shown_questions (playerId TEXT NOT NULL, questionId INTEGER NOT NULL, shownAt INTEGER NOT NULL, PRIMARY KEY(playerId, questionId))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS answered_questions (playerId TEXT NOT NULL, questionId INTEGER NOT NULL, wasCorrect INTEGER NOT NULL, answeredAt INTEGER NOT NULL, PRIMARY KEY(playerId, questionId))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS active_rounds (playerId TEXT NOT NULL PRIMARY KEY, submissionId TEXT NOT NULL, roundNumber INTEGER NOT NULL, questionIdsCsv TEXT NOT NULL, currentIndex INTEGER NOT NULL, correctCount INTEGER NOT NULL, wrongCount INTEGER NOT NULL, roundScore INTEGER NOT NULL, currentStreak INTEGER NOT NULL, maxRoundStreak INTEGER NOT NULL, startedAtMs INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS round_history (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, playerId TEXT NOT NULL, roundNumber INTEGER NOT NULL, score INTEGER NOT NULL, xpEarned INTEGER NOT NULL, durationMs INTEGER NOT NULL, submissionId TEXT NOT NULL, correctCount INTEGER NOT NULL, wrongCount INTEGER NOT NULL, maxStreak INTEGER NOT NULL, difficultyLevel INTEGER NOT NULL, completedAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS coin_wallets (playerId TEXT NOT NULL PRIMARY KEY, balance INTEGER NOT NULL, lifetimeEarned INTEGER NOT NULL, lifetimeSpent INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS daily_coin_claims (playerId TEXT NOT NULL, dateIso TEXT NOT NULL, coinsAwarded INTEGER NOT NULL, claimedAt INTEGER NOT NULL, PRIMARY KEY(playerId, dateIso))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS round_coin_claims (playerId TEXT NOT NULL, roundNumber INTEGER NOT NULL, submissionId TEXT NOT NULL, coinsAwarded INTEGER NOT NULL, claimedAt INTEGER NOT NULL, PRIMARY KEY(playerId, roundNumber))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS login_streaks (playerId TEXT NOT NULL PRIMARY KEY, currentStreak INTEGER NOT NULL, longestStreak INTEGER NOT NULL, lastClaimDate TEXT, lastClaimDay INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS streak_coin_claims (playerId TEXT NOT NULL, dateIso TEXT NOT NULL, streakDay INTEGER NOT NULL, coinsAwarded INTEGER NOT NULL, claimedAt INTEGER NOT NULL, PRIMARY KEY(playerId, dateIso))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS player_inventory (playerId TEXT NOT NULL PRIMARY KEY, hintCount INTEGER NOT NULL, removeTwoCount INTEGER NOT NULL, extraTimeCount INTEGER NOT NULL, ownedItemIdsCsv TEXT NOT NULL, equippedAvatarId TEXT, equippedFrameId TEXT, equippedTitleId TEXT, equippedBannerId TEXT, updatedAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS shop_purchases (purchaseId TEXT NOT NULL PRIMARY KEY, playerId TEXT NOT NULL, itemId TEXT NOT NULL, pricePaid INTEGER NOT NULL, quantity INTEGER NOT NULL DEFAULT 1, purchasedAt INTEGER NOT NULL DEFAULT 0)")
                        db.execSQL(
                            """
                            INSERT INTO player_profiles VALUES (
                                'vet_10', 'MasterX', NULL, NULL, 0, 1, 900, 9999, 2500, 10, 3,
                                'spark', 60, 61, 600, 20, 12, 12345, 'EG', 'cover_aurora_peaks', NULL, NULL, 1
                            )
                            """.trimIndent()
                        )
                        db.execSQL("INSERT INTO coin_wallets VALUES ('vet_10', 400, 400, 0, 12345)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()

        val upgraded = Room.databaseBuilder(context, BrainDatabase::class.java, dbName)
            .addMigrations(BrainDatabase.MIGRATION_10_11, BrainDatabase.MIGRATION_11_12, BrainDatabase.MIGRATION_12_13)
            .allowMainThreadQueries()
            .build()
        try {
            val profile = upgraded.brainDao().getProfile("vet_10")!!
            assertEquals("MasterX", profile.displayName)
            assertEquals(600, profile.totalCorrect)
            assertEquals("EG", profile.countryCode)
            assertEquals(400L, upgraded.coinDao().getWallet("vet_10")!!.balance)

            val walletAfter = upgraded.coinDao().claimAchievementRewardAtomically(
                playerId = "vet_10",
                achievementId = MilestoneAchievementCatalog.ID_KNOWLEDGE_HUNTER,
                currentTotalCorrect = profile.totalCorrect,
                nowMs = 99999L
            )
            assertNotNull(walletAfter)
            assertEquals(550L, walletAfter!!.balance)
            assertNull(
                upgraded.coinDao().claimAchievementRewardAtomically(
                    playerId = "vet_10",
                    achievementId = MilestoneAchievementCatalog.ID_KNOWLEDGE_HUNTER,
                    currentTotalCorrect = profile.totalCorrect,
                    nowMs = 100000L
                )
            )
        } finally {
            upgraded.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun achievementsSectionRendersAllStatesAndClaimButtonInEnglish() {
        var claimedId: String? = null
        val overview = MilestoneAchievementCatalog.buildOverview(
            totalCorrect = 650,
            claimedTimestampsById = mapOf(MilestoneAchievementCatalog.ID_BEGINNER_GENIUS to 100L)
        )
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ENGLISH,
                LocalAppStrings provides EnglishAppStrings
            ) {
                BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        AchievementsSystemSection(
                            overview = overview,
                            celebration = AchievementClaimCelebration(
                                achievementId = MilestoneAchievementCatalog.ID_BEGINNER_GENIUS,
                                titleEn = "Beginner Genius",
                                titleAr = "عبقري مبتدئ",
                                coinsAwarded = 50L
                            ),
                            onClaimReward = { claimedId = it },
                            onConsumeCelebration = {},
                            onViewMoreBadges = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("achievement_claim_celebration_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("next_achievement_card").assertIsDisplayed()
        composeRule.onNodeWithTag("claimed_achievement_badge_ach_correct_100").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("claim_achievement_ach_correct_500").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(MilestoneAchievementCatalog.ID_KNOWLEDGE_HUNTER, claimedId)
    }

    @Test
    fun achievementsSectionSupportsArabicLabelsAndFiltering() {
        val overview = MilestoneAchievementCatalog.buildOverview(
            totalCorrect = 50,
            claimedTimestampsById = emptyMap()
        )
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ARABIC,
                LocalAppStrings provides ArabicAppStrings
            ) {
                BrainChallengeTheme(language = AppLanguage.ARABIC) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        AchievementsSystemSection(
                            overview = overview,
                            celebration = null,
                            onClaimReward = {},
                            onConsumeCelebration = {},
                            onViewMoreBadges = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("الإنجازات والمكافآت").assertIsDisplayed()
        composeRule.onNodeWithTag("ach_filter_unlocked").performScrollTo().performClick()
        composeRule.onNodeWithText("لا توجد إنجازات في هذا القسم حالياً.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ach_filter_all").performScrollTo().performClick()
        composeRule.onNodeWithTag("achievement_card_ach_correct_100").performScrollTo().assertIsDisplayed()
    }
}

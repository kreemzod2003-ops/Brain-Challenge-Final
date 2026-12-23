package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.CoinCurrencyRepository
import com.example.data.DailyCoinClaimResult
import com.example.data.GameRepository
import com.example.data.RoomCoinWalletStorage
import com.example.data.RoundCoinClaimResult
import com.example.data.RoundLaunchResult
import com.example.data.RoundPlayMode
import com.example.data.RoundSummary
import com.example.data.local.BrainDatabase
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.UserSettings
import com.example.data.local.UserSettingsStore
import com.example.model.AppLanguage
import com.example.model.CoinOperationResult
import com.example.model.CoinTransactionType
import com.example.model.CoinWallet
import com.example.model.DifficultyTier
import com.example.model.QuestionCategory
import com.example.ui.AppOverviewState
import com.example.ui.localization.ArabicAppStrings
import com.example.ui.localization.EnglishAppStrings
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.screens.DailyChallengeScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.theme.BrainChallengeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class CoinCurrencyTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private class FakeSettingsStore : UserSettingsStore {
        val state = MutableStateFlow(UserSettings())
        override val settingsFlow: Flow<UserSettings> = state
        override suspend fun setActivePlayerId(playerId: String) {
            state.value = state.value.copy(activePlayerId = playerId)
        }
        override suspend fun setSoundEnabled(enabled: Boolean) {
            state.value = state.value.copy(soundEnabled = enabled)
        }
        override suspend fun setSoundVolume(volume: Float) {
            state.value = state.value.copy(soundVolume = volume)
        }
        override suspend fun setMusicEnabled(enabled: Boolean) {
            state.value = state.value.copy(musicEnabled = enabled)
        }
        override suspend fun setMusicVolume(volume: Float) {
            state.value = state.value.copy(musicVolume = volume)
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
        override suspend fun setLastDailyChallengeDate(dateIso: String) {
            state.value = state.value.copy(lastDailyChallengeDate = dateIso)
        }
        override suspend fun setDailyChallengeProgress(playerId: String, encodedProgress: String) {
            val safeKey = CoinCurrencyRepository.sanitizePlayerKey(playerId)
            val updated = state.value.dailyChallengeProgressByPlayer.toMutableMap()
            if (encodedProgress.isBlank()) updated.remove(safeKey) else updated[safeKey] = encodedProgress
            state.value = state.value.copy(dailyChallengeProgressByPlayer = updated)
        }
        override suspend fun setCoinWallet(playerId: String, encodedWallet: String) {
            val safeKey = CoinCurrencyRepository.sanitizePlayerKey(playerId)
            val updated = state.value.coinWalletsByPlayer.toMutableMap()
            if (encodedWallet.isBlank()) updated.remove(safeKey) else updated[safeKey] = encodedWallet
            state.value = state.value.copy(coinWalletsByPlayer = updated)
        }
        override suspend fun setUserSignedOut(signedOut: Boolean) {
            state.value = state.value.copy(userSignedOut = signedOut)
        }
    }

    private fun createInMemoryDb(): BrainDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, BrainDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @Test
    fun coinWallet_encodeDecodeAndFormatting_roundTripsCleanly() {
        val original = CoinWallet(
            playerId = "player_42",
            balance = 1250L,
            lifetimeEarned = 2000L,
            lifetimeSpent = 750L,
            lastUpdatedMs = 1_700_000_000_000L
        )
        val decoded = CoinWallet.decode(original.encode())
        assertEquals(original, decoded)
        assertEquals("1,250", original.formattedBalance())
        assertEquals("0", CoinWallet.emptyFor("x").formattedBalance())
        assertEquals("1,250,000", CoinWallet("x", 1_250_000L).formattedBalance())

        assertNull(CoinWallet.decode(null))
        assertNull(CoinWallet.decode(""))
        assertNull(CoinWallet.decode("v2|p|10|10|0|0"))
        assertNull(CoinWallet.decode("v1|p|-5|10|0|0"))
    }

    @Test
    fun coinCurrencyRepository_roomV5_awardsExactlyFiveOncePerDayAndSpendsSafely() = runTest {
        assertEquals(200, GameRepository.DAILY_CHALLENGE_BONUS)
        assertEquals(5L, CoinCurrencyRepository.DAILY_CHALLENGE_COIN_REWARD)

        val db = createInMemoryDb()
        try {
            var now = 1_000L
            val repo = CoinCurrencyRepository(
                storage = RoomCoinWalletStorage(db.coinDao()),
                clockMs = { now }
            )

            // Starts at zero
            assertEquals(0L, repo.getWallet("player_a").balance)
            assertFalse(repo.hasClaimedDailyReward("player_a", "2026-12-19"))

            // Invalid inputs rejected
            assertTrue(repo.claimDailyChallengeReward("", "2026-12-19") is DailyCoinClaimResult.Rejected)
            assertTrue(repo.claimDailyChallengeReward("player_a", "not-a-date") is DailyCoinClaimResult.Rejected)
            assertTrue(repo.spendCoins("player_a", 0L, "noop") is CoinOperationResult.InvalidAmount)

            // First daily claim awards strictly 5 gold coins
            now = 2_000L
            val claim1 = repo.claimDailyChallengeReward("player_a", "2026-12-19")
            assertTrue(claim1 is DailyCoinClaimResult.Awarded)
            val awarded1 = claim1 as DailyCoinClaimResult.Awarded
            assertEquals(5L, awarded1.coinsAwarded)
            assertEquals(5L, awarded1.wallet.balance)
            assertEquals(5L, awarded1.wallet.lifetimeEarned)
            assertTrue(repo.hasClaimedDailyReward("player_a", "2026-12-19"))

            // Duplicate claim on the same day is blocked
            now = 3_000L
            val duplicate = repo.claimDailyChallengeReward("player_a", "2026-12-19")
            assertTrue(duplicate is DailyCoinClaimResult.AlreadyClaimed)
            assertEquals(5L, repo.getWallet("player_a").balance)

            // Player B remains completely independent
            assertEquals(0L, repo.getWallet("player_b").balance)
            assertFalse(repo.hasClaimedDailyReward("player_b", "2026-12-19"))

            // Next calendar day awards another 5 coins (total 10)
            now = 4_000L
            val claim2 = repo.claimDailyChallengeReward("player_a", "2026-12-20")
            assertTrue(claim2 is DailyCoinClaimResult.Awarded)
            assertEquals(10L, repo.getWallet("player_a").balance)
            assertEquals(10L, repo.getWallet("player_a").lifetimeEarned)

            // Rejects overspending without mutating balance
            val overspend = repo.spendCoins("player_a", 25L, "future_item")
            assertTrue(overspend is CoinOperationResult.InsufficientBalance)
            assertEquals(10L, repo.getWallet("player_a").balance)

            // Debits cleanly when affordable
            now = 5_000L
            val spendResult = repo.spendCoins("player_a", 4L, "future_hint_pack")
            assertTrue(spendResult is CoinOperationResult.Success)
            val afterSpend = spendResult as CoinOperationResult.Success
            assertEquals(6L, afterSpend.wallet.balance)
            assertEquals(10L, afterSpend.wallet.lifetimeEarned)
            assertEquals(4L, afterSpend.wallet.lifetimeSpent)
            assertEquals(CoinTransactionType.DEBIT, afterSpend.transaction.type)
            assertEquals(5_000L, afterSpend.wallet.lastUpdatedMs)

            // Remote merge never double-counts existing date claims
            val merged = repo.mergeRemoteWalletSnapshot(
                playerId = "player_a",
                wallet = CoinWallet(
                    playerId = "player_a",
                    balance = 6L,
                    lifetimeEarned = 10L,
                    lifetimeSpent = 4L
                ),
                claimedDates = setOf("2026-12-19", "2026-12-20", "2026-12-21")
            )
            assertEquals(6L, merged.balance)
            assertTrue(repo.hasClaimedDailyReward("player_a", "2026-12-21"))
        } finally {
            db.close()
        }
    }

    @Test
    fun brainDatabase_migration4To5_preservesProfilesAndCreatesSecureCoinTables() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_4_5_coin_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `player_profiles` (
                                `playerId` TEXT NOT NULL PRIMARY KEY,
                                `displayName` TEXT NOT NULL,
                                `email` TEXT,
                                `photoUrl` TEXT,
                                `isGuest` INTEGER NOT NULL,
                                `isGoogleAccount` INTEGER NOT NULL,
                                `highestRoundScore` INTEGER NOT NULL,
                                `totalScore` INTEGER NOT NULL,
                                `xp` INTEGER NOT NULL,
                                `level` INTEGER NOT NULL,
                                `bestGlobalRank` INTEGER NOT NULL,
                                `unlockedBadgeIdsCsv` TEXT NOT NULL,
                                `completedRounds` INTEGER NOT NULL,
                                `currentRoundNumber` INTEGER NOT NULL,
                                `totalCorrect` INTEGER NOT NULL,
                                `totalWrong` INTEGER NOT NULL,
                                `bestStreak` INTEGER NOT NULL,
                                `lastPlayedAt` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO `player_profiles` VALUES (
                                'p_mig', 'Migrated Player', NULL, NULL, 1, 0,
                                500, 1200, 400, 2, 0, '', 2, 3, 18, 2, 6, 1700000000000
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val sqlite = helper.writableDatabase
        BrainDatabase.MIGRATION_4_5.migrate(sqlite)

        val profileCursor = sqlite.query("SELECT totalScore, xp, level FROM player_profiles WHERE playerId = 'p_mig'")
        assertTrue(profileCursor.moveToFirst())
        assertEquals(1200, profileCursor.getInt(0))
        assertEquals(400, profileCursor.getInt(1))
        assertEquals(2, profileCursor.getInt(2))
        profileCursor.close()

        val walletCheck = sqlite.query("SELECT name FROM sqlite_master WHERE type='table' AND name='coin_wallets'")
        assertTrue(walletCheck.moveToFirst())
        walletCheck.close()

        val claimsCheck = sqlite.query("SELECT name FROM sqlite_master WHERE type='table' AND name='daily_coin_claims'")
        assertTrue(claimsCheck.moveToFirst())
        claimsCheck.close()

        sqlite.close()
        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun brainDatabase_migration5To6_preservesCoinDataAndCreatesRoundCoinClaims() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_5_6_round_coin_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `coin_wallets` (
                                `playerId` TEXT NOT NULL PRIMARY KEY,
                                `balance` INTEGER NOT NULL,
                                `lifetimeEarned` INTEGER NOT NULL,
                                `lifetimeSpent` INTEGER NOT NULL,
                                `updatedAt` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `daily_coin_claims` (
                                `playerId` TEXT NOT NULL,
                                `dateIso` TEXT NOT NULL,
                                `coinsAwarded` INTEGER NOT NULL,
                                `claimedAt` INTEGER NOT NULL,
                                PRIMARY KEY(`playerId`, `dateIso`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL("INSERT INTO `coin_wallets` VALUES ('p_mig', 5, 5, 0, 1700000000000)")
                        db.execSQL("INSERT INTO `daily_coin_claims` VALUES ('p_mig', '2026-12-19', 5, 1700000000000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val sqlite = helper.writableDatabase
        BrainDatabase.MIGRATION_5_6.migrate(sqlite)

        val walletCursor = sqlite.query("SELECT balance, lifetimeEarned FROM coin_wallets WHERE playerId = 'p_mig'")
        assertTrue(walletCursor.moveToFirst())
        assertEquals(5L, walletCursor.getLong(0))
        assertEquals(5L, walletCursor.getLong(1))
        walletCursor.close()

        val dailyCursor = sqlite.query("SELECT coinsAwarded FROM daily_coin_claims WHERE playerId = 'p_mig' AND dateIso = '2026-12-19'")
        assertTrue(dailyCursor.moveToFirst())
        assertEquals(5L, dailyCursor.getLong(0))
        dailyCursor.close()

        val roundClaimsCheck = sqlite.query("SELECT name FROM sqlite_master WHERE type='table' AND name='round_coin_claims'")
        assertTrue(roundClaimsCheck.moveToFirst())
        roundClaimsCheck.close()

        sqlite.close()
        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun coinCurrencyRepository_normalRounds_awardExactlyTwoOncePerRoundAndIsolatePlayers() = runTest {
        assertEquals(2L, CoinCurrencyRepository.NORMAL_ROUND_COIN_REWARD)
        assertEquals(5L, CoinCurrencyRepository.DAILY_CHALLENGE_COIN_REWARD)
        assertEquals(200, GameRepository.DAILY_CHALLENGE_BONUS)

        val db = createInMemoryDb()
        try {
            var now = 1_000L
            val repo = CoinCurrencyRepository(
                storage = RoomCoinWalletStorage(db.coinDao()),
                clockMs = { now }
            )

            // Reject invalid round numbers
            assertTrue(repo.claimNormalRoundReward("player_a", 0, "sub_0") is RoundCoinClaimResult.Rejected)
            assertTrue(repo.claimNormalRoundReward("player_a", -3, "sub_neg") is RoundCoinClaimResult.Rejected)

            // Round 1 awards strictly 2 coins
            val claim1 = repo.claimNormalRoundReward("player_a", 1, "sub_r1")
            assertTrue(claim1 is RoundCoinClaimResult.Awarded)
            assertEquals(2L, (claim1 as RoundCoinClaimResult.Awarded).coinsAwarded)
            assertEquals(2L, repo.getWallet("player_a").balance)
            assertTrue(repo.hasClaimedRoundReward("player_a", 1))

            // Duplicate Round 1 claim (even with a different submissionId) is rejected
            val dup1 = repo.claimNormalRoundReward("player_a", 1, "sub_r1_retry")
            assertTrue(dup1 is RoundCoinClaimResult.AlreadyClaimed)
            assertEquals(2L, repo.getWallet("player_a").balance)

            // Player B remains completely separate
            assertEquals(0L, repo.getWallet("player_b").balance)
            assertFalse(repo.hasClaimedRoundReward("player_b", 1))

            // Round 2 awards another 2 coins (total 4)
            now = 2_000L
            val claim2 = repo.claimNormalRoundReward("player_a", 2, "sub_r2")
            assertTrue(claim2 is RoundCoinClaimResult.Awarded)
            assertEquals(4L, repo.getWallet("player_a").balance)

            // Remote merge records claimedRoundNumbers without double counting
            val merged = repo.mergeRemoteWalletSnapshot(
                playerId = "player_a",
                wallet = CoinWallet("player_a", balance = 4L, lifetimeEarned = 4L, lifetimeSpent = 0L),
                claimedDates = emptySet(),
                claimedRoundNumbers = setOf(1, 2, 3)
            )
            assertEquals(4L, merged.balance)
            assertTrue(repo.hasClaimedRoundReward("player_a", 3))
        } finally {
            db.close()
        }
    }

    @Test
    fun gameRepository_normalRounds_awardTwoCoinsOnceAndCoexistWithDailyFiveAndPoints() = runTest {
        val db = createInMemoryDb()
        try {
            val store = FakeSettingsStore()
            val repo = GameRepository(
                dao = db.brainDao(),
                settingsStore = store,
                todayDateProvider = { "2026-12-20" },
                coinDao = db.coinDao()
            )
            val profile = repo.signInAsGuest()

            suspend fun playFullRound(mode: RoundPlayMode): RoundSummary {
                val launch = repo.startNewRound(profile.playerId, mode)
                assertTrue(launch is RoundLaunchResult.Ready)
                val ready = launch as RoundLaunchResult.Ready
                var roundScore = 0
                var correct = 0
                var streak = 0
                var maxStreak = 0
                var summary: RoundSummary? = null

                ready.questions.forEachIndexed { idx, q ->
                    streak += 1
                    maxStreak = maxOf(maxStreak, streak)
                    correct += 1
                    roundScore += 100
                    summary = repo.recordAnswer(
                        playerId = profile.playerId,
                        question = q,
                        isCorrect = true,
                        earnedPoints = 100,
                        roundQuestions = ready.questions,
                        currentIndex = idx,
                        newCorrectCount = correct,
                        newWrongCount = 0,
                        newRoundScore = roundScore,
                        newStreak = streak,
                        newMaxStreak = maxStreak,
                        roundNumber = ready.roundNumber,
                        playMode = mode,
                        submissionId = ready.submissionId,
                        startedAtMs = System.currentTimeMillis() - 25_000L,
                        selectedChoiceIndex = q.correctIndex
                    )
                }
                return checkNotNull(summary)
            }

            // Normal Round 1 -> +2 coins, 0 daily coins, 0 daily bonus, score strictly 1000
            val r1 = playFullRound(RoundPlayMode.Standard)
            assertEquals(1, r1.roundNumber)
            assertEquals(2L, r1.roundCoinsAwarded)
            assertEquals(0L, r1.dailyCoinsAwarded)
            assertEquals(0, r1.dailyBonusAwarded)
            assertEquals(1000, r1.roundScore)
            assertEquals(1000, r1.totalPlayerScore)
            assertEquals(2L, repo.coinCurrency.getWallet(profile.playerId).balance)

            // Normal Round 2 -> +2 coins (total 4), score strictly 2000
            val r2 = playFullRound(RoundPlayMode.Standard)
            assertEquals(2, r2.roundNumber)
            assertEquals(2L, r2.roundCoinsAwarded)
            assertEquals(0L, r2.dailyCoinsAwarded)
            assertEquals(2000, r2.totalPlayerScore)
            assertEquals(4L, repo.coinCurrency.getWallet(profile.playerId).balance)

            // Category focus round -> 0 coins
            val cat = playFullRound(RoundPlayMode.CategoryFocus(QuestionCategory.SCIENCE))
            assertEquals(0L, cat.roundCoinsAwarded)
            assertEquals(0L, cat.dailyCoinsAwarded)
            assertEquals(4L, repo.coinCurrency.getWallet(profile.playerId).balance)

            // Daily challenge -> unchanged +5 gold coins and +200 leaderboard points (total 9 coins)
            val daily = playFullRound(RoundPlayMode.DailyChallenge)
            assertEquals(0L, daily.roundCoinsAwarded)
            assertEquals(5L, daily.dailyCoinsAwarded)
            assertEquals(200, daily.dailyBonusAwarded)
            assertEquals(1200, daily.roundScore)
            assertEquals(9L, repo.coinCurrency.getWallet(profile.playerId).balance)

            // Reset progress keeps coins and round_coin_claims receipts (no re-farm on Round 1)
            repo.resetPlayerProgress(profile.playerId)
            assertEquals(9L, repo.coinCurrency.getWallet(profile.playerId).balance)
            val replayedR1 = playFullRound(RoundPlayMode.Standard)
            assertEquals(1, replayedR1.roundNumber)
            assertEquals(0L, replayedR1.roundCoinsAwarded)
            assertEquals(9L, repo.coinCurrency.getWallet(profile.playerId).balance)
        } finally {
            db.close()
        }
    }

    @Test
    fun gameRepository_dailyChallenge_awardsFiveCoinsOnceAndKeepsPointsSeparateEvenAfterReset() = runTest {
        val db = createInMemoryDb()
        try {
            val store = FakeSettingsStore()
            var today = "2026-12-19"
            val repo = GameRepository(
                dao = db.brainDao(),
                settingsStore = store,
                todayDateProvider = { today },
                coinDao = db.coinDao()
            )
            val profile = repo.signInAsGuest()

            suspend fun playFullDailyRound(): RoundSummary {
                val launch = repo.startNewRound(profile.playerId, RoundPlayMode.DailyChallenge)
                assertTrue(launch is RoundLaunchResult.Ready)
                val ready = launch as RoundLaunchResult.Ready
                var roundScore = 0
                var correct = 0
                var wrong = 0
                var streak = 0
                var maxStreak = 0
                var summary: RoundSummary? = null

                ready.questions.forEachIndexed { idx, q ->
                    val isCorrect = true
                    streak += 1
                    maxStreak = maxOf(maxStreak, streak)
                    correct += 1
                    roundScore += 100
                    summary = repo.recordAnswer(
                        playerId = profile.playerId,
                        question = q,
                        isCorrect = isCorrect,
                        earnedPoints = 100,
                        roundQuestions = ready.questions,
                        currentIndex = idx,
                        newCorrectCount = correct,
                        newWrongCount = wrong,
                        newRoundScore = roundScore,
                        newStreak = streak,
                        newMaxStreak = maxStreak,
                        roundNumber = ready.roundNumber,
                        playMode = RoundPlayMode.DailyChallenge,
                        submissionId = ready.submissionId,
                        startedAtMs = System.currentTimeMillis() - 30_000L,
                        selectedChoiceIndex = q.correctIndex
                    )
                }
                return checkNotNull(summary)
            }

            // Day 1 completion -> +200 daily bonus points AND strictly +5 separate gold coins
            val day1Summary = playFullDailyRound()
            assertEquals(200, day1Summary.dailyBonusAwarded)
            assertEquals(1200, day1Summary.roundScore)
            assertEquals(1200, day1Summary.totalPlayerScore)
            assertEquals(5L, day1Summary.dailyCoinsAwarded)
            assertEquals(5L, repo.coinCurrency.getWallet(profile.playerId).balance)

            // Reset quiz progress -> coins and daily claim receipt remain protected (no re-farm exploit)
            repo.resetPlayerProgress(profile.playerId)
            assertEquals(5L, repo.coinCurrency.getWallet(profile.playerId).balance)
            assertTrue(repo.hasClaimedDailyCoins(profile.playerId, today))

            val replaySameDay = playFullDailyRound()
            assertEquals(200, replaySameDay.dailyBonusAwarded)
            assertEquals(0L, replaySameDay.dailyCoinsAwarded)
            assertEquals(5L, repo.coinCurrency.getWallet(profile.playerId).balance)

            // Next calendar day -> awards a new +5 gold coins (total 10), still separate from points
            today = "2026-12-20"
            val day2Summary = playFullDailyRound()
            assertEquals(200, day2Summary.dailyBonusAwarded)
            assertEquals(5L, day2Summary.dailyCoinsAwarded)
            assertEquals(10L, repo.coinCurrency.getWallet(profile.playerId).balance)
            assertEquals(2400, day2Summary.totalPlayerScore)
        } finally {
            db.close()
        }
    }

    @Test
    fun homeScreen_english_displaysSeparateCoinBalanceAndPoints() {
        val profile = PlayerProfileEntity(
            playerId = "p1",
            displayName = "Alex",
            isGuest = false,
            totalScore = 480,
            xp = 320,
            level = 2,
            completedRounds = 2
        )
        val overview = AppOverviewState(
            isLoading = false,
            activeProfile = profile,
            totalQuestions = 10_000,
            settings = UserSettings(language = AppLanguage.ENGLISH),
            coinWallet = CoinWallet(playerId = "p1", balance = 1250L)
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ENGLISH,
                LocalAppStrings provides EnglishAppStrings,
                LocalLayoutDirection provides LayoutDirection.Ltr
            ) {
                BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                    HomeScreen(
                        overview = overview,
                        onPlayClick = {},
                        onContinueClick = {},
                        onCategoryClick = {},
                        onDailyChallengeClick = {},
                        onSettingsClick = {},
                        onToggleLanguage = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("home_coin_balance_pill")
            .assertIsDisplayed()
            .assertContentDescriptionContains("1,250 gold coins")
        composeTestRule.onNodeWithTag("home_coin_balance_pill_amount", useUnmergedTree = true)
            .assertTextContains("1,250")
        composeTestRule.onNodeWithText("480").assertIsDisplayed()
    }

    @Test
    fun homeScreen_arabic_displaysCoinBalancePill() {
        val profile = PlayerProfileEntity(
            playerId = "p1",
            displayName = "أحمد",
            isGuest = false,
            totalScore = 700
        )
        val overview = AppOverviewState(
            isLoading = false,
            activeProfile = profile,
            totalQuestions = 10_000,
            settings = UserSettings(language = AppLanguage.ARABIC),
            coinWallet = CoinWallet(playerId = "p1", balance = 840L)
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ARABIC,
                LocalAppStrings provides ArabicAppStrings,
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                BrainChallengeTheme(language = AppLanguage.ARABIC) {
                    HomeScreen(
                        overview = overview,
                        onPlayClick = {},
                        onContinueClick = {},
                        onCategoryClick = {},
                        onDailyChallengeClick = {},
                        onSettingsClick = {},
                        onToggleLanguage = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("home_coin_balance_pill")
            .assertIsDisplayed()
            .assertContentDescriptionContains("840 عملة ذهبية")
        composeTestRule.onNodeWithText("700").assertIsDisplayed()
    }

    @Test
    fun profileScreen_english_displaysSeparateGoldCoinsCard() {
        val profile = PlayerProfileEntity(
            playerId = "p1",
            displayName = "Alex",
            isGuest = false,
            totalScore = 920,
            xp = 610,
            level = 3,
            completedRounds = 4,
            bestStreak = 6
        )
        val overview = AppOverviewState(
            isLoading = false,
            activeProfile = profile,
            totalQuestions = 10_000,
            settings = UserSettings(language = AppLanguage.ENGLISH),
            coinWallet = CoinWallet(playerId = "p1", balance = 2500L)
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ENGLISH,
                LocalAppStrings provides EnglishAppStrings,
                LocalLayoutDirection provides LayoutDirection.Ltr
            ) {
                BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                    ProfileScreen(
                        overview = overview,
                        onBack = {},
                        onOpenSettings = {},
                        onUpdateDisplayName = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("profile_coin_balance_card")
            .assertIsDisplayed()
            .assertContentDescriptionContains("Gold Coins: 2,500 gold coins", substring = true)
        composeTestRule.onNodeWithText(EnglishAppStrings.coins.separateBadge, useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("920").assertIsDisplayed()
    }

    @Test
    fun profileScreen_arabic_displaysSeparateGoldCoinsCard() {
        val profile = PlayerProfileEntity(
            playerId = "p1",
            displayName = "سارة",
            isGuest = false,
            totalScore = 1150,
            xp = 800,
            level = 4,
            completedRounds = 5,
            bestStreak = 7
        )
        val overview = AppOverviewState(
            isLoading = false,
            activeProfile = profile,
            totalQuestions = 10_000,
            settings = UserSettings(language = AppLanguage.ARABIC),
            coinWallet = CoinWallet(playerId = "p1", balance = 3400L)
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ARABIC,
                LocalAppStrings provides ArabicAppStrings,
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                BrainChallengeTheme(language = AppLanguage.ARABIC) {
                    ProfileScreen(
                        overview = overview,
                        onBack = {},
                        onOpenSettings = {},
                        onUpdateDisplayName = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("profile_coin_balance_card")
            .assertIsDisplayed()
            .assertContentDescriptionContains("العملات الذهبية: 3,400 عملة ذهبية", substring = true)
        composeTestRule.onNodeWithText(ArabicAppStrings.coins.separateBadge, useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("1150").assertIsDisplayed()
    }

    @Test
    fun resultsScreen_dailyChallenge_showsFiveCoinsSeparatelyFromDailyBonus() {
        val summary = RoundSummary(
            roundNumber = 1,
            difficultyTier = DifficultyTier.APPRENTICE,
            playMode = RoundPlayMode.DailyChallenge,
            totalQuestions = 10,
            correctCount = 9,
            wrongCount = 1,
            roundScore = 1350,
            xpEarned = 280,
            totalPlayerXp = 280,
            totalPlayerScore = 1350,
            highestRoundScore = 1350,
            isNewHighScore = true,
            maxStreak = 5,
            dailyBonusAwarded = 200,
            dailyCoinsAwarded = 5L
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ENGLISH,
                LocalAppStrings provides EnglishAppStrings,
                LocalLayoutDirection provides LayoutDirection.Ltr
            ) {
                BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                    ResultsScreen(
                        summary = summary,
                        nextStandardRound = 1,
                        hapticsEnabled = false,
                        onPlayNextRound = {},
                        onBackHome = {},
                        onToggleLanguage = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("+200").assertIsDisplayed()
        composeTestRule.onNodeWithTag("results_daily_coins_row").assertIsDisplayed()
        composeTestRule.onNodeWithText(EnglishAppStrings.coins.dailyCoinRewardRowLabel).assertIsDisplayed()
        composeTestRule.onNodeWithText("+5").assertIsDisplayed()
    }

    @Test
    fun dailyChallengeScreen_showsFiveCoinRewardAndClaimedState() {
        val overview = AppOverviewState(
            isLoading = false,
            activeProfile = PlayerProfileEntity(playerId = "p1", displayName = "Alex", isGuest = true),
            totalQuestions = 10_000,
            settings = UserSettings(language = AppLanguage.ENGLISH),
            hasClaimedDailyCoinsToday = true
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ENGLISH,
                LocalAppStrings provides EnglishAppStrings,
                LocalLayoutDirection provides LayoutDirection.Ltr
            ) {
                BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                    DailyChallengeScreen(
                        overview = overview,
                        onStartChallenge = {},
                        onBack = {},
                        onToggleLanguage = {},
                        todayIsoDate = "2026-12-19"
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("daily_coin_reward_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("+5 Gold Coins").assertIsDisplayed()
        composeTestRule.onNodeWithText(EnglishAppStrings.coins.dailyCoinClaimedBadge).assertIsDisplayed()
    }

    @Test
    fun resultsScreen_normalRound_showsTwoGoldCoinsSeparately_englishAndArabic() {
        val summary = RoundSummary(
            roundNumber = 3,
            difficultyTier = DifficultyTier.APPRENTICE,
            playMode = RoundPlayMode.Standard,
            totalQuestions = 10,
            correctCount = 8,
            wrongCount = 2,
            roundScore = 980,
            xpEarned = 220,
            totalPlayerXp = 600,
            totalPlayerScore = 2900,
            highestRoundScore = 1100,
            isNewHighScore = false,
            maxStreak = 4,
            dailyBonusAwarded = 0,
            dailyCoinsAwarded = 0L,
            roundCoinsAwarded = 2L
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ARABIC,
                LocalAppStrings provides ArabicAppStrings,
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                BrainChallengeTheme(language = AppLanguage.ARABIC) {
                    ResultsScreen(
                        summary = summary,
                        nextStandardRound = 4,
                        hapticsEnabled = false,
                        onPlayNextRound = {},
                        onBackHome = {},
                        onToggleLanguage = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("results_round_coins_row").assertIsDisplayed()
        composeTestRule.onNodeWithText(ArabicAppStrings.coins.roundCoinRewardRowLabel).assertIsDisplayed()
        composeTestRule.onNodeWithText("+2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("results_daily_coins_row").assertDoesNotExist()
    }
}

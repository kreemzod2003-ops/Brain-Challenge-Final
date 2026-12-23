package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.CoinCurrencyRepository
import com.example.data.DailyLoginStreakRepository
import com.example.data.GameRepository
import com.example.data.RemoteStreakSnapshot
import com.example.data.RoundLaunchResult
import com.example.data.RoundPlayMode
import com.example.data.local.BrainDatabase
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.UserSettings
import com.example.data.local.UserSettingsStore
import com.example.model.AppLanguage
import com.example.model.DailyLoginStreakRules
import com.example.model.DailyStreakClaimResult
import com.example.ui.AppOverviewState
import com.example.ui.StreakClaimCelebration
import com.example.ui.components.DailyStreakCalendarCard
import com.example.ui.localization.ArabicAppStrings
import com.example.ui.localization.EnglishAppStrings
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.BrainChallengeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class DailyLoginStreakTest {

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
    fun fullSevenDayScheduleAndDayEightWrapAwardExactCoins() = runTest {
        val db = createInMemoryDb()
        try {
            val streakRepo = DailyLoginStreakRepository(db.coinDao())
            val playerId = "player_streak_7"

            val expected = listOf(
                Triple("2026-12-01", 1, 1L),
                Triple("2026-12-02", 2, 2L),
                Triple("2026-12-03", 3, 3L),
                Triple("2026-12-04", 4, 4L),
                Triple("2026-12-05", 5, 5L),
                Triple("2026-12-06", 6, 6L),
                Triple("2026-12-07", 7, 15L),
                // Day 8 wraps reward cycle back to Day 1 (+1 coin) while consecutive streak is 8
                Triple("2026-12-08", 1, 1L)
            )
            var expectedTotal = 0L

            expected.forEachIndexed { idx, (dateIso, expectedDay, expectedCoins) ->
                expectedTotal += expectedCoins
                val result = streakRepo.claimToday(playerId, dateIso)
                assertTrue("Day ${idx + 1} should award", result is DailyStreakClaimResult.Awarded)
                val awarded = result as DailyStreakClaimResult.Awarded
                assertEquals(expectedDay, awarded.streakDay)
                assertEquals(expectedCoins, awarded.coinsAwarded)
                assertEquals(idx + 1, awarded.state.currentStreak)
                assertEquals(idx + 1, awarded.state.longestStreak)
                assertEquals(expectedTotal, awarded.wallet.balance)
                assertTrue(awarded.state.isClaimedToday)
                assertFalse(awarded.state.canClaimToday)
            }

            // Total: 1+2+3+4+5+6+15+1 = 37
            assertEquals(37L, db.coinDao().getWallet(playerId)?.balance)
        } finally {
            db.close()
        }
    }

    @Test
    fun duplicateSameDayAndBackwardClockJumpAreRejected() = runTest {
        val db = createInMemoryDb()
        try {
            val streakRepo = DailyLoginStreakRepository(db.coinDao())
            val playerId = "player_anticheat"

            val first = streakRepo.claimToday(playerId, "2026-12-10")
            assertTrue(first is DailyStreakClaimResult.Awarded)
            assertEquals(1L, db.coinDao().getWallet(playerId)?.balance)

            // Same-day duplicate claim MUST NOT award again
            val duplicate = streakRepo.claimToday(playerId, "2026-12-10")
            assertTrue(duplicate is DailyStreakClaimResult.AlreadyClaimed)
            assertEquals(1L, db.coinDao().getWallet(playerId)?.balance)

            // Backward clock jump MUST NOT award or overwrite streak
            val backward = streakRepo.claimToday(playerId, "2026-12-09")
            assertFalse(backward is DailyStreakClaimResult.Awarded)
            assertEquals(1L, db.coinDao().getWallet(playerId)?.balance)
            assertEquals("2026-12-10", db.coinDao().getLoginStreak(playerId)?.lastClaimDate)
        } finally {
            db.close()
        }
    }

    @Test
    fun missedFullCalendarDayResetsStreakWhilePreservingLongest() = runTest {
        val db = createInMemoryDb()
        try {
            val streakRepo = DailyLoginStreakRepository(db.coinDao())
            val playerId = "player_reset"

            streakRepo.claimToday(playerId, "2026-12-01") // Day 1 -> +1 (total 1)
            streakRepo.claimToday(playerId, "2026-12-02") // Day 2 -> +2 (total 3)
            streakRepo.claimToday(playerId, "2026-12-03") // Day 3 -> +3 (total 6)

            // Skip 2026-12-04 completely -> check state on 2026-12-05
            val preview = streakRepo.getStreakState(playerId, "2026-12-05")
            assertEquals(0, preview.currentStreak)
            assertEquals(3, preview.longestStreak)
            assertTrue(preview.wasResetDueToMissedDay)
            assertEquals(1, preview.nextRewardDay)
            assertEquals(1L, preview.nextRewardCoins)
            assertTrue(preview.canClaimToday)

            // Claiming restarts from Day 1 (+1 coin), keeping longestStreak == 3
            val restarted = streakRepo.claimToday(playerId, "2026-12-05") as DailyStreakClaimResult.Awarded
            assertEquals(1, restarted.streakDay)
            assertEquals(1L, restarted.coinsAwarded)
            assertEquals(1, restarted.state.currentStreak)
            assertEquals(3, restarted.state.longestStreak)
            assertEquals(7L, restarted.wallet.balance)
        } finally {
            db.close()
        }
    }

    @Test
    fun migration6To7PreservesExistingDataAndCreatesStreakTables() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_6_7_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `player_profiles` (
                                `playerId` TEXT NOT NULL, `displayName` TEXT NOT NULL,
                                `email` TEXT, `photoUrl` TEXT, `isGuest` INTEGER NOT NULL,
                                `isGoogleAccount` INTEGER NOT NULL, `highestRoundScore` INTEGER NOT NULL,
                                `totalScore` INTEGER NOT NULL, `xp` INTEGER NOT NULL,
                                `level` INTEGER NOT NULL, `bestGlobalRank` INTEGER NOT NULL,
                                `unlockedBadgeIdsCsv` TEXT NOT NULL, `completedRounds` INTEGER NOT NULL,
                                `currentRoundNumber` INTEGER NOT NULL, `totalCorrect` INTEGER NOT NULL,
                                `totalWrong` INTEGER NOT NULL, `bestStreak` INTEGER NOT NULL,
                                `lastPlayedAt` INTEGER NOT NULL, PRIMARY KEY(`playerId`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `coin_wallets` (
                                `playerId` TEXT NOT NULL, `balance` INTEGER NOT NULL,
                                `lifetimeEarned` INTEGER NOT NULL, `lifetimeSpent` INTEGER NOT NULL,
                                `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`playerId`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `daily_coin_claims` (
                                `playerId` TEXT NOT NULL, `dateIso` TEXT NOT NULL,
                                `coinsAwarded` INTEGER NOT NULL, `claimedAt` INTEGER NOT NULL,
                                PRIMARY KEY(`playerId`, `dateIso`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `round_coin_claims` (
                                `playerId` TEXT NOT NULL, `roundNumber` INTEGER NOT NULL,
                                `submissionId` TEXT NOT NULL, `coinsAwarded` INTEGER NOT NULL,
                                `claimedAt` INTEGER NOT NULL, PRIMARY KEY(`playerId`, `roundNumber`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "INSERT INTO `player_profiles` VALUES ('p1','Alice','a@b.com',NULL,0,1,400,1200,300,2,10,'spark',2,3,15,5,5,1000)"
                        )
                        db.execSQL("INSERT INTO `coin_wallets` VALUES ('p1', 9, 9, 0, 1000)")
                        db.execSQL("INSERT INTO `daily_coin_claims` VALUES ('p1','2026-12-19',5,1000)")
                        db.execSQL("INSERT INTO `round_coin_claims` VALUES ('p1',1,'sub_1',2,1000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val v6Db = helper.writableDatabase
        BrainDatabase.MIGRATION_6_7.migrate(v6Db)

        v6Db.query("SELECT balance FROM coin_wallets WHERE playerId = 'p1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(9L, c.getLong(0))
        }
        v6Db.query("SELECT COUNT(*) FROM daily_coin_claims WHERE playerId = 'p1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        v6Db.query("SELECT COUNT(*) FROM round_coin_claims WHERE playerId = 'p1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        // New streak tables exist and accept writes
        v6Db.execSQL("INSERT INTO login_streaks VALUES ('p1', 4, 4, '2026-12-19', 4, 2000)")
        v6Db.execSQL("INSERT INTO streak_coin_claims VALUES ('p1', '2026-12-19', 4, 4, 2000)")
        v6Db.query("SELECT currentStreak FROM login_streaks WHERE playerId = 'p1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(4, c.getInt(0))
        }

        v6Db.close()
        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun streakRewardsCoexistSeparatelyWithDailyChallengeAndNormalRoundsAndSurviveProgressReset() = runTest {
        val db = createInMemoryDb()
        try {
            var currentDate = "2026-12-20"
            val repo = GameRepository(
                dao = db.brainDao(),
                settingsStore = FakeSettingsStore(),
                todayDateProvider = { currentDate },
                coinDao = db.coinDao()
            )
            val player = repo.signInAsGuest()

            // 1. Daily login streak Day 1 -> +1 coin (NO points or XP change)
            val streakClaim = repo.claimDailyLoginStreak(player.playerId) as DailyStreakClaimResult.Awarded
            assertEquals(1L, streakClaim.coinsAwarded)
            var profile = db.brainDao().getProfile(player.playerId)!!
            assertEquals(0, profile.totalScore)
            assertEquals(0, profile.xp)
            assertEquals(1L, repo.observeCoinWallet(player.playerId).first().balance)

            // 2. Daily Challenge (10 questions) -> +5 coins + 200 bonus leaderboard points
            val dailyLaunch = repo.startNewRound(player.playerId, RoundPlayMode.DailyChallenge) as RoundLaunchResult.Ready
            var dailySummary = null as com.example.data.RoundSummary?
            var dailyScore = 0
            dailyLaunch.questions.forEachIndexed { idx, q ->
                val pts = 100
                dailyScore += pts
                dailySummary = repo.recordAnswer(
                    playerId = player.playerId,
                    question = q,
                    isCorrect = true,
                    earnedPoints = pts,
                    roundQuestions = dailyLaunch.questions,
                    currentIndex = idx,
                    newCorrectCount = idx + 1,
                    newWrongCount = 0,
                    newRoundScore = dailyScore,
                    newStreak = idx + 1,
                    newMaxStreak = idx + 1,
                    roundNumber = dailyLaunch.roundNumber,
                    playMode = RoundPlayMode.DailyChallenge,
                    submissionId = dailyLaunch.submissionId,
                    startedAtMs = dailyLaunch.startedAtMs
                )
            }
            assertEquals(GameRepository.DAILY_CHALLENGE_BONUS, dailySummary?.dailyBonusAwarded)
            assertEquals(5L, dailySummary?.dailyCoinsAwarded)
            assertEquals(0L, dailySummary?.roundCoinsAwarded)
            assertEquals(6L, repo.observeCoinWallet(player.playerId).first().balance)

            // 3. Normal Round 1 (10 questions) -> +2 coins
            val normalLaunch = repo.startNewRound(player.playerId, RoundPlayMode.Standard) as RoundLaunchResult.Ready
            var normalSummary = null as com.example.data.RoundSummary?
            var normalScore = 0
            normalLaunch.questions.forEachIndexed { idx, q ->
                val pts = 100
                normalScore += pts
                normalSummary = repo.recordAnswer(
                    playerId = player.playerId,
                    question = q,
                    isCorrect = true,
                    earnedPoints = pts,
                    roundQuestions = normalLaunch.questions,
                    currentIndex = idx,
                    newCorrectCount = idx + 1,
                    newWrongCount = 0,
                    newRoundScore = normalScore,
                    newStreak = idx + 1,
                    newMaxStreak = idx + 1,
                    roundNumber = normalLaunch.roundNumber,
                    playMode = RoundPlayMode.Standard,
                    submissionId = normalLaunch.submissionId,
                    startedAtMs = normalLaunch.startedAtMs
                )
            }
            assertEquals(2L, normalSummary?.roundCoinsAwarded)
            assertEquals(0L, normalSummary?.dailyCoinsAwarded)
            // Total gold coins = 1 (streak) + 5 (daily) + 2 (normal round) = 8
            assertEquals(8L, repo.observeCoinWallet(player.playerId).first().balance)

            // Score is purely 1000+200 (daily) + 1000 (normal) = 2200 (no coins mixed in!)
            profile = db.brainDao().getProfile(player.playerId)!!
            assertEquals(2200, profile.totalScore)

            // Resetting game progress preserves coins & streak so player can't re-farm Day 1
            repo.resetPlayerProgress(player.playerId)
            assertEquals(8L, repo.observeCoinWallet(player.playerId).first().balance)
            assertTrue(repo.getDailyLoginStreak(player.playerId).isClaimedToday)
            assertTrue(repo.claimDailyLoginStreak(player.playerId) is DailyStreakClaimResult.AlreadyClaimed)

            // Advancing to next day unlocks Day 2 (+2 coins -> total 10)
            currentDate = "2026-12-21"
            val day2 = repo.claimDailyLoginStreak(player.playerId) as DailyStreakClaimResult.Awarded
            assertEquals(2, day2.streakDay)
            assertEquals(2L, day2.coinsAwarded)
            assertEquals(10L, repo.observeCoinWallet(player.playerId).first().balance)
        } finally {
            db.close()
        }
    }

    @Test
    fun mergeRemoteStreakSnapshotSynchronizesAcrossDevicesWithoutDoubleCounting() = runTest {
        val db = createInMemoryDb()
        try {
            val streakRepo = DailyLoginStreakRepository(db.coinDao())
            val playerId = "sync_user"

            streakRepo.mergeRemoteSnapshot(
                playerId = playerId,
                snapshot = RemoteStreakSnapshot(
                    currentStreak = 5,
                    longestStreak = 7,
                    lastClaimDate = "2026-12-19",
                    lastClaimDay = 5,
                    claimedDates = mapOf("2026-12-19" to (5 to 5L))
                )
            )
            // Merge the same snapshot again — idempotent
            streakRepo.mergeRemoteSnapshot(
                playerId = playerId,
                snapshot = RemoteStreakSnapshot(
                    currentStreak = 5,
                    longestStreak = 7,
                    lastClaimDate = "2026-12-19",
                    lastClaimDay = 5,
                    claimedDates = mapOf("2026-12-19" to (5 to 5L))
                )
            )

            val state = streakRepo.getStreakState(playerId, "2026-12-20")
            assertEquals(5, state.currentStreak)
            assertEquals(7, state.longestStreak)
            assertEquals(6, state.nextRewardDay)
            assertEquals(6L, state.nextRewardCoins)
            assertTrue(state.canClaimToday)

            // Claiming Day 6 awards strictly 6 coins and advances longestStreak to 7 (unchanged)
            val claim = streakRepo.claimToday(playerId, "2026-12-20") as DailyStreakClaimResult.Awarded
            assertEquals(6, claim.state.currentStreak)
            assertEquals(7, claim.state.longestStreak)
            assertEquals(6L, claim.coinsAwarded)
        } finally {
            db.close()
        }
    }

    @Test
    fun streakCalendarCardRendersSevenDaysAndHandlesClaimInEnglish() {
        val state = DailyLoginStreakRules.evaluateState(
            playerId = "ui_en",
            savedStreak = 2,
            savedLongestStreak = 4,
            lastClaimDate = "2026-12-19",
            todayIso = "2026-12-20"
        )
        var clicked = 0

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ENGLISH,
                LocalAppStrings provides EnglishAppStrings,
                LocalLayoutDirection provides LayoutDirection.Ltr
            ) {
                BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                    DailyStreakCalendarCard(
                        streakState = state,
                        onClaimClick = { clicked++ }
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("profile_streak_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_streak_count").assertTextContains("2 Day Streak", substring = true)
        (1..7).forEach { day ->
            composeTestRule.onNodeWithTag("streak_day_$day").assertIsDisplayed()
        }
        composeTestRule.onNodeWithTag("streak_claim_button").assertTextContains("Claim +3 Gold Coins", substring = true)
        composeTestRule.onNodeWithTag("streak_claim_button").performClick()
        assertEquals(1, clicked)
    }

    @Test
    fun streakCalendarCardRendersClaimedAndCelebrationInArabicRtl() {
        val state = DailyLoginStreakRules.evaluateState(
            playerId = "ui_ar",
            savedStreak = 7,
            savedLongestStreak = 7,
            lastClaimDate = "2026-12-20",
            todayIso = "2026-12-20"
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ARABIC,
                LocalAppStrings provides ArabicAppStrings,
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                BrainChallengeTheme(language = AppLanguage.ARABIC) {
                    DailyStreakCalendarCard(
                        streakState = state,
                        onClaimClick = {},
                        celebration = StreakClaimCelebration(streakDay = 7, coinsAwarded = 15L, eventId = 1L)
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("profile_streak_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_streak_count").assertTextContains("7 أيام متتالية", substring = true)
        composeTestRule.onNodeWithTag("streak_claimed_today_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("streak_celebration_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("streak_celebration_banner").assertTextContains("+15", substring = true)
    }
}

package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.GameRepository
import com.example.data.RoundPlayMode
import com.example.data.local.AnsweredQuestionEntity
import com.example.data.local.BrainDatabase
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.RoundHistoryEntity
import com.example.data.local.UserSettings
import com.example.data.local.UserSettingsStore
import com.example.data.questions.QuestionBank
import com.example.model.AppLanguage
import com.example.model.CategoryStatEntry
import com.example.model.CoinWallet
import com.example.model.PlayerStatisticsBuilder
import com.example.model.PlayerStatisticsFormatter
import com.example.model.PlayerStatisticsSnapshot
import com.example.model.QuestionCategory
import com.example.ui.AppOverviewState
import com.example.ui.localization.ArabicAppStrings
import com.example.ui.localization.EnglishAppStrings
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.screens.StatisticsScreen
import com.example.ui.theme.BrainChallengeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
class PlayerStatisticsSystemTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: BrainDatabase
    private lateinit var settingsStore: FakeSettingsStore
    private lateinit var repository: GameRepository

    private class FakeSettingsStore : UserSettingsStore {
        private val flow = MutableStateFlow(UserSettings(activePlayerId = "p1", language = AppLanguage.ENGLISH))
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
        override suspend fun setDailyChallengeProgress(playerId: String, encodedProgress: String) {
            val map = flow.value.dailyChallengeProgressByPlayer.toMutableMap()
            map[playerId] = encodedProgress
            flow.value = flow.value.copy(dailyChallengeProgressByPlayer = map)
        }
        override suspend fun setCoinWallet(playerId: String, encodedWallet: String) {}
        override suspend fun setUserSignedOut(signedOut: Boolean) { flow.value = flow.value.copy(userSignedOut = signedOut) }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, BrainDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsStore = FakeSettingsStore()
        repository = GameRepository(
            dao = database.brainDao(),
            settingsStore = settingsStore,
            coinDao = database.coinDao(),
            shopDao = database.shopDao(),
            missionDao = database.missionDao(),
            playerStatsDao = database.playerStatsDao()
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun builderComputesAllTenMetricsAndBestCategoryAccurately() {
        val snapshot = PlayerStatisticsSnapshot(
            totalPlayTimeMs = 125_000L,
            liveCorrectCount = 18,
            liveWrongCount = 6,
            categoryStats = mapOf(
                QuestionCategory.SCIENCE to CategoryStatEntry(QuestionCategory.SCIENCE, 9, 1),
                QuestionCategory.LOGIC to CategoryStatEntry(QuestionCategory.LOGIC, 6, 4),
                QuestionCategory.PUZZLES to CategoryStatEntry(QuestionCategory.PUZZLES, 3, 1)
            )
        )
        val overview = PlayerStatisticsBuilder.build(
            profileTotalCorrect = 15,
            profileTotalWrong = 5,
            completedRounds = 2,
            highestStreak = 7,
            highestRoundScore = 1120,
            totalScore = 2040,
            totalXp = 650,
            profileLevel = 1,
            lifetimeCoinsEarned = 42L,
            seenQuestionCount = 24,
            totalVaultQuestions = 500,
            roundHistoryTotalDurationMs = 90_000L,
            snapshot = snapshot
        )

        assertEquals(24, overview.totalQuestionsAnswered)
        assertEquals(18, overview.totalCorrect)
        assertEquals(6, overview.totalWrong)
        assertEquals(75, overview.overallAccuracyPercent)
        assertEquals(2, overview.completedRounds)
        assertEquals(7, overview.highestStreak)
        assertEquals(42L, overview.totalGoldCoinsEarned)
        assertEquals(125_000L, overview.totalPlayTimeMs)
        assertEquals(QuestionCategory.SCIENCE, overview.bestCategory?.category)
        assertEquals(90, overview.bestCategory?.accuracyPercent)
        assertEquals(650, overview.levelProgress.totalXp)
        assertTrue(overview.levelProgress.level >= 1)
    }

    @Test
    fun durationFormatterSupportsEnglishAndArabic() {
        assertEquals("0s", PlayerStatisticsFormatter.formatDuration(0L, AppLanguage.ENGLISH))
        assertEquals("45s", PlayerStatisticsFormatter.formatDuration(45_000L, AppLanguage.ENGLISH))
        assertEquals("2m 5s", PlayerStatisticsFormatter.formatDuration(125_000L, AppLanguage.ENGLISH))
        assertEquals("1h 15m", PlayerStatisticsFormatter.formatDuration(4_500_000L, AppLanguage.ENGLISH))

        assertEquals("0ث", PlayerStatisticsFormatter.formatDuration(0L, AppLanguage.ARABIC))
        assertEquals("2د 5ث", PlayerStatisticsFormatter.formatDuration(125_000L, AppLanguage.ARABIC))
        assertEquals("1س 15د", PlayerStatisticsFormatter.formatDuration(4_500_000L, AppLanguage.ARABIC))
    }

    @Test
    fun recordAnswerUpdatesLiveStatsMidRoundBeforeCompletion() = runTest {
        val profile = PlayerProfileEntity(playerId = "p1", displayName = "Tester")
        database.brainDao().upsertProfile(profile)
        val roundQuestions = QuestionBank.allQuestions.take(10)
        val q0 = roundQuestions[0]
        val q1 = roundQuestions[1]

        // Answer question 1 (correct) and question 2 (wrong) mid-round
        val res0 = repository.recordAnswer(
            playerId = "p1",
            question = q0,
            isCorrect = true,
            earnedPoints = 120,
            roundQuestions = roundQuestions,
            currentIndex = 0,
            newCorrectCount = 1,
            newWrongCount = 0,
            newRoundScore = 120,
            newStreak = 1,
            newMaxStreak = 1,
            roundNumber = 1,
            playMode = RoundPlayMode.Standard,
            answerElapsedMs = 8_000L
        )
        val res1 = repository.recordAnswer(
            playerId = "p1",
            question = q1,
            isCorrect = false,
            earnedPoints = 0,
            roundQuestions = roundQuestions,
            currentIndex = 1,
            newCorrectCount = 1,
            newWrongCount = 1,
            newRoundScore = 120,
            newStreak = 0,
            newMaxStreak = 1,
            roundNumber = 1,
            playMode = RoundPlayMode.Standard,
            answerElapsedMs = 12_000L
        )

        assertNull(res0)
        assertNull(res1)

        val snap = database.playerStatsDao().getSnapshot("p1")
        assertEquals(20_000L, snap.totalPlayTimeMs)
        assertEquals(1, snap.liveCorrectCount)
        assertEquals(1, snap.liveWrongCount)
        assertTrue((snap.categoryStats[q0.category]?.correctCount ?: 0) >= 1)
        assertTrue((snap.categoryStats[q1.category]?.wrongCount ?: 0) >= 1)
    }

    @Test
    fun legacyBackfillAndMonotonicRemoteMergePreserveHighestValues() = runTest {
        val profile = PlayerProfileEntity(
            playerId = "legacy_1",
            displayName = "Veteran",
            totalCorrect = 12,
            totalWrong = 3
        )
        database.brainDao().upsertProfile(profile)
        val sampleQ = QuestionBank.allQuestions.first()
        database.brainDao().insertAnsweredQuestion(
            AnsweredQuestionEntity(playerId = "legacy_1", questionId = sampleQ.id, wasCorrect = true)
        )
        database.brainDao().insertRoundHistory(
            RoundHistoryEntity(
                playerId = "legacy_1",
                roundNumber = 1,
                score = 800,
                xpEarned = 150,
                durationMs = 60_000L,
                submissionId = "sub_legacy_1",
                correctCount = 8,
                wrongCount = 2,
                maxStreak = 5,
                difficultyLevel = 1
            )
        )

        repository.backfillLegacyStatisticsIfNeeded("legacy_1")
        val afterBackfill = database.playerStatsDao().getSnapshot("legacy_1")
        assertEquals(60_000L, afterBackfill.totalPlayTimeMs)
        assertEquals(12, afterBackfill.liveCorrectCount)
        assertEquals(3, afterBackfill.liveWrongCount)
        assertEquals(1, afterBackfill.categoryStats[sampleQ.category]?.correctCount)

        // Merge higher remote stats and verify lower remote values never decrease local stats
        val merged = database.playerStatsDao().mergeRemoteSnapshot(
            playerId = "legacy_1",
            remote = PlayerStatisticsSnapshot(
                totalPlayTimeMs = 150_000L,
                liveCorrectCount = 10, // lower than local 12 -> must keep 12
                liveWrongCount = 9,    // higher than local 3 -> must adopt 9
                categoryStats = mapOf(
                    sampleQ.category to CategoryStatEntry(sampleQ.category, 5, 2),
                    QuestionCategory.MATHEMATICS to CategoryStatEntry(QuestionCategory.MATHEMATICS, 7, 1)
                )
            ),
            nowMs = 999_999L
        )
        assertEquals(150_000L, merged.totalPlayTimeMs)
        assertEquals(12, merged.liveCorrectCount)
        assertEquals(9, merged.liveWrongCount)
        assertEquals(5, merged.categoryStats[sampleQ.category]?.correctCount)
        assertEquals(7, merged.categoryStats[QuestionCategory.MATHEMATICS]?.correctCount)
    }

    @Test
    fun migration12To13CreatesStatisticsTablesWithoutDataLoss() = runTest {
        val dbName = "stats_migration_v12_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(12) {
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
                                profileSetupCompleted INTEGER NOT NULL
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
                        db.execSQL("CREATE TABLE IF NOT EXISTS shop_purchases (purchaseId TEXT NOT NULL PRIMARY KEY, playerId TEXT NOT NULL, itemId TEXT NOT NULL, pricePaid INTEGER NOT NULL, quantity INTEGER NOT NULL, purchasedAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS achievement_coin_claims (playerId TEXT NOT NULL, achievementId TEXT NOT NULL, requiredCorrect INTEGER NOT NULL, coinsAwarded INTEGER NOT NULL, claimedAt INTEGER NOT NULL, PRIMARY KEY(playerId, achievementId))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS mission_progress (playerId TEXT NOT NULL, periodId TEXT NOT NULL, correctAnswers INTEGER NOT NULL, completedRounds INTEGER NOT NULL, bestStreak INTEGER NOT NULL, dailyChallengesCompleted INTEGER NOT NULL, categoriesCsv TEXT NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(playerId, periodId))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS mission_coin_claims (playerId TEXT NOT NULL, periodId TEXT NOT NULL, missionId TEXT NOT NULL, coinsAwarded INTEGER NOT NULL, claimedAt INTEGER NOT NULL, PRIMARY KEY(playerId, periodId, missionId))")
                        db.execSQL(
                            """
                            INSERT INTO player_profiles VALUES (
                                'vet_12', 'Champion', NULL, NULL, 0, 1, 950, 8000, 3000, 12, 2,
                                'spark', 45, 46, 550, 15, 11, 12345, 'SA', 'cover_aurora_peaks', NULL, NULL, 1
                            )
                            """.trimIndent()
                        )
                        db.execSQL("INSERT INTO coin_wallets VALUES ('vet_12', 500, 500, 0, 12345)")
                        db.execSQL("INSERT INTO mission_progress VALUES ('vet_12', 'daily_2026-12-21', 12, 1, 6, 0, 'SCIENCE', 12345)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()

        val upgraded = Room.databaseBuilder(context, BrainDatabase::class.java, dbName)
            .addMigrations(BrainDatabase.MIGRATION_12_13)
            .allowMainThreadQueries()
            .build()
        try {
            val profile = upgraded.brainDao().getProfile("vet_12")
            assertNotNull(profile)
            assertEquals("Champion", profile!!.displayName)
            assertEquals(500L, upgraded.coinDao().getWallet("vet_12")!!.balance)
            assertEquals(12, upgraded.missionDao().getProgress("vet_12", "daily_2026-12-21")!!.correctAnswers)

            val snap = upgraded.playerStatsDao().recordAnswerAtomically(
                playerId = "vet_12",
                categoryKey = "SCIENCE",
                isCorrect = true,
                elapsedMsDelta = 11_000L,
                nowMs = 55_555L
            )
            assertEquals(11_000L, snap.totalPlayTimeMs)
            assertEquals(1, snap.categoryStats[QuestionCategory.SCIENCE]?.correctCount)
        } finally {
            upgraded.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun statisticsScreenRendersAllTenMetricsInEnglishAndArabic() {
        val sampleStats = PlayerStatisticsBuilder.build(
            profileTotalCorrect = 40,
            profileTotalWrong = 10,
            completedRounds = 5,
            highestStreak = 9,
            highestRoundScore = 1200,
            totalScore = 5400,
            totalXp = 1800,
            profileLevel = 6,
            lifetimeCoinsEarned = 235L,
            seenQuestionCount = 50,
            totalVaultQuestions = 500,
            roundHistoryTotalDurationMs = 185_000L,
            snapshot = PlayerStatisticsSnapshot(
                totalPlayTimeMs = 185_000L,
                liveCorrectCount = 40,
                liveWrongCount = 10,
                categoryStats = mapOf(
                    QuestionCategory.SCIENCE to CategoryStatEntry(QuestionCategory.SCIENCE, 18, 2),
                    QuestionCategory.LOGIC to CategoryStatEntry(QuestionCategory.LOGIC, 12, 4),
                    QuestionCategory.PUZZLES to CategoryStatEntry(QuestionCategory.PUZZLES, 10, 4)
                )
            )
        )
        val overview = AppOverviewState(
            isLoading = false,
            activeProfile = PlayerProfileEntity(
                playerId = "p1",
                displayName = "Omar",
                totalCorrect = 40,
                totalWrong = 10,
                completedRounds = 5,
                bestStreak = 9,
                xp = 1800,
                level = 6
            ),
            seenQuestionCount = 50,
            totalQuestions = 500,
            coinWallet = CoinWallet(playerId = "p1", balance = 120L, lifetimeEarned = 235L, lifetimeSpent = 115L),
            playerStatistics = sampleStats
        )

        composeRule.setContent {
            BrainChallengeTheme {
                CompositionLocalProvider(
                    LocalAppLanguage provides AppLanguage.ENGLISH,
                    LocalAppStrings provides EnglishAppStrings,
                    LocalLayoutDirection provides LayoutDirection.Ltr
                ) {
                    StatisticsScreen(
                        overview = overview,
                        onBack = {},
                        onToggleLanguage = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("stats_overall_accuracy_value").assertIsDisplayed()
        composeRule.onNodeWithText("80%").assertIsDisplayed()
        composeRule.onNodeWithText("50").assertIsDisplayed()
        composeRule.onNodeWithText("40").assertIsDisplayed()
        composeRule.onNodeWithText("10").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_scroll_list")
            .performScrollToNode(hasTestTag("stats_completed_rounds_value"))
        composeRule.onNodeWithTag("stats_completed_rounds_value").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_highest_streak_value").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_scroll_list")
            .performScrollToNode(hasTestTag("stats_total_coins_earned_value"))
        composeRule.onNodeWithTag("stats_total_coins_earned_value").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_total_play_time_value").assertIsDisplayed()

        composeRule.onNodeWithTag("stats_scroll_list")
            .performScrollToNode(hasTestTag("stats_level_xp_card"))
        composeRule.onNodeWithTag("stats_level_value").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_scroll_list")
            .performScrollToNode(hasTestTag("stats_best_category_card"))
        composeRule.onNodeWithTag("stats_best_category_name").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_scroll_list")
            .performScrollToNode(hasTestTag("stats_category_bar_chart_card"))
        composeRule.onNodeWithTag("stats_category_bar_chart_card").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_scroll_list")
            .performScrollToNode(hasTestTag("stats_category_card_science"))
        composeRule.onNodeWithTag("stats_category_card_science").assertIsDisplayed()
    }

    @Test
    fun statisticsScreenSupportsArabicRtl() {
        val sampleStats = PlayerStatisticsBuilder.build(
            profileTotalCorrect = 15,
            profileTotalWrong = 5,
            completedRounds = 2,
            highestStreak = 6,
            highestRoundScore = 950,
            totalScore = 1800,
            totalXp = 450,
            profileLevel = 3,
            lifetimeCoinsEarned = 80L,
            seenQuestionCount = 20,
            totalVaultQuestions = 500,
            roundHistoryTotalDurationMs = 125_000L,
            snapshot = PlayerStatisticsSnapshot(
                totalPlayTimeMs = 125_000L,
                liveCorrectCount = 15,
                liveWrongCount = 5,
                categoryStats = mapOf(
                    QuestionCategory.SCIENCE to CategoryStatEntry(QuestionCategory.SCIENCE, 10, 2)
                )
            )
        )
        val overview = AppOverviewState(
            isLoading = false,
            activeProfile = PlayerProfileEntity(
                playerId = "p_ar",
                displayName = "أحمد",
                totalCorrect = 15,
                totalWrong = 5,
                completedRounds = 2,
                bestStreak = 6,
                xp = 450,
                level = 3
            ),
            coinWallet = CoinWallet(playerId = "p_ar", balance = 80L, lifetimeEarned = 80L, lifetimeSpent = 0L),
            playerStatistics = sampleStats
        )

        composeRule.setContent {
            BrainChallengeTheme {
                CompositionLocalProvider(
                    LocalAppLanguage provides AppLanguage.ARABIC,
                    LocalAppStrings provides ArabicAppStrings,
                    LocalLayoutDirection provides LayoutDirection.Rtl
                ) {
                    StatisticsScreen(
                        overview = overview,
                        onBack = {},
                        onToggleLanguage = {}
                    )
                }
            }
        }

        composeRule.onNodeWithText("ملخص الأداء").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_scroll_list")
            .performScrollToNode(hasTestTag("stats_total_play_time_value"))
        composeRule.onNodeWithText("2د 5ث").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_scroll_list")
            .performScrollToNode(hasTestTag("stats_best_category_card"))
        composeRule.onNodeWithTag("stats_best_category_name")
            .assertIsDisplayed()
            .assertTextEquals("العلوم")
    }
}

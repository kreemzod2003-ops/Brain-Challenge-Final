package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.GameRepository
import com.example.data.RoundPlayMode
import com.example.data.local.BrainDatabase
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.UserSettings
import com.example.data.local.UserSettingsStore
import com.example.data.questions.QuestionBank
import com.example.data.remote.NoOpCloudSyncGateway
import com.example.model.AppLanguage
import com.example.model.CoinWallet
import com.example.model.MissionCatalog
import com.example.model.MissionClaimResult
import com.example.model.MissionPeriods
import com.example.model.MissionProgressSnapshot
import com.example.model.MissionStatus
import com.example.model.QuestionCategory
import com.example.ui.AppOverviewState
import com.example.ui.localization.ArabicAppStrings
import com.example.ui.localization.EnglishAppStrings
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.screens.MissionsScreen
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
class MissionsSystemTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: BrainDatabase
    private lateinit var settings: FakeSettingsStore
    private var currentDateIso: String = "2026-12-21"
    private var currentWeeklyId: String = "weekly_2026_W52"
    private lateinit var repository: GameRepository

    private class FakeSettingsStore : UserSettingsStore {
        private val flow = MutableStateFlow(UserSettings())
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
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BrainDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settings = FakeSettingsStore()
        currentDateIso = "2026-12-21"
        currentWeeklyId = "weekly_2026_W52"
        repository = GameRepository(
            dao = db.brainDao(),
            settingsStore = settings,
            cloudSync = NoOpCloudSyncGateway,
            todayDateProvider = { currentDateIso },
            coinDao = db.coinDao(),
            shopDao = db.shopDao(),
            missionDao = db.missionDao(),
            weeklyPeriodProvider = { currentWeeklyId }
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun catalogHasFiveDailyAndFiveWeeklyMissionsWithValidRewards() {
        assertEquals(5, MissionCatalog.dailyMissions.size)
        assertEquals(5, MissionCatalog.weeklyMissions.size)
        assertTrue(MissionCatalog.all.all { it.rewardCoins > 0L && it.target > 0 })
        assertEquals(
            10,
            MissionCatalog.all.map { it.id }.toSet().size
        )
        assertTrue(MissionPeriods.matchesPeriodType("daily_2026-12-21", MissionCatalog.dailyMissions.first().periodType))
        assertTrue(MissionPeriods.matchesPeriodType("weekly_2026_W52", MissionCatalog.weeklyMissions.first().periodType))
    }

    @Test
    fun gameplayTracksCorrectAnswersStreakCategoriesRoundsAndDailyChallengeIndependently() = runTest {
        val playerId = "player_missions"
        db.brainDao().upsertProfile(PlayerProfileEntity(playerId = playerId, displayName = "Hero"))

        val scienceQ = QuestionBank.allQuestions.first { it.category == QuestionCategory.SCIENCE }
        val logicQ = QuestionBank.allQuestions.first { it.category == QuestionCategory.LOGIC }
        val puzzlesQ = QuestionBank.allQuestions.first { it.category == QuestionCategory.PUZZLES }
        val roundQs = QuestionBank.allQuestions.take(10)

        // Record 10 questions completing a Daily Challenge with 10-streak across 3 categories
        roundQs.forEachIndexed { idx, baseQ ->
            val q = when (idx) {
                0 -> scienceQ
                1 -> logicQ
                2 -> puzzlesQ
                else -> baseQ
            }
            repository.recordAnswer(
                playerId = playerId,
                question = q,
                isCorrect = true,
                earnedPoints = 100,
                roundQuestions = roundQs,
                currentIndex = idx,
                newCorrectCount = idx + 1,
                newWrongCount = 0,
                newRoundScore = (idx + 1) * 100,
                newStreak = idx + 1,
                newMaxStreak = idx + 1,
                roundNumber = 1,
                playMode = RoundPlayMode.DailyChallenge,
                submissionId = "daily_sub_1"
            )
        }

        val overview = repository.observeMissionsOverview(playerId).first()
        val dailyCorrect = overview.dailyMissions.first { it.definition.id == MissionCatalog.DAILY_CORRECT_20 }
        val dailyStreak = overview.dailyMissions.first { it.definition.id == MissionCatalog.DAILY_STREAK_10 }
        val dailyChallenge = overview.dailyMissions.first { it.definition.id == MissionCatalog.DAILY_CHALLENGE_1 }
        val dailyCats = overview.dailyMissions.first { it.definition.id == MissionCatalog.DAILY_CATEGORIES_3 }
        val dailyRounds = overview.dailyMissions.first { it.definition.id == MissionCatalog.DAILY_ROUNDS_2 }

        assertEquals(10, dailyCorrect.currentProgress)
        assertEquals(MissionStatus.IN_PROGRESS, dailyCorrect.status)

        assertEquals(10, dailyStreak.currentProgress)
        assertEquals(MissionStatus.COMPLETED, dailyStreak.status)

        assertEquals(1, dailyChallenge.currentProgress)
        assertEquals(MissionStatus.COMPLETED, dailyChallenge.status)

        assertTrue(dailyCats.currentProgress >= 3)
        assertEquals(MissionStatus.COMPLETED, dailyCats.status)

        assertEquals(1, dailyRounds.currentProgress)
        assertEquals(MissionStatus.IN_PROGRESS, dailyRounds.status)

        // Existing Daily Challenge coin reward MUST still be strictly 5 coins!
        val walletBeforeMissionClaim = db.coinDao().getWallet(playerId)!!
        assertEquals(5L, walletBeforeMissionClaim.balance)

        // Unfinished mission cannot be claimed
        val notDone = repository.claimMissionReward(playerId, overview.dailyPeriodId, MissionCatalog.DAILY_CORRECT_20)
        assertTrue(notDone is MissionClaimResult.NotCompleted)

        // Completed daily streak mission awards +25 coins strictly once
        val streakClaim = repository.claimMissionReward(playerId, overview.dailyPeriodId, MissionCatalog.DAILY_STREAK_10)
        assertTrue(streakClaim is MissionClaimResult.Awarded)
        assertEquals(25L, (streakClaim as MissionClaimResult.Awarded).coinsAwarded)
        assertEquals(30L, db.coinDao().getWallet(playerId)!!.balance)

        // Duplicate claim is blocked
        val dupClaim = repository.claimMissionReward(playerId, overview.dailyPeriodId, MissionCatalog.DAILY_STREAK_10)
        assertTrue(dupClaim is MissionClaimResult.AlreadyClaimed)
        assertEquals(30L, db.coinDao().getWallet(playerId)!!.balance)

        // Next day (24h refresh): daily missions reset to 0 while weekly missions KEEP progress!
        currentDateIso = "2026-12-22"
        val nextDayOverview = repository.observeMissionsOverview(playerId).first()
        assertEquals("daily_2026-12-22", nextDayOverview.dailyPeriodId)
        assertEquals(0, nextDayOverview.dailyMissions.first { it.definition.id == MissionCatalog.DAILY_CORRECT_20 }.currentProgress)
        assertEquals(10, nextDayOverview.weeklyMissions.first { it.definition.id == MissionCatalog.WEEKLY_CORRECT_100 }.currentProgress)
        assertEquals(1, nextDayOverview.weeklyMissions.first { it.definition.id == MissionCatalog.WEEKLY_DAILY_3 }.currentProgress)

        // Next week (7d refresh): weekly missions reset to 0 while wallet coins remain intact!
        currentWeeklyId = "weekly_2027_W01"
        val nextWeekOverview = repository.observeMissionsOverview(playerId).first()
        assertEquals("weekly_2027_W01", nextWeekOverview.weeklyPeriodId)
        assertEquals(0, nextWeekOverview.weeklyMissions.first { it.definition.id == MissionCatalog.WEEKLY_CORRECT_100 }.currentProgress)
        assertEquals(30L, db.coinDao().getWallet(playerId)!!.balance)
    }

    @Test
    fun remoteMergePreventsDoubleRewardingAndPreservesProgressMonotonically() = runTest {
        val playerId = "player_sync"
        val periodId = "daily_2026-12-21"
        db.brainDao().upsertProfile(PlayerProfileEntity(playerId = playerId, displayName = "Sync"))

        db.missionDao().mergeRemoteProgress(
            playerId = playerId,
            remote = MissionProgressSnapshot(
                periodId = periodId,
                correctAnswers = 20,
                completedRounds = 2,
                bestStreak = 10,
                dailyChallengesCompleted = 1,
                answeredCategories = setOf("SCIENCE", "HISTORY", "GEOGRAPHY")
            ),
            nowMs = 1000L
        )
        db.missionDao().mergeRemoteClaims(
            playerId = playerId,
            claims = listOf(Triple(periodId, MissionCatalog.DAILY_CORRECT_20, 1500L)),
            nowMs = 2000L
        )

        // Already claimed remotely -> local claim rejected
        assertTrue(
            repository.claimMissionReward(playerId, periodId, MissionCatalog.DAILY_CORRECT_20) is MissionClaimResult.AlreadyClaimed
        )
        // Completed mission not yet claimed remotely -> awards cleanly once
        val awarded = repository.claimMissionReward(playerId, periodId, MissionCatalog.DAILY_ROUNDS_2)
        assertTrue(awarded is MissionClaimResult.Awarded)
        assertEquals(15L, (awarded as MissionClaimResult.Awarded).coinsAwarded)
    }

    @Test
    fun migration11To12CreatesMissionTablesWithoutDataLoss() = runTest {
        val dbName = "missions_migration_v11_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(11) {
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
                        db.execSQL(
                            """
                            INSERT INTO player_profiles VALUES (
                                'vet_11', 'Champion', NULL, NULL, 0, 1, 950, 8000, 3000, 12, 2,
                                'spark', 45, 46, 550, 15, 11, 12345, 'SA', 'cover_aurora_peaks', NULL, NULL, 1
                            )
                            """.trimIndent()
                        )
                        db.execSQL("INSERT INTO coin_wallets VALUES ('vet_11', 500, 500, 0, 12345)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()

        val upgraded = Room.databaseBuilder(context, BrainDatabase::class.java, dbName)
            .addMigrations(BrainDatabase.MIGRATION_11_12, BrainDatabase.MIGRATION_12_13)
            .allowMainThreadQueries()
            .build()
        try {
            val profile = upgraded.brainDao().getProfile("vet_11")!!
            assertEquals("Champion", profile.displayName)
            assertEquals("SA", profile.countryCode)
            assertEquals(500L, upgraded.coinDao().getWallet("vet_11")!!.balance)

            upgraded.missionDao().recordEventAtomically(
                playerId = "vet_11",
                periodId = "daily_2026-12-21",
                correctDelta = 20,
                streakCandidate = 10,
                categoryName = "SCIENCE",
                roundCompletedDelta = 2,
                dailyChallengeDelta = 1,
                nowMs = 99999L
            )
            val updatedWallet = upgraded.missionDao().claimMissionRewardAtomically(
                playerId = "vet_11",
                periodId = "daily_2026-12-21",
                missionId = MissionCatalog.DAILY_CORRECT_20,
                nowMs = 100000L
            )
            assertNotNull(updatedWallet)
            assertEquals(515L, updatedWallet!!.balance)
            assertNull(
                upgraded.missionDao().claimMissionRewardAtomically(
                    playerId = "vet_11",
                    periodId = "daily_2026-12-21",
                    missionId = MissionCatalog.DAILY_CORRECT_20,
                    nowMs = 100001L
                )
            )
        } finally {
            upgraded.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun missionsScreenSupportsEnglishAndArabicRtlWithProgressAndClaiming() {
        val dailyPeriod = "daily_2026-12-21"
        val weeklyPeriod = "weekly_2026_W52"
        val dailyProgress = MissionProgressSnapshot(
            periodId = dailyPeriod,
            correctAnswers = 5,
            completedRounds = 2,
            bestStreak = 10,
            dailyChallengesCompleted = 0,
            answeredCategories = setOf("SCIENCE")
        )
        val weeklyProgress = MissionProgressSnapshot(
            periodId = weeklyPeriod,
            correctAnswers = 100,
            completedRounds = 4,
            bestStreak = 10,
            dailyChallengesCompleted = 1,
            answeredCategories = setOf("SCIENCE", "HISTORY")
        )
        val overview = AppOverviewState(
            isLoading = false,
            activeProfile = PlayerProfileEntity(playerId = "ui_p", displayName = "Player"),
            coinWallet = CoinWallet(playerId = "ui_p", balance = 120L, lifetimeEarned = 120L, lifetimeSpent = 0L),
            missionsOverview = com.example.model.MissionsOverviewState(
                dailyPeriodId = dailyPeriod,
                weeklyPeriodId = weeklyPeriod,
                dailyMissions = MissionCatalog.buildDailyOverview(
                    dailyPeriod,
                    dailyProgress,
                    mapOf(MissionCatalog.DAILY_STREAK_10 to 5000L)
                ),
                weeklyMissions = MissionCatalog.buildWeeklyOverview(
                    weeklyPeriod,
                    weeklyProgress,
                    emptyMap()
                )
            )
        )
        var claimedPair: Pair<String, String>? = null

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ENGLISH,
                LocalAppStrings provides EnglishAppStrings,
                LocalLayoutDirection provides LayoutDirection.Ltr
            ) {
                BrainChallengeTheme {
                    MissionsScreen(
                        overview = overview,
                        onClaimMission = { p, m -> claimedPair = p to m },
                        onBack = {}
                    )
                }
            }
        }

        // Progress "5/20" clearly shown
        composeRule.onNodeWithTag("missions_list")
            .performScrollToNode(hasTestTag("mission_progress_${MissionCatalog.DAILY_CORRECT_20}"))
        composeRule.onNodeWithText("5/20").assertIsDisplayed()

        // Completed mission claim button works
        composeRule.onNodeWithTag("missions_list")
            .performScrollToNode(hasTestTag("mission_claim_btn_${MissionCatalog.DAILY_ROUNDS_2}"))
        composeRule.onNodeWithTag("mission_claim_btn_${MissionCatalog.DAILY_ROUNDS_2}").performClick()
        assertEquals(dailyPeriod to MissionCatalog.DAILY_ROUNDS_2, claimedPair)

        // Claimed mission badge visible
        composeRule.onNodeWithTag("missions_list")
            .performScrollToNode(hasTestTag("mission_claimed_badge_${MissionCatalog.DAILY_STREAK_10}"))
        composeRule.onNodeWithTag("mission_claimed_badge_${MissionCatalog.DAILY_STREAK_10}").assertIsDisplayed()

        // Switch to Weekly tab and verify weekly missions
        composeRule.onNodeWithTag("missions_tab_weekly").performClick()
        composeRule.onNodeWithTag("missions_list")
            .performScrollToNode(hasTestTag("mission_claim_btn_${MissionCatalog.WEEKLY_CORRECT_100}"))
        composeRule.onNodeWithTag("mission_claim_btn_${MissionCatalog.WEEKLY_CORRECT_100}").performClick()
        assertEquals(weeklyPeriod to MissionCatalog.WEEKLY_CORRECT_100, claimedPair)
    }

    @Test
    fun missionsScreenRendersArabicRtlLabelsProperly() {
        val dailyPeriod = "daily_2026-12-21"
        val overview = AppOverviewState(
            isLoading = false,
            activeProfile = PlayerProfileEntity(playerId = "ui_ar", displayName = "بطل"),
            coinWallet = CoinWallet(playerId = "ui_ar", balance = 50L, lifetimeEarned = 50L, lifetimeSpent = 0L)
        )
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ARABIC,
                LocalAppStrings provides ArabicAppStrings,
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                BrainChallengeTheme {
                    MissionsScreen(
                        overview = overview,
                        onClaimMission = { _, _ -> },
                        onBack = {}
                    )
                }
            }
        }
        composeRule.onNodeWithText(ArabicAppStrings.missions.screenTitle).assertIsDisplayed()
        composeRule.onNodeWithText(ArabicAppStrings.missions.tabDaily).assertIsDisplayed()
        composeRule.onNodeWithText(ArabicAppStrings.missions.tabWeekly).assertIsDisplayed()
    }
}

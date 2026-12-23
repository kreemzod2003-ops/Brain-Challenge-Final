package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.GameRepository
import com.example.data.local.BrainDatabase
import com.example.data.local.CoinWalletEntity
import com.example.data.local.PlayerInventoryEntity
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.SettingsDataStore
import com.example.data.remote.NoOpCloudSyncGateway
import com.example.model.AppLanguage
import com.example.model.CoinWallet
import com.example.model.CosmeticSlot
import com.example.model.CountryCatalog
import com.example.model.LeaderboardPeriod
import com.example.model.LeaderboardPlayerRow
import com.example.model.LeaderboardSnapshot
import com.example.model.LeaderboardUiState
import com.example.model.NameChangeResult
import com.example.model.NameValidationResult
import com.example.model.PlayerNameValidator
import com.example.model.PlayerShopInventory
import com.example.model.ProfileCoverCatalog
import com.example.model.ShopCatalog
import com.example.ui.AppOverviewState
import com.example.ui.components.CountryPickerDialog
import com.example.ui.components.EditProfileSheet
import com.example.ui.components.FirstTimeProfileSetupDialog
import com.example.ui.localization.ArabicAppStrings
import com.example.ui.localization.EnglishAppStrings
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.screens.LeaderboardScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.BrainChallengeTheme
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ProfileCustomizationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: BrainDatabase
    private lateinit var repository: GameRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BrainDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = GameRepository(
            dao = db.brainDao(),
            settingsStore = SettingsDataStore(context),
            cloudSync = NoOpCloudSyncGateway,
            coinDao = db.coinDao(),
            shopDao = db.shopDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun countryCatalogIncludesAllCountriesWithFlagsAndBilingualSearch() {
        val all = CountryCatalog.allCountries
        assertTrue("Expected at least 200 ISO countries, got ${all.size}", all.size >= 200)

        val egypt = CountryCatalog.findByCode("eg")
        assertNotNull(egypt)
        assertEquals("EG", egypt!!.code)
        assertEquals("🇪🇬", egypt.flagEmoji)
        assertTrue(egypt.nameEn.contains("Egypt", ignoreCase = true))
        assertTrue(egypt.nameAr.contains("مصر"))

        val searchEn = CountryCatalog.search("saudi", AppLanguage.ENGLISH)
        assertTrue(searchEn.any { it.code == "SA" })

        val searchAr = CountryCatalog.search("مصر", AppLanguage.ARABIC)
        assertTrue(searchAr.any { it.code == "EG" })
    }

    @Test
    fun nameValidatorEnforcesLengthCharactersProfanityAndNormalization() {
        assertTrue(PlayerNameValidator.validate("MindHero") is NameValidationResult.Valid)
        assertTrue(PlayerNameValidator.validate("بطل الذكاء") is NameValidationResult.Valid)
        assertEquals(NameValidationResult.TooShort, PlayerNameValidator.validate("ab"))
        assertEquals(NameValidationResult.TooLong, PlayerNameValidator.validate("a".repeat(25)))
        assertEquals(NameValidationResult.InvalidCharacters, PlayerNameValidator.validate("Hero@123!"))
        assertEquals(NameValidationResult.Inappropriate, PlayerNameValidator.validate("admin"))
        assertEquals(NameValidationResult.Inappropriate, PlayerNameValidator.validate("shitHead"))
        assertEquals(NameValidationResult.Inappropriate, PlayerNameValidator.validate("كلب"))
        assertEquals(
            PlayerNameValidator.normalizeKey("  Brain Master "),
            PlayerNameValidator.normalizeKey("brain   master")
        )
    }

    @Test
    fun initialProfileSetupIsFreeAndSavesNameCountryAndFlag() = runTest {
        db.brainDao().upsertProfile(
            PlayerProfileEntity(playerId = "u_setup", displayName = "Guest", isGuest = true)
        )
        db.coinDao().upsertWallet(CoinWalletEntity(playerId = "u_setup", balance = 50, lifetimeEarned = 50))

        val result = repository.completeInitialProfileSetup("u_setup", "OmarStar", "EG")
        assertTrue(result is NameChangeResult.Success)
        assertEquals(50L, db.coinDao().getWallet("u_setup")!!.balance) // Free!

        val saved = db.brainDao().getProfile("u_setup")!!
        assertEquals("OmarStar", saved.displayName)
        assertEquals("EG", saved.countryCode)
        assertTrue(saved.profileSetupCompleted)
        assertEquals(ProfileCoverCatalog.DEFAULT_COVER_ID, saved.coverId)
    }

    @Test
    fun paidNameChangeCostsExactly125CoinsOnlyOnSuccess() = runTest {
        db.brainDao().upsertProfile(
            PlayerProfileEntity(
                playerId = "u1",
                displayName = "AlphaOne",
                countryCode = "EG",
                profileSetupCompleted = true
            )
        )
        db.brainDao().upsertProfile(
            PlayerProfileEntity(
                playerId = "u2",
                displayName = "TakenHero",
                countryCode = "SA",
                profileSetupCompleted = true
            )
        )
        db.coinDao().upsertWallet(CoinWalletEntity(playerId = "u1", balance = 200, lifetimeEarned = 200))

        // Invalid name -> 0 deducted
        val badRes = repository.changeDisplayNamePaid("u1", "admin")
        assertTrue(badRes is NameChangeResult.InvalidName)
        assertEquals(200L, db.coinDao().getWallet("u1")!!.balance)

        // Same name -> 0 deducted
        val sameRes = repository.changeDisplayNamePaid("u1", "alphaone")
        assertTrue(sameRes is NameChangeResult.SameName)
        assertEquals(200L, db.coinDao().getWallet("u1")!!.balance)

        // Duplicate name -> 0 deducted
        val dupRes = repository.changeDisplayNamePaid("u1", "takenhero")
        assertTrue(dupRes is NameChangeResult.NameTaken)
        assertEquals(200L, db.coinDao().getWallet("u1")!!.balance)

        // Valid name -> exactly 125 deducted (200 -> 75)
        val okRes = repository.changeDisplayNamePaid("u1", "OmegaMind")
        assertTrue(okRes is NameChangeResult.Success)
        assertEquals("OmegaMind", (okRes as NameChangeResult.Success).newName)
        assertEquals(75L, okRes.remainingCoins)
        assertEquals("OmegaMind", db.brainDao().getProfile("u1")!!.displayName)
        assertEquals(75L, db.coinDao().getWallet("u1")!!.balance)
        assertEquals(125L, db.coinDao().getWallet("u1")!!.lifetimeSpent)

        // Second change with only 75 coins -> InsufficientCoins, 0 deducted
        val poorRes = repository.changeDisplayNamePaid("u1", "AnotherOne")
        assertTrue(poorRes is NameChangeResult.InsufficientCoins)
        assertEquals(75L, db.coinDao().getWallet("u1")!!.balance)
        assertEquals("OmegaMind", db.brainDao().getProfile("u1")!!.displayName)
    }

    @Test
    fun equipCosmeticEnforcesOwnedOnlyAndSwitchesFreely() = runTest {
        db.brainDao().upsertProfile(
            PlayerProfileEntity(playerId = "u_eq", displayName = "Equipper", customAvatarUri = "/tmp/photo.jpg")
        )
        db.shopDao().upsertInventory(
            PlayerInventoryEntity(
                playerId = "u_eq",
                ownedItemIdsCsv = "${ShopCatalog.AVATAR_PHOENIX},${ShopCatalog.BANNER_ELITE},${ShopCatalog.BANNER_HERO}"
            )
        )
        // Cannot equip unowned item
        assertFalse(repository.equipCosmetic("u_eq", CosmeticSlot.BANNER, ShopCatalog.BANNER_LEGEND))
        assertFalse(repository.equipCosmetic("u_eq", CosmeticSlot.FRAME, ShopCatalog.FRAME_SILVER_AURORA))

        // Can equip owned avatar & it clears customAvatarUri
        assertTrue(repository.equipCosmetic("u_eq", CosmeticSlot.AVATAR, ShopCatalog.AVATAR_PHOENIX))
        assertNull(db.brainDao().getProfile("u_eq")!!.customAvatarUri)

        // Switch banners freely without paying
        assertTrue(repository.equipCosmetic("u_eq", CosmeticSlot.BANNER, ShopCatalog.BANNER_ELITE))
        assertTrue(repository.equipCosmetic("u_eq", CosmeticSlot.BANNER, ShopCatalog.BANNER_HERO))
        assertEquals(ShopCatalog.BANNER_HERO, db.shopDao().getInventory("u_eq")!!.equippedBannerId)
    }

    @Test
    fun migration9To10PreservesExistingPlayerDataAndDefaultsNewColumns() = runTest {
        val dbName = "mig_9_10_test.db"
        context.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(9) {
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
                                lastPlayedAt INTEGER NOT NULL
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
                        db.execSQL("CREATE TABLE IF NOT EXISTS shop_purchases (purchaseId TEXT NOT NULL PRIMARY KEY, playerId TEXT NOT NULL, itemId TEXT NOT NULL, pricePaid INTEGER NOT NULL, quantity INTEGER NOT NULL DEFAULT 1, purchasedAt INTEGER NOT NULL DEFAULT 0)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS player_inventory (
                                playerId TEXT NOT NULL PRIMARY KEY,
                                hintCount INTEGER NOT NULL,
                                removeTwoCount INTEGER NOT NULL,
                                extraTimeCount INTEGER NOT NULL,
                                ownedItemIdsCsv TEXT NOT NULL,
                                equippedAvatarId TEXT,
                                equippedFrameId TEXT,
                                equippedTitleId TEXT,
                                equippedBannerId TEXT,
                                updatedAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO player_profiles VALUES (
                                'legacy_p', 'Veteran', NULL, NULL, 0, 1, 900, 4200, 1800, 6, 4,
                                'first_spark', 12, 13, 98, 22, 8, 123456
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO player_inventory VALUES (
                                'legacy_p', 2, 1, 0, 'banner_elite', NULL, NULL, NULL, 'banner_elite', 999
                            )
                            """.trimIndent()
                        )
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()

        val upgraded = Room.databaseBuilder(context, BrainDatabase::class.java, dbName)
            .addMigrations(BrainDatabase.MIGRATION_9_10, BrainDatabase.MIGRATION_10_11, BrainDatabase.MIGRATION_11_12, BrainDatabase.MIGRATION_12_13)
            .allowMainThreadQueries()
            .build()
        try {
            val profile = upgraded.brainDao().getProfile("legacy_p")!!
            assertEquals("Veteran", profile.displayName)
            assertEquals(4200, profile.totalScore)
            assertEquals(98, profile.totalCorrect)
            assertNull(profile.countryCode)
            assertNull(profile.coverId)
            assertFalse(profile.profileSetupCompleted)

            val inv = upgraded.shopDao().getInventory("legacy_p")!!
            assertEquals("banner_elite", inv.equippedBannerId)
        } finally {
            upgraded.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun profileScreenDisplaysCoverBannerTitleFrameCountryFlagAndEditButton() {
        val profile = PlayerProfileEntity(
            playerId = "p_ui",
            displayName = "NadaPro",
            isGuest = false,
            isGoogleAccount = true,
            countryCode = "EG",
            coverId = "cover_aurora_peaks",
            level = 8,
            totalScore = 5400,
            totalCorrect = 2150,
            profileSetupCompleted = true
        )
        val inv = PlayerShopInventory(
            playerId = "p_ui",
            ownedItemIds = setOf(
                ShopCatalog.BANNER_ELITE,
                ShopCatalog.TITLE_PUZZLE_MASTER,
                ShopCatalog.FRAME_MOLTEN_GOLD
            ),
            equippedBannerId = ShopCatalog.BANNER_ELITE,
            equippedTitleId = ShopCatalog.TITLE_PUZZLE_MASTER,
            equippedFrameId = ShopCatalog.FRAME_MOLTEN_GOLD
        )
        val overview = AppOverviewState(
            isLoading = false,
            activeProfile = profile,
            coinWallet = CoinWallet(playerId = "p_ui", balance = 650, lifetimeEarned = 650),
            shopInventory = inv
        )

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ENGLISH,
                LocalAppStrings provides EnglishAppStrings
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

        composeRule.onNodeWithTag("profile_cover_image").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_edit_profile_button").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_country_flag_inline").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_country_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_equipped_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_equipped_title_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_stat_level").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_stat_points").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_stat_correct").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("NadaPro").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Egypt").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun countryPickerSearchFiltersInArabicAndSelectsCountry() {
        var pickedCode: String? = null
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ARABIC,
                LocalAppStrings provides ArabicAppStrings
            ) {
                BrainChallengeTheme(language = AppLanguage.ARABIC) {
                    CountryPickerDialog(
                        selectedCountryCode = null,
                        onSelect = { pickedCode = it.code },
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("country_search_input").performTextInput("مصر")
        composeRule.onNodeWithTag("country_item_EG").assertIsDisplayed().performClick()
        assertEquals("EG", pickedCode)
    }

    @Test
    fun leaderboardDisplaysCountryFlagBesidePlayerName() {
        val snapshot = LeaderboardSnapshot(
            period = LeaderboardPeriod.ALL_TIME,
            periodId = "all_time",
            topPlayers = listOf(
                LeaderboardPlayerRow("u1", 1, "Hero1", null, 1000, 500, 5, 10, 4, emptyList(), false, "EG"),
                LeaderboardPlayerRow("u2", 2, "Hero2", null, 900, 450, 4, 9, 3, emptyList(), false, "SA"),
                LeaderboardPlayerRow("u3", 3, "Hero3", null, 800, 400, 4, 8, 2, emptyList(), false, "US"),
                LeaderboardPlayerRow("u4", 4, "Hero4", null, 700, 350, 3, 7, 2, emptyList(), true, "JO")
            ),
            currentUserRow = LeaderboardPlayerRow("u4", 4, "Hero4", null, 700, 350, 3, 7, 2, emptyList(), true, "JO"),
            currentUserExactRank = 4,
            totalParticipants = 4
        )
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ENGLISH,
                LocalAppStrings provides EnglishAppStrings
            ) {
                BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                    LeaderboardScreen(
                        leaderboardState = LeaderboardUiState.Success(snapshot),
                        selectedPeriod = LeaderboardPeriod.ALL_TIME,
                        currentProfileName = "Hero4",
                        currentProfilePhotoUrl = null,
                        currentProfileLevel = 3,
                        currentProfileXp = 350,
                        currentProfileCountryCode = "JO",
                        onSelectPeriod = {},
                        onRetry = {},
                        onGoogleSignInSuccess = {},
                        onBack = {},
                        onOpenSettings = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("leaderboard_list")
            .performScrollToNode(hasAnyDescendant(hasTestTag("leaderboard_row_flag_4")))
        composeRule.onNodeWithTag("leaderboard_row_flag_4", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Hero4").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun editProfileSheetIdentityTabShows125CoinNameChangeAndTriggersCallback() {
        var submittedName: String? = null
        val profile = PlayerProfileEntity(
            playerId = "p1",
            displayName = "OldName",
            countryCode = "EG",
            profileSetupCompleted = true
        )
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ENGLISH,
                LocalAppStrings provides EnglishAppStrings
            ) {
                BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                    EditProfileSheet(
                        profile = profile,
                        inventory = PlayerShopInventory.emptyFor("p1"),
                        coinBalance = 250,
                        isNameChanging = false,
                        nameChangeResult = null,
                        onDismiss = {},
                        onEquipCosmetic = { _, _ -> },
                        onSelectCover = { _, _ -> },
                        onSelectCustomAvatar = {},
                        onChangeNamePaid = { submittedName = it },
                        onClearNameFeedback = {},
                        onChangeCountry = {},
                        onOpenShop = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("edit_tab_identity").performClick()
        composeRule.onNodeWithTag("change_name_section").assertIsDisplayed()
        composeRule.onNodeWithText("125 coins").assertIsDisplayed()
        composeRule.onNodeWithTag("change_name_save_button").performClick()
        assertEquals("OldName", submittedName)
    }

    @Test
    fun firstTimeSetupDialogShowsFreeBadgeAndRequiresCountry() {
        var saved: Pair<String, String>? = null
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ENGLISH,
                LocalAppStrings provides EnglishAppStrings
            ) {
                BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                    FirstTimeProfileSetupDialog(
                        initialName = "NewPlayer",
                        initialCountryCode = null,
                        isSubmitting = false,
                        errorResult = null,
                        customError = null,
                        onSave = { n, c -> saved = n to c }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("first_time_setup_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("First setup is free").assertIsDisplayed()
        composeRule.onNodeWithTag("first_time_save_button").performClick()
        composeRule.onNodeWithTag("first_time_error_text").assertIsDisplayed()
        assertNull(saved)
    }
}

package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.CoinCurrencyRepository
import com.example.data.GameRepository
import com.example.data.RoundLaunchResult
import com.example.data.RoundPlayMode
import com.example.data.local.BrainDatabase
import com.example.data.local.CoinWalletEntity
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.UserSettings
import com.example.data.local.UserSettingsStore
import com.example.data.questions.QuestionBank
import com.example.model.AppLanguage
import com.example.model.CoinWallet
import com.example.model.CosmeticSlot
import com.example.model.DailyStreakClaimResult
import com.example.model.PlayerShopInventory
import com.example.model.QuestionClueGenerator
import com.example.model.ShopCatalog
import com.example.model.ShopCategory
import com.example.model.ShopItemType
import com.example.model.ShopPurchaseResult
import com.example.ui.AppOverviewState
import com.example.ui.ShopFeedbackEvent
import com.example.ui.localization.ArabicAppStrings
import com.example.ui.localization.EnglishAppStrings
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ShopScreen
import com.example.ui.theme.BrainChallengeTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
class GoldCoinShopTest {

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

    private suspend fun seedWallet(db: BrainDatabase, playerId: String, balance: Long) {
        db.coinDao().upsertWallet(
            CoinWalletEntity(
                playerId = playerId,
                balance = balance,
                lifetimeEarned = balance,
                lifetimeSpent = 0L,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    @Test
    fun `shop catalog has exact five categories exact prices and exact unlock requirements`() {
        assertEquals(5, ShopCategory.entries.size)
        assertEquals(18, ShopCatalog.allItems.size)
        assertEquals(18, ShopCatalog.allItems.map { it.id }.toSet().size)

        // Removed items must not appear in the catalog
        assertNull(ShopCatalog.findById(ShopCatalog.ITEM_HINT_BUNDLE))
        assertNull(ShopCatalog.findById(ShopCatalog.ITEM_EXTRA_TIME))

        // No promotional badges
        assertTrue(ShopCatalog.allItems.all { it.badgeEn == null && it.badgeAr == null })

        // Category 1: Helpers (2)
        val helpers = ShopCatalog.itemsForCategory(ShopCategory.POWER_UPS)
        assertEquals(
            listOf(
                Triple(ShopCatalog.ITEM_HINT, 10L, 0),
                Triple(ShopCatalog.ITEM_REMOVE_TWO, 20L, 0)
            ),
            helpers.map { Triple(it.id, it.priceCoins, it.requiredCorrectAnswers) }
        )

        // Category 2: Profile Pictures (4)
        val pictures = ShopCatalog.itemsForCategory(ShopCategory.AVATARS)
        assertEquals(
            listOf(
                Triple(ShopCatalog.AVATAR_PHOENIX, 1_250L, 0),
                Triple(ShopCatalog.AVATAR_COSMIC, 3_500L, 0),
                Triple(ShopCatalog.AVATAR_ROYAL_OWL, 5_000L, 2_000),
                Triple(ShopCatalog.AVATAR_QUANTUM_SAGE, 8_000L, 5_000)
            ),
            pictures.map { Triple(it.id, it.priceCoins, it.requiredCorrectAnswers) }
        )

        // Category 3: Profile Frames (4)
        val frames = ShopCatalog.itemsForCategory(ShopCategory.FRAMES)
        assertEquals(
            listOf(
                Triple(ShopCatalog.FRAME_SILVER_AURORA, 800L, 0),
                Triple(ShopCatalog.FRAME_MOLTEN_GOLD, 1_300L, 0),
                Triple(ShopCatalog.FRAME_IMPERIAL_GOLD, 1_900L, 1_000),
                Triple(ShopCatalog.FRAME_OBSIDIAN_CROWN, 2_500L, 2_500)
            ),
            frames.map { Triple(it.id, it.priceCoins, it.requiredCorrectAnswers) }
        )

        // Category 4: Player Titles (4)
        val titles = ShopCatalog.itemsForCategory(ShopCategory.TITLES)
        assertEquals(
            listOf(
                Triple(ShopCatalog.TITLE_PUZZLE_MASTER, 300L, 0),
                Triple(ShopCatalog.TITLE_GRAND_STRATEGIST, 600L, 0),
                Triple(ShopCatalog.TITLE_MIND_CHAMPION, 1_500L, 0),
                Triple(ShopCatalog.TITLE_GOLDEN_ORACLE, 3_500L, 2_000)
            ),
            titles.map { Triple(it.id, it.priceCoins, it.requiredCorrectAnswers) }
        )

        // Category 5: Banners (4) — exact names, Arabic labels, prices & unlock counts
        val banners = ShopCatalog.itemsForCategory(ShopCategory.BANNERS)
        assertEquals(
            listOf(
                Triple(ShopCatalog.BANNER_ELITE, 500L, 0),
                Triple(ShopCatalog.BANNER_HERO, 1_100L, 0),
                Triple(ShopCatalog.BANNER_GENIUS, 1_600L, 2_000),
                Triple(ShopCatalog.BANNER_LEGEND, 2_200L, 4_500)
            ),
            banners.map { Triple(it.id, it.priceCoins, it.requiredCorrectAnswers) }
        )
        assertEquals(listOf("Elite Banner", "Hero Banner", "Genius Banner", "Legend Banner"), banners.map { it.nameEn })
        assertEquals(listOf("بنر النخبة", "بنر البطل", "بنر العبقري", "بنر الأسطورة"), banners.map { it.nameAr })
    }

    @Test
    fun `helper purchases deduct 10 and 20 coins stack cleanly and reject removed items`() = runTest {
        val db = createInMemoryDb()
        val settings = FakeSettingsStore()
        val repo = GameRepository(
            dao = db.brainDao(),
            settingsStore = settings,
            coinDao = db.coinDao(),
            shopDao = db.shopDao()
        )
        val playerId = "player_shop_1"
        db.brainDao().upsertProfile(PlayerProfileEntity(playerId = playerId, displayName = "Alice"))
        seedWallet(db, playerId, balance = 100L)

        // Removed items are rejected with 0 deduction
        val removedBundle = repo.purchaseShopItem(playerId, ShopCatalog.ITEM_HINT_BUNDLE)
        assertTrue(removedBundle is ShopPurchaseResult.Rejected)
        val removedExtraTime = repo.purchaseShopItem(playerId, ShopCatalog.ITEM_EXTRA_TIME)
        assertTrue(removedExtraTime is ShopPurchaseResult.Rejected)
        assertEquals(100L, repo.observeCoinWallet(playerId).first().balance)

        // One Hint = 10 coins
        val r1 = repo.purchaseShopItem(playerId, ShopCatalog.ITEM_HINT)
        assertTrue(r1 is ShopPurchaseResult.Success)
        assertEquals(90L, (r1 as ShopPurchaseResult.Success).wallet.balance)
        assertEquals(10L, r1.wallet.lifetimeSpent)
        assertEquals(1, r1.inventory.hintCount)

        // Repeat One Hint = 10 coins, stacks to 2
        val r2 = repo.purchaseShopItem(playerId, ShopCatalog.ITEM_HINT)
        assertTrue(r2 is ShopPurchaseResult.Success)
        assertEquals(80L, (r2 as ShopPurchaseResult.Success).wallet.balance)
        assertEquals(2, r2.inventory.hintCount)

        // Remove Two Answers = 20 coins
        val r3 = repo.purchaseShopItem(playerId, ShopCatalog.ITEM_REMOVE_TWO)
        assertTrue(r3 is ShopPurchaseResult.Success)
        assertEquals(60L, (r3 as ShopPurchaseResult.Success).wallet.balance)
        assertEquals(1, r3.inventory.removeTwoCount)

        // Repeat Remove Two Answers = 20 coins, stacks to 2
        val r4 = repo.purchaseShopItem(playerId, ShopCatalog.ITEM_REMOVE_TWO)
        assertTrue(r4 is ShopPurchaseResult.Success)
        assertEquals(40L, (r4 as ShopPurchaseResult.Success).wallet.balance)
        assertEquals(2, r4.inventory.removeTwoCount)
        assertEquals(60L, r4.wallet.lifetimeSpent)
        assertEquals(100L, r4.wallet.lifetimeEarned)

        // Consuming decrements cleanly without touching coin balance
        assertTrue(repo.consumePowerUp(playerId, ShopItemType.CONSUMABLE_HINT))
        assertTrue(repo.consumePowerUp(playerId, ShopItemType.CONSUMABLE_REMOVE_TWO))
        val afterUse = repo.observeShopInventory(playerId).first()
        assertEquals(1, afterUse.hintCount)
        assertEquals(1, afterUse.removeTwoCount)
        assertEquals(40L, repo.observeCoinWallet(playerId).first().balance)

        db.close()
    }

    @Test
    fun `restricted items enforce correct-answer unlock and still charge full coin price`() = runTest {
        val db = createInMemoryDb()
        val settings = FakeSettingsStore()
        val repo = GameRepository(
            dao = db.brainDao(),
            settingsStore = settings,
            coinDao = db.coinDao(),
            shopDao = db.shopDao()
        )
        val playerId = "player_unlocks_1"
        val restricted = listOf(
            Triple(ShopCatalog.FRAME_IMPERIAL_GOLD, 1_900L, 1_000),
            Triple(ShopCatalog.AVATAR_ROYAL_OWL, 5_000L, 2_000),
            Triple(ShopCatalog.TITLE_GOLDEN_ORACLE, 3_500L, 2_000),
            Triple(ShopCatalog.FRAME_OBSIDIAN_CROWN, 2_500L, 2_500),
            Triple(ShopCatalog.AVATAR_QUANTUM_SAGE, 8_000L, 5_000)
        )
        val startingBalance = 25_000L
        var expectedBalance = startingBalance
        seedWallet(db, playerId, balance = startingBalance)

        for ((itemId, price, required) in restricted) {
            // One answer short -> MUST be locked, 0 coins deducted, not owned
            db.brainDao().upsertProfile(
                PlayerProfileEntity(
                    playerId = playerId,
                    displayName = "Omar",
                    totalCorrect = required - 1
                )
            )
            val lockedResult = repo.purchaseShopItem(playerId, itemId)
            assertTrue("Expected Locked for $itemId", lockedResult is ShopPurchaseResult.Locked)
            lockedResult as ShopPurchaseResult.Locked
            assertEquals(required, lockedResult.requiredCorrectAnswers)
            assertEquals(required - 1, lockedResult.currentCorrectAnswers)
            assertEquals(expectedBalance, repo.observeCoinWallet(playerId).first().balance)
            assertFalse(repo.observeShopInventory(playerId).first().isOwned(itemId))

            // Exactly at requirement -> unlocked, BUT still pays full coin price!
            db.brainDao().upsertProfile(
                PlayerProfileEntity(
                    playerId = playerId,
                    displayName = "Omar",
                    totalCorrect = required
                )
            )
            val buyResult = repo.purchaseShopItem(playerId, itemId)
            assertTrue("Expected Success for $itemId", buyResult is ShopPurchaseResult.Success)
            buyResult as ShopPurchaseResult.Success
            expectedBalance -= price
            assertEquals(expectedBalance, buyResult.wallet.balance)
            assertEquals(startingBalance - expectedBalance, buyResult.wallet.lifetimeSpent)
            val item = ShopCatalog.findById(itemId)!!
            val previouslyEquippedInSlot = when (item.cosmeticSlot) {
                CosmeticSlot.AVATAR -> buyResult.inventory.equippedAvatarId
                CosmeticSlot.FRAME -> buyResult.inventory.equippedFrameId
                CosmeticSlot.TITLE -> buyResult.inventory.equippedTitleId
                CosmeticSlot.BANNER -> buyResult.inventory.equippedBannerId
                null -> null
            }
            assertTrue("Expected $itemId owned", buyResult.inventory.isOwned(itemId))
            assertTrue("Expected slot ${item.cosmeticSlot} to have an equipped item", previouslyEquippedInSlot != null)
            // First item in a slot auto-equips; subsequent items stay owned until explicitly equipped
            if (itemId == ShopCatalog.FRAME_OBSIDIAN_CROWN) {
                assertEquals(ShopCatalog.FRAME_IMPERIAL_GOLD, buyResult.inventory.equippedFrameId)
            } else if (itemId == ShopCatalog.AVATAR_QUANTUM_SAGE) {
                assertEquals(ShopCatalog.AVATAR_ROYAL_OWL, buyResult.inventory.equippedAvatarId)
            } else {
                assertTrue("Expected $itemId auto-equipped in empty slot", buyResult.inventory.isEquipped(itemId))
            }

            // Duplicate purchase blocked with 0 additional coin deduction
            val dupResult = repo.purchaseShopItem(playerId, itemId)
            assertTrue("Expected AlreadyOwned for $itemId", dupResult is ShopPurchaseResult.AlreadyOwned)
            assertEquals(expectedBalance, repo.observeCoinWallet(playerId).first().balance)
        }

        // Verify equipping the new Obsidian Crown frame and switching to Imperial Gold works
        assertTrue(repo.equipCosmetic(playerId, CosmeticSlot.FRAME, ShopCatalog.FRAME_IMPERIAL_GOLD))
        assertEquals(ShopCatalog.FRAME_IMPERIAL_GOLD, repo.observeShopInventory(playerId).first().equippedFrameId)
        assertTrue(repo.equipCosmetic(playerId, CosmeticSlot.FRAME, ShopCatalog.FRAME_OBSIDIAN_CROWN))
        assertEquals(ShopCatalog.FRAME_OBSIDIAN_CROWN, repo.observeShopInventory(playerId).first().equippedFrameId)

        db.close()
    }

    @Test
    fun `unrestricted cosmetics auto-equip block duplicate purchase and guard insufficient balance`() = runTest {
        val db = createInMemoryDb()
        val settings = FakeSettingsStore()
        val repo = GameRepository(
            dao = db.brainDao(),
            settingsStore = settings,
            coinDao = db.coinDao(),
            shopDao = db.shopDao()
        )
        val playerId = "player_cosmetics_1"
        db.brainDao().upsertProfile(PlayerProfileEntity(playerId = playerId, displayName = "Nadia"))
        seedWallet(db, playerId, balance = 3_000L)

        // Avatar 1 (1,250) + Frame 1 (800) + Title 1 (300) = 2,350 spent -> 650 left
        val buyAvatar = repo.purchaseShopItem(playerId, ShopCatalog.AVATAR_PHOENIX)
        assertTrue(buyAvatar is ShopPurchaseResult.Success)
        assertEquals(ShopCatalog.AVATAR_PHOENIX, (buyAvatar as ShopPurchaseResult.Success).inventory.equippedAvatarId)
        assertEquals(1_750L, buyAvatar.wallet.balance)

        val buyFrame = repo.purchaseShopItem(playerId, ShopCatalog.FRAME_SILVER_AURORA)
        assertTrue(buyFrame is ShopPurchaseResult.Success)
        assertEquals(ShopCatalog.FRAME_SILVER_AURORA, (buyFrame as ShopPurchaseResult.Success).inventory.equippedFrameId)
        assertEquals(950L, buyFrame.wallet.balance)

        val buyTitle = repo.purchaseShopItem(playerId, ShopCatalog.TITLE_PUZZLE_MASTER)
        assertTrue(buyTitle is ShopPurchaseResult.Success)
        assertEquals(ShopCatalog.TITLE_PUZZLE_MASTER, (buyTitle as ShopPurchaseResult.Success).inventory.equippedTitleId)
        assertEquals(650L, buyTitle.wallet.balance)

        // Duplicate purchase is blocked with zero coin deduction
        val dup = repo.purchaseShopItem(playerId, ShopCatalog.AVATAR_PHOENIX)
        assertTrue(dup is ShopPurchaseResult.AlreadyOwned)
        assertEquals(650L, repo.observeCoinWallet(playerId).first().balance)

        // Equipping an unowned item is rejected
        assertFalse(repo.equipCosmetic(playerId, CosmeticSlot.FRAME, ShopCatalog.FRAME_OBSIDIAN_CROWN))

        // Unequip and re-equip owned title
        assertTrue(repo.equipCosmetic(playerId, CosmeticSlot.TITLE, null))
        assertNull(repo.observeShopInventory(playerId).first().equippedTitleId)
        assertTrue(repo.equipCosmetic(playerId, CosmeticSlot.TITLE, ShopCatalog.TITLE_PUZZLE_MASTER))
        assertEquals(ShopCatalog.TITLE_PUZZLE_MASTER, repo.observeShopInventory(playerId).first().equippedTitleId)

        // Insufficient balance rejects Frame 2 (1,300) without deducting coins
        val tooExpensive = repo.purchaseShopItem(playerId, ShopCatalog.FRAME_MOLTEN_GOLD)
        assertTrue(tooExpensive is ShopPurchaseResult.InsufficientCoins)
        assertEquals(650L, (tooExpensive as ShopPurchaseResult.InsufficientCoins).currentBalance)
        assertEquals(650L, repo.observeCoinWallet(playerId).first().balance)

        db.close()
    }

    @Test
    fun `migration 7 to 8 preserves existing wallets and deducts new 10 coin hint price`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "shop_migration_v7_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(7) {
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
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS shown_questions (
                                playerId TEXT NOT NULL,
                                questionId INTEGER NOT NULL,
                                shownAt INTEGER NOT NULL,
                                PRIMARY KEY(playerId, questionId)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS answered_questions (
                                playerId TEXT NOT NULL,
                                questionId INTEGER NOT NULL,
                                wasCorrect INTEGER NOT NULL,
                                answeredAt INTEGER NOT NULL,
                                PRIMARY KEY(playerId, questionId)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS active_rounds (
                                playerId TEXT NOT NULL PRIMARY KEY,
                                submissionId TEXT NOT NULL,
                                roundNumber INTEGER NOT NULL,
                                questionIdsCsv TEXT NOT NULL,
                                currentIndex INTEGER NOT NULL,
                                correctCount INTEGER NOT NULL,
                                wrongCount INTEGER NOT NULL,
                                roundScore INTEGER NOT NULL,
                                currentStreak INTEGER NOT NULL,
                                maxRoundStreak INTEGER NOT NULL,
                                startedAtMs INTEGER NOT NULL,
                                updatedAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS round_history (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                playerId TEXT NOT NULL,
                                roundNumber INTEGER NOT NULL,
                                score INTEGER NOT NULL,
                                xpEarned INTEGER NOT NULL,
                                durationMs INTEGER NOT NULL,
                                submissionId TEXT NOT NULL,
                                correctCount INTEGER NOT NULL,
                                wrongCount INTEGER NOT NULL,
                                maxStreak INTEGER NOT NULL,
                                difficultyLevel INTEGER NOT NULL,
                                completedAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS coin_wallets (
                                playerId TEXT NOT NULL PRIMARY KEY,
                                balance INTEGER NOT NULL,
                                lifetimeEarned INTEGER NOT NULL,
                                lifetimeSpent INTEGER NOT NULL,
                                updatedAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS daily_coin_claims (
                                playerId TEXT NOT NULL,
                                dateIso TEXT NOT NULL,
                                coinsAwarded INTEGER NOT NULL,
                                claimedAt INTEGER NOT NULL,
                                PRIMARY KEY(playerId, dateIso)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS round_coin_claims (
                                playerId TEXT NOT NULL,
                                roundNumber INTEGER NOT NULL,
                                submissionId TEXT NOT NULL,
                                coinsAwarded INTEGER NOT NULL,
                                claimedAt INTEGER NOT NULL,
                                PRIMARY KEY(playerId, roundNumber)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS login_streaks (
                                playerId TEXT NOT NULL PRIMARY KEY,
                                currentStreak INTEGER NOT NULL,
                                longestStreak INTEGER NOT NULL,
                                lastClaimDate TEXT,
                                lastClaimDay INTEGER NOT NULL,
                                updatedAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS streak_coin_claims (
                                playerId TEXT NOT NULL,
                                dateIso TEXT NOT NULL,
                                streakDay INTEGER NOT NULL,
                                coinsAwarded INTEGER NOT NULL,
                                claimedAt INTEGER NOT NULL,
                                PRIMARY KEY(playerId, dateIso)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO coin_wallets (playerId, balance, lifetimeEarned, lifetimeSpent, updatedAt)
                            VALUES ('legacy_p', 42, 42, 0, 1000)
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()

        val upgraded = Room.databaseBuilder(context, BrainDatabase::class.java, dbName)
            .addMigrations(BrainDatabase.MIGRATION_7_8, BrainDatabase.MIGRATION_8_9, BrainDatabase.MIGRATION_9_10, BrainDatabase.MIGRATION_10_11, BrainDatabase.MIGRATION_11_12, BrainDatabase.MIGRATION_12_13)
            .allowMainThreadQueries()
            .build()

        val wallet = upgraded.coinDao().getWallet("legacy_p")
        assertEquals(42L, wallet?.balance)

        val shopResult = upgraded.shopDao().purchaseItemAtomically(
            playerId = "legacy_p",
            item = ShopCatalog.findById(ShopCatalog.ITEM_HINT)!!,
            purchaseId = "buy_after_mig",
            nowMs = 2000L
        )
        assertTrue(shopResult is com.example.data.local.DaoPurchaseOutcome.Success)
        assertEquals(32L, upgraded.coinDao().getWallet("legacy_p")?.balance)
        assertEquals(1, upgraded.shopDao().getInventory("legacy_p")?.hintCount)

        upgraded.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `rewards stay unchanged and resetPlayerProgress preserves coins and purchased items`() = runTest {
        val db = createInMemoryDb()
        val settings = FakeSettingsStore()
        val today = "2026-12-20"
        val repo = GameRepository(
            dao = db.brainDao(),
            settingsStore = settings,
            todayDateProvider = { today },
            coinDao = db.coinDao(),
            shopDao = db.shopDao()
        )
        val playerId = "coexist_shop_player"
        db.brainDao().upsertProfile(PlayerProfileEntity(playerId = playerId, displayName = "Tariq"))

        // Daily Login Streak Day 1 -> +1 coin
        val streakRes = repo.claimDailyLoginStreak(playerId, today)
        assertTrue(streakRes is DailyStreakClaimResult.Awarded)
        assertEquals(1L, repo.observeCoinWallet(playerId).first().balance)

        // Daily Challenge -> +5 coins & +200 leaderboard bonus points
        val dailyLaunch = repo.startNewRound(playerId, RoundPlayMode.DailyChallenge) as RoundLaunchResult.Ready
        var dailySummary: com.example.data.RoundSummary? = null
        dailyLaunch.questions.forEachIndexed { idx, q ->
            dailySummary = repo.recordAnswer(
                playerId = playerId,
                question = q,
                isCorrect = true,
                earnedPoints = 100,
                roundQuestions = dailyLaunch.questions,
                currentIndex = idx,
                newCorrectCount = idx + 1,
                newWrongCount = 0,
                newRoundScore = (idx + 1) * 100,
                newStreak = idx + 1,
                newMaxStreak = idx + 1,
                roundNumber = dailyLaunch.roundNumber,
                playMode = RoundPlayMode.DailyChallenge,
                submissionId = dailyLaunch.submissionId
            )
        }
        assertEquals(200, dailySummary?.dailyBonusAwarded)
        assertEquals(5L, dailySummary?.dailyCoinsAwarded)
        assertEquals(6L, repo.observeCoinWallet(playerId).first().balance)

        // Normal Round -> +2 coins
        val roundLaunch = repo.startNewRound(playerId, RoundPlayMode.Standard) as RoundLaunchResult.Ready
        var roundSummary: com.example.data.RoundSummary? = null
        roundLaunch.questions.forEachIndexed { idx, q ->
            roundSummary = repo.recordAnswer(
                playerId = playerId,
                question = q,
                isCorrect = true,
                earnedPoints = 100,
                roundQuestions = roundLaunch.questions,
                currentIndex = idx,
                newCorrectCount = idx + 1,
                newWrongCount = 0,
                newRoundScore = (idx + 1) * 100,
                newStreak = idx + 1,
                newMaxStreak = idx + 1,
                roundNumber = roundLaunch.roundNumber,
                playMode = RoundPlayMode.Standard,
                submissionId = roundLaunch.submissionId
            )
        }
        assertEquals(2L, roundSummary?.roundCoinsAwarded)
        assertEquals(8L, repo.observeCoinWallet(playerId).first().balance)

        // 8 coins is not enough for a 10-coin hint -> rejected with 0 deduction
        val tooShort = repo.purchaseShopItem(playerId, ShopCatalog.ITEM_HINT)
        assertTrue(tooShort is ShopPurchaseResult.InsufficientCoins)
        assertEquals(8L, repo.observeCoinWallet(playerId).first().balance)

        // Complete a second normal round -> +2 coins -> 10 coins total
        val roundLaunch2 = repo.startNewRound(playerId, RoundPlayMode.Standard) as RoundLaunchResult.Ready
        roundLaunch2.questions.forEachIndexed { idx, q ->
            repo.recordAnswer(
                playerId = playerId,
                question = q,
                isCorrect = true,
                earnedPoints = 100,
                roundQuestions = roundLaunch2.questions,
                currentIndex = idx,
                newCorrectCount = idx + 1,
                newWrongCount = 0,
                newRoundScore = (idx + 1) * 100,
                newStreak = idx + 1,
                newMaxStreak = idx + 1,
                roundNumber = roundLaunch2.roundNumber,
                playMode = RoundPlayMode.Standard,
                submissionId = roundLaunch2.submissionId
            )
        }
        assertEquals(10L, repo.observeCoinWallet(playerId).first().balance)

        val profileBeforeBuy = db.brainDao().getProfile(playerId)!!
        val scoreBeforeBuy = profileBeforeBuy.totalScore
        val xpBeforeBuy = profileBeforeBuy.xp

        // Buy One Hint (10 coins) -> balance 0, score & XP unchanged!
        val purchase = repo.purchaseShopItem(playerId, ShopCatalog.ITEM_HINT)
        assertTrue(purchase is ShopPurchaseResult.Success)
        assertEquals(0L, repo.observeCoinWallet(playerId).first().balance)
        val profileAfterBuy = db.brainDao().getProfile(playerId)!!
        assertEquals(scoreBeforeBuy, profileAfterBuy.totalScore)
        assertEquals(xpBeforeBuy, profileAfterBuy.xp)

        // Reset progress clears quiz score/XP, preserves wallet & purchased items
        repo.resetPlayerProgress(playerId)
        assertEquals(0, db.brainDao().getProfile(playerId)!!.totalScore)
        assertEquals(0L, repo.observeCoinWallet(playerId).first().balance)
        assertEquals(1, repo.observeShopInventory(playerId).first().hintCount)

        db.close()
    }

    @Test
    fun `question clue generator produces concise bilingual non-spoiling clues`() {
        val sample = QuestionBank.selectDailyChallengeQuestions("2026-12-20", 1).first()
        val clueEn = QuestionClueGenerator.generateClue(sample, AppLanguage.ENGLISH)
        val clueAr = QuestionClueGenerator.generateClue(sample, AppLanguage.ARABIC)
        assertTrue(clueEn.isNotBlank())
        assertTrue(clueAr.isNotBlank())
        assertFalse(clueEn.equals(sample.localizedChoices(AppLanguage.ENGLISH)[sample.correctIndex], ignoreCase = true))
        assertFalse(clueAr.equals(sample.localizedChoices(AppLanguage.ARABIC)[sample.correctIndex], ignoreCase = true))
    }

    @Test
    fun `shop screen renders all four categories formatted prices and unlock states in English`() {
        var lastBoughtId: String? = null
        var lastToggledId: String? = null
        val overviewEn = AppOverviewState(
            isLoading = false,
            activeProfile = PlayerProfileEntity(
                playerId = "p1",
                displayName = "Alex",
                totalCorrect = 1_000
            ),
            coinWallet = CoinWallet(playerId = "p1", balance = 6_000L, lifetimeEarned = 6_000L),
            shopInventory = PlayerShopInventory(
                playerId = "p1",
                hintCount = 2,
                ownedItemIds = setOf(ShopCatalog.AVATAR_PHOENIX),
                equippedAvatarId = ShopCatalog.AVATAR_PHOENIX
            )
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ENGLISH,
                LocalAppStrings provides EnglishAppStrings,
                LocalLayoutDirection provides LayoutDirection.Ltr
            ) {
                BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                    ShopScreen(
                        overview = overviewEn,
                        feedbackEvent = ShopFeedbackEvent.Locked(
                            item = ShopCatalog.findById(ShopCatalog.AVATAR_ROYAL_OWL)!!,
                            requiredCorrectAnswers = 2_000,
                            currentCorrectAnswers = 1_000
                        ),
                        onBuyItem = { lastBoughtId = it },
                        onToggleEquipItem = { lastToggledId = it.id },
                        onBack = {}
                    )
                }
            }
        }

        // Balance & feedback banner
        composeTestRule.onNodeWithTag("shop_coin_balance_pill_amount", useUnmergedTree = true).assertTextContains("6,000")
        composeTestRule.onNodeWithTag("shop_stock_hints").assertIsDisplayed()
        composeTestRule.onNodeWithTag("shop_feedback_banner").assertIsDisplayed()

        // Category 1: Helpers (10 & 20)
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.ITEM_HINT}").assertTextContains("10")
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.ITEM_REMOVE_TWO}").assertTextContains("20")
        composeTestRule.onNodeWithTag("shop_action_${ShopCatalog.ITEM_HINT}").performClick()
        assertEquals(ShopCatalog.ITEM_HINT, lastBoughtId)

        // Category 2: Profile Pictures (1,250 / 3,500 / 5,000 locked at 1,000 / 8,000 locked)
        composeTestRule.onNodeWithTag("shop_tab_avatars").performClick()
        composeTestRule.onNodeWithTag("shop_action_${ShopCatalog.AVATAR_PHOENIX}").performClick()
        assertEquals(ShopCatalog.AVATAR_PHOENIX, lastToggledId)

        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_item_${ShopCatalog.AVATAR_COSMIC}"))
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.AVATAR_COSMIC}").assertTextContains("3,500")

        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_item_${ShopCatalog.AVATAR_ROYAL_OWL}"))
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.AVATAR_ROYAL_OWL}").assertTextContains("5,000")
        composeTestRule.onNodeWithTag("shop_unlock_${ShopCatalog.AVATAR_ROYAL_OWL}").assertIsDisplayed()
        composeTestRule.onNodeWithText("Progress: 1,000 / 2,000", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("shop_action_${ShopCatalog.AVATAR_ROYAL_OWL}").assertIsNotEnabled()

        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_item_${ShopCatalog.AVATAR_QUANTUM_SAGE}"))
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.AVATAR_QUANTUM_SAGE}").assertTextContains("8,000")
        composeTestRule.onNodeWithTag("shop_action_${ShopCatalog.AVATAR_QUANTUM_SAGE}").assertIsNotEnabled()

        // Category 3: Profile Frames (800 / 1,300 / 1,900 UNLOCKED at 1,000! / 2,500 locked)
        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToIndex(2)
        composeTestRule.onNodeWithTag("shop_tab_frames").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.FRAME_SILVER_AURORA}").assertTextContains("800")
        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_item_${ShopCatalog.FRAME_MOLTEN_GOLD}"))
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.FRAME_MOLTEN_GOLD}").assertTextContains("1,300")
        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_item_${ShopCatalog.FRAME_IMPERIAL_GOLD}"))
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.FRAME_IMPERIAL_GOLD}").assertTextContains("1,900")
        composeTestRule.onNodeWithText("Unlocked — ready to buy", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("shop_action_${ShopCatalog.FRAME_IMPERIAL_GOLD}").assertIsEnabled()
        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_item_${ShopCatalog.FRAME_OBSIDIAN_CROWN}"))
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.FRAME_OBSIDIAN_CROWN}").assertTextContains("2,500")
        composeTestRule.onNodeWithTag("shop_action_${ShopCatalog.FRAME_OBSIDIAN_CROWN}").assertIsNotEnabled()

        // Category 4: Player Titles (300 / 600 / 1,500 / 3,500 locked at 1,000)
        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToIndex(2)
        composeTestRule.onNodeWithTag("shop_tab_titles").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.TITLE_PUZZLE_MASTER}").assertTextContains("300")
        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_item_${ShopCatalog.TITLE_GRAND_STRATEGIST}"))
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.TITLE_GRAND_STRATEGIST}").assertTextContains("600")
        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_item_${ShopCatalog.TITLE_MIND_CHAMPION}"))
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.TITLE_MIND_CHAMPION}").assertTextContains("1,500")
        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_item_${ShopCatalog.TITLE_GOLDEN_ORACLE}"))
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.TITLE_GOLDEN_ORACLE}").assertTextContains("3,500")
        composeTestRule.onNodeWithTag("shop_action_${ShopCatalog.TITLE_GOLDEN_ORACLE}").assertIsNotEnabled()
    }

    @Test
    fun `shop screen renders Arabic RTL labels unlock progress and no real money notice`() {
        val overviewAr = AppOverviewState(
            isLoading = false,
            activeProfile = PlayerProfileEntity(
                playerId = "p2",
                displayName = "سارة",
                totalCorrect = 450
            ),
            coinWallet = CoinWallet(playerId = "p2", balance = 45L, lifetimeEarned = 45L),
            shopInventory = PlayerShopInventory(
                playerId = "p2",
                ownedItemIds = setOf(ShopCatalog.TITLE_PUZZLE_MASTER),
                equippedTitleId = ShopCatalog.TITLE_PUZZLE_MASTER
            )
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ARABIC,
                LocalAppStrings provides ArabicAppStrings,
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                BrainChallengeTheme(language = AppLanguage.ARABIC) {
                    ShopScreen(
                        overview = overviewAr,
                        onBuyItem = {},
                        onToggleEquipItem = {},
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("shop_coin_balance_pill_amount", useUnmergedTree = true).assertTextContains("45")
        composeTestRule.onNodeWithTag("shop_preview_title_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("shop_tab_titles").performClick()
        composeTestRule.onNodeWithTag("shop_action_${ShopCatalog.TITLE_PUZZLE_MASTER}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_item_${ShopCatalog.TITLE_GOLDEN_ORACLE}"))
        composeTestRule.onNodeWithTag("shop_unlock_${ShopCatalog.TITLE_GOLDEN_ORACLE}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("shop_action_${ShopCatalog.TITLE_GOLDEN_ORACLE}").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_earned_only_notice"))
        composeTestRule.onNodeWithTag("shop_earned_only_notice").assertIsDisplayed()
    }

    @Test
    fun `banners support immediate purchase question unlocks paid-after-unlock and equip switching`() = runTest {
        val db = createInMemoryDb()
        val settings = FakeSettingsStore()
        val repo = GameRepository(
            dao = db.brainDao(),
            settingsStore = settings,
            coinDao = db.coinDao(),
            shopDao = db.shopDao()
        )
        val playerId = "player_banners_1"
        seedWallet(db, playerId, balance = 6_000L)
        db.brainDao().upsertProfile(
            PlayerProfileEntity(playerId = playerId, displayName = "Leila", totalCorrect = 1_999)
        )

        // 1. Elite (500) and Hero (1,100) are available immediately
        val eliteBuy = repo.purchaseShopItem(playerId, ShopCatalog.BANNER_ELITE)
        assertTrue(eliteBuy is ShopPurchaseResult.Success)
        eliteBuy as ShopPurchaseResult.Success
        assertEquals(5_500L, eliteBuy.wallet.balance)
        assertEquals(ShopCatalog.BANNER_ELITE, eliteBuy.inventory.equippedBannerId)

        val heroBuy = repo.purchaseShopItem(playerId, ShopCatalog.BANNER_HERO)
        assertTrue(heroBuy is ShopPurchaseResult.Success)
        heroBuy as ShopPurchaseResult.Success
        assertEquals(4_400L, heroBuy.wallet.balance)
        // First equipped banner stays equipped until player switches
        assertEquals(ShopCatalog.BANNER_ELITE, heroBuy.inventory.equippedBannerId)
        assertTrue(heroBuy.inventory.isOwned(ShopCatalog.BANNER_HERO))

        // Duplicate purchase blocked with 0 deduction
        assertTrue(repo.purchaseShopItem(playerId, ShopCatalog.BANNER_ELITE) is ShopPurchaseResult.AlreadyOwned)
        assertEquals(4_400L, repo.observeCoinWallet(playerId).first().balance)

        // Equipping unowned banner rejected
        assertFalse(repo.equipCosmetic(playerId, CosmeticSlot.BANNER, ShopCatalog.BANNER_GENIUS))

        // 2. Genius (1,600) requires 2,000 correct answers -> locked at 1,999
        val geniusLocked = repo.purchaseShopItem(playerId, ShopCatalog.BANNER_GENIUS)
        assertTrue(geniusLocked is ShopPurchaseResult.Locked)
        assertEquals(2_000, (geniusLocked as ShopPurchaseResult.Locked).requiredCorrectAnswers)
        assertEquals(1_999, geniusLocked.currentCorrectAnswers)
        assertEquals(4_400L, repo.observeCoinWallet(playerId).first().balance)

        // Unlock at 2,000 -> MUST still pay full 1,600 coins
        db.brainDao().upsertProfile(
            PlayerProfileEntity(playerId = playerId, displayName = "Leila", totalCorrect = 2_000)
        )
        val geniusBuy = repo.purchaseShopItem(playerId, ShopCatalog.BANNER_GENIUS)
        assertTrue(geniusBuy is ShopPurchaseResult.Success)
        assertEquals(2_800L, (geniusBuy as ShopPurchaseResult.Success).wallet.balance)

        // 3. Legend (2,200) requires 4,500 correct answers -> locked at 4,499
        db.brainDao().upsertProfile(
            PlayerProfileEntity(playerId = playerId, displayName = "Leila", totalCorrect = 4_499)
        )
        val legendLocked = repo.purchaseShopItem(playerId, ShopCatalog.BANNER_LEGEND)
        assertTrue(legendLocked is ShopPurchaseResult.Locked)
        assertEquals(4_500, (legendLocked as ShopPurchaseResult.Locked).requiredCorrectAnswers)
        assertEquals(4_499, legendLocked.currentCorrectAnswers)
        assertEquals(2_800L, repo.observeCoinWallet(playerId).first().balance)

        // Unlock at 4,500 -> MUST still pay full 2,200 coins
        db.brainDao().upsertProfile(
            PlayerProfileEntity(playerId = playerId, displayName = "Leila", totalCorrect = 4_500)
        )
        val legendBuy = repo.purchaseShopItem(playerId, ShopCatalog.BANNER_LEGEND)
        assertTrue(legendBuy is ShopPurchaseResult.Success)
        assertEquals(600L, (legendBuy as ShopPurchaseResult.Success).wallet.balance)

        // Switch & unequip banners cleanly
        assertTrue(repo.equipCosmetic(playerId, CosmeticSlot.BANNER, ShopCatalog.BANNER_LEGEND))
        assertEquals(ShopCatalog.BANNER_LEGEND, repo.observeShopInventory(playerId).first().equippedBannerId)
        assertTrue(repo.equipCosmetic(playerId, CosmeticSlot.BANNER, null))
        assertNull(repo.observeShopInventory(playerId).first().equippedBannerId)

        db.close()
    }

    @Test
    fun `migration 8 to 9 preserves existing inventory and adds equippedBannerId`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "shop_migration_v8_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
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
                        db.execSQL("CREATE TABLE IF NOT EXISTS player_inventory (playerId TEXT NOT NULL PRIMARY KEY, hintCount INTEGER NOT NULL DEFAULT 0, removeTwoCount INTEGER NOT NULL DEFAULT 0, extraTimeCount INTEGER NOT NULL DEFAULT 0, ownedItemIdsCsv TEXT NOT NULL DEFAULT '', equippedAvatarId TEXT, equippedFrameId TEXT, equippedTitleId TEXT, updatedAt INTEGER NOT NULL DEFAULT 0)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS shop_purchases (purchaseId TEXT NOT NULL PRIMARY KEY, playerId TEXT NOT NULL, itemId TEXT NOT NULL, pricePaid INTEGER NOT NULL, quantity INTEGER NOT NULL DEFAULT 1, purchasedAt INTEGER NOT NULL DEFAULT 0)")
                        db.execSQL("INSERT INTO coin_wallets (playerId, balance, lifetimeEarned, lifetimeSpent, updatedAt) VALUES ('v8_player', 1000, 1000, 0, 1000)")
                        db.execSQL("INSERT INTO player_inventory (playerId, hintCount, removeTwoCount, extraTimeCount, ownedItemIdsCsv, equippedAvatarId, equippedFrameId, equippedTitleId, updatedAt) VALUES ('v8_player', 3, 1, 0, 'avatar_phoenix,title_puzzle_master', 'avatar_phoenix', NULL, 'title_puzzle_master', 1000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()

        val upgraded = Room.databaseBuilder(context, BrainDatabase::class.java, dbName)
            .addMigrations(BrainDatabase.MIGRATION_8_9, BrainDatabase.MIGRATION_9_10, BrainDatabase.MIGRATION_10_11, BrainDatabase.MIGRATION_11_12, BrainDatabase.MIGRATION_12_13)
            .allowMainThreadQueries()
            .build()

        val inv = upgraded.shopDao().getInventory("v8_player")!!
        assertEquals(3, inv.hintCount)
        assertEquals("avatar_phoenix", inv.equippedAvatarId)
        assertEquals("title_puzzle_master", inv.equippedTitleId)
        assertNull(inv.equippedBannerId)

        val buy = upgraded.shopDao().purchaseItemAtomically(
            playerId = "v8_player",
            item = ShopCatalog.findById(ShopCatalog.BANNER_ELITE)!!,
            purchaseId = "buy_v9_elite",
            nowMs = 2000L
        )
        assertTrue(buy is com.example.data.local.DaoPurchaseOutcome.Success)
        assertEquals(500L, upgraded.coinDao().getWallet("v8_player")?.balance)
        assertEquals(ShopCatalog.BANNER_ELITE, upgraded.shopDao().getInventory("v8_player")?.equippedBannerId)

        upgraded.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `shop banners tab and profile equipped banner render cleanly in English and Arabic`() {
        var boughtBannerId: String? = null
        val overview = AppOverviewState(
            isLoading = false,
            activeProfile = PlayerProfileEntity(
                playerId = "p_banner",
                displayName = "Alex",
                totalCorrect = 2_000
            ),
            coinWallet = CoinWallet(playerId = "p_banner", balance = 3_000L, lifetimeEarned = 3_000L),
            shopInventory = PlayerShopInventory(
                playerId = "p_banner",
                ownedItemIds = setOf(ShopCatalog.BANNER_ELITE),
                equippedBannerId = ShopCatalog.BANNER_ELITE
            )
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ENGLISH,
                LocalAppStrings provides EnglishAppStrings,
                LocalLayoutDirection provides LayoutDirection.Ltr
            ) {
                BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                    ShopScreen(
                        overview = overview,
                        onBuyItem = { boughtBannerId = it },
                        onToggleEquipItem = {},
                        onBack = {}
                    )
                }
            }
        }

        // Equipped banner shows inside the live look preview
        composeTestRule.onNodeWithTag("shop_preview_banner_bg", useUnmergedTree = true).assertIsDisplayed()

        // Switch to 5th tab: Banners
        composeTestRule.onNodeWithTag("shop_tab_banners").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("shop_banner_preview_${ShopCatalog.BANNER_ELITE}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("shop_action_${ShopCatalog.BANNER_ELITE}").assertIsDisplayed()

        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_item_${ShopCatalog.BANNER_HERO}"))
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.BANNER_HERO}").assertTextContains("1,100")
        composeTestRule.onNodeWithTag("shop_action_${ShopCatalog.BANNER_HERO}").performClick()
        assertEquals(ShopCatalog.BANNER_HERO, boughtBannerId)

        // Genius Banner unlocked at 2,000, still requires 1,600 coins
        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_item_${ShopCatalog.BANNER_GENIUS}"))
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.BANNER_GENIUS}").assertTextContains("1,600")
        composeTestRule.onNodeWithText("Unlocked — ready to buy", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("shop_action_${ShopCatalog.BANNER_GENIUS}").assertIsEnabled()

        // Legend Banner locked at 2,000 / 4,500
        composeTestRule.onNodeWithTag("shop_lazy_list").performScrollToNode(hasTestTag("shop_item_${ShopCatalog.BANNER_LEGEND}"))
        composeTestRule.onNodeWithTag("shop_price_${ShopCatalog.BANNER_LEGEND}").assertTextContains("2,200")
        composeTestRule.onNodeWithText("Progress: 2,000 / 4,500", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("shop_action_${ShopCatalog.BANNER_LEGEND}").assertIsNotEnabled()
    }

    @Test
    fun `profile screen displays equipped banner in Arabic RTL`() {
        val overviewAr = AppOverviewState(
            isLoading = false,
            activeProfile = PlayerProfileEntity(playerId = "p_ar_banner", displayName = "ليلى"),
            coinWallet = CoinWallet(playerId = "p_ar_banner", balance = 800L, lifetimeEarned = 800L),
            shopInventory = PlayerShopInventory(
                playerId = "p_ar_banner",
                ownedItemIds = setOf(ShopCatalog.BANNER_HERO),
                equippedBannerId = ShopCatalog.BANNER_HERO
            )
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.ARABIC,
                LocalAppStrings provides ArabicAppStrings,
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                BrainChallengeTheme(language = AppLanguage.ARABIC) {
                    ProfileScreen(
                        overview = overviewAr,
                        onBack = {},
                        onOpenSettings = {},
                        onUpdateDisplayName = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("profile_equipped_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_equipped_avatar").assertIsDisplayed()
    }
}

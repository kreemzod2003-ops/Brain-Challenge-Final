package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.audio.GameHapticEvent
import com.example.audio.GameSoundEvent
import com.example.audio.GameSoundPlayer
import com.example.audio.HapticFeedbackPlayer
import com.example.data.CoinCurrencyRepository
import com.example.data.GameRepository
import com.example.data.local.BrainDatabase
import com.example.data.local.CoinWalletEntity
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.UserSettings
import com.example.data.local.UserSettingsStore
import com.example.data.questions.QuestionBank
import com.example.model.AppLanguage
import com.example.model.PlayerShopInventory
import com.example.model.Question
import com.example.model.QuestionCategory
import com.example.model.QuestionClueGenerator
import com.example.model.ShopCatalog
import com.example.ui.GameViewModel
import com.example.ui.QuizSessionState
import com.example.ui.screens.QuizScreen
import com.example.ui.theme.BrainChallengeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class QuizHelperButtonsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val testDispatcher = Dispatchers.Unconfined

    private class FakeSettingsStore(initial: UserSettings = UserSettings()) : UserSettingsStore {
        val state = MutableStateFlow(initial)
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

    private class NoOpSoundPlayer : GameSoundPlayer {
        override var isEnabled: Boolean = false
        override var volumeScale: Float = 0f
        override var isMusicEnabled: Boolean = false
        override var musicVolumeScale: Float = 0f
        override fun play(event: GameSoundEvent) = Unit
        override fun updateAudioConfig(
            soundEnabled: Boolean,
            soundVolume: Float,
            musicEnabled: Boolean,
            musicVolume: Float
        ) = Unit
        override fun setAppInForeground(inForeground: Boolean) = Unit
        override fun release() = Unit
    }

    private class NoOpHapticPlayer : HapticFeedbackPlayer {
        override var isEnabled: Boolean = false
        override fun vibrate(event: GameHapticEvent) = Unit
    }

    private fun createInMemoryDb(): BrainDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, BrainDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    private fun sampleQuestion(): Question {
        return Question(
            id = 999_001,
            category = QuestionCategory.MATHEMATICS,
            difficulty = 2,
            prompt = "A baker makes 3 trays with 4 loaves each. How many loaves in total?",
            choices = listOf("10", "12", "14", "16"),
            correctIndex = 1,
            explanation = "3 × 4 = 12 loaves in total.",
            promptAr = "خباز يخبز 3 صوانٍ في كل صينية 4 أرغفة. كم رغيفاً في المجموع؟",
            choicesAr = listOf("10", "12", "14", "16"),
            explanationAr = "3 × 4 = 12 رغيفاً."
        )
    }

    private suspend fun setupViewModel(
        language: AppLanguage = AppLanguage.ENGLISH
    ): Triple<GameViewModel, GameRepository, BrainDatabase> {
        val db = createInMemoryDb()
        val playerId = "helper_test_player"
        db.brainDao().upsertProfile(PlayerProfileEntity(playerId = playerId, displayName = "Tester"))
        db.coinDao().upsertWallet(
            CoinWalletEntity(
                playerId = playerId,
                balance = 50L,
                lifetimeEarned = 50L,
                lifetimeSpent = 0L,
                updatedAt = System.currentTimeMillis()
            )
        )
        val settings = FakeSettingsStore(
            UserSettings(
                activePlayerId = playerId,
                language = language,
                soundEnabled = false,
                musicEnabled = false,
                hapticsEnabled = false,
                timerSeconds = 30
            )
        )
        val repo = GameRepository(
            dao = db.brainDao(),
            settingsStore = settings,
            coinDao = db.coinDao(),
            shopDao = db.shopDao()
        )
        val vm = GameViewModel(
            repository = repo,
            soundEngine = NoOpSoundPlayer(),
            hapticEngine = NoOpHapticPlayer()
        )
        return Triple(vm, repo, db)
    }

    private suspend fun waitForOverview(
        vm: GameViewModel,
        predicate: (com.example.ui.AppOverviewState) -> Boolean
    ) {
        kotlinx.coroutines.withContext(Dispatchers.Default) {
            withTimeout(5_000L) {
                vm.overviewState.first(predicate)
            }
        }
    }

    private suspend fun waitForQuiz(
        vm: GameViewModel,
        predicate: (QuizSessionState) -> Boolean
    ) {
        kotlinx.coroutines.withContext(Dispatchers.Default) {
            withTimeout(5_000L) {
                vm.quizState.first(predicate)
            }
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun hintButton_showsUsefulClue_andDoesNotRemoveAnyChoices() = runTest {
        val (vm, _, db) = setupViewModel(language = AppLanguage.ENGLISH)
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.overviewState.collect {}
        }
        val quizJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.quizState.collect {}
        }
        try {
            waitForOverview(vm) { it.activeProfile != null }
            vm.startNewRound {}
            waitForQuiz(vm) { it.currentQuestion != null }

            val before = vm.quizState.value
            val question = before.currentQuestion!!
            assertEquals(1, before.hintsRemaining)
            assertEquals(1, before.removeTwoRemaining)
            assertTrue(before.eliminatedChoiceIndices.isEmpty())
            assertNull(before.activeQuestionClue)

            vm.useHint()
            val after = vm.quizState.value

            assertNotNull("Hint button must display a clue", after.activeQuestionClue)
            assertTrue(after.activeQuestionClue!!.isNotBlank())
            assertTrue("Hint must NOT remove or hide any choices", after.eliminatedChoiceIndices.isEmpty())
            assertEquals("Hint counter should decrement", 0, after.hintsRemaining)
            assertEquals("Remove Two counter must remain untouched", 1, after.removeTwoRemaining)

            vm.pauseQuizTimer()
        } finally {
            vm.pauseQuizTimer()
            collectJob.cancel()
            quizJob.cancel()
            db.close()
        }
    }

    @Test
    fun removeTwoButton_removesExactlyTwoIncorrectChoices_andDoesNotShowHint() = runTest {
        val (vm, _, db) = setupViewModel(language = AppLanguage.ENGLISH)
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.overviewState.collect {}
        }
        val quizJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.quizState.collect {}
        }
        try {
            waitForOverview(vm) { it.activeProfile != null }
            vm.startNewRound {}
            waitForQuiz(vm) { it.currentQuestion != null }
            val question = vm.quizState.value.currentQuestion!!

            vm.useRemoveTwoAnswers()
            val after = vm.quizState.value

            assertEquals("Remove Two must eliminate exactly 2 choices", 2, after.eliminatedChoiceIndices.size)
            assertFalse(
                "Correct answer must stay visible",
                question.correctIndex in after.eliminatedChoiceIndices
            )
            assertNull("Remove Two must NOT display a hint", after.activeQuestionClue)
            assertEquals("Remove Two counter should decrement", 0, after.removeTwoRemaining)
            assertEquals("Hint counter must remain untouched", 1, after.hintsRemaining)

            vm.pauseQuizTimer()
        } finally {
            vm.pauseQuizTimer()
            collectJob.cancel()
            quizJob.cancel()
            db.close()
        }
    }

    @Test
    fun hintAndRemoveTwo_workIndependentlyOnSameQuestion_andUseSeparateShopStock() = runTest {
        val (vm, repo, db) = setupViewModel(language = AppLanguage.ENGLISH)
        val playerId = "helper_test_player"
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.overviewState.collect {}
        }
        val quizJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.quizState.collect {}
        }
        try {
            waitForOverview(vm) { it.activeProfile != null }
            // Purchase 2 hints and 1 remove-two from shop
            repo.purchaseShopItem(playerId, ShopCatalog.ITEM_HINT)
            repo.purchaseShopItem(playerId, ShopCatalog.ITEM_HINT)
            repo.purchaseShopItem(playerId, ShopCatalog.ITEM_REMOVE_TWO)
            waitForOverview(vm) { it.shopInventory.hintCount == 2 && it.shopInventory.removeTwoCount == 1 }

            vm.startNewRound {}
            waitForQuiz(vm) { it.currentQuestion != null }
            val q1 = vm.quizState.value.currentQuestion!!

            // Question 1: use free Hint first, then free Remove Two on the SAME question
            vm.useHint()
            val afterHint = vm.quizState.value
            assertNotNull(afterHint.activeQuestionClue)
            assertTrue(afterHint.eliminatedChoiceIndices.isEmpty())
            assertEquals(0, afterHint.hintsRemaining)
            assertEquals(1, afterHint.removeTwoRemaining)
            assertEquals(2, vm.overviewState.value.shopInventory.hintCount)
            assertEquals(1, vm.overviewState.value.shopInventory.removeTwoCount)

            vm.useRemoveTwoAnswers()
            val afterBoth = vm.quizState.value
            assertNotNull("Clue stays visible after removing two choices", afterBoth.activeQuestionClue)
            assertEquals(2, afterBoth.eliminatedChoiceIndices.size)
            assertFalse(q1.correctIndex in afterBoth.eliminatedChoiceIndices)
            assertEquals(0, afterBoth.removeTwoRemaining)
            assertEquals(2, vm.overviewState.value.shopInventory.hintCount)
            assertEquals(1, vm.overviewState.value.shopInventory.removeTwoCount)

            // Advance to Question 2: free charges are 0, so each button consumes ONLY its own shop stock
            vm.selectAnswer(q1.correctIndex)
            waitForQuiz(vm) { it.isAnswerRevealed }
            vm.advanceToNextQuestion {}
            waitForQuiz(vm) { it.currentIndex == 1 && !it.isAnswerRevealed }
            val q2 = vm.quizState.value.currentQuestion!!
            assertNull(vm.quizState.value.activeQuestionClue)
            assertTrue(vm.quizState.value.eliminatedChoiceIndices.isEmpty())

            vm.useHint()
            try {
                waitForQuiz(vm) { it.currentIndex == 1 && it.activeQuestionClue != null }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                val inv = db.shopDao().getInventory(playerId)
                throw AssertionError(
                    "Timed out waiting for Q2 clue. hintsRemaining=${vm.quizState.value.hintsRemaining}, " +
                        "activeProfile=${vm.overviewState.value.activeProfile?.playerId}, " +
                        "overviewHintCount=${vm.overviewState.value.shopInventory.hintCount}, " +
                        "dbHintCount=${inv?.hintCount}",
                    e
                )
            }
            waitForOverview(vm) { it.shopInventory.hintCount == 1 }
            assertTrue(vm.quizState.value.eliminatedChoiceIndices.isEmpty())
            assertEquals("Only hint stock should decrement", 1, vm.overviewState.value.shopInventory.hintCount)
            assertEquals("Remove Two stock must remain untouched", 1, vm.overviewState.value.shopInventory.removeTwoCount)

            vm.useRemoveTwoAnswers()
            waitForQuiz(vm) { it.currentIndex == 1 && it.eliminatedChoiceIndices.size == 2 }
            waitForOverview(vm) { it.shopInventory.removeTwoCount == 0 }
            assertNotNull(vm.quizState.value.activeQuestionClue)
            assertEquals(2, vm.quizState.value.eliminatedChoiceIndices.size)
            assertFalse(q2.correctIndex in vm.quizState.value.eliminatedChoiceIndices)
            assertEquals("Hint stock must remain untouched", 1, vm.overviewState.value.shopInventory.hintCount)
            assertEquals("Only remove-two stock should decrement", 0, vm.overviewState.value.shopInventory.removeTwoCount)

            vm.pauseQuizTimer()
        } finally {
            vm.pauseQuizTimer()
            collectJob.cancel()
            quizJob.cancel()
            // Allow any in-flight Room transaction (markQuestionShown / recordAnswer) to finish cleanly
            kotlinx.coroutines.withContext(Dispatchers.Default) { kotlinx.coroutines.delay(150L) }
            db.close()
        }
    }

    @Test
    fun clueGenerator_masksAnswersAcrossCategories_inEnglishAndArabic() {
        val sampleMath = sampleQuestion()
        val mathClueEn = QuestionClueGenerator.generateClue(sampleMath, AppLanguage.ENGLISH)
        val mathClueAr = QuestionClueGenerator.generateClue(sampleMath, AppLanguage.ARABIC)
        assertTrue("English math clue should mask answer 12: $mathClueEn", !mathClueEn.contains("12"))
        assertTrue("Arabic math clue should mask answer 12: $mathClueAr", !mathClueAr.contains("12"))
        assertTrue("English math clue should contain equation hint: $mathClueEn", mathClueEn.contains("3 × 4"))
        assertTrue("Arabic math clue should contain equation hint: $mathClueAr", mathClueAr.contains("3 × 4"))

        val categories = listOf(
            QuestionCategory.PUZZLES,
            QuestionCategory.LOGIC,
            QuestionCategory.MATHEMATICS,
            QuestionCategory.SCIENCE,
            QuestionCategory.GENERAL_KNOWLEDGE
        )
        val allQuestions = QuestionBank.selectDailyChallengeQuestions("2026-12-19", 10)
        assertTrue(allQuestions.isNotEmpty())
        for (q in allQuestions) {
            val enAnswer = q.localizedChoices(AppLanguage.ENGLISH)[q.correctIndex].trim()
            val arAnswer = q.localizedChoices(AppLanguage.ARABIC)[q.correctIndex].trim()
            val enClue = QuestionClueGenerator.generateClue(q, AppLanguage.ENGLISH)
            val arClue = QuestionClueGenerator.generateClue(q, AppLanguage.ARABIC)
            assertTrue("English clue must be non-blank for ${q.id}", enClue.isNotBlank())
            assertTrue("Arabic clue must be non-blank for ${q.id}", arClue.isNotBlank())
            if (enAnswer.length >= 2) {
                assertFalse(
                    "English clue must not leak exact answer '$enAnswer' for ${q.id}: $enClue",
                    Regex("""\b${Regex.escape(enAnswer)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(enClue)
                )
            }
            if (arAnswer.length >= 2) {
                assertFalse(
                    "Arabic clue must not leak exact answer '$arAnswer' for ${q.id}: $arClue",
                    Regex("""(?:^|[\s,.;:،؛!?()\[\]"'«»])${Regex.escape(arAnswer)}(?:$|[\s,.;:،؛!?()\[\]"'«»])""").containsMatchIn(arClue)
                )
            }
        }

        // Also check at least one real question per category produces a valid clue
        for (category in categories) {
            val q = QuestionBank.selectRoundQuestions(
                roundNumber = 1,
                excludedIds = emptySet(),
                count = 1,
                categoryFilter = category
            ).first()
            assertTrue(QuestionClueGenerator.generateClue(q, AppLanguage.ENGLISH).isNotBlank())
            assertTrue(QuestionClueGenerator.generateClue(q, AppLanguage.ARABIC).isNotBlank())
        }
    }

    @Test
    fun quizScreen_hintButton_triggersOnlyHint_andLeavesAllChoicesEnabled() {
        val question = sampleQuestion()
        val clueText = QuestionClueGenerator.generateClue(question, AppLanguage.ENGLISH)
        var hintClicks = 0
        var removeTwoClicks = 0

        val stateWithClue = QuizSessionState(
            questions = listOf(question),
            currentIndex = 0,
            hintsRemaining = 1,
            removeTwoRemaining = 1,
            eliminatedChoiceIndices = emptySet(),
            activeQuestionClue = clueText
        )

        composeTestRule.setContent {
            BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                QuizScreen(
                    quizState = stateWithClue,
                    soundEnabled = false,
                    hapticsEnabled = false,
                    onSelectChoice = {},
                    onUseHint = { hintClicks++ },
                    onToggleSound = {},
                    onNextQuestion = {},
                    onExitToHome = {},
                    onOpenSettings = {},
                    shopInventory = PlayerShopInventory.emptyFor("p1"),
                    onUseRemoveTwo = { removeTwoClicks++ }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("quiz_hint_clue_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(clueText)
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("quiz_hint_button")
            .performScrollTo()
            .assertTextContains("Hint (1)")
            .assertIsNotEnabled()
        composeTestRule.onNodeWithTag("quiz_remove_two_button")
            .performScrollTo()
            .assertTextContains("50/50 (1)")
            .assertIsEnabled()

        for (i in 0..3) {
            composeTestRule.onNodeWithTag("quiz_choice_$i")
                .performScrollTo()
                .assertIsEnabled()
        }

        // Pressing Remove Two while a clue is active fires ONLY onUseRemoveTwo
        composeTestRule.onNodeWithTag("quiz_remove_two_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(0, hintClicks)
        assertEquals(1, removeTwoClicks)
    }

    @Test
    fun quizScreen_removeTwoButton_triggersOnlyRemoveTwo_hidesClue_andKeepsCorrectEnabled() {
        val question = sampleQuestion() // correctIndex = 1
        var hintClicks = 0
        var removeTwoClicks = 0

        val stateWithEliminated = QuizSessionState(
            questions = listOf(question),
            currentIndex = 0,
            hintsRemaining = 1,
            removeTwoRemaining = 0,
            eliminatedChoiceIndices = setOf(0, 2),
            activeQuestionClue = null
        )

        composeTestRule.setContent {
            BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                QuizScreen(
                    quizState = stateWithEliminated,
                    soundEnabled = false,
                    hapticsEnabled = false,
                    onSelectChoice = {},
                    onUseHint = { hintClicks++ },
                    onToggleSound = {},
                    onNextQuestion = {},
                    onExitToHome = {},
                    onOpenSettings = {},
                    shopInventory = PlayerShopInventory.emptyFor("p1"),
                    onUseRemoveTwo = { removeTwoClicks++ }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("quiz_hint_clue_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("quiz_choice_0").performScrollTo().assertIsNotEnabled()
        composeTestRule.onNodeWithTag("quiz_choice_2").performScrollTo().assertIsNotEnabled()
        composeTestRule.onNodeWithTag("quiz_choice_1").performScrollTo().assertIsEnabled() // correct answer
        composeTestRule.onNodeWithTag("quiz_choice_3").performScrollTo().assertIsEnabled()

        composeTestRule.onNodeWithTag("quiz_remove_two_button")
            .performScrollTo()
            .assertTextContains("50/50 (0)")
            .assertIsNotEnabled()

        // Hint button remains independently enabled even after Remove Two was used
        composeTestRule.onNodeWithTag("quiz_hint_button")
            .performScrollTo()
            .assertTextContains("Hint (1)")
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, hintClicks)
        assertEquals(0, removeTwoClicks)
    }

    @Test
    fun quizScreen_arabicButtons_displayIndependentLabelsAndFireIndependently() {
        val question = sampleQuestion()
        var hintClicks = 0
        var removeTwoClicks = 0

        val state = QuizSessionState(
            questions = listOf(question),
            currentIndex = 0,
            hintsRemaining = 1,
            removeTwoRemaining = 1
        )

        composeTestRule.setContent {
            BrainChallengeTheme(language = AppLanguage.ARABIC) {
                QuizScreen(
                    quizState = state,
                    soundEnabled = false,
                    hapticsEnabled = false,
                    onSelectChoice = {},
                    onUseHint = { hintClicks++ },
                    onToggleSound = {},
                    onNextQuestion = {},
                    onExitToHome = {},
                    onOpenSettings = {},
                    shopInventory = PlayerShopInventory.emptyFor("p1"),
                    onUseRemoveTwo = { removeTwoClicks++ }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("quiz_hint_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("تلميح (1)")
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, hintClicks)
        assertEquals(0, removeTwoClicks)

        composeTestRule.onNodeWithTag("quiz_remove_two_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("50/50 (1)")
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, hintClicks)
        assertEquals(1, removeTwoClicks)
    }
}

package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.RoundPlayMode
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.UserSettings
import com.example.data.questions.QuestionBank
import com.example.model.AppLanguage
import com.example.model.DailyAnswerRecord
import com.example.model.DailyChallengeProgress
import com.example.ui.AppOverviewState
import com.example.ui.QuizSessionState
import com.example.ui.localization.ArabicAppStrings
import com.example.ui.localization.EnglishAppStrings
import com.example.ui.screens.DailyChallengeScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.QuizScreen
import com.example.ui.screens.formatDailyChallengeDate
import com.example.ui.theme.BrainChallengeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class DailyChallengeScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleOverview(
        language: AppLanguage,
        isoDate: String = "2026-12-19",
        lastDailyDate: String = "",
        dailyProgress: DailyChallengeProgress = DailyChallengeProgress.emptyFor(
            dateIso = isoDate,
            playerId = "test_player",
            questionIds = QuestionBank.selectDailyChallengeQuestions(isoDate, 10).map { it.id }
        ),
        timerSeconds: Int = 25
    ) = AppOverviewState(
        isLoading = false,
        activeProfile = PlayerProfileEntity(
            playerId = "test_player",
            displayName = "Test Player",
            isGuest = true,
            completedRounds = 3,
            totalScore = 1500
        ),
        seenQuestionCount = 30,
        totalQuestions = 10_000,
        settings = UserSettings(
            language = language,
            lastDailyChallengeDate = lastDailyDate,
            timerSeconds = timerSeconds,
            soundEnabled = false,
            musicEnabled = false,
            hapticsEnabled = false
        ),
        dailyChallengeProgress = dailyProgress
    )

    @Test
    fun dailyChallengeScreen_arabicPending_displaysDateFormatAndProgress() {
        val isoDate = "2026-12-19"
        val expectedDate = formatDailyChallengeDate(isoDate, AppLanguage.ARABIC)
        var startClicked = false
        var backClicked = false
        var languageToggled = false

        composeTestRule.setContent {
            BrainChallengeTheme(language = AppLanguage.ARABIC) {
                DailyChallengeScreen(
                    overview = sampleOverview(language = AppLanguage.ARABIC, isoDate = isoDate),
                    todayIsoDate = isoDate,
                    onStartChallenge = { startClicked = true },
                    onBack = { backClicked = true },
                    onToggleLanguage = { languageToggled = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(ArabicAppStrings.dailyStatusAvailable).assertIsDisplayed()
        composeTestRule.onNodeWithText(expectedDate).assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_format_badge")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains(ArabicAppStrings.dailyFormatBadge(10))
        composeTestRule.onNodeWithTag("daily_progress_text").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(ArabicAppStrings.dailyProgressSummary(0, 10)).assertIsDisplayed()
        composeTestRule.onNodeWithText("0%").assertIsDisplayed()
        composeTestRule.onNodeWithText(ArabicAppStrings.dailyStartButton).assertIsDisplayed()

        composeTestRule.onNodeWithTag("daily_challenge_start_button").performClick()
        composeTestRule.onNodeWithTag("top_bar_back").performClick()
        composeTestRule.onNodeWithTag("daily_language_toggle").performClick()
        composeTestRule.waitForIdle()

        assertTrue(startClicked)
        assertTrue(backClicked)
        assertTrue(languageToggled)
    }

    @Test
    fun dailyChallengeScreen_inProgressThreeOfTen_showsResumeAndSavedReview() {
        val isoDate = "2026-12-19"
        val questions = QuestionBank.selectDailyChallengeQuestions(isoDate, 10)
        val answers = listOf(
            DailyAnswerRecord(questions[0].id, questions[0].correctIndex, isCorrect = true),
            DailyAnswerRecord(questions[1].id, (questions[1].correctIndex + 1) % 4, isCorrect = false),
            DailyAnswerRecord(questions[2].id, questions[2].correctIndex, isCorrect = true)
        )
        val progress = DailyChallengeProgress(
            dateIso = isoDate,
            playerId = "test_player",
            questionIds = questions.map { it.id },
            answers = answers,
            score = 240,
            correctCount = 2,
            wrongCount = 1,
            currentStreak = 1,
            maxStreak = 1,
            isCompleted = false
        )

        composeTestRule.setContent {
            BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                DailyChallengeScreen(
                    overview = sampleOverview(
                        language = AppLanguage.ENGLISH,
                        isoDate = isoDate,
                        dailyProgress = progress
                    ),
                    todayIsoDate = isoDate,
                    onStartChallenge = {},
                    onBack = {},
                    onToggleLanguage = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(EnglishAppStrings.dailyStatusInProgress).assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_progress_text").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(EnglishAppStrings.dailyProgressSummary(3, 10)).assertIsDisplayed()
        composeTestRule.onNodeWithText("30%").assertIsDisplayed()
        composeTestRule.onNodeWithText(EnglishAppStrings.dailyResumeButton(4, 10)).assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_answer_review_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(EnglishAppStrings.dailyAnswerReviewTitle).assertIsDisplayed()
    }

    @Test
    fun dailyChallengeScreen_englishCompleted_displaysFullProgressAndDisablesReplay() {
        val isoDate = "2026-12-19"
        val expectedDate = formatDailyChallengeDate(isoDate, AppLanguage.ENGLISH)
        val questions = QuestionBank.selectDailyChallengeQuestions(isoDate, 10)
        val answers = questions.map { DailyAnswerRecord(it.id, it.correctIndex, isCorrect = true) }
        val completedProgress = DailyChallengeProgress(
            dateIso = isoDate,
            playerId = "test_player",
            questionIds = questions.map { it.id },
            answers = answers,
            score = 1200,
            correctCount = 10,
            wrongCount = 0,
            isCompleted = true
        )

        composeTestRule.setContent {
            BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                DailyChallengeScreen(
                    overview = sampleOverview(
                        language = AppLanguage.ENGLISH,
                        isoDate = isoDate,
                        lastDailyDate = isoDate,
                        dailyProgress = completedProgress
                    ),
                    todayIsoDate = isoDate,
                    onStartChallenge = {},
                    onBack = {},
                    onToggleLanguage = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(EnglishAppStrings.dailyStatusCompleted).assertIsDisplayed()
        composeTestRule.onNodeWithText(expectedDate).assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_format_badge")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains(EnglishAppStrings.dailyFormatBadge(10))
        composeTestRule.onNodeWithTag("daily_progress_text").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(EnglishAppStrings.dailyProgressSummary(10, 10)).assertIsDisplayed()
        composeTestRule.onNodeWithText("100%").assertIsDisplayed()
        composeTestRule.onNodeWithTag("daily_challenge_start_button").assertIsNotEnabled()
        composeTestRule.onNodeWithText(EnglishAppStrings.dailyCompletedTodayButton).assertIsDisplayed()
    }

    @Test
    fun quizScreen_dailyWrongAnswer_revealsCorrectAnswerAndExplanation() {
        val questions = QuestionBank.selectDailyChallengeQuestions("2026-12-19", 10)
        val q = questions.first()
        val wrongIndex = (q.correctIndex + 1) % 4
        val correctChoiceEn = q.choices[q.correctIndex]

        composeTestRule.setContent {
            BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                QuizScreen(
                    quizState = QuizSessionState(
                        roundNumber = 1,
                        playMode = RoundPlayMode.DailyChallenge,
                        questions = questions,
                        currentIndex = 0,
                        selectedChoiceIndex = wrongIndex,
                        isAnswerRevealed = true,
                        correctCount = 0,
                        wrongCount = 1
                    ),
                    soundEnabled = false,
                    hapticsEnabled = false,
                    onSelectChoice = {},
                    onUseHint = {},
                    onToggleSound = {},
                    onNextQuestion = {},
                    onExitToHome = {},
                    onOpenSettings = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("quiz_correct_answer_text")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains(EnglishAppStrings.quizCorrectAnswerReveal(correctChoiceEn))
        composeTestRule.onNodeWithTag("quiz_explanation_text")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains(q.explanation)
    }

    @Test
    fun homeScreen_dailyChallengeButton_invokesCallbackAndShowsProgressBadge() {
        val isoDate = "2026-12-19"
        val questions = QuestionBank.selectDailyChallengeQuestions(isoDate, 10)
        val partial = DailyChallengeProgress(
            dateIso = isoDate,
            playerId = "test_player",
            questionIds = questions.map { it.id },
            answers = questions.take(3).map { DailyAnswerRecord(it.id, it.correctIndex, true) },
            correctCount = 3
        )
        var dailyClicked = false

        composeTestRule.setContent {
            BrainChallengeTheme(language = AppLanguage.ENGLISH) {
                HomeScreen(
                    overview = sampleOverview(
                        language = AppLanguage.ENGLISH,
                        isoDate = isoDate,
                        dailyProgress = partial
                    ),
                    onPlayClick = {},
                    onContinueClick = {},
                    onCategoryClick = {},
                    onDailyChallengeClick = { dailyClicked = true },
                    onSettingsClick = {},
                    onToggleLanguage = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("3/10").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_daily_challenge_card").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertTrue(dailyClicked)
    }

    @Test
    fun formatDailyChallengeDate_handlesInvalidInputGracefully() {
        assertEquals("invalid-date", formatDailyChallengeDate("invalid-date", AppLanguage.ENGLISH))
        assertTrue(formatDailyChallengeDate("2026-12-19", AppLanguage.ENGLISH).contains("2026"))
        assertTrue(formatDailyChallengeDate("2026-12-19", AppLanguage.ARABIC).contains("2026"))
    }
}

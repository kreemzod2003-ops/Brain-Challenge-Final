package com.example

import com.example.data.questions.QuestionBank
import com.example.model.AppLanguage
import com.example.model.DifficultyLevel
import com.example.model.DifficultyTier
import com.example.model.QuestionCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionBankTest {

    @Test
    fun allQuestionsAreUniqueValidBilingualAcrossSevenCategories() {
        val all = QuestionBank.allQuestions
        assertEquals(10_000, all.size)
        assertEquals(10_000, all.map { it.id }.distinct().size)
        assertEquals(10_000, all.map { it.prompt.trim().lowercase() }.distinct().size)
        assertEquals(10_000, all.map { it.promptAr.trim() }.distinct().size)

        all.forEach { q ->
            assertEquals("Question ${q.id} should have 4 choices", 4, q.choices.size)
            assertEquals("Question ${q.id} should have distinct choices", 4, q.choices.distinct().size)
            assertEquals("Question ${q.id} should have 4 Arabic choices", 4, q.choicesAr.size)
            assertEquals("Question ${q.id} should have distinct Arabic choices", 4, q.choicesAr.distinct().size)
            assertTrue("Question ${q.id} correctIndex invalid", q.correctIndex in 0..3)
            assertTrue("Question ${q.id} difficulty must be >= 1", q.difficulty >= 1)
            assertTrue("Question ${q.id} prompt blank", q.prompt.isNotBlank())
            assertTrue("Question ${q.id} Arabic prompt blank", q.promptAr.isNotBlank())
            assertTrue("Question ${q.id} explanation blank", q.explanation.isNotBlank())
            assertTrue("Question ${q.id} Arabic explanation blank", q.explanationAr.isNotBlank())
            assertNotEquals("Question ${q.id} Arabic prompt not translated", q.prompt, q.promptAr)
        }
    }

    @Test
    fun arabicIsDefaultAndLanguageTogglesCleanly() {
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromCode(null))
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromCode("unknown"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.ARABIC.toggled())
        assertEquals(AppLanguage.ARABIC, AppLanguage.ENGLISH.toggled())
    }

    @Test
    fun allSevenCategoriesAreRepresented() {
        val categories = QuestionBank.allQuestions.map { it.category }.toSet()
        assertEquals(QuestionCategory.entries.toSet(), categories)
    }

    @Test
    fun roundSelectionContainsTenProgressiveQuestionsAndNeverRepeats() {
        val seen = mutableSetOf<Int>()
        var previousAvgDifficulty = 0.0

        for (round in 1..1000) {
            val selected = QuestionBank.selectRoundQuestions(roundNumber = round, excludedIds = seen)
            assertEquals("Round $round should contain exactly 10 questions", 10, selected.size)

            selected.forEach { q ->
                assertTrue("Question ${q.id} repeated in round $round", seen.add(q.id))
            }

            val avgDiff = selected.map { it.difficulty }.average()
            if (round == 1) {
                assertEquals("Round 1 must start with easiest difficulty 1", 1.0, avgDiff, 0.001)
            } else {
                assertTrue(
                    "Round $round avgDifficulty ($avgDiff) must exceed Round ${round - 1} ($previousAvgDifficulty)",
                    avgDiff > previousAvgDifficulty
                )
            }
            previousAvgDifficulty = avgDiff
        }

        assertEquals(10_000, seen.size)
        val exhausted = QuestionBank.selectRoundQuestions(roundNumber = 1001, excludedIds = seen)
        assertTrue("No questions should repeat once pool is exhausted", exhausted.isEmpty())
    }

    @Test
    fun allDifficultyLevelsAreEvenlyPopulated() {
        assertEquals(2500, QuestionBank.countForDifficultyLevel(DifficultyLevel.EASY))
        assertEquals(2500, QuestionBank.countForDifficultyLevel(DifficultyLevel.MEDIUM))
        assertEquals(2500, QuestionBank.countForDifficultyLevel(DifficultyLevel.HARD))
        assertEquals(2500, QuestionBank.countForDifficultyLevel(DifficultyLevel.EXPERT))
        assertEquals(10_000, QuestionBank.totalQuestionCount())
        QuestionCategory.entries.forEach { category ->
            assertTrue(
                "Category $category should have substantial coverage",
                QuestionBank.countForCategory(category) >= 800
            )
        }
    }

    @Test
    fun fewerThanTenUnseenReturnsEmptyWithoutRepeats() {
        val allIds = QuestionBank.allQuestions.map { it.id }
        val almostExhausted = allIds.dropLast(9).toSet()
        val selected = QuestionBank.selectRoundQuestions(roundNumber = 1, excludedIds = almostExhausted)
        assertTrue("Must not deal fewer than 10 questions or repeat old ones", selected.isEmpty())
    }

    @Test
    fun difficultyTiersEscalateAcrossRounds() {
        assertTrue(DifficultyTier.forRound(1).level < DifficultyTier.forRound(6).level)
        assertTrue(DifficultyTier.forRound(6).level < DifficultyTier.forRound(16).level)
        assertTrue(DifficultyTier.forRound(16).level < DifficultyTier.forRound(36).level)
        assertTrue(DifficultyTier.forRound(36).level < DifficultyTier.forRound(76).level)
    }
}

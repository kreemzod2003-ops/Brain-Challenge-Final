package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class CategoryStatEntry(
    val category: QuestionCategory,
    val correctCount: Int = 0,
    val wrongCount: Int = 0
) {
    val totalAnswered: Int
        get() = (correctCount.coerceAtLeast(0) + wrongCount.coerceAtLeast(0))

    val accuracyPercent: Int
        get() = if (totalAnswered > 0) ((correctCount.coerceAtLeast(0) * 100) / totalAnswered) else 0

    val accuracyFraction: Float
        get() = if (totalAnswered > 0) {
            (correctCount.coerceAtLeast(0).toFloat() / totalAnswered.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

@Immutable
data class PlayerStatisticsSnapshot(
    val totalPlayTimeMs: Long = 0L,
    val liveCorrectCount: Int = 0,
    val liveWrongCount: Int = 0,
    val categoryStats: Map<QuestionCategory, CategoryStatEntry> = emptyMap(),
    val updatedAtMs: Long = 0L
)

@Immutable
data class PlayerStatisticsOverview(
    val totalQuestionsAnswered: Int = 0,
    val totalCorrect: Int = 0,
    val totalWrong: Int = 0,
    val overallAccuracyPercent: Int = 0,
    val overallAccuracyFraction: Float = 0f,
    val completedRounds: Int = 0,
    val highestStreak: Int = 0,
    val totalGoldCoinsEarned: Long = 0L,
    val totalPlayTimeMs: Long = 0L,
    val bestCategory: CategoryStatEntry? = null,
    val categoryBreakdowns: List<CategoryStatEntry> = QuestionCategory.entries.map { CategoryStatEntry(it) },
    val levelProgress: LevelProgress = AchievementEvaluator.levelProgressForXp(0),
    val highestRoundScore: Int = 0,
    val totalScore: Int = 0,
    val seenQuestionCount: Int = 0,
    val totalVaultQuestions: Int = 0
)

object PlayerStatisticsBuilder {
    fun build(
        profileTotalCorrect: Int,
        profileTotalWrong: Int,
        completedRounds: Int,
        highestStreak: Int,
        highestRoundScore: Int,
        totalScore: Int,
        totalXp: Int,
        profileLevel: Int,
        lifetimeCoinsEarned: Long,
        seenQuestionCount: Int,
        totalVaultQuestions: Int,
        roundHistoryTotalDurationMs: Long,
        snapshot: PlayerStatisticsSnapshot?
    ): PlayerStatisticsOverview {
        val categoryMap = LinkedHashMap<QuestionCategory, CategoryStatEntry>()
        var catCorrectSum = 0
        var catWrongSum = 0
        for (category in QuestionCategory.entries) {
            val raw = snapshot?.categoryStats?.get(category)
            val entry = CategoryStatEntry(
                category = category,
                correctCount = raw?.correctCount?.coerceAtLeast(0) ?: 0,
                wrongCount = raw?.wrongCount?.coerceAtLeast(0) ?: 0
            )
            categoryMap[category] = entry
            catCorrectSum += entry.correctCount
            catWrongSum += entry.wrongCount
        }

        val totalCorrect = maxOf(
            profileTotalCorrect.coerceAtLeast(0),
            snapshot?.liveCorrectCount?.coerceAtLeast(0) ?: 0,
            catCorrectSum
        )
        val totalWrong = maxOf(
            profileTotalWrong.coerceAtLeast(0),
            snapshot?.liveWrongCount?.coerceAtLeast(0) ?: 0,
            catWrongSum
        )
        val totalAnswered = totalCorrect + totalWrong
        val accuracyPercent = if (totalAnswered > 0) (totalCorrect * 100) / totalAnswered else 0
        val accuracyFraction = if (totalAnswered > 0) {
            (totalCorrect.toFloat() / totalAnswered.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val breakdowns = QuestionCategory.entries.map { categoryMap[it] ?: CategoryStatEntry(it) }
        val bestCategory = breakdowns
            .filter { it.totalAnswered > 0 }
            .maxWithOrNull(
                compareBy<CategoryStatEntry> { it.accuracyPercent }
                    .thenBy { it.correctCount }
                    .thenBy { it.totalAnswered }
            )

        val computedProgress = AchievementEvaluator.levelProgressForXp(totalXp.coerceAtLeast(0))
        val effectiveLevel = maxOf(profileLevel.coerceAtLeast(1), computedProgress.level)
        val levelProgress = computedProgress.copy(level = effectiveLevel)

        val effectivePlayTimeMs = maxOf(
            snapshot?.totalPlayTimeMs?.coerceAtLeast(0L) ?: 0L,
            roundHistoryTotalDurationMs.coerceAtLeast(0L)
        )

        return PlayerStatisticsOverview(
            totalQuestionsAnswered = totalAnswered,
            totalCorrect = totalCorrect,
            totalWrong = totalWrong,
            overallAccuracyPercent = accuracyPercent,
            overallAccuracyFraction = accuracyFraction,
            completedRounds = completedRounds.coerceAtLeast(0),
            highestStreak = highestStreak.coerceAtLeast(0),
            totalGoldCoinsEarned = lifetimeCoinsEarned.coerceAtLeast(0L),
            totalPlayTimeMs = effectivePlayTimeMs,
            bestCategory = bestCategory,
            categoryBreakdowns = breakdowns,
            levelProgress = levelProgress,
            highestRoundScore = highestRoundScore.coerceAtLeast(0),
            totalScore = totalScore.coerceAtLeast(0),
            seenQuestionCount = seenQuestionCount.coerceAtLeast(0),
            totalVaultQuestions = totalVaultQuestions.coerceAtLeast(0)
        )
    }
}

object PlayerStatisticsFormatter {
    fun formatDuration(millis: Long, language: AppLanguage): String {
        val totalSeconds = (millis.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (language == AppLanguage.ARABIC) {
            when {
                hours > 0L -> "${hours}س ${minutes}د"
                minutes > 0L && seconds > 0L -> "${minutes}د ${seconds}ث"
                minutes > 0L -> "${minutes}د"
                else -> "${seconds}ث"
            }
        } else {
            when {
                hours > 0L -> "${hours}h ${minutes}m"
                minutes > 0L && seconds > 0L -> "${minutes}m ${seconds}s"
                minutes > 0L -> "${minutes}m"
                else -> "${seconds}s"
            }
        }
    }
}

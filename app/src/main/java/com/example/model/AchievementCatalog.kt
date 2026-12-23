package com.example.model

enum class AchievementKey(val id: String) {
    FIRST_SPARK("spark"),
    TACTICIAN("tactician"),
    STREAK_MASTER("streak"),
    SHARP_MIND("sharp"),
    VAULT_SCHOLAR("scholar"),
    VAULT_LEGEND("legend"),
    XP_VANGUARD("xp_master"),
    GLOBAL_TOP_100("top_100"),
    ELITE_TOP_10("top_10"),
    PODIUM_CHAMPION("top_3")
}

data class LevelProgress(
    val level: Int,
    val totalXp: Int,
    val xpIntoCurrentLevel: Int,
    val xpNeededForNextLevel: Int,
    val progressFraction: Float
)

object AchievementEvaluator {
    private const val BASE_LEVEL_XP = 250
    private const val LEVEL_XP_STEP = 100
    const val MAX_ROUND_XP = 2500

    fun xpRequiredForNextLevel(level: Int): Int =
        BASE_LEVEL_XP + ((level.coerceAtLeast(1) - 1) * LEVEL_XP_STEP)

    fun levelProgressForXp(totalXp: Int): LevelProgress {
        val safeXp = totalXp.coerceAtLeast(0)
        var remaining = safeXp
        var currentLevel = 1
        var threshold = xpRequiredForNextLevel(currentLevel)
        while (remaining >= threshold && currentLevel < 500) {
            remaining -= threshold
            currentLevel++
            threshold = xpRequiredForNextLevel(currentLevel)
        }
        val fraction = if (threshold > 0) (remaining.toFloat() / threshold.toFloat()).coerceIn(0f, 1f) else 1f
        return LevelProgress(
            level = currentLevel,
            totalXp = safeXp,
            xpIntoCurrentLevel = remaining,
            xpNeededForNextLevel = threshold,
            progressFraction = fraction
        )
    }

    fun playerLevelForXp(totalXp: Int): Int = levelProgressForXp(totalXp).level

    fun calculateRoundXp(
        correctCount: Int,
        totalQuestions: Int,
        timerSecondsPerQuestion: Int,
        durationMs: Long,
        difficultyLevel: Int,
        maxStreak: Int,
        isDailyChallenge: Boolean
    ): Int {
        val safeTotal = totalQuestions.coerceAtLeast(1)
        val safeCorrect = correctCount.coerceIn(0, safeTotal)
        val baseParticipationXp = 30
        val answerXp = safeCorrect * 22
        val difficultyBonus = if (safeCorrect >= 5) difficultyLevel * 12 else difficultyLevel * 5
        val streakBonus = maxStreak.coerceAtLeast(0) * 6

        val maxBudgetMs = (safeTotal.toLong() * timerSecondsPerQuestion.coerceAtLeast(10).toLong() * 1000L)
            .coerceAtLeast(10_000L)
        val clampedDuration = durationMs.coerceIn(1_000L, maxBudgetMs)
        val speedRatio = if (safeCorrect > 0) {
            ((maxBudgetMs - clampedDuration).toFloat() / maxBudgetMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val accuracyRatio = safeCorrect.toFloat() / safeTotal.toFloat()
        val speedBonus = (120f * speedRatio * accuracyRatio).toInt()
        val perfectBonus = if (safeCorrect == safeTotal) 50 else 0
        val dailyBonus = if (isDailyChallenge) 40 else 0

        return (baseParticipationXp + answerXp + difficultyBonus + streakBonus + speedBonus + perfectBonus + dailyBonus)
            .coerceIn(0, MAX_ROUND_XP)
    }

    fun evaluateUnlockedIds(
        completedRounds: Int,
        bestStreak: Int,
        totalCorrect: Int,
        totalWrong: Int,
        seenQuestionCount: Int,
        totalScore: Int,
        totalXp: Int = 0,
        bestGlobalRank: Int = 0
    ): Set<String> {
        val totalAttempted = totalCorrect + totalWrong
        val accuracy = if (totalAttempted > 0) (totalCorrect * 100) / totalAttempted else 0
        return buildSet {
            if (completedRounds >= 1) add(AchievementKey.FIRST_SPARK.id)
            if (completedRounds >= 5) add(AchievementKey.TACTICIAN.id)
            if (bestStreak >= 5) add(AchievementKey.STREAK_MASTER.id)
            if (totalAttempted >= 10 && accuracy >= 80) add(AchievementKey.SHARP_MIND.id)
            if (seenQuestionCount >= 100) add(AchievementKey.VAULT_SCHOLAR.id)
            if (totalScore >= 5000) add(AchievementKey.VAULT_LEGEND.id)
            if (totalXp >= 2500) add(AchievementKey.XP_VANGUARD.id)
            if (bestGlobalRank in 1..100) add(AchievementKey.GLOBAL_TOP_100.id)
            if (bestGlobalRank in 1..10) add(AchievementKey.ELITE_TOP_10.id)
            if (bestGlobalRank in 1..3) add(AchievementKey.PODIUM_CHAMPION.id)
            addAll(MilestoneAchievementCatalog.unlockedIdsForCorrectCount(totalCorrect))
        }
    }

    fun playerLevelForCompletedRounds(completedRounds: Int): Int =
        (completedRounds / 3) + 1
}

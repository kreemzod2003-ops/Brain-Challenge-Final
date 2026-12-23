package com.example.model

import androidx.compose.runtime.Immutable

enum class AchievementStatus {
    LOCKED,
    UNLOCKED,
    CLAIMED
}

enum class MilestoneBadgeStyle {
    BRONZE_SPARK,
    SAPPHIRE_HUNTER,
    EMERALD_MIND,
    CRIMSON_LEGEND,
    ROYAL_GOLD,
    COSMIC_APEX
}

@Immutable
data class MilestoneAchievementDefinition(
    val id: String,
    val titleEn: String,
    val titleAr: String,
    val descriptionEn: String,
    val descriptionAr: String,
    val requiredCorrectAnswers: Int,
    val rewardCoins: Long,
    val style: MilestoneBadgeStyle
) {
    fun localizedTitle(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) titleAr else titleEn

    fun localizedDescription(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) descriptionAr else descriptionEn
}

@Immutable
data class MilestoneAchievementItemState(
    val definition: MilestoneAchievementDefinition,
    val currentCorrectAnswers: Int,
    val status: AchievementStatus,
    val claimedAtMs: Long? = null
) {
    val progressFraction: Float
        get() = if (definition.requiredCorrectAnswers <= 0) 1f
        else (currentCorrectAnswers.toFloat() / definition.requiredCorrectAnswers.toFloat()).coerceIn(0f, 1f)

    val clampedCurrent: Int
        get() = currentCorrectAnswers.coerceIn(0, definition.requiredCorrectAnswers)

    val remainingCorrect: Int
        get() = (definition.requiredCorrectAnswers - currentCorrectAnswers).coerceAtLeast(0)
}

@Immutable
data class AchievementsOverviewState(
    val totalCorrectAnswers: Int = 0,
    val items: List<MilestoneAchievementItemState> = MilestoneAchievementCatalog.buildOverview(0, emptyMap()).items,
    val unlockedUnclaimedCount: Int = 0,
    val claimedCount: Int = 0,
    val totalEarnedCount: Int = 0,
    val totalClaimedCoins: Long = 0L,
    val unclaimedCoinsAvailable: Long = 0L,
    val nextAchievement: MilestoneAchievementItemState? = null
) {
    val totalCount: Int
        get() = items.size
}

sealed interface AchievementClaimResult {
    data class Awarded(
        val achievement: MilestoneAchievementDefinition,
        val coinsAwarded: Long,
        val newBalance: Long
    ) : AchievementClaimResult

    data class AlreadyClaimed(
        val achievement: MilestoneAchievementDefinition
    ) : AchievementClaimResult

    data class Locked(
        val achievement: MilestoneAchievementDefinition,
        val currentCorrect: Int,
        val requiredCorrect: Int
    ) : AchievementClaimResult

    data class Error(
        val message: String
    ) : AchievementClaimResult
}

object MilestoneAchievementCatalog {
    const val ID_BEGINNER_GENIUS = "ach_correct_100"
    const val ID_KNOWLEDGE_HUNTER = "ach_correct_500"
    const val ID_ADVANCED_MIND = "ach_correct_1000"
    const val ID_CHALLENGE_LEGEND = "ach_correct_2000"
    const val ID_KING_OF_MINDS = "ach_correct_5000"
    const val ID_UNSTOPPABLE_GENIUS = "ach_correct_10000"

    val all: List<MilestoneAchievementDefinition> = listOf(
        MilestoneAchievementDefinition(
            id = ID_BEGINNER_GENIUS,
            titleEn = "Beginner Genius",
            titleAr = "عبقري مبتدئ",
            descriptionEn = "Answer 100 questions correctly.",
            descriptionAr = "أجب عن 100 سؤال إجابة صحيحة.",
            requiredCorrectAnswers = 100,
            rewardCoins = 50L,
            style = MilestoneBadgeStyle.BRONZE_SPARK
        ),
        MilestoneAchievementDefinition(
            id = ID_KNOWLEDGE_HUNTER,
            titleEn = "Knowledge Hunter",
            titleAr = "صائد المعرفة",
            descriptionEn = "Answer 500 questions correctly.",
            descriptionAr = "أجب عن 500 سؤال إجابة صحيحة.",
            requiredCorrectAnswers = 500,
            rewardCoins = 150L,
            style = MilestoneBadgeStyle.SAPPHIRE_HUNTER
        ),
        MilestoneAchievementDefinition(
            id = ID_ADVANCED_MIND,
            titleEn = "Advanced Mind",
            titleAr = "عقل متقدم",
            descriptionEn = "Answer 1,000 questions correctly.",
            descriptionAr = "أجب عن 1,000 سؤال إجابة صحيحة.",
            requiredCorrectAnswers = 1_000,
            rewardCoins = 300L,
            style = MilestoneBadgeStyle.EMERALD_MIND
        ),
        MilestoneAchievementDefinition(
            id = ID_CHALLENGE_LEGEND,
            titleEn = "Challenge Legend",
            titleAr = "أسطورة التحدي",
            descriptionEn = "Answer 2,000 questions correctly.",
            descriptionAr = "أجب عن 2,000 سؤال إجابة صحيحة.",
            requiredCorrectAnswers = 2_000,
            rewardCoins = 500L,
            style = MilestoneBadgeStyle.CRIMSON_LEGEND
        ),
        MilestoneAchievementDefinition(
            id = ID_KING_OF_MINDS,
            titleEn = "King of Minds",
            titleAr = "ملك العقول",
            descriptionEn = "Answer 5,000 questions correctly.",
            descriptionAr = "أجب عن 5,000 سؤال إجابة صحيحة.",
            requiredCorrectAnswers = 5_000,
            rewardCoins = 1_000L,
            style = MilestoneBadgeStyle.ROYAL_GOLD
        ),
        MilestoneAchievementDefinition(
            id = ID_UNSTOPPABLE_GENIUS,
            titleEn = "Unstoppable Genius",
            titleAr = "عبقري لا يُوقف",
            descriptionEn = "Answer 10,000 questions correctly.",
            descriptionAr = "أجب عن 10,000 سؤال إجابة صحيحة.",
            requiredCorrectAnswers = 10_000,
            rewardCoins = 2_000L,
            style = MilestoneBadgeStyle.COSMIC_APEX
        )
    )

    private val byId: Map<String, MilestoneAchievementDefinition> = all.associateBy { it.id }

    fun findById(id: String): MilestoneAchievementDefinition? = byId[id]

    fun unlockedIdsForCorrectCount(totalCorrect: Int): Set<String> =
        all.filter { totalCorrect >= it.requiredCorrectAnswers }.map { it.id }.toSet()

    fun buildOverview(
        totalCorrect: Int,
        claimedTimestampsById: Map<String, Long>
    ): AchievementsOverviewState {
        val safeCorrect = totalCorrect.coerceAtLeast(0)
        val items = all.map { def ->
            val claimedAt = claimedTimestampsById[def.id]
            val status = when {
                claimedAt != null -> AchievementStatus.CLAIMED
                safeCorrect >= def.requiredCorrectAnswers -> AchievementStatus.UNLOCKED
                else -> AchievementStatus.LOCKED
            }
            MilestoneAchievementItemState(
                definition = def,
                currentCorrectAnswers = safeCorrect,
                status = status,
                claimedAtMs = claimedAt
            )
        }
        val unlockedUnclaimed = items.filter { it.status == AchievementStatus.UNLOCKED }
        val claimed = items.filter { it.status == AchievementStatus.CLAIMED }
        val nextLocked = items.firstOrNull { it.status == AchievementStatus.LOCKED }
        return AchievementsOverviewState(
            totalCorrectAnswers = safeCorrect,
            items = items,
            unlockedUnclaimedCount = unlockedUnclaimed.size,
            claimedCount = claimed.size,
            totalEarnedCount = unlockedUnclaimed.size + claimed.size,
            totalClaimedCoins = claimed.sumOf { it.definition.rewardCoins },
            unclaimedCoinsAvailable = unlockedUnclaimed.sumOf { it.definition.rewardCoins },
            nextAchievement = nextLocked
        )
    }
}

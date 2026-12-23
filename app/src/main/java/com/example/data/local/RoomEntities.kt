package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "player_profiles")
data class PlayerProfileEntity(
    @PrimaryKey val playerId: String,
    val displayName: String,
    val email: String? = null,
    val photoUrl: String? = null,
    val isGuest: Boolean = true,
    val isGoogleAccount: Boolean = false,
    val highestRoundScore: Int = 0,
    val totalScore: Int = 0,
    val xp: Int = 0,
    val level: Int = 1,
    val bestGlobalRank: Int = 0,
    val unlockedBadgeIdsCsv: String = "",
    val completedRounds: Int = 0,
    val currentRoundNumber: Int = 1,
    val totalCorrect: Int = 0,
    val totalWrong: Int = 0,
    val bestStreak: Int = 0,
    val lastPlayedAt: Long = System.currentTimeMillis(),
    val countryCode: String? = null,
    val coverId: String? = null,
    val customAvatarUri: String? = null,
    val customCoverUri: String? = null,
    val profileSetupCompleted: Boolean = false
)

@Entity(
    tableName = "shown_questions",
    primaryKeys = ["playerId", "questionId"]
)
data class ShownQuestionEntity(
    val playerId: String,
    val questionId: Int,
    val shownAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "answered_questions",
    primaryKeys = ["playerId", "questionId"]
)
data class AnsweredQuestionEntity(
    val playerId: String,
    val questionId: Int,
    val wasCorrect: Boolean,
    val answeredAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "active_rounds")
data class ActiveRoundEntity(
    @PrimaryKey val playerId: String,
    val submissionId: String = "",
    val roundNumber: Int,
    val questionIdsCsv: String,
    val currentIndex: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val roundScore: Int,
    val currentStreak: Int,
    val maxRoundStreak: Int,
    val startedAtMs: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "round_history")
data class RoundHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val playerId: String,
    val roundNumber: Int,
    val score: Int,
    val xpEarned: Int = 0,
    val durationMs: Long = 0L,
    val submissionId: String = "",
    val correctCount: Int,
    val wrongCount: Int,
    val maxStreak: Int,
    val difficultyLevel: Int,
    val completedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "coin_wallets")
data class CoinWalletEntity(
    @PrimaryKey val playerId: String,
    val balance: Long = 0L,
    val lifetimeEarned: Long = 0L,
    val lifetimeSpent: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "daily_coin_claims",
    primaryKeys = ["playerId", "dateIso"]
)
data class DailyCoinClaimEntity(
    val playerId: String,
    val dateIso: String,
    val coinsAwarded: Long = 5L,
    val claimedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "round_coin_claims",
    primaryKeys = ["playerId", "roundNumber"]
)
data class RoundCoinClaimEntity(
    val playerId: String,
    val roundNumber: Int,
    val submissionId: String = "",
    val coinsAwarded: Long = 2L,
    val claimedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "login_streaks")
data class LoginStreakEntity(
    @PrimaryKey val playerId: String,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val lastClaimDate: String? = null,
    val lastClaimDay: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "streak_coin_claims",
    primaryKeys = ["playerId", "dateIso"]
)
data class StreakCoinClaimEntity(
    val playerId: String,
    val dateIso: String,
    val streakDay: Int,
    val coinsAwarded: Long,
    val claimedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "player_inventory")
data class PlayerInventoryEntity(
    @PrimaryKey val playerId: String,
    val hintCount: Int = 0,
    val removeTwoCount: Int = 0,
    val extraTimeCount: Int = 0,
    val ownedItemIdsCsv: String = "",
    val equippedAvatarId: String? = null,
    val equippedFrameId: String? = null,
    val equippedTitleId: String? = null,
    val equippedBannerId: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "shop_purchases")
data class ShopPurchaseEntity(
    @PrimaryKey val purchaseId: String,
    val playerId: String,
    val itemId: String,
    val pricePaid: Long,
    val quantity: Int = 1,
    val purchasedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "achievement_coin_claims",
    primaryKeys = ["playerId", "achievementId"]
)
data class AchievementCoinClaimEntity(
    val playerId: String,
    val achievementId: String,
    val requiredCorrect: Int,
    val coinsAwarded: Long,
    val claimedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "mission_progress",
    primaryKeys = ["playerId", "periodId"]
)
data class MissionProgressEntity(
    val playerId: String,
    val periodId: String,
    val correctAnswers: Int = 0,
    val completedRounds: Int = 0,
    val bestStreak: Int = 0,
    val dailyChallengesCompleted: Int = 0,
    val categoriesCsv: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "mission_coin_claims",
    primaryKeys = ["playerId", "periodId", "missionId"]
)
data class MissionCoinClaimEntity(
    val playerId: String,
    val periodId: String,
    val missionId: String,
    val coinsAwarded: Long,
    val claimedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "player_stats")
data class PlayerStatsEntity(
    @PrimaryKey val playerId: String,
    val totalPlayTimeMs: Long = 0L,
    val liveCorrectCount: Int = 0,
    val liveWrongCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "category_stats",
    primaryKeys = ["playerId", "categoryKey"]
)
data class CategoryStatsEntity(
    val playerId: String,
    val categoryKey: String,
    val correctCount: Int = 0,
    val wrongCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)


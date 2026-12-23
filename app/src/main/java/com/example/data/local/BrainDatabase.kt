package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlayerProfileEntity::class,
        ShownQuestionEntity::class,
        AnsweredQuestionEntity::class,
        ActiveRoundEntity::class,
        RoundHistoryEntity::class,
        CoinWalletEntity::class,
        DailyCoinClaimEntity::class,
        RoundCoinClaimEntity::class,
        LoginStreakEntity::class,
        StreakCoinClaimEntity::class,
        PlayerInventoryEntity::class,
        ShopPurchaseEntity::class,
        AchievementCoinClaimEntity::class,
        MissionProgressEntity::class,
        MissionCoinClaimEntity::class,
        PlayerStatsEntity::class,
        CategoryStatsEntity::class
    ],
    version = 13,
    exportSchema = false
)
abstract class BrainDatabase : RoomDatabase() {
    abstract fun brainDao(): BrainDao
    abstract fun coinDao(): CoinDao
    abstract fun shopDao(): ShopDao
    abstract fun missionDao(): MissionDao
    abstract fun playerStatsDao(): PlayerStatsDao

    companion object {
        @Volatile
        private var INSTANCE: BrainDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE player_profiles ADD COLUMN isGoogleAccount INTEGER NOT NULL DEFAULT 0"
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
                    INSERT OR IGNORE INTO shown_questions (playerId, questionId, shownAt)
                    SELECT playerId, questionId, answeredAt FROM answered_questions
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE player_profiles ADD COLUMN photoUrl TEXT")
                db.execSQL("ALTER TABLE player_profiles ADD COLUMN xp INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE player_profiles ADD COLUMN level INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE player_profiles ADD COLUMN bestGlobalRank INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE active_rounds ADD COLUMN submissionId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE active_rounds ADD COLUMN startedAtMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE round_history ADD COLUMN xpEarned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE round_history ADD COLUMN durationMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE round_history ADD COLUMN submissionId TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE player_profiles ADD COLUMN unlockedBadgeIdsCsv TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
            }
        }

        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS player_inventory (
                        playerId TEXT NOT NULL PRIMARY KEY,
                        hintCount INTEGER NOT NULL DEFAULT 0,
                        removeTwoCount INTEGER NOT NULL DEFAULT 0,
                        extraTimeCount INTEGER NOT NULL DEFAULT 0,
                        ownedItemIdsCsv TEXT NOT NULL DEFAULT '',
                        equippedAvatarId TEXT,
                        equippedFrameId TEXT,
                        equippedTitleId TEXT,
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS shop_purchases (
                        purchaseId TEXT NOT NULL PRIMARY KEY,
                        playerId TEXT NOT NULL,
                        itemId TEXT NOT NULL,
                        pricePaid INTEGER NOT NULL,
                        quantity INTEGER NOT NULL DEFAULT 1,
                        purchasedAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE player_inventory ADD COLUMN equippedBannerId TEXT"
                )
            }
        }

        val MIGRATION_9_10: Migration = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE player_profiles ADD COLUMN countryCode TEXT")
                db.execSQL("ALTER TABLE player_profiles ADD COLUMN coverId TEXT")
                db.execSQL("ALTER TABLE player_profiles ADD COLUMN customAvatarUri TEXT")
                db.execSQL("ALTER TABLE player_profiles ADD COLUMN customCoverUri TEXT")
                db.execSQL(
                    "ALTER TABLE player_profiles ADD COLUMN profileSetupCompleted INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_10_11: Migration = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS achievement_coin_claims (
                        playerId TEXT NOT NULL,
                        achievementId TEXT NOT NULL,
                        requiredCorrect INTEGER NOT NULL,
                        coinsAwarded INTEGER NOT NULL,
                        claimedAt INTEGER NOT NULL,
                        PRIMARY KEY(playerId, achievementId)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_11_12: Migration = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS mission_progress (
                        playerId TEXT NOT NULL,
                        periodId TEXT NOT NULL,
                        correctAnswers INTEGER NOT NULL DEFAULT 0,
                        completedRounds INTEGER NOT NULL DEFAULT 0,
                        bestStreak INTEGER NOT NULL DEFAULT 0,
                        dailyChallengesCompleted INTEGER NOT NULL DEFAULT 0,
                        categoriesCsv TEXT NOT NULL DEFAULT '',
                        updatedAt INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(playerId, periodId)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS mission_coin_claims (
                        playerId TEXT NOT NULL,
                        periodId TEXT NOT NULL,
                        missionId TEXT NOT NULL,
                        coinsAwarded INTEGER NOT NULL,
                        claimedAt INTEGER NOT NULL,
                        PRIMARY KEY(playerId, periodId, missionId)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_12_13: Migration = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS player_stats (
                        playerId TEXT NOT NULL PRIMARY KEY,
                        totalPlayTimeMs INTEGER NOT NULL DEFAULT 0,
                        liveCorrectCount INTEGER NOT NULL DEFAULT 0,
                        liveWrongCount INTEGER NOT NULL DEFAULT 0,
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS category_stats (
                        playerId TEXT NOT NULL,
                        categoryKey TEXT NOT NULL,
                        correctCount INTEGER NOT NULL DEFAULT 0,
                        wrongCount INTEGER NOT NULL DEFAULT 0,
                        updatedAt INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(playerId, categoryKey)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): BrainDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BrainDatabase::class.java,
                    "brain_challenge.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

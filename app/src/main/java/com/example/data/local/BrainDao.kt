package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BrainDao {

    @Query("SELECT * FROM player_profiles WHERE playerId = :playerId LIMIT 1")
    fun observeProfile(playerId: String): Flow<PlayerProfileEntity?>

    @Query("SELECT * FROM player_profiles WHERE playerId = :playerId LIMIT 1")
    suspend fun getProfile(playerId: String): PlayerProfileEntity?

    @Query("SELECT * FROM player_profiles ORDER BY lastPlayedAt DESC")
    fun observeAllProfiles(): Flow<List<PlayerProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: PlayerProfileEntity)

    @Query(
        """
        SELECT COUNT(*) FROM player_profiles
        WHERE LOWER(TRIM(displayName)) = :normalizedName
          AND playerId != :excludePlayerId
        """
    )
    suspend fun countOtherProfilesWithName(normalizedName: String, excludePlayerId: String): Int

    @Query("SELECT questionId FROM shown_questions WHERE playerId = :playerId")
    fun observeShownQuestionIds(playerId: String): Flow<List<Int>>

    @Query("SELECT questionId FROM shown_questions WHERE playerId = :playerId")
    suspend fun getShownQuestionIds(playerId: String): List<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertShownQuestion(entry: ShownQuestionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertShownQuestions(entries: List<ShownQuestionEntity>)

    @Query("DELETE FROM shown_questions WHERE playerId = :playerId")
    suspend fun clearShownQuestions(playerId: String)

    @Query("SELECT questionId FROM answered_questions WHERE playerId = :playerId")
    fun observeAnsweredQuestionIds(playerId: String): Flow<List<Int>>

    @Query("SELECT questionId FROM answered_questions WHERE playerId = :playerId")
    suspend fun getAnsweredQuestionIds(playerId: String): List<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAnsweredQuestion(entry: AnsweredQuestionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAnsweredQuestions(entries: List<AnsweredQuestionEntity>)

    @Query("DELETE FROM answered_questions WHERE playerId = :playerId")
    suspend fun clearAnsweredQuestions(playerId: String)

    @Query("SELECT * FROM active_rounds WHERE playerId = :playerId LIMIT 1")
    fun observeActiveRound(playerId: String): Flow<ActiveRoundEntity?>

    @Query("SELECT * FROM active_rounds WHERE playerId = :playerId LIMIT 1")
    suspend fun getActiveRound(playerId: String): ActiveRoundEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActiveRound(round: ActiveRoundEntity)

    @Query("DELETE FROM active_rounds WHERE playerId = :playerId")
    suspend fun clearActiveRound(playerId: String)

    @Query("SELECT * FROM round_history WHERE playerId = :playerId ORDER BY completedAt DESC LIMIT 50")
    fun observeRoundHistory(playerId: String): Flow<List<RoundHistoryEntity>>

    @Query("SELECT * FROM round_history WHERE playerId = :playerId ORDER BY roundNumber DESC")
    suspend fun getRoundHistory(playerId: String): List<RoundHistoryEntity>

    @Insert
    suspend fun insertRoundHistory(history: RoundHistoryEntity)

    @Query("DELETE FROM round_history WHERE playerId = :playerId")
    suspend fun clearRoundHistory(playerId: String)
}

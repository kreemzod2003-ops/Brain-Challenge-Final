package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.model.CategoryStatEntry
import com.example.model.PlayerStatisticsSnapshot
import com.example.model.QuestionCategory
import kotlinx.coroutines.flow.Flow

@Dao
interface PlayerStatsDao {

    @Query("SELECT * FROM player_stats WHERE playerId = :playerId LIMIT 1")
    fun observePlayerStats(playerId: String): Flow<PlayerStatsEntity?>

    @Query("SELECT * FROM player_stats WHERE playerId = :playerId LIMIT 1")
    suspend fun getPlayerStats(playerId: String): PlayerStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlayerStats(entity: PlayerStatsEntity)

    @Query("SELECT * FROM category_stats WHERE playerId = :playerId")
    fun observeCategoryStats(playerId: String): Flow<List<CategoryStatsEntity>>

    @Query("SELECT * FROM category_stats WHERE playerId = :playerId")
    suspend fun getCategoryStats(playerId: String): List<CategoryStatsEntity>

    @Query("SELECT * FROM category_stats WHERE playerId = :playerId AND categoryKey = :categoryKey LIMIT 1")
    suspend fun getCategoryStat(playerId: String, categoryKey: String): CategoryStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategoryStat(entity: CategoryStatsEntity)

    @Query("SELECT * FROM answered_questions WHERE playerId = :playerId")
    suspend fun getAnsweredQuestionsForBackfill(playerId: String): List<AnsweredQuestionEntity>

    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM round_history WHERE playerId = :playerId")
    suspend fun getTotalRoundDurationMs(playerId: String): Long

    @Transaction
    suspend fun recordAnswerAtomically(
        playerId: String,
        categoryKey: String,
        isCorrect: Boolean,
        elapsedMsDelta: Long,
        nowMs: Long
    ): PlayerStatisticsSnapshot {
        val safeDeltaMs = elapsedMsDelta.coerceAtLeast(0L)
        val existingStats = getPlayerStats(playerId)
        val updatedStats = PlayerStatsEntity(
            playerId = playerId,
            totalPlayTimeMs = ((existingStats?.totalPlayTimeMs ?: 0L) + safeDeltaMs).coerceAtLeast(0L),
            liveCorrectCount = ((existingStats?.liveCorrectCount ?: 0) + if (isCorrect) 1 else 0).coerceAtLeast(0),
            liveWrongCount = ((existingStats?.liveWrongCount ?: 0) + if (isCorrect) 0 else 1).coerceAtLeast(0),
            updatedAt = nowMs
        )
        upsertPlayerStats(updatedStats)

        val existingCat = getCategoryStat(playerId, categoryKey)
        val updatedCat = CategoryStatsEntity(
            playerId = playerId,
            categoryKey = categoryKey,
            correctCount = ((existingCat?.correctCount ?: 0) + if (isCorrect) 1 else 0).coerceAtLeast(0),
            wrongCount = ((existingCat?.wrongCount ?: 0) + if (isCorrect) 0 else 1).coerceAtLeast(0),
            updatedAt = nowMs
        )
        upsertCategoryStat(updatedCat)

        return buildSnapshot(playerId, updatedStats, getCategoryStats(playerId))
    }

    @Transaction
    suspend fun mergeRemoteSnapshot(
        playerId: String,
        remote: PlayerStatisticsSnapshot,
        nowMs: Long
    ): PlayerStatisticsSnapshot {
        val localStats = getPlayerStats(playerId)
        val mergedStats = PlayerStatsEntity(
            playerId = playerId,
            totalPlayTimeMs = maxOf(localStats?.totalPlayTimeMs ?: 0L, remote.totalPlayTimeMs.coerceAtLeast(0L)),
            liveCorrectCount = maxOf(localStats?.liveCorrectCount ?: 0, remote.liveCorrectCount.coerceAtLeast(0)),
            liveWrongCount = maxOf(localStats?.liveWrongCount ?: 0, remote.liveWrongCount.coerceAtLeast(0)),
            updatedAt = maxOf(localStats?.updatedAt ?: 0L, nowMs)
        )
        upsertPlayerStats(mergedStats)

        for (category in QuestionCategory.entries) {
            val localCat = getCategoryStat(playerId, category.name)
            val remoteCat = remote.categoryStats[category]
            if (localCat != null || remoteCat != null) {
                val mergedCat = CategoryStatsEntity(
                    playerId = playerId,
                    categoryKey = category.name,
                    correctCount = maxOf(localCat?.correctCount ?: 0, remoteCat?.correctCount?.coerceAtLeast(0) ?: 0),
                    wrongCount = maxOf(localCat?.wrongCount ?: 0, remoteCat?.wrongCount?.coerceAtLeast(0) ?: 0),
                    updatedAt = maxOf(localCat?.updatedAt ?: 0L, nowMs)
                )
                upsertCategoryStat(mergedCat)
            }
        }
        return buildSnapshot(playerId, mergedStats, getCategoryStats(playerId))
    }

    /**
     * Backfills permanent stats non-destructively for existing players who already have
     * answered_questions or round_history rows from before v13.
     */
    @Transaction
    suspend fun backfillIfMissing(
        playerId: String,
        profileCorrect: Int,
        profileWrong: Int,
        legacyCategoryCounts: Map<QuestionCategory, Pair<Int, Int>>,
        nowMs: Long
    ) {
        val existingStats = getPlayerStats(playerId)
        val existingCats = getCategoryStats(playerId)
        val historyDuration = getTotalRoundDurationMs(playerId)

        if (existingStats == null) {
            upsertPlayerStats(
                PlayerStatsEntity(
                    playerId = playerId,
                    totalPlayTimeMs = historyDuration.coerceAtLeast(0L),
                    liveCorrectCount = profileCorrect.coerceAtLeast(0),
                    liveWrongCount = profileWrong.coerceAtLeast(0),
                    updatedAt = nowMs
                )
            )
        } else {
            val mergedPlayTime = maxOf(existingStats.totalPlayTimeMs, historyDuration)
            val mergedCorrect = maxOf(existingStats.liveCorrectCount, profileCorrect)
            val mergedWrong = maxOf(existingStats.liveWrongCount, profileWrong)
            if (
                mergedPlayTime != existingStats.totalPlayTimeMs ||
                mergedCorrect != existingStats.liveCorrectCount ||
                mergedWrong != existingStats.liveWrongCount
            ) {
                upsertPlayerStats(
                    existingStats.copy(
                        totalPlayTimeMs = mergedPlayTime,
                        liveCorrectCount = mergedCorrect,
                        liveWrongCount = mergedWrong,
                        updatedAt = nowMs
                    )
                )
            }
        }

        if (existingCats.isEmpty() && legacyCategoryCounts.isNotEmpty()) {
            legacyCategoryCounts.forEach { (category, pair) ->
                upsertCategoryStat(
                    CategoryStatsEntity(
                        playerId = playerId,
                        categoryKey = category.name,
                        correctCount = pair.first.coerceAtLeast(0),
                        wrongCount = pair.second.coerceAtLeast(0),
                        updatedAt = nowMs
                    )
                )
            }
        }
    }

    suspend fun getSnapshot(playerId: String): PlayerStatisticsSnapshot =
        buildSnapshot(playerId, getPlayerStats(playerId), getCategoryStats(playerId))
}

fun buildSnapshot(
    playerId: String,
    stats: PlayerStatsEntity?,
    categories: List<CategoryStatsEntity>
): PlayerStatisticsSnapshot {
    val map = LinkedHashMap<QuestionCategory, CategoryStatEntry>()
    categories.forEach { entity ->
        val cat = QuestionCategory.entries.firstOrNull { it.name == entity.categoryKey } ?: return@forEach
        map[cat] = CategoryStatEntry(
            category = cat,
            correctCount = entity.correctCount.coerceAtLeast(0),
            wrongCount = entity.wrongCount.coerceAtLeast(0)
        )
    }
    return PlayerStatisticsSnapshot(
        totalPlayTimeMs = stats?.totalPlayTimeMs?.coerceAtLeast(0L) ?: 0L,
        liveCorrectCount = stats?.liveCorrectCount?.coerceAtLeast(0) ?: 0,
        liveWrongCount = stats?.liveWrongCount?.coerceAtLeast(0) ?: 0,
        categoryStats = map,
        updatedAtMs = stats?.updatedAt ?: 0L
    )
}

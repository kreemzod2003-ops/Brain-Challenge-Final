package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class LeaderboardPeriod {
    ALL_TIME,
    WEEKLY,
    MONTHLY
}

object LeaderboardPeriods {
    const val ALL_TIME_ID = "all_time"

    fun currentWeeklyPeriodId(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = utcIsoCalendar(nowMillis)
        val weekYear = cal.weekYear
        val week = cal.get(Calendar.WEEK_OF_YEAR)
        return String.format(Locale.US, "weekly_%04d_W%02d", weekYear, week)
    }

    fun currentMonthlyPeriodId(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = utcIsoCalendar(nowMillis)
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        return String.format(Locale.US, "monthly_%04d_%02d", year, month)
    }

    fun periodIdFor(period: LeaderboardPeriod, nowMillis: Long = System.currentTimeMillis()): String =
        when (period) {
            LeaderboardPeriod.ALL_TIME -> ALL_TIME_ID
            LeaderboardPeriod.WEEKLY -> currentWeeklyPeriodId(nowMillis)
            LeaderboardPeriod.MONTHLY -> currentMonthlyPeriodId(nowMillis)
        }

    fun daysRemainingInWeek(nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = utcIsoCalendar(nowMillis)
        // Day of week with MONDAY=2..SUNDAY=1 in java.util.Calendar
        val isoDay = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
        return (8 - isoDay).coerceIn(1, 7)
    }

    fun daysRemainingInMonth(nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = utcIsoCalendar(nowMillis)
        val currentDay = cal.get(Calendar.DAY_OF_MONTH)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return (maxDay - currentDay + 1).coerceAtLeast(1)
    }

    private fun utcIsoCalendar(timeMillis: Long): Calendar =
        Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            timeInMillis = timeMillis
        }
}

@Keep
@IgnoreExtraProperties
data class FirestoreLeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val periodId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val countryCode: String? = null,
    val score: Long = 0L,
    val xp: Long = 0L,
    val level: Long = 1L,
    val completedRounds: Long = 0L,
    val bestStreak: Long = 0L,
    val badgeIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class LeaderboardPlayerRow(
    val userId: String,
    val rank: Int,
    val displayName: String,
    val photoUrl: String?,
    val score: Int,
    val xp: Int,
    val level: Int,
    val completedRounds: Int,
    val bestStreak: Int,
    val badgeIds: List<String>,
    val isCurrentUser: Boolean,
    val countryCode: String? = null
)

data class LeaderboardSnapshot(
    val period: LeaderboardPeriod,
    val periodId: String,
    val topPlayers: List<LeaderboardPlayerRow> = emptyList(),
    val currentUserRow: LeaderboardPlayerRow? = null,
    val currentUserExactRank: Int? = null,
    val totalParticipants: Int = 0
)

sealed interface LeaderboardUiState {
    data object Loading : LeaderboardUiState
    data object AuthRequired : LeaderboardUiState
    data class Success(val snapshot: LeaderboardSnapshot) : LeaderboardUiState
    data class Error(val message: String) : LeaderboardUiState
}

package com.example.model

import androidx.compose.runtime.Immutable
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

enum class StreakDayStatus {
    CLAIMED,
    AVAILABLE,
    UPCOMING
}

@Immutable
data class StreakDaySlot(
    val dayNumber: Int,
    val rewardCoins: Long,
    val status: StreakDayStatus
) {
    val isGrandReward: Boolean get() = dayNumber == DailyLoginStreakRules.CYCLE_LENGTH
}

@Immutable
data class DailyLoginStreakState(
    val playerId: String = "",
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val lastClaimDate: String? = null,
    val isClaimedToday: Boolean = false,
    val wasResetDueToMissedDay: Boolean = false,
    val nextRewardDay: Int = 1,
    val nextRewardCoins: Long = DailyLoginStreakRules.rewardCoinsForDay(1),
    val days: List<StreakDaySlot> = DailyLoginStreakRules.buildCalendarSlots(
        effectiveStreak = 0,
        isClaimedToday = false
    )
) {
    val canClaimToday: Boolean
        get() = !isClaimedToday && nextRewardDay in 1..DailyLoginStreakRules.CYCLE_LENGTH
}

sealed interface DailyStreakClaimResult {
    data class Awarded(
        val state: DailyLoginStreakState,
        val wallet: CoinWallet,
        val streakDay: Int,
        val coinsAwarded: Long,
        val dateIso: String
    ) : DailyStreakClaimResult

    data class AlreadyClaimed(
        val state: DailyLoginStreakState,
        val wallet: CoinWallet,
        val dateIso: String
    ) : DailyStreakClaimResult

    data class Rejected(
        val reason: String
    ) : DailyStreakClaimResult
}

object DailyLoginStreakRules {
    const val CYCLE_LENGTH = 7
    private const val MILLIS_PER_DAY = 86_400_000L
    val ISO_DATE_REGEX = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")

    val REWARD_SCHEDULE: List<Long> = listOf(1L, 2L, 3L, 4L, 5L, 6L, 15L)

    fun rewardCoinsForDay(dayNumber: Int): Long = when (dayNumber) {
        in 1..6 -> dayNumber.toLong()
        7 -> 15L
        else -> 0L
    }

    fun cycleDayForStreak(streak: Int): Int {
        if (streak <= 0) return 0
        return ((streak - 1) % CYCLE_LENGTH) + 1
    }

    /**
     * Exact UTC calendar day difference (todayIso - previousIso).
     * Returns null if either date string is malformed.
     */
    fun daysBetween(previousIso: String, todayIso: String): Int? {
        val prevMs = parseUtcMidnightMs(previousIso) ?: return null
        val todayMs = parseUtcMidnightMs(todayIso) ?: return null
        return ((todayMs - prevMs).toDouble() / MILLIS_PER_DAY.toDouble()).roundToLong().toInt()
    }

    private fun parseUtcMidnightMs(isoDate: String): Long? {
        if (!ISO_DATE_REGEX.matches(isoDate)) return null
        return try {
            val utc = TimeZone.getTimeZone("UTC")
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                isLenient = false
                timeZone = utc
            }
            val parsed = parser.parse(isoDate) ?: return null
            Calendar.getInstance(utc).apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        } catch (_: Exception) {
            null
        }
    }

    data class NextClaimPlan(
        val newStreak: Int,
        val newLongestStreak: Int,
        val rewardDay: Int,
        val rewardCoins: Long,
        val wasReset: Boolean
    )

    fun computeNextClaimPlan(
        savedStreak: Int,
        savedLongestStreak: Int,
        lastClaimDate: String?,
        todayIso: String
    ): NextClaimPlan? {
        if (!ISO_DATE_REGEX.matches(todayIso)) return null
        val cleanSaved = savedStreak.coerceAtLeast(0)
        val cleanLongest = maxOf(savedLongestStreak.coerceAtLeast(0), cleanSaved)

        if (lastClaimDate.isNullOrBlank()) {
            return NextClaimPlan(
                newStreak = 1,
                newLongestStreak = maxOf(cleanLongest, 1),
                rewardDay = 1,
                rewardCoins = rewardCoinsForDay(1),
                wasReset = false
            )
        }

        val diff = daysBetween(lastClaimDate, todayIso) ?: return null
        return when {
            diff <= 0 -> null // Same day (duplicate) or backward clock jump
            diff == 1 -> {
                val nextStreak = cleanSaved + 1
                val rewardDay = cycleDayForStreak(nextStreak)
                NextClaimPlan(
                    newStreak = nextStreak,
                    newLongestStreak = maxOf(cleanLongest, nextStreak),
                    rewardDay = rewardDay,
                    rewardCoins = rewardCoinsForDay(rewardDay),
                    wasReset = false
                )
            }
            else -> {
                // Missed at least one full calendar day -> reset streak to Day 1
                NextClaimPlan(
                    newStreak = 1,
                    newLongestStreak = maxOf(cleanLongest, 1),
                    rewardDay = 1,
                    rewardCoins = rewardCoinsForDay(1),
                    wasReset = cleanSaved > 0
                )
            }
        }
    }

    fun evaluateState(
        playerId: String,
        savedStreak: Int,
        savedLongestStreak: Int,
        lastClaimDate: String?,
        todayIso: String
    ): DailyLoginStreakState {
        val cleanSaved = savedStreak.coerceAtLeast(0)
        val cleanLongest = maxOf(savedLongestStreak.coerceAtLeast(0), cleanSaved)

        if (lastClaimDate.isNullOrBlank()) {
            return DailyLoginStreakState(
                playerId = playerId,
                currentStreak = 0,
                longestStreak = cleanLongest,
                lastClaimDate = null,
                isClaimedToday = false,
                wasResetDueToMissedDay = false,
                nextRewardDay = 1,
                nextRewardCoins = rewardCoinsForDay(1),
                days = buildCalendarSlots(effectiveStreak = 0, isClaimedToday = false)
            )
        }

        val diff = daysBetween(lastClaimDate, todayIso)
        return when {
            diff == null -> DailyLoginStreakState(
                playerId = playerId,
                currentStreak = 0,
                longestStreak = cleanLongest,
                lastClaimDate = lastClaimDate,
                isClaimedToday = false,
                wasResetDueToMissedDay = false,
                nextRewardDay = 1,
                nextRewardCoins = rewardCoinsForDay(1),
                days = buildCalendarSlots(effectiveStreak = 0, isClaimedToday = false)
            )
            diff <= 0 -> {
                // Claimed today (or future date guarded as already claimed)
                val activeDay = cycleDayForStreak(cleanSaved.coerceAtLeast(1))
                DailyLoginStreakState(
                    playerId = playerId,
                    currentStreak = cleanSaved.coerceAtLeast(1),
                    longestStreak = maxOf(cleanLongest, cleanSaved.coerceAtLeast(1)),
                    lastClaimDate = lastClaimDate,
                    isClaimedToday = true,
                    wasResetDueToMissedDay = false,
                    nextRewardDay = activeDay,
                    nextRewardCoins = rewardCoinsForDay(activeDay),
                    days = buildCalendarSlots(
                        effectiveStreak = cleanSaved.coerceAtLeast(1),
                        isClaimedToday = true
                    )
                )
            }
            diff == 1 -> {
                val nextDay = cycleDayForStreak(cleanSaved + 1)
                DailyLoginStreakState(
                    playerId = playerId,
                    currentStreak = cleanSaved,
                    longestStreak = cleanLongest,
                    lastClaimDate = lastClaimDate,
                    isClaimedToday = false,
                    wasResetDueToMissedDay = false,
                    nextRewardDay = nextDay,
                    nextRewardCoins = rewardCoinsForDay(nextDay),
                    days = buildCalendarSlots(
                        effectiveStreak = cleanSaved,
                        isClaimedToday = false
                    )
                )
            }
            else -> {
                // Missed a full calendar day -> reset streak display to 0, restart at Day 1
                DailyLoginStreakState(
                    playerId = playerId,
                    currentStreak = 0,
                    longestStreak = cleanLongest,
                    lastClaimDate = lastClaimDate,
                    isClaimedToday = false,
                    wasResetDueToMissedDay = cleanSaved > 0,
                    nextRewardDay = 1,
                    nextRewardCoins = rewardCoinsForDay(1),
                    days = buildCalendarSlots(effectiveStreak = 0, isClaimedToday = false)
                )
            }
        }
    }

    fun buildCalendarSlots(
        effectiveStreak: Int,
        isClaimedToday: Boolean
    ): List<StreakDaySlot> {
        val claimedCountInCycle: Int
        val availableDay: Int
        if (isClaimedToday) {
            claimedCountInCycle = cycleDayForStreak(effectiveStreak.coerceAtLeast(1))
            availableDay = -1
        } else {
            val completedInCycle = if (effectiveStreak <= 0) 0 else effectiveStreak % CYCLE_LENGTH
            claimedCountInCycle = completedInCycle
            availableDay = completedInCycle + 1
        }

        return (1..CYCLE_LENGTH).map { day ->
            val status = when {
                day <= claimedCountInCycle -> StreakDayStatus.CLAIMED
                day == availableDay -> StreakDayStatus.AVAILABLE
                else -> StreakDayStatus.UPCOMING
            }
            StreakDaySlot(
                dayNumber = day,
                rewardCoins = rewardCoinsForDay(day),
                status = status
            )
        }
    }
}

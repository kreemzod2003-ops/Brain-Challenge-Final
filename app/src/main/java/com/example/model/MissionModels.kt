package com.example.model

import androidx.compose.runtime.Immutable
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class MissionPeriodType {
    DAILY,
    WEEKLY
}

enum class MissionMetricType {
    CORRECT_ANSWERS,
    COMPLETE_ROUNDS,
    BEST_STREAK,
    DAILY_CHALLENGE,
    DISTINCT_CATEGORIES
}

enum class MissionStatus {
    IN_PROGRESS,
    COMPLETED,
    CLAIMED
}

@Immutable
data class MissionDefinition(
    val id: String,
    val periodType: MissionPeriodType,
    val metricType: MissionMetricType,
    val target: Int,
    val rewardCoins: Long,
    val titleEn: String,
    val titleAr: String,
    val descriptionEn: String,
    val descriptionAr: String
) {
    fun localizedTitle(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) titleAr else titleEn

    fun localizedDescription(language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) descriptionAr else descriptionEn
}

@Immutable
data class MissionProgressSnapshot(
    val periodId: String = "",
    val correctAnswers: Int = 0,
    val completedRounds: Int = 0,
    val bestStreak: Int = 0,
    val dailyChallengesCompleted: Int = 0,
    val answeredCategories: Set<String> = emptySet()
) {
    fun valueFor(metricType: MissionMetricType): Int = when (metricType) {
        MissionMetricType.CORRECT_ANSWERS -> correctAnswers.coerceAtLeast(0)
        MissionMetricType.COMPLETE_ROUNDS -> completedRounds.coerceAtLeast(0)
        MissionMetricType.BEST_STREAK -> bestStreak.coerceAtLeast(0)
        MissionMetricType.DAILY_CHALLENGE -> dailyChallengesCompleted.coerceAtLeast(0)
        MissionMetricType.DISTINCT_CATEGORIES -> answeredCategories.size
    }
}

@Immutable
data class MissionItemState(
    val definition: MissionDefinition,
    val periodId: String,
    val currentProgress: Int,
    val status: MissionStatus,
    val claimedAtMs: Long? = null
) {
    val clampedProgress: Int
        get() = currentProgress.coerceIn(0, definition.target)

    val progressFraction: Float
        get() = if (definition.target <= 0) 1f
        else (currentProgress.toFloat() / definition.target.toFloat()).coerceIn(0f, 1f)
}

@Immutable
data class MissionsOverviewState(
    val dailyPeriodId: String = MissionPeriods.dailyPeriodIdFor(),
    val weeklyPeriodId: String = MissionPeriods.weeklyPeriodIdFor(),
    val dailyMissions: List<MissionItemState> = MissionCatalog.buildDailyOverview(
        MissionPeriods.dailyPeriodIdFor(),
        MissionProgressSnapshot(),
        emptyMap()
    ),
    val weeklyMissions: List<MissionItemState> = MissionCatalog.buildWeeklyOverview(
        MissionPeriods.weeklyPeriodIdFor(),
        MissionProgressSnapshot(),
        emptyMap()
    ),
    val millisUntilDailyReset: Long = MissionPeriods.millisUntilNextDailyReset(),
    val millisUntilWeeklyReset: Long = MissionPeriods.millisUntilNextWeeklyReset()
) {
    val dailyCompletedCount: Int get() = dailyMissions.count { it.status != MissionStatus.IN_PROGRESS }
    val dailyClaimedCount: Int get() = dailyMissions.count { it.status == MissionStatus.CLAIMED }
    val dailyReadyCount: Int get() = dailyMissions.count { it.status == MissionStatus.COMPLETED }

    val weeklyCompletedCount: Int get() = weeklyMissions.count { it.status != MissionStatus.IN_PROGRESS }
    val weeklyClaimedCount: Int get() = weeklyMissions.count { it.status == MissionStatus.CLAIMED }
    val weeklyReadyCount: Int get() = weeklyMissions.count { it.status == MissionStatus.COMPLETED }

    val totalReadyToClaimCount: Int get() = dailyReadyCount + weeklyReadyCount
    val totalClaimedCount: Int get() = dailyClaimedCount + weeklyClaimedCount
    val totalMissionCount: Int get() = dailyMissions.size + weeklyMissions.size
}

sealed interface MissionClaimResult {
    data class Awarded(
        val mission: MissionDefinition,
        val periodId: String,
        val coinsAwarded: Long,
        val newBalance: Long
    ) : MissionClaimResult

    data class AlreadyClaimed(
        val mission: MissionDefinition,
        val periodId: String
    ) : MissionClaimResult

    data class NotCompleted(
        val mission: MissionDefinition,
        val currentProgress: Int,
        val target: Int
    ) : MissionClaimResult

    data class Error(
        val message: String
    ) : MissionClaimResult
}

object MissionPeriods {
    private val DAILY_REGEX = Regex("^daily_[0-9]{4}-[0-9]{2}-[0-9]{2}$")
    private val WEEKLY_REGEX = Regex("^weekly_[0-9]{4}_W[0-9]{2}$")

    fun dailyPeriodIdFor(dateIso: String = todayUtcIsoDate()): String = "daily_$dateIso"

    fun weeklyPeriodIdFor(nowMillis: Long = System.currentTimeMillis()): String =
        LeaderboardPeriods.currentWeeklyPeriodId(nowMillis)

    fun isValidPeriodId(periodId: String): Boolean =
        DAILY_REGEX.matches(periodId) || WEEKLY_REGEX.matches(periodId)

    fun matchesPeriodType(periodId: String, type: MissionPeriodType): Boolean = when (type) {
        MissionPeriodType.DAILY -> DAILY_REGEX.matches(periodId)
        MissionPeriodType.WEEKLY -> WEEKLY_REGEX.matches(periodId)
    }

    fun claimDocId(periodId: String, missionId: String): String = "${periodId}__${missionId}"

    fun todayUtcIsoDate(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US)
        cal.timeInMillis = nowMillis
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    fun millisUntilNextDailyReset(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return (cal.timeInMillis - nowMillis).coerceAtLeast(0L)
    }

    fun millisUntilNextWeeklyReset(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            timeInMillis = nowMillis
            val isoDay = when (get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> 1
                Calendar.TUESDAY -> 2
                Calendar.WEDNESDAY -> 3
                Calendar.THURSDAY -> 4
                Calendar.FRIDAY -> 5
                Calendar.SATURDAY -> 6
                Calendar.SUNDAY -> 7
                else -> 1
            }
            add(Calendar.DAY_OF_YEAR, 8 - isoDay)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return (cal.timeInMillis - nowMillis).coerceAtLeast(0L)
    }

    fun formatRemainingTime(millis: Long, language: AppLanguage): String {
        val totalMinutes = (millis / 60_000L).coerceAtLeast(0L)
        val days = totalMinutes / (24L * 60L)
        val hours = (totalMinutes % (24L * 60L)) / 60L
        val minutes = totalMinutes % 60L
        return if (language == AppLanguage.ARABIC) {
            when {
                days > 0 -> "يتجدد خلال ${days}ي ${hours}س"
                hours > 0 -> "يتجدد خلال ${hours}س ${minutes}د"
                else -> "يتجدد خلال ${minutes}د"
            }
        } else {
            when {
                days > 0 -> "Resets in ${days}d ${hours}h"
                hours > 0 -> "Resets in ${hours}h ${minutes}m"
                else -> "Resets in ${minutes}m"
            }
        }
    }
}

object MissionCatalog {
    const val DAILY_CORRECT_20 = "daily_correct_20"
    const val DAILY_ROUNDS_2 = "daily_rounds_2"
    const val DAILY_STREAK_10 = "daily_streak_10"
    const val DAILY_CHALLENGE_1 = "daily_challenge_1"
    const val DAILY_CATEGORIES_3 = "daily_categories_3"

    const val WEEKLY_CORRECT_100 = "weekly_correct_100"
    const val WEEKLY_ROUNDS_10 = "weekly_rounds_10"
    const val WEEKLY_STREAK_10 = "weekly_streak_10"
    const val WEEKLY_DAILY_3 = "weekly_daily_3"
    const val WEEKLY_CATEGORIES_5 = "weekly_categories_5"

    val dailyMissions: List<MissionDefinition> = listOf(
        MissionDefinition(
            id = DAILY_CORRECT_20,
            periodType = MissionPeriodType.DAILY,
            metricType = MissionMetricType.CORRECT_ANSWERS,
            target = 20,
            rewardCoins = 15L,
            titleEn = "Sharp Mind",
            titleAr = "عقل متوقد",
            descriptionEn = "Answer 20 questions correctly today.",
            descriptionAr = "أجب عن 20 سؤالاً بشكل صحيح اليوم."
        ),
        MissionDefinition(
            id = DAILY_ROUNDS_2,
            periodType = MissionPeriodType.DAILY,
            metricType = MissionMetricType.COMPLETE_ROUNDS,
            target = 2,
            rewardCoins = 15L,
            titleEn = "Round Runner",
            titleAr = "متسابق الجولات",
            descriptionEn = "Complete 2 rounds today.",
            descriptionAr = "أكمل جولتين اليوم."
        ),
        MissionDefinition(
            id = DAILY_STREAK_10,
            periodType = MissionPeriodType.DAILY,
            metricType = MissionMetricType.BEST_STREAK,
            target = 10,
            rewardCoins = 25L,
            titleEn = "Perfect Streak",
            titleAr = "سلسلة مثالية",
            descriptionEn = "Get 10 correct answers in a row.",
            descriptionAr = "احصل على 10 إجابات صحيحة متتالية."
        ),
        MissionDefinition(
            id = DAILY_CHALLENGE_1,
            periodType = MissionPeriodType.DAILY,
            metricType = MissionMetricType.DAILY_CHALLENGE,
            target = 1,
            rewardCoins = 20L,
            titleEn = "Daily Hero",
            titleAr = "بطل التحدي اليومي",
            descriptionEn = "Complete today's Daily Challenge.",
            descriptionAr = "أكمل التحدي اليومي لهذا اليوم."
        ),
        MissionDefinition(
            id = DAILY_CATEGORIES_3,
            periodType = MissionPeriodType.DAILY,
            metricType = MissionMetricType.DISTINCT_CATEGORIES,
            target = 3,
            rewardCoins = 15L,
            titleEn = "Explorer",
            titleAr = "مستكشف المعرفة",
            descriptionEn = "Answer questions from 3 different categories.",
            descriptionAr = "أجب عن أسئلة من 3 أقسام مختلفة."
        )
    )

    val weeklyMissions: List<MissionDefinition> = listOf(
        MissionDefinition(
            id = WEEKLY_CORRECT_100,
            periodType = MissionPeriodType.WEEKLY,
            metricType = MissionMetricType.CORRECT_ANSWERS,
            target = 100,
            rewardCoins = 75L,
            titleEn = "Weekly Scholar",
            titleAr = "باحث الأسبوع",
            descriptionEn = "Answer 100 questions correctly this week.",
            descriptionAr = "أجب عن 100 سؤال بشكل صحيح هذا الأسبوع."
        ),
        MissionDefinition(
            id = WEEKLY_ROUNDS_10,
            periodType = MissionPeriodType.WEEKLY,
            metricType = MissionMetricType.COMPLETE_ROUNDS,
            target = 10,
            rewardCoins = 60L,
            titleEn = "Marathon Player",
            titleAr = "لاعب الماراثون",
            descriptionEn = "Complete 10 rounds this week.",
            descriptionAr = "أكمل 10 جولات هذا الأسبوع."
        ),
        MissionDefinition(
            id = WEEKLY_STREAK_10,
            periodType = MissionPeriodType.WEEKLY,
            metricType = MissionMetricType.BEST_STREAK,
            target = 10,
            rewardCoins = 40L,
            titleEn = "Unbroken Focus",
            titleAr = "تركيز لا ينكسر",
            descriptionEn = "Get 10 correct answers in a row this week.",
            descriptionAr = "حقق سلسلة 10 إجابات صحيحة متتالية هذا الأسبوع."
        ),
        MissionDefinition(
            id = WEEKLY_DAILY_3,
            periodType = MissionPeriodType.WEEKLY,
            metricType = MissionMetricType.DAILY_CHALLENGE,
            target = 3,
            rewardCoins = 80L,
            titleEn = "Challenge Devotee",
            titleAr = "مثابر التحديات",
            descriptionEn = "Complete 3 Daily Challenges this week.",
            descriptionAr = "أكمل 3 تحديات يومية هذا الأسبوع."
        ),
        MissionDefinition(
            id = WEEKLY_CATEGORIES_5,
            periodType = MissionPeriodType.WEEKLY,
            metricType = MissionMetricType.DISTINCT_CATEGORIES,
            target = 5,
            rewardCoins = 50L,
            titleEn = "All-Rounder",
            titleAr = "شامل المعرفة",
            descriptionEn = "Answer questions from 5 different categories.",
            descriptionAr = "أجب عن أسئلة من 5 أقسام مختلفة."
        )
    )

    val all: List<MissionDefinition> = dailyMissions + weeklyMissions
    private val byId: Map<String, MissionDefinition> = all.associateBy { it.id }

    fun findById(id: String): MissionDefinition? = byId[id]

    fun buildDailyOverview(
        periodId: String,
        progress: MissionProgressSnapshot,
        claimedTimestamps: Map<String, Long>
    ): List<MissionItemState> = buildListFor(dailyMissions, periodId, progress, claimedTimestamps)

    fun buildWeeklyOverview(
        periodId: String,
        progress: MissionProgressSnapshot,
        claimedTimestamps: Map<String, Long>
    ): List<MissionItemState> = buildListFor(weeklyMissions, periodId, progress, claimedTimestamps)

    private fun buildListFor(
        defs: List<MissionDefinition>,
        periodId: String,
        progress: MissionProgressSnapshot,
        claimedTimestamps: Map<String, Long>
    ): List<MissionItemState> = defs.map { def ->
        val value = progress.valueFor(def.metricType)
        val claimedAt = claimedTimestamps[def.id]
        val status = when {
            claimedAt != null -> MissionStatus.CLAIMED
            value >= def.target -> MissionStatus.COMPLETED
            else -> MissionStatus.IN_PROGRESS
        }
        MissionItemState(
            definition = def,
            periodId = periodId,
            currentProgress = value,
            status = status,
            claimedAtMs = claimedAt
        )
    }
}

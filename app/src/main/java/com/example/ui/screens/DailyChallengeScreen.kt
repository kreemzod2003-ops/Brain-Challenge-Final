package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CoinCurrencyRepository
import com.example.data.GameRepository
import com.example.data.questions.QuestionBank
import com.example.model.AppLanguage
import com.example.model.DailyAnswerRecord
import com.example.model.Question
import com.example.ui.AppOverviewState
import com.example.ui.components.BrainGoldCoin
import com.example.ui.components.BrainTopBar
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.GlowActionButton
import com.example.ui.components.LanguageToggleButton
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.StatTile
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonWrong
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberContainer
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldCorrect
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.ScienceBrightBlue
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite
import java.text.SimpleDateFormat
import java.util.Locale

private const val DAILY_QUESTIONS_COUNT = 10

internal fun formatDailyChallengeDate(isoDate: String, language: AppLanguage): String {
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val date = parser.parse(isoDate) ?: return isoDate
        val locale = if (language == AppLanguage.ARABIC) {
            Locale.forLanguageTag("ar")
        } else {
            Locale.ENGLISH
        }
        val formatter = SimpleDateFormat("EEEE, d MMMM yyyy", locale)
        formatter.format(date).normalizeToLatinDigits()
    } catch (_: Exception) {
        isoDate
    }
}

private fun String.normalizeToLatinDigits(): String = buildString(length) {
    for (ch in this@normalizeToLatinDigits) {
        append(
            when (ch) {
                in '\u0660'..'\u0669' -> ('0' + (ch - '\u0660'))
                in '\u06F0'..'\u06F9' -> ('0' + (ch - '\u06F0'))
                else -> ch
            }
        )
    }
}

@Composable
fun DailyChallengeScreen(
    overview: AppOverviewState,
    onStartChallenge: () -> Unit,
    onBack: () -> Unit,
    onToggleLanguage: () -> Unit,
    todayIsoDate: String = overview.dailyChallengeProgress.dateIso.ifBlank { GameRepository.todayIsoDate() }
) {
    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current
    val progress = overview.dailyChallengeProgress
    val matchesToday = progress.dateIso == todayIsoDate
    val isCompletedToday = (matchesToday && progress.isCompleted) ||
        overview.settings.lastDailyChallengeDate == todayIsoDate
    val answeredCount = when {
        isCompletedToday -> DAILY_QUESTIONS_COUNT
        matchesToday -> progress.answeredCount.coerceIn(0, DAILY_QUESTIONS_COUNT)
        else -> 0
    }
    val correctCount = if (matchesToday) progress.correctCount.coerceIn(0, DAILY_QUESTIONS_COUNT) else 0
    val isInProgress = !isCompletedToday && answeredCount in 1 until DAILY_QUESTIONS_COUNT
    val hapticsEnabled = overview.settings.hapticsEnabled
    val timerSeconds = overview.settings.timerSeconds
    val progressFraction = (answeredCount.toFloat() / DAILY_QUESTIONS_COUNT.toFloat()).coerceIn(0f, 1f)
    val progressPercent = ((answeredCount * 100) / DAILY_QUESTIONS_COUNT).coerceIn(0, 100)

    val formattedDate = remember(todayIsoDate, language) {
        formatDailyChallengeDate(todayIsoDate, language)
    }
    val dailyQuestions = remember(todayIsoDate, matchesToday, progress.questionIds) {
        val ids = if (matchesToday && progress.questionIds.size == DAILY_QUESTIONS_COUNT) {
            progress.questionIds
        } else {
            emptyList()
        }
        val resolved = ids.mapNotNull { QuestionBank.getQuestionById(it) }
        if (resolved.size == DAILY_QUESTIONS_COUNT) {
            resolved
        } else {
            QuestionBank.selectDailyChallengeQuestions(todayIsoDate, DAILY_QUESTIONS_COUNT)
        }
    }
    val answeredItems = remember(dailyQuestions, matchesToday, progress.answers) {
        if (!matchesToday) emptyList()
        else dailyQuestions.mapNotNull { question ->
            val record = progress.answerFor(question.id)
            if (record != null) question to record else null
        }
    }

    val accentColor = when {
        isCompletedToday -> EmeraldCorrect
        isInProgress -> EmberOrange
        else -> MoltenGold
    }
    val secondaryAccent = if (isCompletedToday) EmeraldCorrect else EmberOrange
    val badgeBg = if (isCompletedToday) EmeraldContainer else EmberContainer

    val pulseTransition = rememberInfiniteTransition(label = "dailyHeroPulse")
    val haloAlpha by pulseTransition.animateFloat(
        initialValue = 0.24f,
        targetValue = 0.52f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dailyHaloAlpha"
    )

    ObsidianBackdrop(showHorizonGlow = true) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxSize()
            ) {
                BrainTopBar(
                    title = strings.dailyChallengeTitle,
                    onBack = onBack,
                    trailing = {
                        LanguageToggleButton(
                            hapticsEnabled = hapticsEnabled,
                            onToggle = onToggleLanguage,
                            testTag = "daily_language_toggle"
                        )
                    }
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    // Hero Banner Card: Emblem + Title + Date + Status + 10-Question Format
                    GlassSurfaceCard(
                        cornerRadius = 26.dp,
                        borderColor = accentColor.copy(alpha = 0.55f),
                        glowAccent = accentColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("daily_hero_card")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(92.dp)
                                    .drawBehind {
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    accentColor.copy(alpha = haloAlpha),
                                                    secondaryAccent.copy(alpha = haloAlpha * 0.35f),
                                                    Color.Transparent
                                                )
                                            ),
                                            radius = size.minDimension * 0.65f
                                        )
                                    }
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = badgeBg,
                                    border = BorderStroke(1.8.dp, accentColor.copy(alpha = 0.78f)),
                                    modifier = Modifier.size(68.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isCompletedToday) {
                                                Icons.Rounded.CheckCircle
                                            } else {
                                                Icons.Rounded.CalendarMonth
                                            },
                                            contentDescription = strings.dailyChallengeTitle,
                                            tint = accentColor,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            // Status Pill
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accentColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                                modifier = Modifier.testTag("daily_status_badge")
                            ) {
                                Text(
                                    text = when {
                                        isCompletedToday -> strings.dailyStatusCompleted
                                        isInProgress -> strings.dailyStatusInProgress
                                        else -> strings.dailyStatusAvailable
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = accentColor,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }

                            Spacer(Modifier.height(12.dp))

                            Text(
                                text = strings.dailyChallengeTitle,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = StarlightWhite,
                                textAlign = TextAlign.Center
                            )

                            Spacer(Modifier.height(6.dp))

                            Text(
                                text = strings.dailyScreenSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistSilver,
                                textAlign = TextAlign.Center
                            )

                            Spacer(Modifier.height(14.dp))

                            // Date Pill
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ElevatedSlate.copy(alpha = 0.9f),
                                border = BorderStroke(1.dp, SlateBorder),
                                modifier = Modifier
                                    .semantics(mergeDescendants = true) {}
                                    .testTag("daily_date_badge")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        tint = MoltenGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = formattedDate,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = StarlightWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            // 10-Question Format Badge
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ScienceBrightBlue.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, ScienceBrightBlue.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .semantics(mergeDescendants = true) {}
                                    .testTag("daily_format_badge")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FormatListNumbered,
                                        contentDescription = null,
                                        tint = ScienceBrightBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = strings.dailyFormatBadge(DAILY_QUESTIONS_COUNT),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = StarlightWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Quick Format Stat Tiles
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StatTile(
                            label = strings.dailyQuestionsStatLabel,
                            value = "$DAILY_QUESTIONS_COUNT",
                            accent = ScienceBrightBlue,
                            icon = Icons.Rounded.FormatListNumbered,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = strings.dailyTimePerQuestionLabel,
                            value = strings.dailySecondsShort(timerSeconds),
                            accent = EmberOrange,
                            icon = Icons.Rounded.Timer,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = strings.dailyBonusStatLabel,
                            value = "+${GameRepository.DAILY_CHALLENGE_BONUS}",
                            accent = MoltenGold,
                            icon = Icons.Rounded.Star,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    val coinsAlreadyClaimed = overview.hasClaimedDailyCoinsToday
                    GlassSurfaceCard(
                        cornerRadius = 18.dp,
                        borderColor = if (coinsAlreadyClaimed) {
                            EmeraldCorrect.copy(alpha = 0.45f)
                        } else {
                            MoltenGold.copy(alpha = 0.55f)
                        },
                        glowAccent = if (coinsAlreadyClaimed) EmeraldCorrect else MoltenGold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("daily_coin_reward_card")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            BrainGoldCoin(
                                size = 36.dp,
                                showGlow = !coinsAlreadyClaimed,
                                contentDescription = strings.coins.coinIconDesc
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "+${CoinCurrencyRepository.DAILY_CHALLENGE_COIN_REWARD} ${strings.coins.currencyName}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MoltenGold
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (coinsAlreadyClaimed) {
                                            EmeraldCorrect.copy(alpha = 0.16f)
                                        } else {
                                            MoltenGold.copy(alpha = 0.16f)
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (coinsAlreadyClaimed) {
                                                EmeraldCorrect.copy(alpha = 0.5f)
                                            } else {
                                                MoltenGold.copy(alpha = 0.45f)
                                            }
                                        )
                                    ) {
                                        Text(
                                            text = if (coinsAlreadyClaimed) {
                                                strings.coins.dailyCoinClaimedBadge
                                            } else {
                                                strings.coins.dailyCoinAvailableBadge
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (coinsAlreadyClaimed) EmeraldCorrect else MoltenGold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = strings.coins.dailyRewardSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MistSilver
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Player's Daily Challenge Progress Card
                    GlassSurfaceCard(
                        cornerRadius = 22.dp,
                        borderColor = accentColor.copy(alpha = 0.45f),
                        glowAccent = accentColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("daily_progress_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = strings.dailyProgressHeader,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = StarlightWhite
                                )
                                Text(
                                    text = "$progressPercent%",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = accentColor
                                )
                            }

                            Spacer(Modifier.height(6.dp))

                            Text(
                                text = strings.dailyProgressSummary(answeredCount, DAILY_QUESTIONS_COUNT),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = StarlightWhite,
                                modifier = Modifier.testTag("daily_progress_text")
                            )

                            Spacer(Modifier.height(12.dp))

                            // Linear progress track
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(ElevatedSlate)
                            ) {
                                if (progressFraction > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progressFraction)
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                Brush.horizontalGradient(
                                                    colors = listOf(secondaryAccent, accentColor)
                                                )
                                            )
                                    )
                                }
                            }

                            Spacer(Modifier.height(12.dp))

                            // 10-question visual slot strip reflecting saved per-question answers
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("daily_question_slots")
                            ) {
                                dailyQuestions.forEachIndexed { index, q ->
                                    val answer = if (matchesToday) progress.answerFor(q.id) else null
                                    val bg = when {
                                        answer != null && answer.isCorrect -> EmeraldCorrect.copy(alpha = 0.24f)
                                        answer != null && !answer.isCorrect -> CrimsonWrong.copy(alpha = 0.24f)
                                        isCompletedToday -> EmeraldCorrect.copy(alpha = 0.20f)
                                        else -> ElevatedSlate.copy(alpha = 0.9f)
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(26.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(bg)
                                    ) {
                                        when {
                                            answer != null && answer.isCorrect -> Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = strings.correctHud,
                                                tint = EmeraldCorrect,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            answer != null && !answer.isCorrect -> Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = strings.wrongHud,
                                                tint = CrimsonWrong,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            else -> Text(
                                                text = "${index + 1}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = if (isCompletedToday) EmeraldCorrect else MistSilver
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(12.dp))

                            Text(
                                text = when {
                                    isCompletedToday -> strings.dailyProgressCompletedNote
                                    isInProgress -> strings.dailyProgressInProgressNote(correctCount, answeredCount)
                                    else -> strings.dailyProgressPendingNote
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    isCompletedToday -> EmeraldCorrect
                                    isInProgress -> MoltenGold
                                    else -> MistSilver
                                }
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Challenge Details Card (5 Categories + Balanced Difficulty + Shared/Daily Reset)
                    GlassSurfaceCard(
                        cornerRadius = 22.dp,
                        borderColor = SlateBorder,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp)
                        ) {
                            Text(
                                text = strings.dailyRulesHeader,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = StarlightWhite
                            )
                            DailyRuleRow(
                                icon = Icons.Rounded.FormatListNumbered,
                                accent = ScienceBrightBlue,
                                text = strings.dailyCategoriesIncludedLabel
                            )
                            DailyRuleRow(
                                icon = Icons.Rounded.Tune,
                                accent = MoltenGold,
                                text = strings.dailyDifficultyMixLabel
                            )
                            DailyRuleRow(
                                icon = Icons.Rounded.Groups,
                                accent = EmeraldCorrect,
                                text = strings.dailySharedNotice
                            )
                            DailyRuleRow(
                                icon = Icons.Rounded.Schedule,
                                accent = EmberOrange,
                                text = strings.dailyRefreshNotice
                            )
                        }
                    }

                    // Saved Answers & Explanations Review Section
                    if (answeredItems.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        GlassSurfaceCard(
                            cornerRadius = 22.dp,
                            borderColor = SlateBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("daily_answer_review_card")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 16.dp)
                            ) {
                                Text(
                                    text = strings.dailyAnswerReviewTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = StarlightWhite
                                )
                                answeredItems.forEachIndexed { idx, (question, record) ->
                                    if (idx > 0) {
                                        HorizontalDivider(color = SlateBorder.copy(alpha = 0.55f))
                                    }
                                    DailyAnswerReviewRow(
                                        questionNumber = dailyQuestions.indexOf(question) + 1,
                                        question = question,
                                        record = record
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                }

                // Bottom Pinned Primary Action Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    val buttonText = when {
                        isCompletedToday -> strings.dailyCompletedTodayButton
                        isInProgress -> strings.dailyResumeButton(answeredCount + 1, DAILY_QUESTIONS_COUNT)
                        else -> strings.dailyStartButton
                    }
                    GlowActionButton(
                        text = buttonText,
                        subtitle = if (isCompletedToday) {
                            strings.dailyRefreshNotice
                        } else {
                            strings.dailyFormatBadge(DAILY_QUESTIONS_COUNT)
                        },
                        icon = if (isCompletedToday) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow,
                        enabled = !isCompletedToday,
                        hapticsEnabled = hapticsEnabled,
                        onClick = onStartChallenge,
                        testTag = "daily_challenge_start_button"
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyAnswerReviewRow(
    questionNumber: Int,
    question: Question,
    record: DailyAnswerRecord
) {
    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current
    val choices = question.localizedChoices(language)
    val selectedText = record.selectedChoiceIndex?.let { choices.getOrNull(it) } ?: strings.dailyTimedOutShort
    val correctText = choices.getOrElse(question.correctIndex) { "" }
    val statusColor = if (record.isCorrect) EmeraldCorrect else CrimsonWrong
    val statusBg = if (record.isCorrect) EmeraldContainer else CrimsonContainer

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = statusBg,
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.7f)),
                modifier = Modifier.size(26.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "$questionNumber",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = statusColor
                    )
                }
            }
            Text(
                text = "${question.category.displayName(language)} • ${question.difficultyLevel.displayName(language)}",
                style = MaterialTheme.typography.labelSmall,
                color = MistSilver,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (record.isCorrect) Icons.Rounded.CheckCircle else Icons.Rounded.Close,
                contentDescription = if (record.isCorrect) strings.correctHud else strings.wrongHud,
                tint = statusColor,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = question.localizedPrompt(language),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = StarlightWhite
        )
        Text(
            text = strings.dailyYourAnswerLabel(selectedText),
            style = MaterialTheme.typography.bodySmall,
            color = statusColor
        )
        if (!record.isCorrect && correctText.isNotBlank()) {
            Text(
                text = strings.dailyCorrectAnswerLabel(correctText),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = EmeraldCorrect
            )
        }
        Text(
            text = question.localizedExplanation(language),
            style = MaterialTheme.typography.bodySmall,
            color = MistSilver
        )
    }
}

@Composable
private fun DailyRuleRow(
    icon: ImageVector,
    accent: Color,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = accent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
            modifier = Modifier.size(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MistSilver,
            modifier = Modifier.weight(1f)
        )
    }
}

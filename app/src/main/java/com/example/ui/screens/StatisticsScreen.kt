package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DifficultyTier
import com.example.model.PlayerStatisticsBuilder
import com.example.model.PlayerStatisticsFormatter
import com.example.ui.AppOverviewState
import com.example.ui.components.AccuracyDonutChartCard
import com.example.ui.components.BestCategorySpotlightCard
import com.example.ui.components.BrainTopBar
import com.example.ui.components.CategoryAccuracyBarChartCard
import com.example.ui.components.CategoryStatBreakdownCard
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.LanguageToggleButton
import com.example.ui.components.LevelAndXpProgressCard
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.StatTile
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CyanLogic
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.RiddlesLightPurple
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite

@Composable
fun StatisticsScreen(
    overview: AppOverviewState,
    bottomPadding: PaddingValues = PaddingValues(0.dp),
    onBack: () -> Unit,
    onToggleLanguage: () -> Unit
) {
    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current
    val statsStrings = strings.playerStats
    val profile = overview.activeProfile

    // Derive fallback-safe stats if a caller/test passes default AppOverviewState without prebuilding playerStatistics.
    val stats = if (
        overview.playerStatistics.totalQuestionsAnswered == 0 &&
        overview.playerStatistics.completedRounds == 0 &&
        overview.playerStatistics.totalGoldCoinsEarned == 0L &&
        overview.playerStatistics.totalPlayTimeMs == 0L &&
        (profile != null || overview.coinWallet.lifetimeEarned > 0L || overview.roundHistory.isNotEmpty())
    ) {
        PlayerStatisticsBuilder.build(
            profileTotalCorrect = profile?.totalCorrect ?: 0,
            profileTotalWrong = profile?.totalWrong ?: 0,
            completedRounds = profile?.completedRounds ?: 0,
            highestStreak = profile?.bestStreak ?: 0,
            highestRoundScore = profile?.highestRoundScore ?: 0,
            totalScore = profile?.totalScore ?: 0,
            totalXp = profile?.xp ?: 0,
            profileLevel = profile?.level ?: 1,
            lifetimeCoinsEarned = overview.coinWallet.lifetimeEarned,
            seenQuestionCount = overview.seenQuestionCount,
            totalVaultQuestions = overview.totalQuestions,
            roundHistoryTotalDurationMs = overview.roundHistory.sumOf { it.durationMs.coerceAtLeast(0L) },
            snapshot = null
        )
    } else {
        overview.playerStatistics
    }

    val vaultProgress = if (overview.totalQuestions > 0) {
        overview.seenQuestionCount.toFloat() / overview.totalQuestions.toFloat()
    } else 0f

    val playerName = when {
        profile == null || profile.isGuest -> strings.guestDefaultName
        else -> profile.displayName
    }

    val formattedPlayTime = PlayerStatisticsFormatter.formatDuration(stats.totalPlayTimeMs, language)

    ObsidianBackdrop {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottomPadding)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxSize()
            ) {
                BrainTopBar(
                    title = strings.statisticsTitle,
                    onBack = onBack,
                    trailing = {
                        LanguageToggleButton(
                            hapticsEnabled = overview.settings.hapticsEnabled,
                            onToggle = onToggleLanguage,
                            testTag = "stats_language_toggle"
                        )
                    }
                )

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp)
                        .testTag("stats_scroll_list")
                ) {
                    // Mastery Hero Card
                    item {
                        GlassSurfaceCard(
                            cornerRadius = 22.dp,
                            borderColor = EmberOrange.copy(alpha = 0.45f),
                            glowAccent = EmberOrange,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Psychology,
                                        contentDescription = null,
                                        tint = EmberOrange,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = strings.masteryHeader(playerName),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = StarlightWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = strings.uniqueSolvedCount(
                                        overview.seenQuestionCount,
                                        overview.totalQuestions
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MistSilver
                                )
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { vaultProgress },
                                    color = MoltenGold,
                                    trackColor = SlateBorder,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50))
                                )
                            }
                        }
                    }

                    // Metrics 1, 2, 3, 4: Total Answered, Correct, Wrong, Overall Accuracy Donut Chart
                    item {
                        AccuracyDonutChartCard(stats = stats)
                    }

                    // Metrics 5, 6, 7, 8: Completed Rounds, Highest Streak, Total Coins Earned, Total Play Time
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            StatisticsIconMetricCard(
                                icon = Icons.Rounded.SportsEsports,
                                label = statsStrings.completedRoundsLabel,
                                value = "${stats.completedRounds}",
                                accent = CyanLogic,
                                testTag = "stats_completed_rounds_value",
                                modifier = Modifier.weight(1f)
                            )
                            StatisticsIconMetricCard(
                                icon = Icons.Rounded.LocalFireDepartment,
                                label = statsStrings.highestStreakLabel,
                                value = "${stats.highestStreak}x",
                                accent = EmberOrange,
                                testTag = "stats_highest_streak_value",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            StatisticsIconMetricCard(
                                icon = Icons.Rounded.MonetizationOn,
                                label = statsStrings.totalCoinsEarnedLabel,
                                value = "${stats.totalGoldCoinsEarned}",
                                accent = MoltenGold,
                                testTag = "stats_total_coins_earned_value",
                                modifier = Modifier.weight(1f)
                            )
                            StatisticsIconMetricCard(
                                icon = Icons.Rounded.Schedule,
                                label = statsStrings.totalPlayTimeLabel,
                                value = formattedPlayTime,
                                accent = RiddlesLightPurple,
                                testTag = "stats_total_play_time_value",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Metric 10: Level & Total XP Progress Bar
                    item {
                        LevelAndXpProgressCard(levelProgress = stats.levelProgress)
                    }

                    // Metric 9: Best-Performing Category Spotlight
                    item {
                        BestCategorySpotlightCard(bestCategory = stats.bestCategory)
                    }

                    // Preserved Score Summary Row
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            StatTile(
                                label = strings.highestRoundLabel,
                                value = "${stats.highestRoundScore}",
                                accent = MoltenGold,
                                modifier = Modifier.weight(1f)
                            )
                            StatTile(
                                label = strings.totalScoreLabel,
                                value = "${stats.totalScore}",
                                accent = EmberOrange,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Category Accuracy Comparison Chart
                    item {
                        CategoryAccuracyBarChartCard(categories = stats.categoryBreakdowns)
                    }

                    // Per-Category Breakdown Header
                    item {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Category,
                                contentDescription = null,
                                tint = MoltenGold,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = statsStrings.categoryBreakdownTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = StarlightWhite
                            )
                        }
                    }

                    items(
                        items = stats.categoryBreakdowns,
                        key = { "cat_${it.category.name}" }
                    ) { entry ->
                        CategoryStatBreakdownCard(entry = entry)
                    }

                    // Preserved Recent Rounds Section
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = strings.recentRoundsTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = StarlightWhite
                        )
                    }

                    if (overview.roundHistory.isEmpty()) {
                        item {
                            GlassSurfaceCard(
                                cornerRadius = 18.dp,
                                borderColor = SlateBorder,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoGraph,
                                        contentDescription = null,
                                        tint = MistSilver,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = strings.noRoundsYetTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = StarlightWhite
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = strings.noRoundsYetBody,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MistSilver
                                    )
                                }
                            }
                        }
                    } else {
                        items(overview.roundHistory, key = { it.id }) { item ->
                            val tier = DifficultyTier.forRound(item.roundNumber)
                            GlassSurfaceCard(
                                cornerRadius = 16.dp,
                                borderColor = SlateBorder,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.roundHistoryTitle(
                                                item.roundNumber,
                                                tier.title(language)
                                            ),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = StarlightWhite
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = strings.roundHistoryMeta(
                                                item.correctCount,
                                                item.wrongCount,
                                                item.maxStreak
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MistSilver
                                        )
                                    }
                                    Text(
                                        text = strings.pointsSuffix(item.score),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MoltenGold
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatisticsIconMetricCard(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    GlassSurfaceCard(
        cornerRadius = 18.dp,
        borderColor = accent.copy(alpha = 0.35f),
        glowAccent = accent,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MistSilver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = StarlightWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}

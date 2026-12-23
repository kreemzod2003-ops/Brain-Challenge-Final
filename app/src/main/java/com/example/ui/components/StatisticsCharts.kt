package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CategoryStatEntry
import com.example.model.LevelProgress
import com.example.model.PlayerStatisticsOverview
import com.example.model.QuestionCategory
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CrimsonWrong
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.EmeraldCorrect
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KnowledgePurple
import com.example.ui.theme.LogicRedOrange
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.RiddlesLightPurple
import com.example.ui.theme.RoseObservation
import com.example.ui.theme.ScienceBrightBlue
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite

fun categoryAccentColor(category: QuestionCategory): Color = when (category) {
    QuestionCategory.PUZZLES -> RiddlesLightPurple
    QuestionCategory.LOGIC -> LogicRedOrange
    QuestionCategory.MATHEMATICS -> MoltenGold
    QuestionCategory.SCIENCE -> ScienceBrightBlue
    QuestionCategory.GENERAL_KNOWLEDGE -> KnowledgePurple
    QuestionCategory.OBSERVATION -> RoseObservation
    QuestionCategory.TRICKY -> EmberOrange
}

fun categoryIconVector(category: QuestionCategory): ImageVector = when (category) {
    QuestionCategory.PUZZLES -> Icons.Rounded.Extension
    QuestionCategory.LOGIC -> Icons.Rounded.Psychology
    QuestionCategory.MATHEMATICS -> Icons.Rounded.Calculate
    QuestionCategory.SCIENCE -> Icons.Rounded.Science
    QuestionCategory.GENERAL_KNOWLEDGE -> Icons.Rounded.Public
    QuestionCategory.OBSERVATION -> Icons.Rounded.Visibility
    QuestionCategory.TRICKY -> Icons.Rounded.Lightbulb
}

@Composable
fun AccuracyDonutChartCard(
    stats: PlayerStatisticsOverview,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current.playerStats
    val animatedCorrectFraction by animateFloatAsState(
        targetValue = stats.overallAccuracyFraction,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "accuracy_donut_correct"
    )
    val animatedWrongFraction by animateFloatAsState(
        targetValue = if (stats.totalQuestionsAnswered > 0) {
            (1f - stats.overallAccuracyFraction).coerceIn(0f, 1f)
        } else 0f,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "accuracy_donut_wrong"
    )

    GlassSurfaceCard(
        cornerRadius = 22.dp,
        borderColor = EmeraldCorrect.copy(alpha = 0.35f),
        glowAccent = EmeraldCorrect,
        modifier = modifier
            .fillMaxWidth()
            .testTag("stats_accuracy_donut_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TrendingUp,
                        contentDescription = null,
                        tint = EmeraldCorrect,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = strings.overviewSectionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = StarlightWhite
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ScienceBrightBlue.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ScienceBrightBlue.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = strings.liveSyncBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = ScienceBrightBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(132.dp)
                ) {
                    Canvas(modifier = Modifier.size(132.dp)) {
                        val strokeWidth = 14.dp.toPx()
                        val diameter = size.minDimension - strokeWidth
                        val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                        val arcSize = Size(diameter, diameter)

                        drawArc(
                            color = SlateBorder.copy(alpha = 0.65f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )

                        if (stats.totalQuestionsAnswered > 0) {
                            val correctSweep = animatedCorrectFraction * 360f
                            val wrongSweep = animatedWrongFraction * 360f
                            if (wrongSweep > 0.5f) {
                                drawArc(
                                    color = CrimsonWrong,
                                    startAngle = -90f + correctSweep,
                                    sweepAngle = wrongSweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                )
                            }
                            if (correctSweep > 0.5f) {
                                drawArc(
                                    color = EmeraldCorrect,
                                    startAngle = -90f,
                                    sweepAngle = correctSweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                            }
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${stats.overallAccuracyPercent}%",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = StarlightWhite,
                            modifier = Modifier.testTag("stats_overall_accuracy_value")
                        )
                        Text(
                            text = strings.overallAccuracyLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MistSilver,
                            maxLines = 1
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    CompactLegendMetricRow(
                        label = strings.totalAnsweredLabel,
                        value = "${stats.totalQuestionsAnswered}",
                        accent = ScienceBrightBlue,
                        testTag = "stats_total_answered_value"
                    )
                    CompactLegendMetricRow(
                        label = strings.totalCorrectLabel,
                        value = "${stats.totalCorrect}",
                        accent = EmeraldCorrect,
                        testTag = "stats_total_correct_value"
                    )
                    CompactLegendMetricRow(
                        label = strings.totalWrongLabel,
                        value = "${stats.totalWrong}",
                        accent = CrimsonWrong,
                        testTag = "stats_total_wrong_value"
                    )
                }
            }

            Text(
                text = strings.accuracyRingHint,
                style = MaterialTheme.typography.bodySmall,
                color = MistSilver
            )
        }
    }
}

@Composable
private fun CompactLegendMetricRow(
    label: String,
    value: String,
    accent: Color,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ElevatedSlate.copy(alpha = 0.72f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MistSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = accent,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
fun LevelAndXpProgressCard(
    levelProgress: LevelProgress,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current.playerStats
    val animatedProgress by animateFloatAsState(
        targetValue = levelProgress.progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "stats_xp_progress"
    )

    GlassSurfaceCard(
        cornerRadius = 20.dp,
        borderColor = MoltenGold.copy(alpha = 0.42f),
        glowAccent = MoltenGold,
        modifier = modifier
            .fillMaxWidth()
            .testTag("stats_level_xp_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(MoltenGold.copy(alpha = 0.30f), EmberOrange.copy(alpha = 0.25f))
                                )
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MoltenGold,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = strings.levelAndXpTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = StarlightWhite
                        )
                        Text(
                            text = strings.totalXpLabel(levelProgress.totalXp),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = MoltenGold,
                            modifier = Modifier.testTag("stats_total_xp_value")
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MoltenGold.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = strings.levelBadge(levelProgress.level),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MoltenGold,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("stats_level_value")
                    )
                }
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                color = MoltenGold,
                trackColor = SlateBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
            )

            Text(
                text = strings.xpToNextLevelLabel(
                    levelProgress.xpIntoCurrentLevel,
                    levelProgress.xpNeededForNextLevel
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MistSilver
            )
        }
    }
}

@Composable
fun BestCategorySpotlightCard(
    bestCategory: CategoryStatEntry?,
    modifier: Modifier = Modifier
) {
    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current.playerStats
    val accent = bestCategory?.let { categoryAccentColor(it.category) } ?: MistSilver
    val icon = bestCategory?.let { categoryIconVector(it.category) } ?: Icons.Rounded.EmojiEvents

    GlassSurfaceCard(
        cornerRadius = 20.dp,
        borderColor = accent.copy(alpha = 0.45f),
        glowAccent = if (bestCategory != null) accent else null,
        modifier = modifier
            .fillMaxWidth()
            .testTag("stats_best_category_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accent.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(28.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = MoltenGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = strings.bestCategoryTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MoltenGold
                    )
                }
                if (bestCategory != null) {
                    Text(
                        text = bestCategory.category.displayName(language),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = StarlightWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("stats_best_category_name")
                    )
                    Text(
                        text = strings.bestCategoryMeta(bestCategory.correctCount, bestCategory.totalAnswered),
                        style = MaterialTheme.typography.bodySmall,
                        color = MistSilver
                    )
                } else {
                    Text(
                        text = strings.bestCategoryEmptyTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite
                    )
                    Text(
                        text = strings.bestCategoryEmptyBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MistSilver
                    )
                }
            }
            if (bestCategory != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "${bestCategory.accuracyPercent}%",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun CategoryAccuracyBarChartCard(
    categories: List<CategoryStatEntry>,
    modifier: Modifier = Modifier
) {
    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current.playerStats

    GlassSurfaceCard(
        cornerRadius = 20.dp,
        borderColor = SlateBorder,
        modifier = modifier
            .fillMaxWidth()
            .testTag("stats_category_bar_chart_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.BarChart,
                    contentDescription = null,
                    tint = ScienceBrightBlue,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = strings.categoryChartTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = StarlightWhite
                )
            }

            categories.forEach { entry ->
                val accent = categoryAccentColor(entry.category)
                val animatedFill by animateFloatAsState(
                    targetValue = entry.accuracyFraction,
                    animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                    label = "bar_${entry.category.name}"
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = entry.category.displayName(language),
                            style = MaterialTheme.typography.bodySmall,
                            color = StarlightWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (entry.totalAnswered > 0) "${entry.accuracyPercent}%" else "—",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (entry.totalAnswered > 0) accent else MistSilver
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(SlateBorder.copy(alpha = 0.7f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction = animatedFill)
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(accent.copy(alpha = 0.72f), accent)
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryStatBreakdownCard(
    entry: CategoryStatEntry,
    modifier: Modifier = Modifier
) {
    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current.playerStats
    val accent = categoryAccentColor(entry.category)
    val icon = categoryIconVector(entry.category)
    val animatedFill by animateFloatAsState(
        targetValue = entry.accuracyFraction,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "cat_progress_${entry.category.name}"
    )

    GlassSurfaceCard(
        cornerRadius = 18.dp,
        borderColor = if (entry.totalAnswered > 0) accent.copy(alpha = 0.35f) else SlateBorder,
        modifier = modifier
            .fillMaxWidth()
            .testTag("stats_category_card_${entry.category.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.16f))
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = entry.category.displayName(language),
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.category.displayName(language),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = StarlightWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (entry.totalAnswered > 0) {
                            "${strings.categoryCorrectShort(entry.correctCount)} • ${strings.categoryWrongShort(entry.wrongCount)} • ${strings.categoryTotalShort(entry.totalAnswered)}"
                        } else {
                            strings.noCategoryDataYet
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MistSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (entry.totalAnswered > 0) accent.copy(alpha = 0.16f) else ElevatedSlate,
                    border = BorderStroke(
                        1.dp,
                        if (entry.totalAnswered > 0) accent.copy(alpha = 0.45f) else SlateBorder
                    )
                ) {
                    Text(
                        text = "${entry.accuracyPercent}%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (entry.totalAnswered > 0) accent else MistSilver,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            LinearProgressIndicator(
                progress = { animatedFill },
                color = accent,
                trackColor = SlateBorder.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
            )
        }
    }
}

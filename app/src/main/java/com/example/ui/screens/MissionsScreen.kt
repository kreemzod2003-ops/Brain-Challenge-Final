package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.MissionItemState
import com.example.model.MissionMetricType
import com.example.model.MissionPeriodType
import com.example.model.MissionPeriods
import com.example.model.MissionStatus
import com.example.ui.AppOverviewState
import com.example.ui.MissionClaimCelebration
import com.example.ui.components.BrainGoldCoin
import com.example.ui.components.BrainTopBar
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.GoldCoinBalancePill
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberContainer
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldCorrect
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RiddlesLightPurple
import com.example.ui.theme.ScienceBrightBlue
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite
import kotlinx.coroutines.delay

@Composable
fun MissionsScreen(
    overview: AppOverviewState,
    celebration: MissionClaimCelebration? = null,
    onClaimMission: (periodId: String, missionId: String) -> Unit,
    onConsumeCelebration: () -> Unit = {},
    onBack: () -> Unit,
    onToggleLanguage: () -> Unit = {}
) {
    BackHandler { onBack() }

    val language = LocalAppLanguage.current
    val strings = LocalAppStrings.current
    val missionStrings = strings.missions
    val missionsOverview = overview.missionsOverview

    var selectedTab by remember { mutableStateOf(MissionPeriodType.DAILY) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    LaunchedEffect(celebration?.eventId) {
        if (celebration != null) {
            delay(3200L)
            onConsumeCelebration()
        }
    }

    val activeMissions = if (selectedTab == MissionPeriodType.DAILY) {
        missionsOverview.dailyMissions
    } else {
        missionsOverview.weeklyMissions
    }
    val completedCount = if (selectedTab == MissionPeriodType.DAILY) {
        missionsOverview.dailyCompletedCount
    } else {
        missionsOverview.weeklyCompletedCount
    }
    val claimedCount = if (selectedTab == MissionPeriodType.DAILY) {
        missionsOverview.dailyClaimedCount
    } else {
        missionsOverview.weeklyClaimedCount
    }
    val resetMillis = if (selectedTab == MissionPeriodType.DAILY) {
        MissionPeriods.millisUntilNextDailyReset(nowMillis)
    } else {
        MissionPeriods.millisUntilNextWeeklyReset(nowMillis)
    }
    val allClaimed = activeMissions.isNotEmpty() && claimedCount == activeMissions.size

    ObsidianBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize()
            ) {
                BrainTopBar(
                    title = missionStrings.screenTitle,
                    onBack = onBack,
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            GoldCoinBalancePill(
                                wallet = overview.coinWallet,
                                testTag = "missions_coin_balance_pill"
                            )
                            IconButton(
                                onClick = onToggleLanguage,
                                modifier = Modifier.testTag("missions_language_toggle")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = strings.switchLanguageDesc,
                                    tint = StarlightWhite,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    MissionsSegmentedTabs(
                        selectedTab = selectedTab,
                        dailyReadyCount = missionsOverview.dailyReadyCount,
                        weeklyReadyCount = missionsOverview.weeklyReadyCount,
                        dailyLabel = missionStrings.tabDaily,
                        weeklyLabel = missionStrings.tabWeekly,
                        onSelect = { selectedTab = it }
                    )
                }

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .testTag("missions_list")
                ) {

                    // Summary Header Card with Reset Timer
                    item(key = "missions_summary") {
                        MissionsSummaryCard(
                            title = if (selectedTab == MissionPeriodType.DAILY) {
                                missionStrings.dailyHeaderTitle
                            } else {
                                missionStrings.weeklyHeaderTitle
                            },
                            subtitle = missionStrings.completedCountLabel(completedCount, activeMissions.size),
                            resetText = MissionPeriods.formatRemainingTime(resetMillis, language),
                            completedCount = completedCount,
                            totalCount = activeMissions.size,
                            accentColor = if (selectedTab == MissionPeriodType.DAILY) MoltenGold else ScienceBrightBlue
                        )
                    }

                    if (allClaimed) {
                        item(key = "missions_all_claimed") {
                            GlassSurfaceCard(
                                cornerRadius = 18.dp,
                                borderColor = EmeraldCorrect.copy(alpha = 0.6f),
                                glowAccent = EmeraldCorrect,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = EmeraldContainer,
                                        border = BorderStroke(1.dp, EmeraldCorrect),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = EmeraldCorrect,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = missionStrings.allClaimedTitle,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = EmeraldCorrect
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = missionStrings.allClaimedBody,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MistSilver
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Individual Mission Cards
                    items(
                        items = activeMissions,
                        key = { "${it.periodId}__${it.definition.id}" }
                    ) { itemState ->
                        MissionCard(
                            itemState = itemState,
                            language = language,
                            onClaim = {
                                onClaimMission(itemState.periodId, itemState.definition.id)
                            }
                        )
                    }

                    // Coin Separation Note
                    item(key = "missions_note") {
                        Text(
                            text = missionStrings.coinsEarnedHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MistSilver.copy(alpha = 0.8f),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Animated Claim Toast Banner
            AnimatedVisibility(
                visible = celebration != null,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 68.dp, start = 16.dp, end = 16.dp)
            ) {
                celebration?.let { event ->
                    val title = if (language == AppLanguage.ARABIC) event.titleAr else event.titleEn
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ElevatedSlate,
                        border = BorderStroke(1.5.dp, MoltenGold),
                        shadowElevation = 10.dp,
                        modifier = Modifier.testTag("mission_claim_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            BrainGoldCoin(size = 24.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = missionStrings.claimedToast(title, event.coinsAwarded),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = StarlightWhite
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MissionsSegmentedTabs(
    selectedTab: MissionPeriodType,
    dailyReadyCount: Int,
    weeklyReadyCount: Int,
    dailyLabel: String,
    weeklyLabel: String,
    onSelect: (MissionPeriodType) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MidnightSurface,
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            MissionTabPill(
                label = dailyLabel,
                readyCount = dailyReadyCount,
                selected = selectedTab == MissionPeriodType.DAILY,
                accentColor = MoltenGold,
                testTag = "missions_tab_daily",
                onClick = { onSelect(MissionPeriodType.DAILY) },
                modifier = Modifier.weight(1f)
            )
            MissionTabPill(
                label = weeklyLabel,
                readyCount = weeklyReadyCount,
                selected = selectedTab == MissionPeriodType.WEEKLY,
                accentColor = ScienceBrightBlue,
                testTag = "missions_tab_weekly",
                onClick = { onSelect(MissionPeriodType.WEEKLY) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MissionTabPill(
    label: String,
    readyCount: Int,
    selected: Boolean,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentColor.copy(alpha = 0.2f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, accentColor.copy(alpha = 0.7f)) else null,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (selected) accentColor else MistSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (readyCount > 0) {
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = accentColor,
                    modifier = Modifier.size(20.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = readyCount.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = ObsidianVoid
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MissionsSummaryCard(
    title: String,
    subtitle: String,
    resetText: String,
    completedCount: Int,
    totalCount: Int,
    accentColor: Color
) {
    val targetFraction = if (totalCount <= 0) 0f else (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "missions_summary_progress"
    )
    GlassSurfaceCard(
        cornerRadius = 20.dp,
        borderColor = accentColor.copy(alpha = 0.5f),
        glowAccent = accentColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = StarlightWhite
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MistSilver
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ElevatedSlate,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = resetText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = accentColor,
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { animatedFraction },
                color = accentColor,
                trackColor = SlateBorder.copy(alpha = 0.5f),
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
            )
        }
    }
}

@Composable
private fun MissionCard(
    itemState: MissionItemState,
    language: AppLanguage,
    onClaim: () -> Unit
) {
    val strings = LocalAppStrings.current.missions
    val def = itemState.definition
    val isCompleted = itemState.status == MissionStatus.COMPLETED
    val isClaimed = itemState.status == MissionStatus.CLAIMED
    val accentColor = when {
        isClaimed -> EmeraldCorrect
        isCompleted -> MoltenGold
        else -> metricAccentColor(def.metricType)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = itemState.progressFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "mission_progress_${def.id}"
    )

    GlassSurfaceCard(
        cornerRadius = 18.dp,
        borderColor = when {
            isClaimed -> EmeraldCorrect.copy(alpha = 0.5f)
            isCompleted -> MoltenGold.copy(alpha = 0.85f)
            else -> SlateBorder
        },
        glowAccent = if (isCompleted) MoltenGold else if (isClaimed) EmeraldCorrect else null,
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = false) {}
            .testTag("mission_card_${def.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isClaimed) Icons.Rounded.CheckCircle else metricIcon(def.metricType),
                            contentDescription = def.localizedTitle(language),
                            tint = accentColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = def.localizedTitle(language),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = StarlightWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = def.localizedDescription(language),
                        style = MaterialTheme.typography.bodySmall,
                        color = MistSilver,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                // Reward Coin Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = EmberContainer,
                    border = BorderStroke(1.dp, MoltenGold.copy(alpha = 0.5f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        BrainGoldCoin(size = 14.dp)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "+${def.rewardCoins}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = MoltenGold
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.progressLabel(itemState.clampedProgress, def.target),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = if (isClaimed) EmeraldCorrect else if (isCompleted) MoltenGold else StarlightWhite,
                            modifier = Modifier.testTag("mission_progress_${def.id}")
                        )
                        Text(
                            text = "${(itemState.progressFraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = MistSilver
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(SlateBorder.copy(alpha = 0.45f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedProgress)
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(accentColor.copy(alpha = 0.8f), accentColor)
                                    )
                                )
                        )
                    }
                }

                when (itemState.status) {
                    MissionStatus.COMPLETED -> {
                        Button(
                            onClick = onClaim,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MoltenGold,
                                contentColor = ObsidianVoid
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("mission_claim_btn_${def.id}")
                        ) {
                            Text(
                                text = strings.claimButton(def.rewardCoins),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                maxLines = 1
                            )
                        }
                    }
                    MissionStatus.CLAIMED -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldContainer,
                            border = BorderStroke(1.dp, EmeraldCorrect.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("mission_claimed_badge_${def.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = strings.claimedButton,
                                    tint = EmeraldCorrect,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = strings.claimedButton,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = EmeraldCorrect,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    MissionStatus.IN_PROGRESS -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ElevatedSlate,
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = strings.inProgressButton,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MistSilver,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun metricIcon(metric: MissionMetricType): ImageVector = when (metric) {
    MissionMetricType.CORRECT_ANSWERS -> Icons.Rounded.TaskAlt
    MissionMetricType.COMPLETE_ROUNDS -> Icons.Rounded.Flag
    MissionMetricType.BEST_STREAK -> Icons.Rounded.LocalFireDepartment
    MissionMetricType.DAILY_CHALLENGE -> Icons.Rounded.CalendarMonth
    MissionMetricType.DISTINCT_CATEGORIES -> Icons.Rounded.Category
}

private fun metricAccentColor(metric: MissionMetricType): Color = when (metric) {
    MissionMetricType.CORRECT_ANSWERS -> EmeraldCorrect
    MissionMetricType.COMPLETE_ROUNDS -> ScienceBrightBlue
    MissionMetricType.BEST_STREAK -> EmberOrange
    MissionMetricType.DAILY_CHALLENGE -> MoltenGold
    MissionMetricType.DISTINCT_CATEGORIES -> RiddlesLightPurple
}

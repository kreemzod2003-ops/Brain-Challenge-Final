package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DailyLoginStreakState
import com.example.model.StreakDaySlot
import com.example.model.StreakDayStatus
import com.example.ui.StreakClaimCelebration
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CyanLogic
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberContainer
import com.example.ui.theme.EmberGlow
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.EmeraldCorrect
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 7-day consecutive Daily Login Streak reward calendar card.
 * Displays strictly Days 1-6 (+1..+6) in a balanced 3x2 grid and Day 7 (+15) as a grand reward banner,
 * with glowing pulse, spring bounce, sparkle burst ring, and floating reward banner animations on claim.
 */
@Composable
fun DailyStreakCalendarCard(
    streakState: DailyLoginStreakState,
    onClaimClick: () -> Unit,
    modifier: Modifier = Modifier,
    celebration: StreakClaimCelebration? = null,
    onConsumeCelebration: () -> Unit = {},
    testTag: String = "profile_streak_card"
) {
    val strings = LocalAppStrings.current
    val streakStrings = strings.coins.streak
    val gameSound = LocalGameSound.current
    val gameHaptics = LocalGameHaptics.current

    val infiniteTransition = rememberInfiniteTransition(label = "streakPulse")
    val availablePulse by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "availableGlow"
    )
    val flameScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = if (streakState.currentStreak > 0 || streakState.canClaimToday) 1.12f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flameScale"
    )

    val burstProgress = remember { Animatable(0f) }
    val slotBounce = remember { Animatable(1f) }
    val celebratedDay = celebration?.streakDay

    LaunchedEffect(celebration?.eventId) {
        if (celebration != null) {
            burstProgress.snapTo(0f)
            slotBounce.snapTo(0.84f)
            launch {
                slotBounce.animateTo(
                    targetValue = 1.0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            launch {
                burstProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing)
                )
            }
            delay(2200L)
            onConsumeCelebration()
        } else {
            burstProgress.snapTo(0f)
            slotBounce.snapTo(1f)
        }
    }

    val firstSix = streakState.days.take(6)
    val grandDay = streakState.days.getOrNull(6)

    Box(modifier = modifier.fillMaxWidth()) {
        GlassSurfaceCard(
            cornerRadius = 22.dp,
            borderColor = if (streakState.canClaimToday) {
                MoltenGold.copy(alpha = 0.45f + availablePulse * 0.4f)
            } else {
                SlateBorder.copy(alpha = 0.85f)
            },
            glowAccent = if (streakState.canClaimToday || streakState.currentStreak > 0) EmberOrange else null,
            testTag = testTag,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                // Celebratory expanding golden ring & sparkle burst overlay
                if (burstProgress.value > 0f && burstProgress.value < 1f) {
                    val progress = burstProgress.value
                    Canvas(
                        modifier = Modifier
                            .matchParentSize()
                            .testTag("streak_celebration_burst")
                    ) {
                        val center = Offset(size.width / 2f, size.height * 0.48f)
                        val maxRadius = size.minDimension * 0.85f
                        val alpha = (1f - progress).coerceIn(0f, 1f)
                        drawCircle(
                            color = MoltenGold.copy(alpha = alpha * 0.55f),
                            radius = maxRadius * progress,
                            center = center,
                            style = Stroke(width = (10f * (1f - progress) + 2f))
                        )
                        val sparkCount = 12
                        for (i in 0 until sparkCount) {
                            val angle = (i * (360.0 / sparkCount)) * PI / 180.0
                            val r = maxRadius * (0.28f + 0.72f * progress)
                            val sx = center.x + (cos(angle) * r).toFloat()
                            val sy = center.y + (sin(angle) * r).toFloat()
                            drawCircle(
                                color = if (i % 2 == 0) MoltenGold.copy(alpha = alpha) else EmberGlow.copy(alpha = alpha),
                                radius = 7f * (1f - progress * 0.55f),
                                center = Offset(sx, sy)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    // Header row: flame + title + current & best streak badge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = EmberContainer.copy(alpha = 0.85f),
                            border = BorderStroke(1.2.dp, EmberOrange.copy(alpha = 0.85f)),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = if (streakState.currentStreak > 0 || streakState.canClaimToday) MoltenGold else MistSilver,
                                    modifier = Modifier
                                        .size(25.dp)
                                        .graphicsLayer {
                                            scaleX = flameScale
                                            scaleY = flameScale
                                        }
                                )
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = streakStrings.cardTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = StarlightWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = streakStrings.calendarSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MistSilver,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        Column(horizontalAlignment = Alignment.End) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (streakState.currentStreak > 0) {
                                    EmberOrange.copy(alpha = 0.18f)
                                } else {
                                    ElevatedSlate
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (streakState.currentStreak > 0) EmberOrange.copy(alpha = 0.72f) else SlateBorder
                                ),
                                modifier = Modifier
                                    .semantics(mergeDescendants = true) {}
                                    .testTag("profile_streak_count")
                            ) {
                                Text(
                                    text = streakStrings.streakCountLabel(streakState.currentStreak),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (streakState.currentStreak > 0) MoltenGold else StarlightWhite,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            if (streakState.longestStreak > 0) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = streakStrings.longestStreakLabel(streakState.longestStreak),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = CyanLogic,
                                    maxLines = 1,
                                    modifier = Modifier.testTag("profile_longest_streak")
                                )
                            }
                        }
                    }

                    // Missed-day reset banner
                    if (streakState.wasResetDueToMissedDay) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmberContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, EmberOrange.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("streak_reset_notice")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = EmberGlow,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = streakStrings.resetNotice,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StarlightWhite,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Days 1-3 row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        firstSix.take(3).forEach { slot ->
                            StreakDayCell(
                                slot = slot,
                                availablePulse = availablePulse,
                                bounceScale = if (celebratedDay == slot.dayNumber) slotBounce.value else 1f,
                                onClick = {
                                    if (slot.status == StreakDayStatus.AVAILABLE) {
                                        gameSound.playTap()
                                        gameHaptics.vibrateButtonClick()
                                        onClaimClick()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Days 4-6 row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        firstSix.drop(3).take(3).forEach { slot ->
                            StreakDayCell(
                                slot = slot,
                                availablePulse = availablePulse,
                                bounceScale = if (celebratedDay == slot.dayNumber) slotBounce.value else 1f,
                                onClick = {
                                    if (slot.status == StreakDayStatus.AVAILABLE) {
                                        gameSound.playTap()
                                        gameHaptics.vibrateButtonClick()
                                        onClaimClick()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Featured Day 7 Grand Reward slot (+15 gold coins)
                    if (grandDay != null) {
                        Spacer(Modifier.height(10.dp))
                        StreakGrandDayBanner(
                            slot = grandDay,
                            availablePulse = availablePulse,
                            bounceScale = if (celebratedDay == grandDay.dayNumber) slotBounce.value else 1f,
                            onClick = {
                                if (grandDay.status == StreakDayStatus.AVAILABLE) {
                                    gameSound.playTap()
                                    gameHaptics.vibrateButtonClick()
                                    onClaimClick()
                                }
                            }
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    // Claim action button OR Claimed Today pill
                    if (streakState.canClaimToday) {
                        Button(
                            onClick = {
                                gameSound.playTap()
                                gameHaptics.vibrateButtonClick()
                                onClaimClick()
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MoltenGold,
                                contentColor = MidnightNavy
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("streak_claim_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = streakStrings.claimButtonLabel(streakState.nextRewardCoins),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = EmeraldCorrect.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, EmeraldCorrect.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("streak_claimed_today_badge")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldCorrect,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = streakStrings.claimedTodayBadge,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = EmeraldCorrect,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Animated floating reward celebration pill
        AnimatedVisibility(
            visible = celebration != null,
            enter = fadeIn(tween(220)) +
                scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) +
                slideInVertically { it / 2 },
            exit = fadeOut(tween(320)) + scaleOut(tween(280)) + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
        ) {
            if (celebration != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MidnightSurface,
                    border = BorderStroke(1.5.dp, MoltenGold),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .semantics(mergeDescendants = true) {}
                        .testTag("streak_celebration_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        EmberContainer.copy(alpha = 0.92f),
                                        MidnightSurface,
                                        EmberContainer.copy(alpha = 0.92f)
                                    )
                                )
                            )
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        BrainGoldCoin(size = 24.dp, showGlow = true, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = streakStrings.celebrationBanner(celebration.coinsAwarded),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = MoltenGold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakDayCell(
    slot: StreakDaySlot,
    availablePulse: Float,
    bounceScale: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val streakStrings = LocalAppStrings.current.coins.streak
    val isAvailable = slot.status == StreakDayStatus.AVAILABLE
    val isClaimed = slot.status == StreakDayStatus.CLAIMED

    val borderBrush = when (slot.status) {
        StreakDayStatus.CLAIMED -> Brush.linearGradient(
            listOf(EmeraldCorrect.copy(alpha = 0.8f), EmeraldCorrect.copy(alpha = 0.45f))
        )
        StreakDayStatus.AVAILABLE -> Brush.linearGradient(
            listOf(
                MoltenGold.copy(alpha = 0.65f + availablePulse * 0.35f),
                EmberOrange.copy(alpha = 0.6f + availablePulse * 0.35f)
            )
        )
        StreakDayStatus.UPCOMING -> Brush.linearGradient(
            listOf(SlateBorder.copy(alpha = 0.75f), SlateBorder.copy(alpha = 0.45f))
        )
    }

    val containerBrush = when (slot.status) {
        StreakDayStatus.CLAIMED -> Brush.verticalGradient(
            listOf(EmeraldCorrect.copy(alpha = 0.16f), MidnightSurface.copy(alpha = 0.9f))
        )
        StreakDayStatus.AVAILABLE -> Brush.verticalGradient(
            listOf(EmberContainer.copy(alpha = 0.92f), MidnightNavy.copy(alpha = 0.94f))
        )
        StreakDayStatus.UPCOMING -> Brush.verticalGradient(
            listOf(ElevatedSlate.copy(alpha = 0.55f), MidnightSurface.copy(alpha = 0.72f))
        )
    }

    val statusDesc = when (slot.status) {
        StreakDayStatus.CLAIMED -> streakStrings.claimedTodayBadge
        StreakDayStatus.AVAILABLE -> streakStrings.claimButtonLabel(slot.rewardCoins)
        StreakDayStatus.UPCOMING -> ""
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = bounceScale
                scaleY = bounceScale
            }
            .clip(RoundedCornerShape(14.dp))
            .background(containerBrush)
            .border(
                width = if (isAvailable) 1.6.dp else 1.dp,
                brush = borderBrush,
                shape = RoundedCornerShape(14.dp)
            )
            .then(
                if (isAvailable) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .semantics(mergeDescendants = true) {
                contentDescription = streakStrings.dayRewardAccessibility(
                    slot.dayNumber,
                    slot.rewardCoins,
                    statusDesc
                )
            }
            .testTag("streak_day_${slot.dayNumber}")
            .padding(horizontal = 6.dp, vertical = 10.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = streakStrings.dayLabel(slot.dayNumber),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = when {
                        isAvailable -> MoltenGold
                        isClaimed -> EmeraldCorrect
                        else -> MistSilver
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                if (isClaimed) {
                    Spacer(Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldCorrect,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            BrainGoldCoin(
                size = 30.dp,
                showGlow = isAvailable,
                contentDescription = null,
                modifier = Modifier.graphicsLayer {
                    alpha = if (slot.status == StreakDayStatus.UPCOMING) 0.72f else 1f
                }
            )

            Spacer(Modifier.height(5.dp))

            Text(
                text = "+${slot.rewardCoins}",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = when {
                    isAvailable -> MoltenGold
                    isClaimed -> StarlightWhite
                    else -> StarlightWhite.copy(alpha = 0.85f)
                },
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StreakGrandDayBanner(
    slot: StreakDaySlot,
    availablePulse: Float,
    bounceScale: Float,
    onClick: () -> Unit
) {
    val streakStrings = LocalAppStrings.current.coins.streak
    val isAvailable = slot.status == StreakDayStatus.AVAILABLE
    val isClaimed = slot.status == StreakDayStatus.CLAIMED

    val borderBrush = Brush.horizontalGradient(
        colors = when (slot.status) {
            StreakDayStatus.CLAIMED -> listOf(EmeraldCorrect, EmeraldCorrect.copy(alpha = 0.65f))
            StreakDayStatus.AVAILABLE -> listOf(
                MoltenGold,
                StarlightWhite.copy(alpha = 0.6f + availablePulse * 0.35f),
                EmberOrange,
                MoltenGold
            )
            StreakDayStatus.UPCOMING -> listOf(
                MoltenGold.copy(alpha = 0.52f),
                EmberOrange.copy(alpha = 0.35f),
                MoltenGold.copy(alpha = 0.52f)
            )
        }
    )

    val bgBrush = Brush.horizontalGradient(
        colors = when (slot.status) {
            StreakDayStatus.CLAIMED -> listOf(
                EmeraldCorrect.copy(alpha = 0.18f),
                MidnightSurface.copy(alpha = 0.92f),
                EmeraldCorrect.copy(alpha = 0.14f)
            )
            StreakDayStatus.AVAILABLE -> listOf(
                EmberContainer.copy(alpha = 0.95f),
                MoltenGold.copy(alpha = 0.22f),
                EmberContainer.copy(alpha = 0.95f)
            )
            StreakDayStatus.UPCOMING -> listOf(
                EmberContainer.copy(alpha = 0.45f),
                MidnightNavy.copy(alpha = 0.9f),
                EmberContainer.copy(alpha = 0.45f)
            )
        }
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = bounceScale
                scaleY = bounceScale
            }
            .clip(RoundedCornerShape(16.dp))
            .background(bgBrush)
            .border(
                width = if (isAvailable) 1.8.dp else 1.2.dp,
                brush = borderBrush,
                shape = RoundedCornerShape(16.dp)
            )
            .then(if (isAvailable) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("streak_day_${slot.dayNumber}")
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            BrainGoldCoin(
                size = 42.dp,
                showGlow = !isClaimed,
                contentDescription = null
            )

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isClaimed) Icons.Rounded.CheckCircle else Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = if (isClaimed) EmeraldCorrect else MoltenGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = streakStrings.dayLabel(slot.dayNumber),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isClaimed) EmeraldCorrect else StarlightWhite,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = streakStrings.grandPrizeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isClaimed) EmeraldCorrect.copy(alpha = 0.9f) else MoltenGold.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isClaimed) EmeraldCorrect.copy(alpha = 0.18f) else MoltenGold.copy(alpha = 0.18f),
                border = BorderStroke(
                    1.dp,
                    if (isClaimed) EmeraldCorrect.copy(alpha = 0.7f) else MoltenGold.copy(alpha = 0.75f)
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "+${slot.rewardCoins}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = if (isClaimed) EmeraldCorrect else MoltenGold
                    )
                }
            }
        }
    }
}

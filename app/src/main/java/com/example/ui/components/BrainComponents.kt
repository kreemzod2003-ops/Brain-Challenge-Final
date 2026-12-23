package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.BrainRoutes
import com.example.audio.GameSoundPlayer
import com.example.audio.HapticFeedbackEngine
import com.example.audio.HapticFeedbackPlayer
import com.example.audio.SoundEffectsEngine
import com.example.model.AppLanguage
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CosmicBlue
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmberGlow
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.GoogleBlue
import com.example.ui.theme.GoogleGreen
import com.example.ui.theme.GoogleRed
import com.example.ui.theme.GoogleYellow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MistSilver
import com.example.ui.theme.MoltenGold
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.SurfaceHighlight
import kotlin.math.cos
import kotlin.math.sin

val LocalGameSound = staticCompositionLocalOf<GameSoundPlayer> { SoundEffectsEngine() }
val LocalGameHaptics = staticCompositionLocalOf<HapticFeedbackPlayer> { HapticFeedbackEngine() }

@Composable
fun ObsidianBackdrop(
    showHorizonGlow: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "aura")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "auraPulse"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        ObsidianVoid,
                        MidnightNavy,
                        ObsidianVoid
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Warm top amber neural halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        EmberOrange.copy(alpha = 0.22f),
                        MoltenGold.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.14f),
                    radius = w * 0.65f * pulse
                ),
                center = Offset(w * 0.5f, h * 0.14f),
                radius = w * 0.65f * pulse
            )

            // Deep sapphire side glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CosmicBlue.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.12f, h * 0.62f),
                    radius = w * 0.55f
                ),
                center = Offset(w * 0.12f, h * 0.62f),
                radius = w * 0.55f
            )

            // Neural circuitry side traces
            val traceColor = MoltenGold.copy(alpha = 0.13f)
            val stroke = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val leftPath = Path().apply {
                moveTo(0f, h * 0.11f)
                lineTo(w * 0.12f, h * 0.11f)
                lineTo(w * 0.18f, h * 0.16f)
                lineTo(w * 0.26f, h * 0.16f)
                moveTo(0f, h * 0.22f)
                lineTo(w * 0.09f, h * 0.22f)
                lineTo(w * 0.14f, h * 0.26f)
            }
            drawPath(leftPath, color = traceColor, style = stroke)
            drawCircle(traceColor.copy(alpha = 0.28f), radius = 3.dp.toPx(), center = Offset(w * 0.26f, h * 0.16f))
            drawCircle(traceColor.copy(alpha = 0.28f), radius = 2.5.dp.toPx(), center = Offset(w * 0.14f, h * 0.26f))

            val rightPath = Path().apply {
                moveTo(w, h * 0.11f)
                lineTo(w * 0.88f, h * 0.11f)
                lineTo(w * 0.82f, h * 0.16f)
                lineTo(w * 0.74f, h * 0.16f)
                moveTo(w, h * 0.22f)
                lineTo(w * 0.91f, h * 0.22f)
                lineTo(w * 0.86f, h * 0.26f)
            }
            drawPath(rightPath, color = traceColor, style = stroke)
            drawCircle(traceColor.copy(alpha = 0.28f), radius = 3.dp.toPx(), center = Offset(w * 0.74f, h * 0.16f))
            drawCircle(traceColor.copy(alpha = 0.28f), radius = 2.5.dp.toPx(), center = Offset(w * 0.86f, h * 0.26f))

            // Subtle cosmic horizon arc on Question / Victory screens
            if (showHorizonGlow) {
                val horizonRadius = w * 1.15f
                val horizonCenter = Offset(w * 0.5f, h + horizonRadius * 0.80f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CosmicBlue.copy(alpha = 0.40f),
                            MidnightNavy.copy(alpha = 0.65f),
                            Color.Transparent
                        ),
                        center = horizonCenter,
                        radius = horizonRadius * 1.04f
                    ),
                    center = horizonCenter,
                    radius = horizonRadius * 1.04f
                )
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            MoltenGold.copy(alpha = 0.45f),
                            Color.Transparent
                        )
                    ),
                    center = horizonCenter,
                    radius = horizonRadius,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
        }
        content()
    }
}

@Composable
fun GlassSurfaceCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    borderColor: Color = SlateBorder.copy(alpha = 0.85f),
    glowAccent: Color? = null,
    onClick: (() -> Unit)? = null,
    testTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val gameSound = LocalGameSound.current
    val gameHaptics = LocalGameHaptics.current
    val baseModifier = modifier
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        .clip(RoundedCornerShape(cornerRadius))
        .then(
            if (onClick != null) {
                Modifier
                    .minimumInteractiveComponentSize()
                    .clickable {
                        gameSound.playTap()
                        gameHaptics.vibrateButtonClick()
                        onClick()
                    }
            } else {
                Modifier
            }
        )

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = MidnightSurface.copy(alpha = 0.84f),
        border = BorderStroke(1.1.dp, borderColor),
        modifier = baseModifier
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        (glowAccent ?: SurfaceHighlight).copy(alpha = 0.14f),
                        MidnightSurface.copy(alpha = 0.90f),
                        MidnightNavy.copy(alpha = 0.94f)
                    )
                )
            )
        ) {
            Column(content = content)
        }
    }
}

@Composable
fun GlowingBrainEmblem(
    size: Dp = 96.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "brainPulse")
    val glowAlpha by transition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "brainGlow"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f

            // Ambient golden aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        EmberOrange.copy(alpha = 0.42f * glowAlpha),
                        MoltenGold.copy(alpha = 0.16f * glowAlpha),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = w * 0.56f
                ),
                center = Offset(cx, cy),
                radius = w * 0.56f
            )

            // Left & Right glowing brain hemispheres
            val leftLobe = Path().apply {
                moveTo(cx - w * 0.03f, cy - h * 0.28f)
                cubicTo(cx - w * 0.26f, cy - h * 0.34f, cx - w * 0.36f, cy - h * 0.14f, cx - w * 0.32f, cy + h * 0.02f)
                cubicTo(cx - w * 0.36f, cy + h * 0.18f, cx - w * 0.20f, cy + h * 0.30f, cx - w * 0.04f, cy + h * 0.24f)
                lineTo(cx - w * 0.04f, cy - h * 0.26f)
            }
            val rightLobe = Path().apply {
                moveTo(cx + w * 0.03f, cy - h * 0.28f)
                cubicTo(cx + w * 0.26f, cy - h * 0.34f, cx + w * 0.36f, cy - h * 0.14f, cx + w * 0.32f, cy + h * 0.02f)
                cubicTo(cx + w * 0.36f, cy + h * 0.18f, cx + w * 0.20f, cy + h * 0.30f, cx + w * 0.04f, cy + h * 0.24f)
                lineTo(cx + w * 0.04f, cy - h * 0.26f)
            }

            val fillBrush = Brush.verticalGradient(
                colors = listOf(
                    MoltenGold.copy(alpha = 0.85f),
                    EmberOrange.copy(alpha = 0.72f)
                )
            )
            drawPath(leftLobe, brush = fillBrush)
            drawPath(rightLobe, brush = fillBrush)

            val outlineStroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawPath(leftLobe, color = StarlightWhite.copy(alpha = 0.9f), style = outlineStroke)
            drawPath(rightLobe, color = StarlightWhite.copy(alpha = 0.9f), style = outlineStroke)

            // Neural synapse folds inside hemispheres
            val synStroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            val foldColor = ObsidianVoid.copy(alpha = 0.55f)
            drawArc(
                color = foldColor,
                startAngle = 120f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(cx - w * 0.25f, cy - h * 0.17f),
                size = Size(w * 0.17f, h * 0.16f),
                style = synStroke
            )
            drawArc(
                color = foldColor,
                startAngle = -90f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(cx + w * 0.08f, cy - h * 0.17f),
                size = Size(w * 0.17f, h * 0.16f),
                style = synStroke
            )
            drawArc(
                color = foldColor,
                startAngle = 140f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(cx - w * 0.24f, cy + h * 0.02f),
                size = Size(w * 0.16f, h * 0.14f),
                style = synStroke
            )
            drawArc(
                color = foldColor,
                startAngle = -100f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(cx + w * 0.08f, cy + h * 0.02f),
                size = Size(w * 0.16f, h * 0.14f),
                style = synStroke
            )

            // Circuit sparks radiating outward
            val nodePositions = listOf(
                Offset(cx - w * 0.40f, cy - h * 0.16f),
                Offset(cx + w * 0.40f, cy - h * 0.16f),
                Offset(cx - w * 0.38f, cy + h * 0.16f),
                Offset(cx + w * 0.38f, cy + h * 0.16f),
                Offset(cx, cy - h * 0.39f)
            )
            nodePositions.forEach { pos ->
                drawLine(
                    color = MoltenGold.copy(alpha = 0.65f * glowAlpha),
                    start = Offset(cx, cy),
                    end = pos,
                    strokeWidth = 1.dp.toPx()
                )
                drawCircle(
                    color = MoltenGold.copy(alpha = 0.95f),
                    radius = 2.6.dp.toPx(),
                    center = pos
                )
            }
        }
    }
}

@Composable
fun GlowingTrophyCrest(
    size: Dp = 152.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "trophyShine")
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "trophyPulse"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h * 0.48f

            // Radial victory starburst
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        MoltenGold.copy(alpha = 0.45f),
                        EmberOrange.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = w * 0.48f * pulse
                ),
                center = Offset(cx, cy),
                radius = w * 0.48f * pulse
            )

            // Laurel arcs left & right
            val laurelStroke = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = MoltenGold.copy(alpha = 0.78f),
                startAngle = 115f,
                sweepAngle = 115f,
                useCenter = false,
                topLeft = Offset(cx - w * 0.34f, cy - h * 0.24f),
                size = Size(w * 0.68f, h * 0.56f),
                style = laurelStroke
            )
            drawArc(
                color = MoltenGold.copy(alpha = 0.78f),
                startAngle = -50f,
                sweepAngle = 115f,
                useCenter = false,
                topLeft = Offset(cx - w * 0.34f, cy - h * 0.24f),
                size = Size(w * 0.68f, h * 0.56f),
                style = laurelStroke
            )

            // Golden trophy cup body
            val goldBrush = Brush.verticalGradient(
                colors = listOf(StarlightWhite.copy(alpha = 0.9f), MoltenGold, EmberOrange)
            )
            val cupPath = Path().apply {
                moveTo(cx - w * 0.16f, cy - h * 0.19f)
                lineTo(cx + w * 0.16f, cy - h * 0.19f)
                cubicTo(cx + w * 0.15f, cy + h * 0.04f, cx + w * 0.07f, cy + h * 0.10f, cx + w * 0.03f, cy + h * 0.12f)
                lineTo(cx + w * 0.03f, cy + h * 0.21f)
                lineTo(cx + w * 0.14f, cy + h * 0.26f)
                lineTo(cx - w * 0.14f, cy + h * 0.26f)
                lineTo(cx - w * 0.03f, cy + h * 0.21f)
                lineTo(cx - w * 0.03f, cy + h * 0.12f)
                cubicTo(cx - w * 0.07f, cy + h * 0.10f, cx - w * 0.15f, cy + h * 0.04f, cx - w * 0.16f, cy - h * 0.19f)
                close()
            }
            drawPath(cupPath, brush = goldBrush)

            // Trophy handles
            val handleStroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = MoltenGold,
                startAngle = 90f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(cx - w * 0.25f, cy - h * 0.14f),
                size = Size(w * 0.13f, h * 0.17f),
                style = handleStroke
            )
            drawArc(
                color = MoltenGold,
                startAngle = -90f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(cx + w * 0.12f, cy - h * 0.14f),
                size = Size(w * 0.13f, h * 0.17f),
                style = handleStroke
            )

            // Sparkle stars around the trophy
            val starAngles = listOf(-140.0, -105.0, -75.0, -40.0, 20.0, 160.0)
            starAngles.forEachIndexed { idx, deg ->
                val rad = Math.toRadians(deg)
                val dist = w * (if (idx % 2 == 0) 0.41f else 0.34f)
                val sx = cx + (cos(rad) * dist).toFloat()
                val sy = cy + (sin(rad) * dist).toFloat()
                drawCircle(
                    color = if (idx % 2 == 0) MoltenGold else StarlightWhite,
                    radius = (if (idx % 2 == 0) 3.dp else 2.dp).toPx(),
                    center = Offset(sx, sy)
                )
            }
        }
    }
}

@Composable
fun GoogleGLogo(
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val strokeWidth = this.size.minDimension * 0.22f
        val inset = strokeWidth / 2f
        val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
        val topLeft = Offset(inset, inset)
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)

        drawArc(GoogleRed, -155f, 110f, false, topLeft, arcSize, style = stroke)
        drawArc(GoogleYellow, 150f, 58f, false, topLeft, arcSize, style = stroke)
        drawArc(GoogleGreen, 45f, 108f, false, topLeft, arcSize, style = stroke)
        drawArc(GoogleBlue, -10f, 60f, false, topLeft, arcSize, style = stroke)
        drawLine(
            color = GoogleBlue,
            start = Offset(this.size.width * 0.50f, this.size.height * 0.50f),
            end = Offset(this.size.width - inset * 0.3f, this.size.height * 0.50f),
            strokeWidth = strokeWidth
        )
    }
}

@Composable
fun LanguageToggleButton(
    hapticsEnabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "language_toggle_button"
) {
    val language = LocalAppLanguage.current
    val gameSound = LocalGameSound.current
    val gameHaptics = LocalGameHaptics.current
    val isArabic = language == AppLanguage.ARABIC

    Surface(
        shape = RoundedCornerShape(50),
        color = MidnightSurface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable {
                if (hapticsEnabled) gameHaptics.vibrateButtonClick()
                gameSound.playTap()
                onToggle()
            }
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = if (!isArabic) EmberOrange else Color.Transparent
            ) {
                Text(
                    text = "EN",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (!isArabic) ObsidianVoid else MistSilver,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isArabic) EmberOrange else Color.Transparent
            ) {
                Text(
                    text = "عربي",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isArabic) ObsidianVoid else MistSilver,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun GlowActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    testTag: String = "glow_action_button"
) {
    val gameSound = LocalGameSound.current
    val gameHaptics = LocalGameHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "btnScale"
    )

    Button(
        onClick = {
            if (hapticsEnabled) gameHaptics.vibrateButtonClick()
            gameSound.playTap()
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(50),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = ObsidianVoid,
            disabledContainerColor = ElevatedSlate,
            disabledContentColor = MistSilver
        ),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .drawBehind {
                if (enabled) {
                    // Subtle warm glow aura behind button
                    drawRoundRect(
                        color = EmberOrange.copy(alpha = 0.24f),
                        topLeft = Offset(-2.dp.toPx(), 3.dp.toPx()),
                        size = Size(size.width + 4.dp.toPx(), size.height + 2.dp.toPx()),
                        cornerRadius = CornerRadius(size.height / 2f)
                    )
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(EmberOrange, EmberGlow, MoltenGold)
                        ),
                        cornerRadius = CornerRadius(size.height / 2f)
                    )
                }
            }
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = if (enabled) ObsidianVoid else MistSilver
                )
                Spacer(Modifier.width(10.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (enabled) ObsidianVoid.copy(alpha = 0.85f) else MistSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun ObsidianSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    accentColor: Color = EmberOrange,
    enabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    testTag: String = "secondary_button"
) {
    val gameSound = LocalGameSound.current
    val gameHaptics = LocalGameHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "secBtnScale"
    )

    OutlinedButton(
        onClick = {
            if (hapticsEnabled) gameHaptics.vibrateButtonClick()
            gameSound.playTap()
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, if (enabled) accentColor.copy(alpha = 0.50f) else SlateBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MidnightSurface.copy(alpha = 0.82f),
            contentColor = StarlightWhite,
            disabledContainerColor = MidnightNavy,
            disabledContentColor = MistSilver.copy(alpha = 0.5f)
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) accentColor else MistSilver.copy(alpha = 0.5f),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MistSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun BrainTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val gameSound = LocalGameSound.current
    val gameHaptics = LocalGameHaptics.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MidnightSurface.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable {
                    gameSound.playMenuNav()
                    gameHaptics.vibrateMenuNav()
                    onBack()
                }
                .testTag("top_bar_back")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.navigateBackDesc,
                    tint = StarlightWhite
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = StarlightWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun BrainBottomBar(
    currentRoute: String?,
    hapticsEnabled: Boolean,
    onNavigate: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val gameSound = LocalGameSound.current
    val gameHaptics = LocalGameHaptics.current

    val items = listOf(
        Triple(BrainRoutes.HOME, strings.navHome, Icons.Rounded.Home),
        Triple(BrainRoutes.LEADERBOARD, strings.navLeaderboard, Icons.Rounded.EmojiEvents),
        Triple(BrainRoutes.STATISTICS, strings.navStats, Icons.Rounded.BarChart),
        Triple(BrainRoutes.PROFILE, strings.navProfile, Icons.Rounded.Person),
        Triple(BrainRoutes.SETTINGS, strings.navSettings, Icons.Rounded.Settings)
    )

    Surface(
        color = MidnightNavy.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(vertical = 6.dp, horizontal = 8.dp)
        ) {
            items.forEach { (route, label, icon) ->
                val selected = currentRoute == route
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            if (!selected) {
                                if (hapticsEnabled) gameHaptics.vibrateMenuNav()
                                gameSound.playMenuNav()
                                onNavigate(route)
                            }
                        }
                        .padding(vertical = 6.dp)
                        .testTag("bottom_nav_$route")
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (selected) MoltenGold else MistSilver,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) MoltenGold else MistSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(if (selected) 22.dp else 0.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) EmberOrange else Color.Transparent)
                    )
                }
            }
        }
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    GlassSurfaceCard(
        cornerRadius = 18.dp,
        borderColor = SlateBorder,
        glowAccent = accent,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = StarlightWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MistSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PlayerAvatar(
    displayName: String,
    photoUrl: String?,
    borderColor: Color = MoltenGold,
    size: Dp = 44.dp,
    borderWidth: Dp = 1.6.dp,
    modifier: Modifier = Modifier
) {
    val initial = displayName.trim().take(1).uppercase().ifBlank { "B" }
    Surface(
        shape = CircleShape,
        color = MidnightSurface,
        border = BorderStroke(borderWidth, borderColor),
        modifier = modifier.size(size)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            borderColor.copy(alpha = 0.34f),
                            MidnightSurface
                        )
                    )
                )
        ) {
            Text(
                text = initial,
                style = if (size >= 72.dp) {
                    MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold)
                } else if (size >= 48.dp) {
                    MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                } else {
                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                },
                color = StarlightWhite
            )
            if (!photoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = photoUrl,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        }
    }
}

package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.ShopCatalog
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Banner 1: Elite Banner — Emerald & Champagne Gold
private val EliteDeep = Color(0xFF061E19)
private val EliteMid = Color(0xFF0E4438)
private val EliteBright = Color(0xFF1CC596)
private val EliteGold = Color(0xFFF3D487)

// Banner 2: Hero Banner — Crimson & Forged Bronze
private val HeroDeep = Color(0xFF24090D)
private val HeroMid = Color(0xFF5D131E)
private val HeroFlame = Color(0xFFE94D35)
private val HeroBronze = Color(0xFFF7AE59)

// Banner 3: Genius Banner — Sapphire Aurora & Quantum Cyan
private val GeniusDeep = Color(0xFF07132D)
private val GeniusMid = Color(0xFF112C63)
private val GeniusCyan = Color(0xFF39D8FF)
private val GeniusPrism = Color(0xFFA2F0FF)

// Banner 4: Legend Banner — Imperial Amethyst & 24K Solar Gold
private val LegendDeep = Color(0xFF190B2E)
private val LegendMid = Color(0xFF471E72)
private val LegendViolet = Color(0xFFC58CFF)
private val LegendGold = Color(0xFFFFD86A)

fun resolveBannerBorderColor(bannerId: String?): Color = when (bannerId) {
    ShopCatalog.BANNER_ELITE -> EliteGold.copy(alpha = 0.72f)
    ShopCatalog.BANNER_HERO -> HeroBronze.copy(alpha = 0.78f)
    ShopCatalog.BANNER_GENIUS -> GeniusCyan.copy(alpha = 0.80f)
    ShopCatalog.BANNER_LEGEND -> LegendGold.copy(alpha = 0.88f)
    else -> Color.Transparent
}

fun resolveBannerAccentColor(bannerId: String?): Color = when (bannerId) {
    ShopCatalog.BANNER_ELITE -> EliteBright
    ShopCatalog.BANNER_HERO -> HeroFlame
    ShopCatalog.BANNER_GENIUS -> GeniusCyan
    ShopCatalog.BANNER_LEGEND -> LegendGold
    else -> EliteGold
}

/**
 * High-craft resolution-independent profile banner backdrop rendered with layered
 * metallic gradients, geometric latticework, ambient auroras, and a distinctive crest emblem.
 */
@Composable
fun ProfileBannerArtwork(
    bannerId: String,
    cornerRadius: Dp = 14.dp,
    showBorder: Boolean = true,
    showScrim: Boolean = false,
    scrimAlpha: Float = 0.42f,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    val borderColor = resolveBannerBorderColor(bannerId)
    val borderModifier = if (showBorder && borderColor != Color.Transparent) {
        Modifier.border(width = 1.2.dp, color = borderColor, shape = shape)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .then(borderModifier)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (bannerId) {
                ShopCatalog.BANNER_ELITE -> drawEliteBanner()
                ShopCatalog.BANNER_HERO -> drawHeroBanner()
                ShopCatalog.BANNER_GENIUS -> drawGeniusBanner()
                ShopCatalog.BANNER_LEGEND -> drawLegendBanner()
                else -> drawEliteBanner()
            }

            if (showScrim) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFF070A12).copy(alpha = scrimAlpha + 0.16f),
                            Color(0xFF070A12).copy(alpha = scrimAlpha * 0.72f),
                            Color(0xFF070A12).copy(alpha = scrimAlpha * 0.28f)
                        )
                    )
                )
            }
        }
    }
}

private fun DrawScope.drawEliteBanner() {
    val w = size.width
    val h = size.height

    // 1. Deep jade-to-obsidian base sweep
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(EliteDeep, EliteMid, Color(0xFF092A23), EliteDeep),
            start = Offset.Zero,
            end = Offset(w, h)
        )
    )

    // 2. Ambient emerald aurora bloom
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(EliteBright.copy(alpha = 0.36f), Color.Transparent),
            center = Offset(w * 0.80f, h * 0.45f),
            radius = h * 1.45f
        ),
        center = Offset(w * 0.80f, h * 0.45f),
        radius = h * 1.45f
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(EliteGold.copy(alpha = 0.16f), Color.Transparent),
            center = Offset(w * 0.22f, h * 0.18f),
            radius = h * 1.1f
        ),
        center = Offset(w * 0.22f, h * 0.18f),
        radius = h * 1.1f
    )

    // 3. Diagonal metallic silk ribbons
    val ribbon = Path().apply {
        moveTo(w * 0.40f, 0f)
        lineTo(w * 0.56f, 0f)
        lineTo(w * 0.34f, h)
        lineTo(w * 0.18f, h)
        close()
    }
    drawPath(
        path = ribbon,
        brush = Brush.linearGradient(
            colors = listOf(
                EliteGold.copy(alpha = 0.04f),
                EliteBright.copy(alpha = 0.14f),
                EliteGold.copy(alpha = 0.02f)
            ),
            start = Offset(w * 0.4f, 0f),
            end = Offset(w * 0.2f, h)
        )
    )

    // 4. Crisp architectural diamond lattice along the right half
    val step = (h * 0.44f).coerceAtLeast(18f)
    var x = w * 0.42f
    while (x < w + step) {
        drawLine(
            color = EliteGold.copy(alpha = 0.11f),
            start = Offset(x, 0f),
            end = Offset(x - h * 0.65f, h),
            strokeWidth = 1.2f
        )
        drawLine(
            color = EliteBright.copy(alpha = 0.09f),
            start = Offset(x - h * 0.65f, 0f),
            end = Offset(x, h),
            strokeWidth = 1.1f
        )
        x += step
    }

    // 5. Champagne gold horizontal speed-lines
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, EliteGold.copy(alpha = 0.65f), Color.Transparent)
        ),
        start = Offset(w * 0.08f, h * 0.14f),
        end = Offset(w * 0.92f, h * 0.14f),
        strokeWidth = 1.6f
    )
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, EliteBright.copy(alpha = 0.50f), EliteGold.copy(alpha = 0.55f))
        ),
        start = Offset(w * 0.12f, h * 0.86f),
        end = Offset(w * 0.96f, h * 0.86f),
        strokeWidth = 1.6f
    )

    // 6. Faceted Emerald Diamond Crest Emblem on trailing side
    val cx = w * 0.82f
    val cy = h * 0.50f
    val r = (h * 0.30f).coerceIn(14f, 44f)
    drawDiamondCrest(center = Offset(cx, cy), radius = r, primary = EliteGold, secondary = EliteBright)
}

private fun DrawScope.drawHeroBanner() {
    val w = size.width
    val h = size.height

    // 1. Forged obsidian-to-crimson base gradient
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(HeroDeep, HeroMid, Color(0xFF3A0C16), HeroDeep),
            start = Offset.Zero,
            end = Offset(w, h)
        )
    )

    // 2. Fiery ember burst behind the shield crest
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(HeroFlame.copy(alpha = 0.45f), HeroBronze.copy(alpha = 0.16f), Color.Transparent),
            center = Offset(w * 0.80f, h * 0.52f),
            radius = h * 1.45f
        ),
        center = Offset(w * 0.80f, h * 0.52f),
        radius = h * 1.45f
    )

    // 3. Sharp heroic diagonal chevron slashes
    val slashOffsets = listOf(0.46f, 0.54f, 0.62f)
    slashOffsets.forEachIndexed { idx, frac ->
        val alpha = 0.10f + idx * 0.055f
        val slashWidth = h * (0.14f - idx * 0.02f)
        val slash = Path().apply {
            moveTo(w * frac, 0f)
            lineTo(w * frac + slashWidth, 0f)
            lineTo(w * frac - h * 0.45f + slashWidth, h)
            lineTo(w * frac - h * 0.45f, h)
            close()
        }
        drawPath(
            path = slash,
            brush = Brush.linearGradient(
                colors = listOf(
                    HeroBronze.copy(alpha = alpha * 1.4f),
                    HeroFlame.copy(alpha = alpha),
                    Color.Transparent
                ),
                start = Offset(w * frac, 0f),
                end = Offset(w * frac - h * 0.4f, h)
            )
        )
    }

    // 4. Sweeping kinetic spark arcs
    drawArc(
        brush = Brush.linearGradient(
            colors = listOf(Color.Transparent, HeroBronze.copy(alpha = 0.55f), HeroFlame.copy(alpha = 0.25f))
        ),
        startAngle = 195f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(w * 0.48f, -h * 0.42f),
        size = Size(w * 0.58f, h * 1.85f),
        style = Stroke(width = 2.2f, cap = StrokeCap.Round)
    )

    // 5. Floating ember sparks
    val sparks = listOf(
        Triple(0.18f, 0.28f, 2.2f),
        Triple(0.29f, 0.68f, 2.8f),
        Triple(0.43f, 0.22f, 2.0f),
        Triple(0.61f, 0.78f, 2.5f),
        Triple(0.71f, 0.19f, 3.0f),
        Triple(0.91f, 0.26f, 2.6f),
        Triple(0.94f, 0.74f, 2.2f)
    )
    sparks.forEach { (sx, sy, sr) ->
        drawCircle(
            color = HeroBronze.copy(alpha = 0.78f),
            radius = sr,
            center = Offset(w * sx, h * sy)
        )
    }

    // 6. Winged Bronze Shield Crest Emblem
    val cx = w * 0.81f
    val cy = h * 0.50f
    val r = (h * 0.30f).coerceIn(14f, 44f)
    drawWingedShieldCrest(center = Offset(cx, cy), radius = r, primary = HeroBronze, secondary = HeroFlame)
}

private fun DrawScope.drawGeniusBanner() {
    val w = size.width
    val h = size.height

    // 1. Deep sapphire-to-cosmic-indigo gradient
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(GeniusDeep, GeniusMid, Color(0xFF0A204C), GeniusDeep),
            start = Offset.Zero,
            end = Offset(w, h)
        )
    )

    // 2. Electric cyan aurora waves
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(GeniusCyan.copy(alpha = 0.42f), Color(0xFF2858F5).copy(alpha = 0.18f), Color.Transparent),
            center = Offset(w * 0.79f, h * 0.46f),
            radius = h * 1.48f
        ),
        center = Offset(w * 0.79f, h * 0.46f),
        radius = h * 1.48f
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(GeniusPrism.copy(alpha = 0.16f), Color.Transparent),
            center = Offset(w * 0.24f, h * 0.82f),
            radius = h * 1.1f
        ),
        center = Offset(w * 0.24f, h * 0.82f),
        radius = h * 1.1f
    )

    // 3. Perspective crystalline blueprint grid
    val gridLines = 5
    for (i in 1 until gridLines) {
        val y = h * (i.toFloat() / gridLines)
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, GeniusCyan.copy(alpha = 0.12f), GeniusPrism.copy(alpha = 0.08f))
            ),
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = 1f
        )
    }

    // 4. Connected neural constellation graph
    val nodes = listOf(
        Offset(w * 0.12f, h * 0.72f),
        Offset(w * 0.26f, h * 0.30f),
        Offset(w * 0.40f, h * 0.62f),
        Offset(w * 0.54f, h * 0.24f),
        Offset(w * 0.66f, h * 0.58f),
        Offset(w * 0.78f, h * 0.26f),
        Offset(w * 0.90f, h * 0.68f)
    )
    val edges = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 4, 4 to 5, 5 to 6, 1 to 3, 2 to 4, 4 to 6)
    edges.forEach { (a, b) ->
        drawLine(
            color = GeniusCyan.copy(alpha = 0.28f),
            start = nodes[a],
            end = nodes[b],
            strokeWidth = 1.4f
        )
    }
    nodes.forEachIndexed { idx, pt ->
        drawCircle(
            color = GeniusCyan.copy(alpha = 0.28f),
            radius = if (idx % 2 == 0) 6.5f else 5.2f,
            center = pt
        )
        drawCircle(
            color = GeniusPrism.copy(alpha = 0.92f),
            radius = if (idx % 2 == 0) 2.8f else 2.2f,
            center = pt
        )
    }

    // 5. Orbital Quantum Prism Emblem on trailing side
    val cx = w * 0.81f
    val cy = h * 0.50f
    val r = (h * 0.31f).coerceIn(14f, 44f)
    drawOval(
        color = GeniusCyan.copy(alpha = 0.52f),
        topLeft = Offset(cx - r * 1.45f, cy - r * 0.48f),
        size = Size(r * 2.9f, r * 0.96f),
        style = Stroke(width = 1.8f)
    )
    drawOval(
        color = GeniusPrism.copy(alpha = 0.40f),
        topLeft = Offset(cx - r * 0.52f, cy - r * 1.25f),
        size = Size(r * 1.04f, r * 2.5f),
        style = Stroke(width = 1.5f)
    )
    drawFourPointStar(center = Offset(cx, cy), outerRadius = r * 0.92f, innerRadius = r * 0.30f, fill = GeniusPrism, stroke = GeniusCyan)
}

private fun DrawScope.drawLegendBanner() {
    val w = size.width
    val h = size.height

    // 1. Imperial amethyst-obsidian velvet gradient
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(LegendDeep, LegendMid, Color(0xFF2D124F), Color(0xFF140826)),
            start = Offset.Zero,
            end = Offset(w, h)
        )
    )

    // 2. Solar 24k gold radial burst behind sovereign crown
    val cx = w * 0.80f
    val cy = h * 0.50f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                LegendGold.copy(alpha = 0.52f),
                LegendViolet.copy(alpha = 0.24f),
                Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = h * 1.55f
        ),
        center = Offset(cx, cy),
        radius = h * 1.55f
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(LegendViolet.copy(alpha = 0.22f), Color.Transparent),
            center = Offset(w * 0.16f, h * 0.24f),
            radius = h * 1.15f
        ),
        center = Offset(w * 0.16f, h * 0.24f),
        radius = h * 1.15f
    )

    // 3. Radiating imperial sunburst rays
    val rayCount = 12
    val rayOuter = w * 0.45f
    for (i in 0 until rayCount) {
        val baseAngle = (i * 360.0 / rayCount) * PI / 180.0
        val spread = 0.08
        val rayPath = Path().apply {
            moveTo(cx, cy)
            lineTo(cx + cos(baseAngle - spread).toFloat() * rayOuter, cy + sin(baseAngle - spread).toFloat() * rayOuter)
            lineTo(cx + cos(baseAngle + spread).toFloat() * rayOuter, cy + sin(baseAngle + spread).toFloat() * rayOuter)
            close()
        }
        drawPath(
            path = rayPath,
            color = LegendGold.copy(alpha = if (i % 2 == 0) 0.11f else 0.05f)
        )
    }

    // 4. Double gilded filigree borders inside the banner
    val inset = 7f
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(LegendGold.copy(alpha = 0.18f), LegendGold.copy(alpha = 0.85f), LegendGold.copy(alpha = 0.95f))
        ),
        start = Offset(inset, inset),
        end = Offset(w - inset, inset),
        strokeWidth = 1.6f
    )
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(LegendGold.copy(alpha = 0.18f), LegendGold.copy(alpha = 0.85f), LegendGold.copy(alpha = 0.95f))
        ),
        start = Offset(inset, h - inset),
        end = Offset(w - inset, h - inset),
        strokeWidth = 1.6f
    )

    // 5. Shimmering royal stardust
    val dust = listOf(
        Triple(0.14f, 0.32f, 2.2f),
        Triple(0.24f, 0.72f, 1.9f),
        Triple(0.35f, 0.24f, 2.6f),
        Triple(0.47f, 0.66f, 2.2f),
        Triple(0.56f, 0.34f, 2.8f),
        Triple(0.64f, 0.76f, 2.0f),
        Triple(0.92f, 0.22f, 2.5f),
        Triple(0.95f, 0.74f, 2.4f)
    )
    dust.forEach { (dx, dy, dr) ->
        drawCircle(
            color = if (dr > 2.3f) LegendGold.copy(alpha = 0.9f) else LegendViolet.copy(alpha = 0.78f),
            radius = dr,
            center = Offset(w * dx, h * dy)
        )
    }

    // 6. Sovereign Halo + Sunburst Crown Crest
    val r = (h * 0.30f).coerceIn(14f, 44f)
    drawCircle(
        color = LegendGold.copy(alpha = 0.56f),
        radius = r * 1.28f,
        center = Offset(cx, cy),
        style = Stroke(width = 1.8f)
    )
    drawCircle(
        color = LegendViolet.copy(alpha = 0.45f),
        radius = r * 1.50f,
        center = Offset(cx, cy),
        style = Stroke(width = 1.1f)
    )
    drawRoyalCrownCrest(center = Offset(cx, cy), radius = r, primary = LegendGold, secondary = LegendViolet)
}

private fun DrawScope.drawDiamondCrest(
    center: Offset,
    radius: Float,
    primary: Color,
    secondary: Color
) {
    val outer = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + radius * 0.82f, center.y)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - radius * 0.82f, center.y)
        close()
    }
    drawPath(
        path = outer,
        brush = Brush.linearGradient(
            colors = listOf(secondary.copy(alpha = 0.55f), Color(0xFF0A2E26)),
            start = Offset(center.x, center.y - radius),
            end = Offset(center.x, center.y + radius)
        )
    )
    drawPath(path = outer, color = primary, style = Stroke(width = 2.6f))

    val inner = Path().apply {
        moveTo(center.x, center.y - radius * 0.54f)
        lineTo(center.x + radius * 0.44f, center.y)
        lineTo(center.x, center.y + radius * 0.54f)
        lineTo(center.x - radius * 0.44f, center.y)
        close()
    }
    drawPath(path = inner, color = primary.copy(alpha = 0.90f))
}

private fun DrawScope.drawWingedShieldCrest(
    center: Offset,
    radius: Float,
    primary: Color,
    secondary: Color
) {
    // Sweeping twin metallic wings
    val leftWing = Path().apply {
        moveTo(center.x - radius * 0.55f, center.y - radius * 0.25f)
        lineTo(center.x - radius * 1.95f, center.y - radius * 0.55f)
        lineTo(center.x - radius * 1.45f, center.y + radius * 0.05f)
        lineTo(center.x - radius * 1.75f, center.y + radius * 0.30f)
        lineTo(center.x - radius * 0.65f, center.y + radius * 0.38f)
        close()
    }
    val rightWing = Path().apply {
        moveTo(center.x + radius * 0.55f, center.y - radius * 0.25f)
        lineTo(center.x + radius * 1.95f, center.y - radius * 0.55f)
        lineTo(center.x + radius * 1.45f, center.y + radius * 0.05f)
        lineTo(center.x + radius * 1.75f, center.y + radius * 0.30f)
        lineTo(center.x + radius * 0.65f, center.y + radius * 0.38f)
        close()
    }
    drawPath(leftWing, color = primary.copy(alpha = 0.50f))
    drawPath(rightWing, color = primary.copy(alpha = 0.50f))

    val shield = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + radius * 0.78f, center.y - radius * 0.58f)
        lineTo(center.x + radius * 0.64f, center.y + radius * 0.32f)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - radius * 0.64f, center.y + radius * 0.32f)
        lineTo(center.x - radius * 0.78f, center.y - radius * 0.58f)
        close()
    }
    drawPath(
        path = shield,
        brush = Brush.verticalGradient(
            colors = listOf(secondary.copy(alpha = 0.85f), Color(0xFF2E080E)),
            startY = center.y - radius,
            endY = center.y + radius
        )
    )
    drawPath(path = shield, color = primary, style = Stroke(width = 2.6f))
    drawLine(
        color = primary.copy(alpha = 0.85f),
        start = Offset(center.x, center.y - radius * 0.65f),
        end = Offset(center.x, center.y + radius * 0.68f),
        strokeWidth = 2.0f
    )
}

private fun DrawScope.drawFourPointStar(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    fill: Color,
    stroke: Color
) {
    val path = Path().apply {
        moveTo(center.x, center.y - outerRadius)
        lineTo(center.x + innerRadius, center.y - innerRadius)
        lineTo(center.x + outerRadius, center.y)
        lineTo(center.x + innerRadius, center.y + innerRadius)
        lineTo(center.x, center.y + outerRadius)
        lineTo(center.x - innerRadius, center.y + innerRadius)
        lineTo(center.x - outerRadius, center.y)
        lineTo(center.x - innerRadius, center.y - innerRadius)
        close()
    }
    drawPath(path, color = fill.copy(alpha = 0.88f))
    drawPath(path, color = stroke, style = Stroke(width = 2.0f))
}

private fun DrawScope.drawRoyalCrownCrest(
    center: Offset,
    radius: Float,
    primary: Color,
    secondary: Color
) {
    val w = radius * 1.10f
    val h = radius * 0.72f
    val crown = Path().apply {
        moveTo(center.x - w, center.y + h * 0.58f)
        lineTo(center.x - w * 1.05f, center.y - h * 0.42f)
        lineTo(center.x - w * 0.42f, center.y + h * 0.06f)
        lineTo(center.x, center.y - h * 0.82f)
        lineTo(center.x + w * 0.42f, center.y + h * 0.06f)
        lineTo(center.x + w * 1.05f, center.y - h * 0.42f)
        lineTo(center.x + w, center.y + h * 0.58f)
        close()
    }
    drawPath(
        path = crown,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFFFF1BA), primary, Color(0xFFD59624)),
            startY = center.y - h,
            endY = center.y + h
        )
    )
    drawPath(path = crown, color = Color(0xFFFFF5CE), style = Stroke(width = 1.6f))
    // Jewel accents on the three tips
    drawCircle(secondary, radius = radius * 0.12f, center = Offset(center.x, center.y - h * 0.82f))
    drawCircle(Color.White.copy(alpha = 0.92f), radius = radius * 0.09f, center = Offset(center.x - w * 1.05f, center.y - h * 0.42f))
    drawCircle(Color.White.copy(alpha = 0.92f), radius = radius * 0.09f, center = Offset(center.x + w * 1.05f, center.y - h * 0.42f))
    // Base band
    drawLine(
        color = Color(0xFFFFF2C2),
        start = Offset(center.x - w * 0.96f, center.y + h * 0.78f),
        end = Offset(center.x + w * 0.96f, center.y + h * 0.78f),
        strokeWidth = 3.2f,
        cap = StrokeCap.Round
    )
}

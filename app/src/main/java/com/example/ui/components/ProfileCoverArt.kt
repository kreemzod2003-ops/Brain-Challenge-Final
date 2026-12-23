package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.AppLanguage
import com.example.model.CountryCatalog
import com.example.model.ProfileCoverCatalog
import java.io.File
import kotlin.math.min

/**
 * Renders either the user's selected local Photo Picker cover image or one of the
 * 6 curated gaming Canvas cover artworks.
 */
@Composable
fun ProfileCoverArtwork(
    coverId: String?,
    customCoverUri: String? = null,
    contentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    val resolvedId = ProfileCoverCatalog.findById(coverId).id
    Box(modifier = modifier) {
        if (!customCoverUri.isNullOrBlank()) {
            val model: Any = if (customCoverUri.startsWith("/") && File(customCoverUri).exists()) {
                File(customCoverUri)
            } else {
                customCoverUri
            }
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.14f),
                                Color.Black.copy(alpha = 0.42f),
                                Color(0xFF0A0B0F).copy(alpha = 0.90f)
                            )
                        )
                    )
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                when (resolvedId) {
                    "cover_aurora_peaks" -> drawAuroraPeaks()
                    "cover_crimson_forge" -> drawCrimsonForge()
                    "cover_golden_vault" -> drawGoldenVault()
                    "cover_emerald_circuit" -> drawEmeraldCircuit()
                    "cover_royal_cosmos" -> drawRoyalCosmos()
                    else -> drawObsidianNebula()
                }
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.15f),
                            Color(0xFF0A0B0F).copy(alpha = 0.85f)
                        )
                    )
                )
            }
        }
    }
}

private fun DrawScope.drawObsidianNebula() {
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF080A12), Color(0xFF141828), Color(0xFF0D111D)),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFF5C542).copy(alpha = 0.28f), Color.Transparent),
            center = Offset(size.width * 0.78f, size.height * 0.25f),
            radius = size.width * 0.55f
        ),
        radius = size.width * 0.55f,
        center = Offset(size.width * 0.78f, size.height * 0.25f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF3E63DD).copy(alpha = 0.25f), Color.Transparent),
            center = Offset(size.width * 0.2f, size.height * 0.65f),
            radius = size.width * 0.48f
        ),
        radius = size.width * 0.48f,
        center = Offset(size.width * 0.2f, size.height * 0.65f)
    )
    val stars = listOf(
        0.08f to 0.2f, 0.18f to 0.35f, 0.29f to 0.16f, 0.42f to 0.42f,
        0.56f to 0.18f, 0.67f to 0.38f, 0.84f to 0.52f, 0.92f to 0.22f
    )
    stars.forEachIndexed { idx, (fx, fy) ->
        drawCircle(
            color = if (idx % 2 == 0) Color(0xFFFFE599).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.45f),
            radius = if (idx % 3 == 0) 2.5.dp.toPx() else 1.4.dp.toPx(),
            center = Offset(size.width * fx, size.height * fy)
        )
    }
}

private fun DrawScope.drawAuroraPeaks() {
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF06161C), Color(0xFF0B2C38), Color(0xFF0A1724)),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
    )
    val aurora = Path().apply {
        moveTo(0f, size.height * 0.32f)
        cubicTo(
            size.width * 0.25f, size.height * 0.04f,
            size.width * 0.55f, size.height * 0.55f,
            size.width, size.height * 0.18f
        )
        lineTo(size.width, size.height * 0.48f)
        cubicTo(
            size.width * 0.65f, size.height * 0.72f,
            size.width * 0.3f, size.height * 0.28f,
            0f, size.height * 0.55f
        )
        close()
    }
    drawPath(
        path = aurora,
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color(0xFF00E5FF).copy(alpha = 0.24f),
                Color(0xFF34D399).copy(alpha = 0.32f),
                Color(0xFF818CF8).copy(alpha = 0.22f)
            )
        )
    )
    val peaks = Path().apply {
        moveTo(0f, size.height)
        lineTo(size.width * 0.18f, size.height * 0.58f)
        lineTo(size.width * 0.34f, size.height * 0.74f)
        lineTo(size.width * 0.56f, size.height * 0.48f)
        lineTo(size.width * 0.78f, size.height * 0.69f)
        lineTo(size.width * 0.92f, size.height * 0.54f)
        lineTo(size.width, size.height * 0.66f)
        lineTo(size.width, size.height)
        close()
    }
    drawPath(peaks, color = Color(0xFF081018).copy(alpha = 0.82f))
}

private fun DrawScope.drawCrimsonForge() {
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF1A090B), Color(0xFF381016), Color(0xFF140A0D)),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFF6B35).copy(alpha = 0.34f), Color.Transparent),
            center = Offset(size.width * 0.5f, size.height * 0.82f),
            radius = size.width * 0.62f
        ),
        radius = size.width * 0.62f,
        center = Offset(size.width * 0.5f, size.height * 0.82f)
    )
    for (i in 0..5) {
        val x = size.width * (i * 0.2f - 0.1f)
        drawLine(
            color = Color(0xFFF59E0B).copy(alpha = 0.16f),
            start = Offset(x, size.height),
            end = Offset(x + size.width * 0.28f, 0f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawGoldenVault() {
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF130F07), Color(0xFF2B200B), Color(0xFF120E08)),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
    )
    val center = Offset(size.width * 0.72f, size.height * 0.45f)
    val base = min(size.width, size.height)
    listOf(0.35f, 0.62f, 0.92f).forEachIndexed { i, factor ->
        drawCircle(
            color = Color(0xFFF5C542).copy(alpha = 0.26f - i * 0.06f),
            radius = base * factor,
            center = center,
            style = Stroke(width = 1.6.dp.toPx())
        )
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFDE68A).copy(alpha = 0.30f), Color.Transparent),
            center = center,
            radius = base * 0.78f
        ),
        radius = base * 0.78f,
        center = center
    )
}

private fun DrawScope.drawEmeraldCircuit() {
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF061511), Color(0xFF0B2920), Color(0xFF091418)),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
    )
    val step = 28.dp.toPx()
    var x = 0f
    while (x < size.width) {
        drawLine(
            color = Color(0xFF10B981).copy(alpha = 0.12f),
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = 1.dp.toPx()
        )
        x += step
    }
    var y = 0f
    while (y < size.height) {
        drawLine(
            color = Color(0xFF10B981).copy(alpha = 0.10f),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1.dp.toPx()
        )
        y += step
    }
    val trace = Path().apply {
        moveTo(0f, size.height * 0.62f)
        lineTo(size.width * 0.22f, size.height * 0.62f)
        lineTo(size.width * 0.32f, size.height * 0.36f)
        lineTo(size.width * 0.66f, size.height * 0.36f)
        lineTo(size.width * 0.76f, size.height * 0.56f)
        lineTo(size.width, size.height * 0.56f)
    }
    drawPath(trace, color = Color(0xFF34D399).copy(alpha = 0.5f), style = Stroke(width = 2.dp.toPx()))
    listOf(0.22f to 0.62f, 0.32f to 0.36f, 0.66f to 0.36f, 0.76f to 0.56f).forEach { (fx, fy) ->
        drawCircle(
            color = Color(0xFF6EE7B7),
            radius = 3.5.dp.toPx(),
            center = Offset(size.width * fx, size.height * fy)
        )
    }
}

private fun DrawScope.drawRoyalCosmos() {
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF110A21), Color(0xFF281548), Color(0xFF0E1024)),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFC084FC).copy(alpha = 0.32f), Color.Transparent),
            center = Offset(size.width * 0.28f, size.height * 0.32f),
            radius = size.width * 0.52f
        ),
        radius = size.width * 0.52f,
        center = Offset(size.width * 0.28f, size.height * 0.32f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFF5C542).copy(alpha = 0.24f), Color.Transparent),
            center = Offset(size.width * 0.78f, size.height * 0.66f),
            radius = size.width * 0.45f
        ),
        radius = size.width * 0.45f,
        center = Offset(size.width * 0.78f, size.height * 0.66f)
    )
    val arcPath = Path().apply {
        moveTo(-size.width * 0.1f, size.height * 0.72f)
        quadraticTo(size.width * 0.5f, size.height * 0.05f, size.width * 1.1f, size.height * 0.55f)
    }
    drawPath(arcPath, color = Color(0xFFE9D5FF).copy(alpha = 0.22f), style = Stroke(width = 2.dp.toPx()))
}

@Composable
fun CountryFlagChip(
    countryCode: String?,
    language: AppLanguage,
    showName: Boolean = true,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val country = CountryCatalog.findByCode(countryCode) ?: return
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .padding(
                horizontal = if (compact) 7.dp else 10.dp,
                vertical = if (compact) 2.dp else 4.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)
    ) {
        Text(
            text = country.flagEmoji,
            fontSize = if (compact) 12.sp else 14.sp
        )
        if (showName) {
            Text(
                text = country.localizedName(language),
                style = if (compact) {
                    MaterialTheme.typography.labelSmall
                } else {
                    MaterialTheme.typography.labelMedium
                },
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CountryFlagInline(
    countryCode: String?,
    modifier: Modifier = Modifier,
    sizeSp: Int = 14
) {
    val flag = CountryCatalog.countryCodeToFlagEmoji(countryCode)
    if (flag.isNotEmpty()) {
        Text(
            text = flag,
            fontSize = sizeSp.sp,
            modifier = modifier
        )
    }
}

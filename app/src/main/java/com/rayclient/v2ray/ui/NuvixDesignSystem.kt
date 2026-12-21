package com.rayclient.v2ray.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Core Nuvix VPN Futuristic Glassmorphic Design System (v3.5.0).
 * All screens (Home, Servers, Network, Settings) inherit colors, glass surfaces,
 * glow badges, sparklines, and navigation chrome from this single source of truth.
 */
object NuvixColors {
    // Primary Brand & Semantic Accents
    val Emerald = Color(0xFF00B87A)
    val EmeraldBright = Color(0xFF00E59B)
    val EmeraldDeep = Color(0xFF043D34)
    val TealDark = Color(0xFF0E3A35)
    val TealSurface = Color(0xFF144B45)

    // Metric Semantic Colors (strictly consistent across app)
    val Download = Color(0xFF00B87A)
    val Upload = Color(0xFF0284C7)
    val UploadBright = Color(0xFF38BDF8)
    val Jitter = Color(0xFF8B5CF6)
    val PacketLoss = Color(0xFFEA580C)
    val PacketLossBright = Color(0xFFF59E0B)
    val Danger = Color(0xFFEF4444)

    // Light Mint/Cyan Atmospheric Palette (Default Futuristic Theme)
    val LightBgTop = Color(0xFFF1FDFB)
    val LightBgMid = Color(0xFFC2F3EA)
    val LightBgBottom = Color(0xFFDDF7F3)
    val LightGlass = Color(0xA6FFFFFF)
    val LightGlassStrong = Color(0xCCFFFFFF)
    val LightGlassBorder = Color(0xD9FFFFFF)
    val LightTextPrimary = Color(0xFF0A2422)
    val LightTextSecondary = Color(0xFF3F615D)

    // Dark Emerald-Slate Atmospheric Palette
    val DarkBgTop = Color(0xFF071615)
    val DarkBgMid = Color(0xFF0C2623)
    val DarkBgBottom = Color(0xFF081918)
    val DarkGlass = Color(0xB8102A27)
    val DarkGlassBorder = Color(0x3D6EE7B7)
    val DarkTextPrimary = Color(0xFFECFDF5)
    val DarkTextSecondary = Color(0xFF91B7AE)

    fun glassColor(isDark: Boolean): Color = if (isDark) DarkGlass else LightGlass
    fun glassBorder(isDark: Boolean): Color = if (isDark) DarkGlassBorder else LightGlassBorder
}

/**
 * Full-screen atmospheric mint/cyan (light) or deep emerald (dark) gradient canvas
 * with subtle diagonal luminous glow sweeps. Pure native Compose (no bitmap background).
 */
@Composable
fun NuvixMeshBackground(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (isDark) {
                        listOf(NuvixColors.DarkBgTop, NuvixColors.DarkBgMid, NuvixColors.DarkBgBottom)
                    } else {
                        listOf(NuvixColors.LightBgTop, NuvixColors.LightBgMid, NuvixColors.LightBgBottom)
                    }
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Upper-right diagonal soft cyan sheen
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(Color(0x2800E59B), Color.Transparent)
                    } else {
                        listOf(Color(0x88FFFFFF), Color.Transparent)
                    },
                    center = Offset(w * 0.88f, h * 0.08f),
                    radius = w * 0.72f
                ),
                center = Offset(w * 0.88f, h * 0.08f),
                radius = w * 0.72f
            )
            // Center-behind-button emerald ambient aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(Color(0x3000B87A), Color.Transparent)
                    } else {
                        listOf(Color(0x6640E0C8), Color.Transparent)
                    },
                    center = Offset(w * 0.50f, h * 0.30f),
                    radius = w * 0.65f
                ),
                center = Offset(w * 0.50f, h * 0.30f),
                radius = w * 0.65f
            )
            // Lower soft blue-teal balance glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(Color(0x1F0284C7), Color.Transparent)
                    } else {
                        listOf(Color(0x4580D8FF), Color.Transparent)
                    },
                    center = Offset(w * 0.15f, h * 0.80f),
                    radius = w * 0.65f
                ),
                center = Offset(w * 0.15f, h * 0.80f),
                radius = w * 0.65f
            )
        }
        content()
    }
}

/**
 * Reusable translucent Glassmorphic card with thin crisp luminous border.
 */
@Composable
fun NuvixGlassCard(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    accentTint: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val bg = NuvixColors.glassColor(isDark)
    val border = accentTint?.copy(alpha = if (isDark) 0.35f else 0.28f) ?: NuvixColors.glassBorder(isDark)
    val clickableMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Surface(
        shape = shape,
        color = bg,
        border = BorderStroke(1.dp, border),
        shadowElevation = if (isDark) 0.dp else 2.dp,
        modifier = modifier
            .clip(shape)
            .then(clickableMod)
    ) {
        Box(content = content)
    }
}

/**
 * Layered glowing circular icon badge matching the reference Home metrics.
 */
@Composable
fun NuvixGlowBadge(
    icon: ImageVector,
    color: Color,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .background(color.copy(alpha = 0.18f), CircleShape)
            .border(1.dp, color.copy(alpha = 0.30f), CircleShape)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size * 0.72f)
                .shadow(4.dp, CircleShape, ambientColor = color, spotColor = color)
                .background(
                    Brush.linearGradient(
                        listOf(color, color.copy(alpha = 0.78f))
                    ),
                    CircleShape
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Smooth native Compose Canvas sparkline with translucent vertical area gradient.
 */
@Composable
fun NuvixSparkline(
    points: List<Float>,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val data = if (points.size >= 2) points else listOf(0.18f, 0.24f, 0.19f, 0.28f, 0.22f, 0.34f, 0.26f)
        val maxVal = (data.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val minVal = 0f
        val span = (maxVal - minVal).coerceAtLeast(1f)
        val stepX = w / (data.size - 1).coerceAtLeast(1)

        val coords = data.mapIndexed { idx, v ->
            val norm = ((v - minVal) / span).coerceIn(0.08f, 0.90f)
            Offset(idx * stepX, h - (norm * h * 0.82f))
        }

        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 1 until coords.size) {
                val prev = coords[i - 1]
                val cur = coords[i]
                val cx = (prev.x + cur.x) / 2f
                cubicTo(cx, prev.y, cx, cur.y, cur.x, cur.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, h)
            lineTo(coords.first().x, h)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(color.copy(alpha = 0.36f), color.copy(alpha = 0.04f))
            )
        )
        drawPath(
            path = linePath,
            color = color,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Subtle native dotted world-halo wave painted behind the Home power button.
 */
@Composable
fun NuvixHeroBackdrop(
    glowColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        // Subtle curved aura wave ribbons
        val wave = Path().apply {
            moveTo(0f, h * 0.68f)
            cubicTo(w * 0.25f, h * 0.84f, w * 0.72f, h * 0.56f, w, h * 0.72f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = wave,
            brush = Brush.verticalGradient(
                colors = listOf(glowColor.copy(alpha = 0.14f), Color.Transparent)
            )
        )

        // Minimal futuristic dot grid simulating subtle global map ambience
        val cols = 22
        val rows = 8
        val dx = w / cols
        val dy = h / (rows + 2)
        for (r in 1..rows) {
            for (c in 1 until cols) {
                val px = c * dx
                val py = r * dy
                val dist = kotlin.math.hypot((px - cx) / (w * 0.48f), (py - cy) / (h * 0.48f))
                if (dist in 0.32f..1.02f) {
                    val alpha = ((1.05f - dist) * 0.16f).coerceIn(0.02f, 0.14f)
                    drawCircle(
                        color = glowColor.copy(alpha = alpha),
                        radius = 1.6.dp.toPx(),
                        center = Offset(px, py)
                    )
                }
            }
        }
    }
}

/**
 * Floating dark-emerald pill bottom navigation bar matching the reference design.
 */
data class NuvixNavItem(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit
)

@Composable
fun NuvixFloatingBottomNav(
    items: List<NuvixNavItem>,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            shadowElevation = 10.dp,
            color = Color.Transparent,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color(0xFF0C3632), Color(0xFF134B45), Color(0xFF0C3632))
                    ),
                    shape = RoundedCornerShape(28.dp)
                )
                .border(1.dp, Color(0x3D6EE7B7), RoundedCornerShape(28.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                items.forEachIndexed { idx, item ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(onClick = item.onClick)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(if (item.selected) 62.dp else 40.dp)
                                .height(30.dp)
                                .then(
                                    if (item.selected) {
                                        Modifier
                                            .shadow(8.dp, RoundedCornerShape(999.dp), ambientColor = NuvixColors.EmeraldBright, spotColor = NuvixColors.EmeraldBright)
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(Color(0xFF00C987), Color(0xFF009D6C))
                                                ),
                                                RoundedCornerShape(999.dp)
                                            )
                                    } else Modifier
                                )
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = if (item.selected) Color.White else Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            fontSize = 11.sp,
                            fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (item.selected) Color.White else Color.White.copy(alpha = 0.75f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (idx < items.lastIndex && !item.selected && !items[idx + 1].selected) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(22.dp)
                                .background(Color.White.copy(alpha = 0.14f))
                        )
                    }
                }
            }
        }
    }
}

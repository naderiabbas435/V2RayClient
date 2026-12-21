package com.rayclient.v2ray.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Refined Nuvix VPN Glassmorphic & Controlled Neon Design System (v3.5.2).
 * Lightweight pure Compose Canvas/Brush rendering — zero heavy blur/shadow shaders.
 */
object NuvixColors {
    // Primary Brand & Semantic Accents
    val Emerald = Color(0xFF00B87A)
    val EmeraldBright = Color(0xFF00F2A4)
    val EmeraldDeep = Color(0xFF043D34)
    val TealDark = Color(0xFF082E29)
    val TealSurface = Color(0xFF104942)

    // Strict Semantic Metric Colors
    val Download = Color(0xFF00B87A)
    val Upload = Color(0xFF0284C7)
    val UploadBright = Color(0xFF38BDF8)
    val Jitter = Color(0xFF8B5CF6)
    val PacketLoss = Color(0xFFEA580C)
    val PacketLossBright = Color(0xFFF59E0B)
    val Danger = Color(0xFFEF4444)

    // Rich Mint / Turquoise Atmospheric Palette
    val LightBgTop = Color(0xFFE7FAF7)
    val LightBgUpperMid = Color(0xFF9CE9D8)
    val LightBgMid = Color(0xFF7CDAC7)
    val LightBgLowerMid = Color(0xFFC0F1E7)
    val LightBgBottom = Color(0xFFDDF6F2)
    val LightGlassStrong = Color(0xCCFFFFFF)
    val LightGlassBorder = Color(0xCCFFFFFF)
    val LightTextPrimary = Color(0xFF072320)
    val LightTextSecondary = Color(0xFF325954)

    // Dark Emerald-Slate Atmospheric Palette
    val DarkBgTop = Color(0xFF051413)
    val DarkBgMid = Color(0xFF0B2A26)
    val DarkBgBottom = Color(0xFF061716)
    val DarkGlassBorder = Color(0x456EE7B7)
    val DarkTextPrimary = Color(0xFFECFDF5)
    val DarkTextSecondary = Color(0xFF91B7AE)

    fun glassBrush(isDark: Boolean): Brush = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xC00F322E), Color(0xA608201D)))
    } else {
        Brush.verticalGradient(listOf(Color(0xADFFFFFF), Color(0x66DAF7F1)))
    }

    fun glassBorder(isDark: Boolean): Color = if (isDark) DarkGlassBorder else LightGlassBorder
}

/**
 * Rich mint-turquoise atmospheric gradient canvas with subtle diagonal light sheen & emerald aura.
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
                        listOf(
                            NuvixColors.LightBgTop,
                            NuvixColors.LightBgUpperMid,
                            NuvixColors.LightBgMid,
                            NuvixColors.LightBgLowerMid,
                            NuvixColors.LightBgBottom
                        )
                    }
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Soft upper-right sheen
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isDark) listOf(Color(0x2200E59B), Color.Transparent)
                    else listOf(Color(0xA6FFFFFF), Color.Transparent),
                    center = Offset(w * 0.92f, h * 0.05f),
                    radius = w * 0.70f
                ),
                center = Offset(w * 0.92f, h * 0.05f),
                radius = w * 0.70f
            )

            // Centered atmospheric glow behind Connect hero
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isDark) listOf(Color(0x3000D08E), Color.Transparent)
                    else listOf(Color(0x7832DCBA), Color.Transparent),
                    center = Offset(w * 0.50f, h * 0.28f),
                    radius = w * 0.68f
                ),
                center = Offset(w * 0.50f, h * 0.28f),
                radius = w * 0.68f
            )

            // Subtle lower-left cool cyan balance glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isDark) listOf(Color(0x1E0284C7), Color.Transparent)
                    else listOf(Color(0x4873D2FF), Color.Transparent),
                    center = Offset(w * 0.14f, h * 0.80f),
                    radius = w * 0.65f
                ),
                center = Offset(w * 0.14f, h * 0.80f),
                radius = w * 0.65f
            )
        }
        content()
    }
}

/**
 * Pure translucent glass card with subtle luminous top-edge neon rim.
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
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            if (isDark) Color(0x66A7F3D0) else Color(0xF0FFFFFF),
            accentTint?.copy(alpha = if (isDark) 0.45f else 0.38f) ?: NuvixColors.glassBorder(isDark).copy(alpha = 0.55f)
        )
    )
    val bgBrush = if (accentTint != null && !isDark) {
        Brush.verticalGradient(listOf(Color(0xB8FFFFFF), accentTint.copy(alpha = 0.11f)))
    } else if (accentTint != null && isDark) {
        Brush.verticalGradient(listOf(Color(0xC70F322E), accentTint.copy(alpha = 0.18f)))
    } else {
        NuvixColors.glassBrush(isDark)
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(bgBrush, shape)
            .border(1.1.dp, borderBrush, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content
    )
}

/**
 * Controlled Neon Glowing Circle Badge for metrics (Download/Upload/Jitter/Packet Loss).
 */
@Composable
fun NuvixGlowBadge(
    icon: ImageVector,
    color: Color,
    size: Dp = 38.dp,
    iconSize: Dp = 19.dp
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .background(
                Brush.radialGradient(
                    listOf(color.copy(alpha = 0.45f), color.copy(alpha = 0.14f), Color.Transparent)
                ),
                CircleShape
            )
            .border(1.dp, color.copy(alpha = 0.45f), CircleShape)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size * 0.72f)
                .background(
                    Brush.verticalGradient(listOf(color.copy(alpha = 0.92f), color)),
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
 * Smooth live sparkline with controlled dual-pass neon glow (lightweight, zero blur shader).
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

        val data = if (points.size >= 2) points else listOf(0.18f, 0.24f, 0.20f, 0.30f, 0.24f, 0.38f, 0.28f)
        val maxVal = (data.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val stepX = w / (data.size - 1).coerceAtLeast(1)

        val coords = data.mapIndexed { idx, v ->
            val norm = (v / maxVal).coerceIn(0.10f, 0.86f)
            Offset(idx * stepX, h - (norm * h * 0.80f))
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
                colors = listOf(color.copy(alpha = 0.42f), color.copy(alpha = 0.03f))
            )
        )
        // Soft neon outer halo pass
        drawPath(
            path = linePath,
            color = color.copy(alpha = 0.28f),
            style = Stroke(width = 5.5.dp.toPx(), cap = StrokeCap.Round)
        )
        // Crisp primary neon line
        drawPath(
            path = linePath,
            color = color,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Refined, delicate dotted world map silhouette + subtle concentric tech rings behind Connect button.
 * Clean, minimal, no messy wave lines.
 */
private val WORLD_MAP_ROWS = arrayOf(
    "00000011111000000000000111000000000000000000",
    "00001111111111000000011111111111100000000000",
    "00011111111110000001111111111111111110000000",
    "00001111111000000001111111111111111100000000",
    "00000111100000000001111111111111110000000000",
    "00000011000000000000111111111111100000000000",
    "00000001110000000000111111011110000000000000",
    "00000000111100000000011110001001100000000000",
    "00000000111110000000011110000000011100000000",
    "00000000011100000000001100000000111110000000",
    "00000000011000000000001100000000111100000000",
    "00000000001000000000000000000000001000000000"
)

@Composable
fun NuvixHeroBackdrop(
    glowColor: Color,
    isConnected: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.40f

        // Delicate, evenly-spaced world map dots with edge fade
        val rows = WORLD_MAP_ROWS.size
        val cols = WORLD_MAP_ROWS[0].length
        val padX = w * 0.02f
        val padY = h * 0.05f
        val cellW = (w - padX * 2f) / cols
        val cellH = (h * 0.72f) / rows
        val dotRadius = minOf(cellW, cellH) * 0.19f

        for (r in 0 until rows) {
            val line = WORLD_MAP_ROWS[r]
            for (c in 0 until cols) {
                if (line[c] == '1') {
                    val px = padX + c * cellW + cellW / 2f
                    val py = padY + r * cellH + cellH / 2f
                    val dist = kotlin.math.hypot((px - cx) / (w * 0.52f), (py - cy) / (h * 0.52f))
                    val edgeFade = (1.1f - dist).coerceIn(0.25f, 1.0f)
                    val baseAlpha = if (isConnected) 0.19f else 0.12f
                    drawCircle(
                        color = Color(0xFF0A6D5C).copy(alpha = baseAlpha * edgeFade),
                        radius = dotRadius,
                        center = Offset(px, py)
                    )
                }
            }
        }

        // Subtle futuristic concentric tech rings centered behind Connect button
        val rInner = minOf(w, h) * 0.36f
        val rOuter = minOf(w, h) * 0.44f
        drawCircle(
            color = glowColor.copy(alpha = if (isConnected) 0.22f else 0.12f),
            radius = rInner,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx())
        )
        drawCircle(
            color = glowColor.copy(alpha = if (isConnected) 0.12f else 0.06f),
            radius = rOuter,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

/**
 * Compact Dark-Glass Floating Emerald Bottom Navigation Bar with neon active glow.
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
    val barShape = RoundedCornerShape(26.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(barShape)
                .background(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color(0xF2062420), Color(0xF20E413B), Color(0xF2062420))
                    ),
                    shape = barShape
                )
                .border(1.dp, Color(0x5A6EE7B7), barShape)
                .padding(horizontal = 6.dp, vertical = 5.dp),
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
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = item.onClick)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (item.selected) {
                            // Subtle radial neon emerald glow behind active pill
                            Box(
                                modifier = Modifier
                                    .width(74.dp)
                                    .height(34.dp)
                                    .background(
                                        Brush.radialGradient(
                                            listOf(NuvixColors.EmeraldBright.copy(alpha = 0.42f), Color.Transparent)
                                        ),
                                        RoundedCornerShape(999.dp)
                                    )
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(if (item.selected) 64.dp else 38.dp)
                                .height(28.dp)
                                .then(
                                    if (item.selected) {
                                        Modifier
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(Color(0xFF00DB93), Color(0xFF009B6A))
                                                ),
                                                RoundedCornerShape(999.dp)
                                            )
                                            .border(1.dp, Color(0x99A7F3D0), RoundedCornerShape(999.dp))
                                    } else Modifier
                                )
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = if (item.selected) Color.White else Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = item.label,
                        fontSize = 10.5.sp,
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
                            .height(20.dp)
                            .background(Color.White.copy(alpha = 0.16f))
                    )
                }
            }
        }
    }
}

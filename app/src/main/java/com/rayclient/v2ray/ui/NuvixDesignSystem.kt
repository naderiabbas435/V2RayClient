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
 * Pixel-faithful Nuvix VPN Glassmorphic Design System (v3.5.1).
 * Uses pure Brush/Box glass rendering (zero nested Surface elevation artifacts / white inner boxes).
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

    // Rich Mint / Turquoise Atmospheric Palette (matches reference 35ecfd88.png)
    val LightBgTop = Color(0xFFE7FAF7)
    val LightBgUpperMid = Color(0xFF9EEAD9)
    val LightBgMid = Color(0xFF7FDCC9)
    val LightBgLowerMid = Color(0xFFC5F3EA)
    val LightBgBottom = Color(0xFFDFF7F3)
    val LightGlassStrong = Color(0xCCFFFFFF)
    val LightGlassBorder = Color(0xCCFFFFFF)
    val LightTextPrimary = Color(0xFF072320)
    val LightTextSecondary = Color(0xFF325954)

    // Dark Emerald-Slate Atmospheric Palette
    val DarkBgTop = Color(0xFF051413)
    val DarkBgMid = Color(0xFF0B2A26)
    val DarkBgBottom = Color(0xFF061716)
    val DarkGlassBorder = Color(0x406EE7B7)
    val DarkTextPrimary = Color(0xFFECFDF5)
    val DarkTextSecondary = Color(0xFF91B7AE)

    fun glassBrush(isDark: Boolean): Brush = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xB80E2F2B), Color(0x9E08201D)))
    } else {
        Brush.verticalGradient(listOf(Color(0x99FFFFFF), Color(0x55DCF8F2)))
    }

    fun glassBorder(isDark: Boolean): Color = if (isDark) DarkGlassBorder else LightGlassBorder
}

/**
 * Rich mint-turquoise gradient canvas with diagonal frosted light ribbons & radial emerald glow.
 * Pure native Compose Canvas — zero bitmap background.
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

            // Soft diagonal upper-right luminous sheen
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isDark) listOf(Color(0x2800E59B), Color.Transparent)
                    else listOf(Color(0xAAFFFFFF), Color.Transparent),
                    center = Offset(w * 0.90f, h * 0.06f),
                    radius = w * 0.72f
                ),
                center = Offset(w * 0.90f, h * 0.06f),
                radius = w * 0.72f
            )

            // Vivid turquoise-emerald center aura behind Connect button
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isDark) listOf(Color(0x3800D08E), Color.Transparent)
                    else listOf(Color(0x8835DFBE), Color.Transparent),
                    center = Offset(w * 0.50f, h * 0.28f),
                    radius = w * 0.68f
                ),
                center = Offset(w * 0.50f, h * 0.28f),
                radius = w * 0.68f
            )

            // Diagonal silk ribbon sweep behind metrics
            val ribbon = Path().apply {
                moveTo(0f, h * 0.44f)
                cubicTo(w * 0.30f, h * 0.52f, w * 0.70f, h * 0.38f, w, h * 0.46f)
                lineTo(w, h * 0.64f)
                cubicTo(w * 0.70f, h * 0.56f, w * 0.30f, h * 0.70f, 0f, h * 0.62f)
                close()
            }
            drawPath(
                path = ribbon,
                brush = Brush.horizontalGradient(
                    colors = if (isDark) listOf(Color(0x1400E59B), Color(0x0A0284C7))
                    else listOf(Color(0x55FFFFFF), Color(0x337CE8D8))
                )
            )

            // Subtle lower-left cool cyan balance glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isDark) listOf(Color(0x220284C7), Color.Transparent)
                    else listOf(Color(0x5573D2FF), Color.Transparent),
                    center = Offset(w * 0.14f, h * 0.78f),
                    radius = w * 0.65f
                ),
                center = Offset(w * 0.14f, h * 0.78f),
                radius = w * 0.65f
            )
        }
        content()
    }
}

/**
 * Pure translucent glass card — NO inner Surface elevation rectangle!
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
    val borderColor = accentTint?.copy(alpha = if (isDark) 0.42f else 0.34f) ?: NuvixColors.glassBorder(isDark)
    val bgBrush = if (accentTint != null && !isDark) {
        Brush.verticalGradient(listOf(Color(0xA6FFFFFF), accentTint.copy(alpha = 0.09f)))
    } else if (accentTint != null && isDark) {
        Brush.verticalGradient(listOf(Color(0xBF0F302C), accentTint.copy(alpha = 0.16f)))
    } else {
        NuvixColors.glassBrush(isDark)
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(bgBrush, shape)
            .border(1.dp, borderColor, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content
    )
}

/**
 * Multi-layered glowing circular badge (matches Download/Upload/Jitter/Packet Loss badges).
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
            .background(
                Brush.radialGradient(listOf(color.copy(alpha = 0.34f), color.copy(alpha = 0.06f))),
                CircleShape
            )
            .border(1.dp, color.copy(alpha = 0.38f), CircleShape)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size * 0.72f)
                .background(
                    Brush.verticalGradient(listOf(color.copy(alpha = 0.95f), color)),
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

        val data = if (points.size >= 2) points else listOf(0.18f, 0.24f, 0.20f, 0.30f, 0.24f, 0.38f, 0.28f)
        val maxVal = (data.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val stepX = w / (data.size - 1).coerceAtLeast(1)

        val coords = data.mapIndexed { idx, v ->
            val norm = (v / maxVal).coerceIn(0.10f, 0.88f)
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
                colors = listOf(color.copy(alpha = 0.42f), color.copy(alpha = 0.04f))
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
 * Real Equirectangular Dotted World Map Silhouette + glowing silk wave behind the Connect button.
 * Pure native Compose Canvas vector dots (zero bitmap).
 */
private val WORLD_MAP_ROWS = arrayOf(
    "0000000111110000000000011100000000000000",
    "0000111111111100000001111111111100000000",
    "0001111111111000001111111111111111100000",
    "0000111111100000001111111111111111000000",
    "0000011110000000001111111111111100000000",
    "0000001100000000000111111111111000000000",
    "0000000111000000000111111011100000000000",
    "0000000011110000000011110001001100000000",
    "0000000011111000000011110000000011100000",
    "0000000001110000000001100000000111100000",
    "0000000001100000000001100000000111000000",
    "0000000000100000000000000000000000000000"
)

@Composable
fun NuvixHeroBackdrop(
    glowColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Subtle dotted world map across hero width
        val rows = WORLD_MAP_ROWS.size
        val cols = WORLD_MAP_ROWS[0].length
        val padX = w * 0.02f
        val padY = h * 0.06f
        val cellW = (w - padX * 2f) / cols
        val cellH = (h * 0.72f) / rows
        val dotRadius = minOf(cellW, cellH) * 0.28f

        for (r in 0 until rows) {
            val line = WORLD_MAP_ROWS[r]
            for (c in 0 until cols) {
                if (line[c] == '1') {
                    val px = padX + c * cellW + cellW / 2f
                    val py = padY + r * cellH + cellH / 2f
                    drawCircle(
                        color = Color(0xFF0A6D5C).copy(alpha = 0.20f),
                        radius = dotRadius,
                        center = Offset(px, py)
                    )
                }
            }
        }

        // Luminous emerald/cyan silk wave sweeping under the button & timer
        val wave1 = Path().apply {
            moveTo(0f, h * 0.72f)
            cubicTo(w * 0.28f, h * 0.90f, w * 0.68f, h * 0.56f, w, h * 0.76f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = wave1,
            brush = Brush.verticalGradient(
                colors = listOf(glowColor.copy(alpha = 0.24f), Color.Transparent)
            )
        )
        val waveStroke = Path().apply {
            moveTo(0f, h * 0.72f)
            cubicTo(w * 0.28f, h * 0.90f, w * 0.68f, h * 0.56f, w, h * 0.76f)
        }
        drawPath(
            path = waveStroke,
            color = glowColor.copy(alpha = 0.36f),
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Dark-Glass Floating Emerald Bottom Navigation Bar (matches reference 35ecfd88.png).
 * Pure Box/Brush chrome — zero inner white box artifacts.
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
    val barShape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(barShape)
                .background(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color(0xF0062622), Color(0xF00D3F39), Color(0xF0062622))
                    ),
                    shape = barShape
                )
                .border(1.dp, Color(0x556EE7B7), barShape)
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
                            .width(if (item.selected) 68.dp else 40.dp)
                            .height(30.dp)
                            .then(
                                if (item.selected) {
                                    Modifier
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color(0xFF00D68F), Color(0xFF009B6A))
                                            ),
                                            RoundedCornerShape(999.dp)
                                        )
                                        .border(1.dp, Color(0x88A7F3D0), RoundedCornerShape(999.dp))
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
                            .background(Color.White.copy(alpha = 0.16f))
                    )
                }
            }
        }
    }
}

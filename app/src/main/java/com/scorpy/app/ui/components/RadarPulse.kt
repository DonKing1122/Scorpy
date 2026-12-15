package com.scorpy.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.scorpy.app.R
import kotlin.math.PI
import kotlin.math.sin

private val DefaultRadarBlips = listOf(
    Color(0xFFD97706),
    Color(0xFF0E8F86),
    Color(0xFFBE3455),
)

/** Relative positions of up to five contacts around the radar ring. */
private val RadarBlipOffsets = listOf(
    Offset(-0.32f, -0.17f),
    Offset(0.29f, 0.20f),
    Offset(0.12f, -0.40f),
    Offset(-0.34f, 0.26f),
    Offset(0.35f, -0.24f),
)

/**
 * Radar with three expanding pulses, a rotating sweep and live contact blips.
 * The scorpion app icon sits in the center. Used on the welcome screen, splash and Nearby tab.
 *
 * @param blipColors avatar colors of the contacts to show. Each color draws one breathing blip
 * (up to five). Pass an empty list or [showBlips] = false to draw a clean radar.
 */
@Composable
fun RadarPulse(
    modifier: Modifier = Modifier,
    showBlips: Boolean = true,
    blipColors: List<Color> = DefaultRadarBlips,
    markSize: Dp = 50.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val description = stringResource(R.string.cd_radar)
    val transition = rememberInfiniteTransition(label = "radar")
    val wave by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "radar-wave",
    )
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "radar-rotation",
    )

    val primary = scheme.primary
    val ringColor = scheme.primary.copy(alpha = 0.17f)

    Box(
        modifier = modifier.semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = this.center
            val radius = size.minDimension / 2f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.20f),
                        primary.copy(alpha = 0.06f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )

            // Static range rings.
            listOf(0.42f, 0.65f, 0.88f).forEach { factor ->
                drawCircle(
                    color = ringColor,
                    radius = radius * factor,
                    center = center,
                    style = Stroke(width = 1.2.dp.toPx()),
                )
            }

            // Expanding waves.
            repeat(3) { index ->
                val phase = (wave + index / 3f) % 1f
                drawCircle(
                    color = primary.copy(alpha = (1f - phase) * 0.32f),
                    radius = radius * (0.26f + 0.62f * phase),
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }

            // Rotating sweep wedge.
            rotate(degrees = rotation, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            primary.copy(alpha = 0.12f),
                            primary.copy(alpha = 0.30f),
                            Color.Transparent,
                        ),
                        center = center,
                    ),
                    startAngle = -90f,
                    sweepAngle = 76f,
                    useCenter = true,
                    topLeft = Offset(center.x - radius * 0.88f, center.y - radius * 0.88f),
                    size = Size(radius * 1.76f, radius * 1.76f),
                )
            }

            if (showBlips) {
                val colors = blipColors.ifEmpty { DefaultRadarBlips }
                colors.take(RadarBlipOffsets.size).forEachIndexed { index, color ->
                    val offset = RadarBlipOffsets[index]
                    val angle = (wave * 2f * PI + index * 1.7f).toFloat()
                    val breath = 0.86f + 0.14f * sin(angle)
                    val position = center + Offset(offset.x * radius, offset.y * radius)
                    drawCircle(
                        color = color.copy(alpha = 0.20f),
                        radius = radius * 0.060f * breath,
                        center = position,
                    )
                    drawCircle(
                        color = color,
                        radius = radius * 0.032f,
                        center = position,
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.9f),
                        radius = radius * 0.011f,
                        center = position,
                    )
                }
            }

            // Center medallion that wraps the app icon tile.
            val medallionRadius = markSize.toPx() / 2f + 7.dp.toPx()
            drawCircle(
                color = scheme.surfaceContainerLowest.copy(alpha = 0.96f),
                radius = medallionRadius,
                center = center,
            )
            drawCircle(
                color = primary.copy(alpha = 0.42f),
                radius = medallionRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx()),
            )
        }

        ScorpyMark(modifier = Modifier.size(markSize))
    }
}

/** Small breathing halo used around success check marks and the splash logo. */
@Composable
fun PulseHalo(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val transition = rememberInfiniteTransition(label = "halo")
    val wave by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "halo-wave",
    )
    Canvas(modifier = modifier) {
        val center = this.center
        val radius = size.minDimension / 2f
        repeat(2) { index ->
            val phase = (wave + index / 2f) % 1f
            drawCircle(
                color = color.copy(alpha = (1f - phase) * 0.28f),
                radius = radius * (0.48f + 0.48f * phase),
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}

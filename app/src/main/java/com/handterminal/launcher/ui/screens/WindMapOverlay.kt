package com.handterminal.launcher.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.domain.model.WeatherSnapshot
import com.handterminal.launcher.ui.theme.TerminalTheme
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val WIND_PARTICLE_COUNT = 56
private const val WIND_LOOP_MS = 4_800

private data class WindParticleSeed(
    val startX: Float,
    val startY: Float,
    val phaseOffset: Float,
    val cycles: Int,
    val lengthScale: Float,
)

/**
 * Non-interactive animated particle flow overlay showing wind velocity and direction over the map.
 * Meteorological [windDirectionDegrees] (where wind blows from) is converted to travel direction
 * `(deg + 180) % 360`.
 */
@Composable
fun WindParticleOverlay(
    windKmh: Double,
    windDirectionDegrees: Double,
    paused: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val seeds = remember {
        val rng = Random(1337)
        List(WIND_PARTICLE_COUNT) { idx ->
            WindParticleSeed(
                startX = rng.nextFloat(),
                startY = rng.nextFloat(),
                phaseOffset = rng.nextFloat(),
                cycles = if (idx % 3 == 0) 2 else 1,
                lengthScale = 0.75f + rng.nextFloat() * 0.5f,
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "wind_flow")
    val flowPhase by if (paused) {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = WIND_LOOP_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wind_flow_phase",
        )
    }

    val travelRad = Math.toRadians((windDirectionDegrees + 180.0) % 360.0)
    val dirX = sin(travelRad).toFloat()
    val dirY = -cos(travelRad).toFloat()
    val speedRatio = (windKmh.toFloat().coerceIn(0f, 80f) / 80f)
    val travelSpan = 0.18f + speedRatio * 0.56f

    Canvas(modifier = modifier.testTag("wind_particle_overlay")) {
        val trailLengthPx = (10f + speedRatio * 24f).dp.toPx()
        val strokeWidthPx = 1.4.dp.toPx()

        for (seed in seeds) {
            val life = (flowPhase * seed.cycles + seed.phaseOffset) % 1f
            val fadeAlpha = when {
                life < 0.15f -> life / 0.15f
                life > 0.75f -> (1f - life) / 0.25f
                else -> 1f
            }.coerceIn(0f, 1f)

            val distance = life * travelSpan
            val headX = wrapUnit(seed.startX + dirX * distance) * size.width
            val headY = wrapUnit(seed.startY + dirY * distance) * size.height
            val tailLen = trailLengthPx * seed.lengthScale
            val tailX = headX - dirX * tailLen
            val tailY = headY - dirY * tailLen

            drawLine(
                color = palette.accent.copy(alpha = 0.68f * fadeAlpha),
                start = Offset(tailX, tailY),
                end = Offset(headX, headY),
                strokeWidth = strokeWidthPx,
                cap = StrokeCap.Round,
            )
        }
    }
}

/**
 * Corner circular tactical wind rose HUD showing cardinal ticks, travel flow arrow,
 * meteorological bearing, wind speed, and gust speed.
 */
@Composable
fun WindRoseHud(
    weather: WeatherSnapshot?,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography

    val windKmh = weather?.windKmh
    val windDir = weather?.windDirectionDegrees ?: 0.0
    val gustsKmh = weather?.windGustsKmh ?: 0.0
    val travelRad = Math.toRadians((windDir + 180.0) % 360.0)
    val dirX = sin(travelRad).toFloat()
    val dirY = -cos(travelRad).toFloat()

    Column(
        modifier = modifier
            .background(palette.baseSurface.copy(alpha = 0.82f), CircleShape)
            .padding(4.dp)
            .testTag("wind_rose_hud"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .border(1.dp, palette.hairlineBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(56.dp)) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val outerR = size.minDimension * 0.44f
                val innerR = size.minDimension * 0.34f

                // Cardinal ticks (N, E, S, W)
                drawLine(palette.accent, Offset(cx, cy - outerR), Offset(cx, cy - innerR), strokeWidth = 1.5.dp.toPx())
                drawLine(palette.hairlineBorder, Offset(cx, cy + innerR), Offset(cx, cy + outerR), strokeWidth = 1.dp.toPx())
                drawLine(palette.hairlineBorder, Offset(cx + innerR, cy), Offset(cx + outerR, cy), strokeWidth = 1.dp.toPx())
                drawLine(palette.hairlineBorder, Offset(cx - outerR, cy), Offset(cx - innerR, cy), strokeWidth = 1.dp.toPx())

                if (weather != null) {
                    val shaftR = size.minDimension * 0.28f
                    val tip = Offset(cx + dirX * shaftR, cy + dirY * shaftR)
                    val tail = Offset(cx - dirX * shaftR * 0.65f, cy - dirY * shaftR * 0.65f)
                    drawLine(
                        color = palette.accent,
                        start = tail,
                        end = tip,
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    // Arrowhead wings
                    val wingLen = 5.dp.toPx()
                    val perpX = -dirY
                    val perpY = dirX
                    val wingBackX = tip.x - dirX * wingLen
                    val wingBackY = tip.y - dirY * wingLen
                    val headPath = Path().apply {
                        moveTo(tip.x, tip.y)
                        lineTo(wingBackX + perpX * (wingLen * 0.55f), wingBackY + perpY * (wingLen * 0.55f))
                        lineTo(wingBackX - perpX * (wingLen * 0.55f), wingBackY - perpY * (wingLen * 0.55f))
                        close()
                    }
                    drawPath(path = headPath, color = palette.accent)
                    drawCircle(color = palette.primaryText, radius = 2.dp.toPx(), center = Offset(cx, cy))
                }
            }
            if (weather != null) {
                BasicText(
                    text = formatCompassCardinal(windDir),
                    style = typography.ticker.copy(
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        color = palette.secondaryText,
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 3.dp),
                )
            }
        }

        if (windKmh == null) {
            BasicText(
                text = "-- KM/H",
                style = typography.ticker.copy(color = palette.secondaryText),
                maxLines = 1,
                softWrap = false,
            )
        } else {
            BasicText(
                text = "${formatCompassBearing(windDir)} ${windKmh.roundToInt()}",
                style = typography.ticker.copy(color = palette.primaryText),
                maxLines = 1,
                softWrap = false,
            )
            if (gustsKmh > windKmh + 1.0) {
                BasicText(
                    text = "G${gustsKmh.roundToInt()} KM/H",
                    style = typography.ticker.copy(color = palette.accent),
                    maxLines = 1,
                    softWrap = false,
                )
            } else {
                BasicText(
                    text = "KM/H",
                    style = typography.ticker.copy(color = palette.secondaryText),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** Formats meteorological bearing in degrees as 3-digit padded degrees with cardinal code (`045° NE`). */
fun formatCompassBearing(degrees: Double): String {
    val norm = ((degrees % 360.0) + 360.0) % 360.0
    val rounded = norm.roundToInt() % 360
    return String.format("%03d° %s", rounded, formatCompassCardinal(norm))
}

private fun formatCompassCardinal(degrees: Double): String {
    val norm = ((degrees % 360.0) + 360.0) % 360.0
    val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val idx = ((norm + 22.5) / 45.0).toInt() % 8
    return dirs[idx]
}

private fun wrapUnit(value: Float): Float = when {
    value < 0f -> value + 1f
    value >= 1f -> value - 1f
    else -> value
}

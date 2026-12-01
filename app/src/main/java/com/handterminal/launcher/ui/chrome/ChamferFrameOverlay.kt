package com.handterminal.launcher.ui.chrome

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.handterminal.launcher.ui.theme.TerminalTheme
import kotlin.math.min

/**
 * Builds the 45-degree chamfered perimeter [Path] with side step indents and optional top cutout
 * contour inside `[0..width] x [0..height]`.
 */
fun buildChamferFramePath(
    width: Float,
    height: Float,
    chamferPx: Float,
    stepIndentPx: Float,
    stepDepthPx: Float,
    cutoutRects: List<Rect>,
): Path {
    val path = Path()
    if (width <= 0f || height <= 0f) return path

    val c = min(chamferPx, min(width, height) * 0.2f)
    val depth = min(stepDepthPx, width * 0.05f)
    val indentHalfSpan = min(stepIndentPx, height * 0.25f)
    val midY = height * 0.5f
    val stepTopY = (midY - indentHalfSpan).coerceAtLeast(c + depth + 4f)
    val stepBottomY = (midY + indentHalfSpan).coerceAtMost(height - c - depth - 4f)

    // Top-left chamfer start
    path.moveTo(0f, c)
    path.lineTo(c, 0f)

    // Optional top display cutout contour
    val topCutout = cutoutRects
        .filter { it.width > 0f && it.height > 0f && it.top <= height * 0.2f }
        .minByOrNull { it.top }

    if (topCutout != null) {
        val shoulder = min(depth * 2f, c)
        val notchLeft = topCutout.left.coerceIn(c + shoulder + 4f, width - c - shoulder - 20f)
        val notchRight = topCutout.right.coerceIn(notchLeft + 16f, width - c - shoulder - 4f)
        val notchDrop = topCutout.bottom.coerceIn(4f, height * 0.14f)
        val diag = min(shoulder, notchDrop)

        path.lineTo((notchLeft - diag).coerceAtLeast(c), 0f)
        path.lineTo(notchLeft, diag)
        if (notchDrop > diag) {
            path.lineTo(notchLeft, notchDrop)
        }
        path.lineTo(notchRight, notchDrop)
        if (notchDrop > diag) {
            path.lineTo(notchRight, diag)
        }
        path.lineTo((notchRight + diag).coerceAtMost(width - c), 0f)
    }

    // Top-right corner chamfer
    path.lineTo(width - c, 0f)
    path.lineTo(width, c)

    // Right edge with inward machined step indent
    if (stepBottomY > stepTopY + depth * 2f) {
        path.lineTo(width, stepTopY)
        path.lineTo(width - depth, stepTopY + depth)
        path.lineTo(width - depth, stepBottomY - depth)
        path.lineTo(width, stepBottomY)
    }

    // Bottom-right corner chamfer
    path.lineTo(width, height - c)
    path.lineTo(width - c, height)

    // Bottom-left corner chamfer
    path.lineTo(c, height)
    path.lineTo(0f, height - c)

    // Left edge with inward machined step indent
    if (stepBottomY > stepTopY + depth * 2f) {
        path.lineTo(0f, stepBottomY)
        path.lineTo(depth, stepBottomY - depth)
        path.lineTo(depth, stepTopY + depth)
        path.lineTo(0f, stepTopY)
    }

    path.close()
    return path
}

/**
 * Draws the 1.35dp matte OLED chamfered perimeter bezel, pulsating charging power glow when charging,
 * and optional 16% peak lower-dock radial ambient wash inside `drawWithCache` to avoid per-frame allocations.
 */
@Composable
fun ChamferFrameOverlay(
    modifier: Modifier = Modifier,
    notchContourEnabled: Boolean = true,
    ambientWashEnabled: Boolean = true,
    isCharging: Boolean = false,
    alertPulseTrigger: Int = 0,
    cutoutRectsOverride: List<Rect>? = null,
) {
    val palette = TerminalTheme.palette
    val view = LocalView.current
    val resolvedCutouts: List<Rect> = if (!notchContourEnabled) {
        emptyList()
    } else {
        cutoutRectsOverride ?: view.rootWindowInsets?.displayCutout?.boundingRects?.map { r ->
            Rect(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
        }.orEmpty()
    }

    val infiniteTransition = rememberInfiniteTransition(label = "charging_frame_glow")
    val chargingGlow by if (isCharging) {
        infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "frame_glow_pulse",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val alertFlash = remember { Animatable(0f) }
    LaunchedEffect(alertPulseTrigger) {
        if (alertPulseTrigger > 0) {
            alertFlash.snapTo(1f)
            alertFlash.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val strokePx = 1.35.dp.toPx()
                val halfStroke = strokePx * 0.5f
                val chamferPx = 16.dp.toPx()
                val stepIndentPx = 56.dp.toPx()
                val stepDepthPx = 3.dp.toPx()
                val insetWidth = (size.width - strokePx).coerceAtLeast(0f)
                val insetHeight = (size.height - strokePx).coerceAtLeast(0f)

                val framePath = buildChamferFramePath(
                    width = insetWidth,
                    height = insetHeight,
                    chamferPx = chamferPx,
                    stepIndentPx = stepIndentPx,
                    stepDepthPx = stepDepthPx,
                    cutoutRects = resolvedCutouts.map {
                        Rect(
                            left = it.left - halfStroke,
                            top = (it.top - halfStroke).coerceAtLeast(0f),
                            right = it.right - halfStroke,
                            bottom = it.bottom - halfStroke,
                        )
                    },
                )
                framePath.translate(Offset(halfStroke, halfStroke))

                val frameStroke = Stroke(width = strokePx, join = StrokeJoin.Miter)
                val outerGlowStroke = Stroke(width = 4.5.dp.toPx(), join = StrokeJoin.Miter)
                val midGlowStroke = Stroke(width = 2.8.dp.toPx(), join = StrokeJoin.Miter)
                val accentColor = palette.accent
                val highlightColor = palette.highlight

                val washBrush = if (ambientWashEnabled && size.width > 0f && size.height > 0f) {
                    Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.16f),
                            accentColor.copy(alpha = 0.05f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.85f),
                        radius = size.width * 0.65f,
                    )
                } else {
                    null
                }

                onDrawBehind {
                    if (washBrush != null) {
                        drawRect(brush = washBrush)
                    }

                    val pulse = maxOf(
                        if (isCharging) chargingGlow else 0f,
                        alertFlash.value,
                    )
                    if (pulse > 0f && size.width > 0f && size.height > 0f) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.18f * pulse),
                                    accentColor.copy(alpha = 0.05f * pulse),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width * 0.5f, 0f),
                                radius = size.width * 0.75f,
                            ),
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    highlightColor.copy(alpha = 0.14f * pulse),
                                    accentColor.copy(alpha = 0.04f * pulse),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width * 0.5f, size.height),
                                radius = size.width * 0.7f,
                            ),
                        )

                        drawPath(
                            path = framePath,
                            color = accentColor.copy(alpha = 0.35f * pulse),
                            style = outerGlowStroke,
                        )
                        drawPath(
                            path = framePath,
                            color = highlightColor.copy(alpha = 0.28f * pulse),
                            style = midGlowStroke,
                        )
                    }

                    drawPath(
                        path = framePath,
                        color = accentColor.copy(alpha = (0.72f + 0.28f * pulse).coerceIn(0f, 1f)),
                        style = frameStroke,
                    )
                }
            },
    )
}

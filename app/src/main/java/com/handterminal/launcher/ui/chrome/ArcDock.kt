package com.handterminal.launcher.ui.chrome

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.handterminal.launcher.domain.model.ThumbstickDirection
import com.handterminal.launcher.ui.theme.TerminalTheme
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Maps a pointer offset `(dx, dy)` relative to the thumbstick center to a cardinal
 * [ThumbstickDirection] once radial displacement exceeds [thresholdPx].
 */
fun classifyThumbstickDirection(
    dx: Float,
    dy: Float,
    thresholdPx: Float,
): ThumbstickDirection? {
    if (hypot(dx, dy) < thresholdPx) return null
    return if (abs(dx) >= abs(dy)) {
        if (dx >= 0f) ThumbstickDirection.RIGHT else ThumbstickDirection.LEFT
    } else {
        if (dy >= 0f) ThumbstickDirection.DOWN else ThumbstickDirection.UP
    }
}

/**
 * Bottom curved bridge deck hosting the original 68dp central ring/nub button,
 * wired to toggle the sidebars open/closed.
 */
@Composable
fun ArcDock(
    sidebarsOpen: Boolean,
    onToggleSidebars: () -> Unit,
    modifier: Modifier = Modifier,
    isCharging: Boolean = false,
) {
    val palette = TerminalTheme.palette
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current

    val infiniteTransition = rememberInfiniteTransition(label = "dock_charging_glow")
    val chargingGlow by if (isCharging) {
        infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dock_glow_pulse",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawWithCache {
                val archPeakY = 2.dp.toPx()
                val shoulderY = 16.dp.toPx()
                val chamfer = 16.dp.toPx()
                val cx = size.width * 0.5f
                val bridgeHalfWidth = 62.dp.toPx()

                val deckFill = Path().apply {
                    moveTo(0f, shoulderY)
                    lineTo(cx - bridgeHalfWidth - chamfer, shoulderY)
                    lineTo(cx - bridgeHalfWidth, archPeakY)
                    lineTo(cx + bridgeHalfWidth, archPeakY)
                    lineTo(cx + bridgeHalfWidth + chamfer, shoulderY)
                    lineTo(size.width, shoulderY)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }

                val bridgeOutline = Path().apply {
                    moveTo(0f, shoulderY)
                    lineTo(cx - bridgeHalfWidth - chamfer, shoulderY)
                    lineTo(cx - bridgeHalfWidth, archPeakY)
                    lineTo(cx + bridgeHalfWidth, archPeakY)
                    lineTo(cx + bridgeHalfWidth + chamfer, shoulderY)
                    lineTo(size.width, shoulderY)
                }

                val centerAccent = Path().apply {
                    moveTo(cx - bridgeHalfWidth, archPeakY)
                    lineTo(cx + bridgeHalfWidth, archPeakY)
                }

                val bridgeStroke = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Miter)
                val bridgeOuterGlowStroke = Stroke(width = 4.5.dp.toPx(), join = StrokeJoin.Miter)
                val bridgeMidGlowStroke = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Miter)
                val centerAccentStroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Square)

                val accent = palette.accent
                val highlight = palette.highlight
                val hairline = palette.hairlineBorder

                onDrawBehind {
                    drawPath(
                        path = deckFill,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                palette.cardFill.copy(alpha = 0.86f),
                                palette.baseSurface.copy(alpha = 0.94f),
                            ),
                            startY = archPeakY,
                            endY = size.height,
                        ),
                    )

                    if (isCharging && size.width > 0f && size.height > 0f) {
                        val pulse = chargingGlow
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.28f * pulse),
                                    accent.copy(alpha = 0.08f * pulse),
                                    Color.Transparent,
                                ),
                                center = Offset(cx, size.height),
                                radius = size.width * 0.75f,
                            ),
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    highlight.copy(alpha = 0.45f * pulse),
                                    accent.copy(alpha = 0.15f * pulse),
                                    Color.Transparent,
                                ),
                                center = Offset(cx, size.height),
                                radius = 72.dp.toPx(),
                            ),
                            radius = 72.dp.toPx(),
                            center = Offset(cx, size.height),
                        )
                        drawPath(
                            path = bridgeOutline,
                            color = accent.copy(alpha = 0.38f * pulse),
                            style = bridgeOuterGlowStroke,
                        )
                        drawPath(
                            path = bridgeOutline,
                            color = highlight.copy(alpha = 0.30f * pulse),
                            style = bridgeMidGlowStroke,
                        )
                    }

                    drawPath(
                        path = bridgeOutline,
                        color = if (isCharging) accent.copy(alpha = 0.75f + 0.25f * chargingGlow) else hairline,
                        style = bridgeStroke,
                    )

                    if (isCharging) {
                        drawPath(
                            path = centerAccent,
                            color = highlight.copy(alpha = 0.9f * chargingGlow),
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Square),
                        )
                    }
                    drawPath(
                        path = centerAccent,
                        color = if (isCharging) highlight else accent.copy(alpha = 0.55f),
                        style = centerAccentStroke,
                    )
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 26.dp, bottom = 34.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .testTag("dock_sidebar_toggle")
                    .clip(CircleShape)
                    .semantics { contentDescription = "Toggle sidebar" }
                    .clickable(role = Role.Button) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onToggleSidebars()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(68.dp)) {
                    drawCircle(color = palette.cardFill)
                    drawCircle(
                        color = if (sidebarsOpen) palette.accent else palette.inactiveRing,
                        style = Stroke(width = 1.4.dp.toPx()),
                    )

                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val edgeOffset = size.width * 0.5f - 8.dp.toPx()
                    val arm = 3.2.dp.toPx()
                    val chevronStroke = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round)
                    val chevronColor = palette.secondaryText.copy(alpha = 0.72f)

                    drawPath(
                        path = Path().apply {
                            moveTo(cx - arm, cy - edgeOffset + arm * 0.6f)
                            lineTo(cx, cy - edgeOffset - arm * 0.4f)
                            lineTo(cx + arm, cy - edgeOffset + arm * 0.6f)
                        },
                        color = chevronColor,
                        style = chevronStroke,
                    )
                    drawPath(
                        path = Path().apply {
                            moveTo(cx - arm, cy + edgeOffset - arm * 0.6f)
                            lineTo(cx, cy + edgeOffset + arm * 0.4f)
                            lineTo(cx + arm, cy + edgeOffset - arm * 0.6f)
                        },
                        color = chevronColor,
                        style = chevronStroke,
                    )
                    drawPath(
                        path = Path().apply {
                            moveTo(cx - edgeOffset + arm * 0.6f, cy - arm)
                            lineTo(cx - edgeOffset - arm * 0.4f, cy)
                            lineTo(cx - edgeOffset + arm * 0.6f, cy + arm)
                        },
                        color = chevronColor,
                        style = chevronStroke,
                    )
                    drawPath(
                        path = Path().apply {
                            moveTo(cx + edgeOffset - arm * 0.6f, cy - arm)
                            lineTo(cx + edgeOffset + arm * 0.4f, cy)
                            lineTo(cx + edgeOffset - arm * 0.6f, cy + arm)
                        },
                        color = chevronColor,
                        style = chevronStroke,
                    )
                }

                Canvas(modifier = Modifier.size(26.dp)) {
                    drawCircle(
                        color = if (sidebarsOpen) palette.accent.copy(alpha = 0.28f) else palette.hairlineBorder,
                    )
                    drawCircle(
                        color = if (sidebarsOpen) palette.accent else palette.primaryText.copy(alpha = 0.7f),
                        style = Stroke(width = 1.35.dp.toPx()),
                    )
                    drawCircle(
                        color = if (sidebarsOpen) palette.highlight else palette.accent,
                        radius = 2.6.dp.toPx(),
                    )
                }
            }
        }
    }
}

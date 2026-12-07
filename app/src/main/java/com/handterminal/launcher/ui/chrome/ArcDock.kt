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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
 * Minimal bottom dock hosting a single center button that toggles the sidebars open/closed.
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

    val pulseTransition = rememberInfiniteTransition(label = "dockChargePulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dockChargeAlpha",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ringColor = if (sidebarsOpen) palette.accent else palette.inactiveRing
        val iconColor = if (sidebarsOpen) palette.primaryText else palette.secondaryText

        Box(
            modifier = Modifier
                .size(44.dp)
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
            Canvas(modifier = Modifier.size(44.dp)) {
                if (isCharging) {
                    drawCircle(
                        color = palette.accent.copy(alpha = pulseAlpha * 0.4f),
                        radius = size.minDimension * 0.49f,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
                if (sidebarsOpen) {
                    drawCircle(color = palette.accent.copy(alpha = 0.14f))
                }
                drawCircle(
                    color = ringColor,
                    style = Stroke(width = if (sidebarsOpen) 1.5.dp.toPx() else 1.1.dp.toPx()),
                )

                val stroke = 1.4.dp.toPx()
                val boxW = 16.dp.toPx()
                val boxH = 12.dp.toPx()
                val left = (size.width - boxW) * 0.5f
                val top = (size.height - boxH) * 0.5f
                drawRoundRect(
                    color = iconColor,
                    topLeft = Offset(left, top),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    style = Stroke(width = stroke),
                )
                val dividerX = left + boxW * 0.34f
                drawLine(
                    color = iconColor,
                    start = Offset(dividerX, top),
                    end = Offset(dividerX, top + boxH),
                    strokeWidth = stroke,
                )
            }
        }
    }
}

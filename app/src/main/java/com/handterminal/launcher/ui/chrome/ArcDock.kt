package com.handterminal.launcher.ui.chrome

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.domain.model.DockAction
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.domain.model.ThumbstickDirection
import com.handterminal.launcher.domain.model.ThumbstickEvent
import com.handterminal.launcher.ui.theme.TerminalTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val HOLD_SIDEBAR_MS = 360L
private const val REPEAT_INITIAL_DELAY_MS = 420L
private const val REPEAT_INTERVAL_MS = 260L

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

private fun dockActionLabel(action: DockAction): String = when (action) {
    is DockAction.LaunchApp -> action.label.ifBlank { "APP" }.uppercase()
    is DockAction.OpenScreen -> when (action.screen) {
        ScreenView.HOME -> "HOME"
        ScreenView.MAP -> "MAP"
        ScreenView.WEATHER -> "WTHR"
        ScreenView.DRAWER -> "APPS"
        ScreenView.NOTIFICATIONS -> "NOTE"
        ScreenView.CONTROLS -> "CTRL"
    }
}

/**
 * Raised 3-circle curved arc dock with 56dp bottom clearance, two 44dp outer shortcut rings,
 * and a 54dp central 5-way thumbstick ring supporting directional detents, auto-repeat, tap,
 * and 360ms deadzone hold sidebar toggling.
 */
@Composable
fun ArcDock(
    leftAction: DockAction,
    rightAction: DockAction,
    onEvent: (ThumbstickEvent) -> Unit,
    onLeftDockClick: () -> Unit,
    onRightDockClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 56.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockShortcutRing(
            action = leftAction,
            onClick = onLeftDockClick,
            modifier = Modifier
                .offset(y = 10.dp)
                .testTag("dock_left_ring"),
        )

        ThumbstickNub(
            onEvent = onEvent,
            modifier = Modifier.testTag("thumbstick_nub"),
        )

        DockShortcutRing(
            action = rightAction,
            onClick = onRightDockClick,
            modifier = Modifier
                .offset(y = 10.dp)
                .testTag("dock_right_ring"),
        )
    }
}

@Composable
private fun DockShortcutRing(
    action: DockAction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val fullLabel = dockActionLabel(action)
    val badgeText = fullLabel.take(4)

    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .semantics { contentDescription = fullLabel }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(44.dp)) {
            drawCircle(color = palette.cardFill)
            drawCircle(
                color = palette.inactiveRing,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        BasicText(
            text = badgeText,
            style = typography.monoLabel.copy(
                fontSize = 9.sp,
                lineHeight = 11.sp,
                color = palette.primaryText,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun ThumbstickNub(
    onEvent: (ThumbstickEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val deadzonePx = with(density) { 14.dp.toPx() }
    val detentPx = with(density) { 16.dp.toPx() }
    val maxVisualOffsetPx = with(density) { 9.dp.toPx() }

    var nubOffsetX by remember { mutableFloatStateOf(0f) }
    var nubOffsetY by remember { mutableFloatStateOf(0f) }
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var activeDirection by remember { mutableStateOf<ThumbstickDirection?>(null) }

    fun fireDetentHaptic() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    Box(
        modifier = modifier
            .size(54.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "5-way thumbstick"
                onClick {
                    fireDetentHaptic()
                    onEvent(ThumbstickEvent.Tap)
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val origin = down.position
                    var holdTriggered = false
                    var detentTriggered = false
                    var currentDir: ThumbstickDirection? = null
                    var repeatJob: Job? = null

                    val holdJob = scope.launch {
                        val stepMs = 16L
                        var elapsed = 0L
                        while (isActive && elapsed < HOLD_SIDEBAR_MS) {
                            delay(stepMs)
                            elapsed += stepMs
                            holdProgress = (elapsed.toFloat() / HOLD_SIDEBAR_MS).coerceIn(0f, 1f)
                        }
                        if (isActive) {
                            holdTriggered = true
                            holdProgress = 0f
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onEvent(ThumbstickEvent.HoldToggleSidebars)
                        }
                    }

                    fun startRepeat(direction: ThumbstickDirection) {
                        repeatJob?.cancel()
                        repeatJob = scope.launch {
                            delay(REPEAT_INITIAL_DELAY_MS)
                            while (isActive) {
                                fireDetentHaptic()
                                onEvent(ThumbstickEvent.Move(direction))
                                delay(REPEAT_INTERVAL_MS)
                            }
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (!holdTriggered && !detentTriggered) {
                                    fireDetentHaptic()
                                    onEvent(ThumbstickEvent.Tap)
                                }
                                change.consume()
                                break
                            }
                            val dx = change.position.x - origin.x
                            val dy = change.position.y - origin.y
                            val dist = hypot(dx, dy)

                            if (dist > 0f) {
                                val scale = (dist.coerceAtMost(maxVisualOffsetPx)) / dist
                                nubOffsetX = dx * scale
                                nubOffsetY = dy * scale
                            }

                            if (dist > deadzonePx) {
                                holdJob.cancel()
                                holdProgress = 0f
                            }

                            val nextDir = classifyThumbstickDirection(dx, dy, detentPx)
                            if (nextDir != currentDir) {
                                currentDir = nextDir
                                activeDirection = nextDir
                                if (nextDir != null) {
                                    detentTriggered = true
                                    fireDetentHaptic()
                                    onEvent(ThumbstickEvent.Move(nextDir))
                                    startRepeat(nextDir)
                                } else {
                                    repeatJob?.cancel()
                                }
                            }
                            change.consume()
                        }
                    } finally {
                        holdJob.cancel()
                        repeatJob?.cancel()
                        nubOffsetX = 0f
                        nubOffsetY = 0f
                        holdProgress = 0f
                        activeDirection = null
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Outer ring, directional micro-chevrons, and 360ms hold sweep arc
        Canvas(modifier = Modifier.size(54.dp)) {
            drawCircle(color = palette.cardFill)
            drawCircle(
                color = if (activeDirection != null || holdProgress > 0f) palette.accent else palette.inactiveRing,
                style = Stroke(width = 1.35.dp.toPx()),
            )

            if (holdProgress > 0f) {
                val inset = 2.dp.toPx()
                drawArc(
                    color = palette.accent,
                    startAngle = -90f,
                    sweepAngle = 360f * holdProgress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2f, size.height - inset * 2f),
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Directional micro-chevrons (^, v, <, >)
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val edgeOffset = size.width * 0.5f - 6.dp.toPx()
            val arm = 2.6.dp.toPx()
            val chevronStroke = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round)

            fun chevronColor(dir: ThumbstickDirection) =
                if (activeDirection == dir) palette.accent else palette.secondaryText.copy(alpha = 0.72f)

            // Up ^
            drawPath(
                path = Path().apply {
                    moveTo(cx - arm, cy - edgeOffset + arm * 0.6f)
                    lineTo(cx, cy - edgeOffset - arm * 0.4f)
                    lineTo(cx + arm, cy - edgeOffset + arm * 0.6f)
                },
                color = chevronColor(ThumbstickDirection.UP),
                style = chevronStroke,
            )
            // Down v
            drawPath(
                path = Path().apply {
                    moveTo(cx - arm, cy + edgeOffset - arm * 0.6f)
                    lineTo(cx, cy + edgeOffset + arm * 0.4f)
                    lineTo(cx + arm, cy + edgeOffset - arm * 0.6f)
                },
                color = chevronColor(ThumbstickDirection.DOWN),
                style = chevronStroke,
            )
            // Left <
            drawPath(
                path = Path().apply {
                    moveTo(cx - edgeOffset + arm * 0.6f, cy - arm)
                    lineTo(cx - edgeOffset - arm * 0.4f, cy)
                    lineTo(cx - edgeOffset + arm * 0.6f, cy + arm)
                },
                color = chevronColor(ThumbstickDirection.LEFT),
                style = chevronStroke,
            )
            // Right >
            drawPath(
                path = Path().apply {
                    moveTo(cx + edgeOffset - arm * 0.6f, cy - arm)
                    lineTo(cx + edgeOffset + arm * 0.4f, cy)
                    lineTo(cx + edgeOffset - arm * 0.6f, cy + arm)
                },
                color = chevronColor(ThumbstickDirection.RIGHT),
                style = chevronStroke,
            )
        }

        // Tactile inner nub that tracks thumb tilt within the ring
        Canvas(
            modifier = Modifier
                .offset { IntOffset(nubOffsetX.roundToInt(), nubOffsetY.roundToInt()) }
                .size(20.dp),
        ) {
            drawCircle(
                color = if (activeDirection != null) palette.accent.copy(alpha = 0.28f) else palette.hairlineBorder,
            )
            drawCircle(
                color = if (activeDirection != null) palette.accent else palette.primaryText.copy(alpha = 0.7f),
                style = Stroke(width = 1.2.dp.toPx()),
            )
            drawCircle(
                color = if (activeDirection != null) palette.highlight else palette.accent,
                radius = 2.2.dp.toPx(),
            )
        }
    }
}

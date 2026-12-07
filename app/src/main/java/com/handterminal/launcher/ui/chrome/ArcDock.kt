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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import androidx.compose.ui.text.style.TextAlign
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
private const val DOUBLE_TAP_WINDOW_MS = 280L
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
    is DockAction.LaunchApp -> {
        val raw = action.label.ifBlank { "APP" }.trim()
        when {
            raw.equals("Phone by Google", ignoreCase = true) -> "PHONE"
            raw.equals("Camera by Google", ignoreCase = true) -> "CAMERA"
            raw.equals("Google Camera", ignoreCase = true) -> "CAMERA"
            raw.equals("Google Chrome", ignoreCase = true) -> "CHROME"
            raw.equals("Messages by Google", ignoreCase = true) -> "MESSAGES"
            else -> raw.uppercase()
        }
    }
    is DockAction.OpenScreen -> when (action.screen) {
        ScreenView.HOME -> "HOME"
        ScreenView.NAV -> "NAV"
        ScreenView.DRAWER -> "APPS"
        ScreenView.NOTIFICATIONS -> "ALERTS"
        ScreenView.CONTROLS -> "CTRL"
    }
    is DockAction.OpenTool -> when (action.tool) {
        com.handterminal.launcher.domain.model.LauncherTool.ALL_APPS -> "APPS"
        com.handterminal.launcher.domain.model.LauncherTool.NOTIFICATIONS -> "ALERTS"
        com.handterminal.launcher.domain.model.LauncherTool.CONTROLS -> "CTRL"
        com.handterminal.launcher.domain.model.LauncherTool.SETTINGS -> "SET"
        com.handterminal.launcher.domain.model.LauncherTool.CATEGORY_EDITOR -> "CATS"
        com.handterminal.launcher.domain.model.LauncherTool.FOCUS_TIMER -> "TIMER"
        com.handterminal.launcher.domain.model.LauncherTool.SCRATCHPAD -> "NOTE"
        com.handterminal.launcher.domain.model.LauncherTool.WEB_SEARCH -> "FIND"
        com.handterminal.launcher.domain.model.LauncherTool.STORAGE_VIEW -> "DISK"
        com.handterminal.launcher.domain.model.LauncherTool.WEATHER_DRAWER -> "ATMOS"
        com.handterminal.launcher.domain.model.LauncherTool.NAV_MAP -> "MAP"
    }
    is DockAction.OpenCategory -> action.categoryId.uppercase()
}

/**
 * Raised 3-circle curved arc dock positioned in the lower thumb zone (96dp bottom clearance),
 * with two 58dp outer shortcut rings and a 68dp central 5-way thumbstick ring supporting
 * directional detents, auto-repeat, tap, and 360ms deadzone hold sidebar toggling.
 */
@Composable
fun ArcDock(
    leftAction: DockAction,
    rightAction: DockAction,
    onEvent: (ThumbstickEvent) -> Unit,
    onLeftDockClick: () -> Unit,
    onRightDockClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCharging: Boolean = false,
) {
    val palette = TerminalTheme.palette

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

                    // Bottom charging radiant glow and USB port underglow wash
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

                        // Bridge outer glowing aura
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

                    // Bridge outline
                    drawPath(
                        path = bridgeOutline,
                        color = if (isCharging) {
                            accent.copy(alpha = 0.75f + 0.25f * chargingGlow)
                        } else {
                            hairline
                        },
                        style = bridgeStroke,
                    )

                    // Bridge center accent
                    if (isCharging) {
                        drawPath(
                            path = centerAccent,
                            color = highlight.copy(alpha = 0.9f * chargingGlow),
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Square),
                        )
                    }
                    drawPath(
                        path = centerAccent,
                        color = if (isCharging) {
                            highlight
                        } else {
                            accent.copy(alpha = 0.55f)
                        },
                        style = centerAccentStroke,
                    )
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 26.dp, bottom = 80.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ThumbstickNub(
                onEvent = onEvent,
                modifier = Modifier.testTag("thumbstick_nub"),
            )
        }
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

    Box(
        modifier = modifier
            .size(58.dp)
            .clip(CircleShape)
            .semantics { contentDescription = fullLabel }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(58.dp)) {
            drawCircle(color = palette.cardFill)
            drawCircle(
                color = palette.inactiveRing,
                style = Stroke(width = 1.2.dp.toPx()),
            )
        }
        BasicText(
            text = fullLabel,
            style = typography.monoLabel.copy(
                fontSize = when {
                    fullLabel.length <= 4 -> 11.sp
                    fullLabel.length <= 6 -> 9.5.sp
                    fullLabel.length <= 8 -> 8.5.sp
                    else -> 7.5.sp
                },
                lineHeight = when {
                    fullLabel.length <= 4 -> 13.sp
                    fullLabel.length <= 6 -> 11.5.sp
                    fullLabel.length <= 8 -> 10.sp
                    else -> 9.sp
                },
                letterSpacing = 0.1.sp,
                color = palette.primaryText,
                textAlign = TextAlign.Center,
            ),
            maxLines = 2,
            softWrap = true,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

private fun DrawScope.drawPhoneGlyph(color: Color) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val r = 6.dp.toPx()
    val stroke = 1.35.dp.toPx()
    val path = Path().apply {
        moveTo(cx - r * 0.75f, cy - r * 0.45f)
        lineTo(cx - r * 0.35f, cy - r * 0.85f)
        lineTo(cx - r * 0.05f, cy - r * 0.35f)
        lineTo(cx - r * 0.32f, cy - r * 0.1f)
        lineTo(cx + r * 0.1f, cy + r * 0.32f)
        lineTo(cx + r * 0.35f, cy + r * 0.05f)
        lineTo(cx + r * 0.85f, cy + r * 0.35f)
        lineTo(cx + r * 0.45f, cy + r * 0.75f)
        lineTo(cx - r * 0.1f, cy + r * 0.55f)
        lineTo(cx - r * 0.55f, cy + r * 0.1f)
        close()
    }
    drawPath(path = path, color = color, style = Stroke(width = stroke, join = StrokeJoin.Round))
}

private fun DrawScope.drawCameraGlyph(color: Color) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val w = 14.dp.toPx()
    val h = 10.dp.toPx()
    val stroke = 1.35.dp.toPx()
    val left = cx - w * 0.5f
    val top = cy - h * 0.4f
    val body = Path().apply {
        moveTo(left, top + 2.dp.toPx())
        lineTo(left + 3.5.dp.toPx(), top + 2.dp.toPx())
        lineTo(left + 4.8.dp.toPx(), top)
        lineTo(left + w - 4.8.dp.toPx(), top)
        lineTo(left + w - 3.5.dp.toPx(), top + 2.dp.toPx())
        lineTo(left + w, top + 2.dp.toPx())
        lineTo(left + w, top + h)
        lineTo(left, top + h)
        close()
    }
    drawPath(path = body, color = color, style = Stroke(width = stroke, join = StrokeJoin.Miter))
    drawCircle(
        color = color,
        radius = 2.6.dp.toPx(),
        center = Offset(cx, top + h * 0.6f),
        style = Stroke(width = stroke),
    )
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

    val deadzonePx = with(density) { 16.dp.toPx() }
    val detentPx = with(density) { 20.dp.toPx() }
    val maxVisualOffsetPx = with(density) { 12.dp.toPx() }

    var nubOffsetX by remember { mutableFloatStateOf(0f) }
    var nubOffsetY by remember { mutableFloatStateOf(0f) }
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var activeDirection by remember { mutableStateOf<ThumbstickDirection?>(null) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }

    fun fireDetentHaptic() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    Box(
        modifier = modifier
            .size(68.dp)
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
                                    val nowMs = System.currentTimeMillis()
                                    if (nowMs - lastTapTimeMs <= DOUBLE_TAP_WINDOW_MS) {
                                        lastTapTimeMs = 0L
                                        onEvent(
                                            ThumbstickEvent.SelectCategory(
                                                com.handterminal.launcher.domain.model.DefaultCategories.HOME_ID,
                                            ),
                                        )
                                    } else {
                                        lastTapTimeMs = nowMs
                                        onEvent(ThumbstickEvent.Tap)
                                    }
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
        Canvas(modifier = Modifier.size(68.dp)) {
            drawCircle(color = palette.cardFill)
            drawCircle(
                color = if (activeDirection != null || holdProgress > 0f) palette.accent else palette.inactiveRing,
                style = Stroke(width = 1.4.dp.toPx()),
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
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Directional micro-chevrons (^, v, <, >)
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val edgeOffset = size.width * 0.5f - 8.dp.toPx()
            val arm = 3.2.dp.toPx()
            val chevronStroke = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round)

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
                .size(26.dp),
        ) {
            drawCircle(
                color = if (activeDirection != null) palette.accent.copy(alpha = 0.28f) else palette.hairlineBorder,
            )
            drawCircle(
                color = if (activeDirection != null) palette.accent else palette.primaryText.copy(alpha = 0.7f),
                style = Stroke(width = 1.35.dp.toPx()),
            )
            drawCircle(
                color = if (activeDirection != null) palette.highlight else palette.accent,
                radius = 2.6.dp.toPx(),
            )
        }
    }
}

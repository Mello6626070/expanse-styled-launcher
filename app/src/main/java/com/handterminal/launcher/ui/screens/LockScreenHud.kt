package com.handterminal.launcher.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.domain.model.DeviceStatus
import com.handterminal.launcher.ui.chrome.BracketReadoutRow
import com.handterminal.launcher.ui.chrome.ChamferCard
import com.handterminal.launcher.ui.chrome.ChamferFrameOverlay
import com.handterminal.launcher.ui.theme.TerminalTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val UNLOCK_HOLD_DURATION_MS = 500
private const val OLED_DRIFT_INTERVAL_MS = 60_000L

/**
 * Shared Expanse-styled lockscreen and screensaver HUD displaying minimal redacted telemetry
 * and a centered bottom hold-to-unlock thumbstick ring.
 */
@Composable
fun LockScreenHud(
    deviceStatus: DeviceStatus,
    clockText: String,
    dateText: String,
    unreadCount: Int,
    isDreamMode: Boolean,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 0.88f,
    notchContourEnabled: Boolean = true,
    ambientWashEnabled: Boolean = true,
    alertPulseTrigger: Int = 0,
    unlockResetNonce: Int = 0,
) {
    val clampedScrim = scrimAlpha.coerceIn(0.45f, 1.0f)

    var driftStep by remember(isDreamMode) { mutableIntStateOf(0) }
    LaunchedEffect(isDreamMode) {
        if (!isDreamMode) return@LaunchedEffect
        while (isActive) {
            delay(OLED_DRIFT_INTERVAL_MS)
            driftStep = (driftStep + 1) % 4
        }
    }

    val density = LocalDensity.current
    val targetDriftPx = remember(driftStep, isDreamMode, density) {
        if (!isDreamMode) {
            IntOffset.Zero
        } else {
            val maxPx = with(density) { 6.dp.toPx() }.roundToInt()
            when (driftStep) {
                0 -> IntOffset.Zero
                1 -> IntOffset(maxPx, -maxPx / 2)
                2 -> IntOffset(maxPx / 2, maxPx)
                else -> IntOffset(-maxPx, maxPx / 2)
            }
        }
    }
    val animatedDrift by animateIntOffsetAsState(
        targetValue = targetDriftPx,
        animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
        label = "oled_burn_in_drift",
    )

    TerminalTheme(batteryPercent = deviceStatus.batteryPercent) {
        val palette = TerminalTheme.palette

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(palette.baseSurface.copy(alpha = clampedScrim)),
        ) {
            ChamferFrameOverlay(
                notchContourEnabled = notchContourEnabled,
                ambientWashEnabled = ambientWashEnabled,
                isCharging = deviceStatus.isCharging,
                alertPulseTrigger = alertPulseTrigger,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LockScreenStatusHeader(
                    deviceStatus = deviceStatus,
                    isDreamMode = isDreamMode,
                    modifier = Modifier.padding(top = 4.dp),
                )

                LockScreenTelemetryStack(
                    deviceStatus = deviceStatus,
                    clockText = clockText,
                    dateText = dateText,
                    unreadCount = unreadCount,
                    isDreamMode = isDreamMode,
                    modifier = Modifier
                        .weight(1f)
                        .offset { animatedDrift }
                        .padding(horizontal = 24.dp),
                )

                LockScreenArcDock(
                    isCharging = deviceStatus.isCharging,
                    isDreamMode = isDreamMode,
                    unlockResetNonce = unlockResetNonce,
                    onUnlock = onUnlock,
                )
            }
        }
    }
}

@Composable
private fun LockScreenStatusHeader(
    deviceStatus: DeviceStatus,
    isDreamMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val clampedBattery = deviceStatus.batteryPercent.coerceIn(0, 100)
    val batteryFillColor = if (clampedBattery <= 15 && !deviceStatus.isCharging) {
        palette.alert
    } else {
        palette.accent
    }
    val hasNetwork = deviceStatus.networkSummary.isNotBlank() &&
        !deviceStatus.networkSummary.equals("OFFLINE", ignoreCase = true)
    val signalBars = deviceStatus.signalBars.coerceIn(0, 4)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .width(38.dp)
                    .height(10.dp)
                    .semantics { contentDescription = "Battery $clampedBattery%" },
            ) {
                val stroke = 1.dp.toPx()
                val capWidth = 2.dp.toPx()
                val bodyWidth = (size.width - capWidth - stroke).coerceAtLeast(1f)
                drawRect(
                    color = palette.hairlineBorder,
                    topLeft = Offset(stroke * 0.5f, stroke * 0.5f),
                    size = Size(bodyWidth, size.height - stroke),
                    style = Stroke(width = stroke),
                )
                val innerPad = stroke * 1.5f
                val maxFill = (bodyWidth - innerPad * 2f).coerceAtLeast(0f)
                val fillW = maxFill * (clampedBattery / 100f)
                if (fillW > 0f) {
                    drawRect(
                        color = batteryFillColor,
                        topLeft = Offset(innerPad + stroke * 0.5f, innerPad + stroke * 0.5f),
                        size = Size(fillW, (size.height - stroke - innerPad * 2f).coerceAtLeast(1f)),
                    )
                }
                drawRect(
                    color = palette.secondaryText,
                    topLeft = Offset(bodyWidth + stroke, size.height * 0.28f),
                    size = Size(capWidth, size.height * 0.44f),
                )
            }

            BasicText(
                text = "[$clampedBattery%]",
                style = typography.monoValue.copy(color = palette.primaryText),
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                text = if (hasNetwork) deviceStatus.networkSummary.uppercase() else "OFFLINE",
                style = typography.ticker.copy(color = palette.secondaryText),
            )

            Canvas(
                modifier = Modifier
                    .size(13.dp)
                    .semantics { contentDescription = "Signal glyph" },
            ) {
                val barCount = 4
                val gap = 1.5.dp.toPx()
                val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(1f)
                for (i in 0 until barCount) {
                    val fraction = (i + 1) / barCount.toFloat()
                    val barH = size.height * (0.28f + 0.72f * fraction)
                    val x = i * (barW + gap)
                    val y = size.height - barH
                    val color = if (i < signalBars) palette.primaryText else palette.hairlineBorder
                    drawRect(color = color, topLeft = Offset(x, y), size = Size(barW, barH))
                }
            }

            BasicText(
                text = if (isDreamMode) "[DOCKED]" else "[LOCKED]",
                style = typography.ticker.copy(
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    color = palette.secondaryText,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .border(1.dp, palette.hairlineBorder, RoundedCornerShape(3.dp))
                    .background(palette.baseSurface.copy(alpha = 0.35f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun LockScreenTelemetryStack(
    deviceStatus: DeviceStatus,
    clockText: String,
    dateText: String,
    unreadCount: Int,
    isDreamMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography

    val batteryStatus = if (deviceStatus.isCharging) "CHARGING" else "STANDBY"
    val clampedBattery = deviceStatus.batteryPercent.coerceIn(0, 100)
    val hasNetwork = deviceStatus.networkSummary.isNotBlank() &&
        !deviceStatus.networkSummary.equals("OFFLINE", ignoreCase = true)
    val networkReadout = if (hasNetwork) {
        "${deviceStatus.networkSummary.uppercase()} · ${deviceStatus.signalBars.coerceIn(0, 4)}/4"
    } else {
        "OFFLINE"
    }
    val alarmReadout = deviceStatus.nextAlarm?.takeIf { it.isNotBlank() } ?: "NONE"
    val alertsReadout = if (unreadCount > 0) "$unreadCount PENDING" else "CLEAR"

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ChamferCard(
                modifier = Modifier.fillMaxWidth(),
                title = if (isDreamMode) "SCREENSAVER // DOCKED" else "TERMINAL // STANDBY",
                headerTrailing = if (deviceStatus.isCharging) {
                    {
                        BasicText(
                            text = "CHG",
                            style = typography.monoLabel.copy(color = palette.highlight),
                        )
                    }
                } else {
                    null
                },
            ) {
                BasicText(
                    text = clockText,
                    style = typography.clockDisplay.copy(
                        fontSize = 56.sp,
                        lineHeight = 60.sp,
                        letterSpacing = 2.sp,
                    ),
                )
                Spacer(modifier = Modifier.height(6.dp))
                BasicText(
                    text = dateText,
                    style = typography.sectionHeader.copy(
                        color = palette.secondaryText,
                        letterSpacing = 1.6.sp,
                    ),
                )
            }

            ChamferCard(
                modifier = Modifier.fillMaxWidth(),
                title = "TELEMETRY",
                headerTrailing = {
                    BasicText(
                        text = "REDACTED",
                        style = typography.monoLabel.copy(color = palette.secondaryText),
                    )
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BracketReadoutRow(
                        label = "BAT",
                        value = "$clampedBattery% · $batteryStatus",
                        valueColor = if (clampedBattery <= 15 && !deviceStatus.isCharging) {
                            palette.alert
                        } else {
                            palette.primaryText
                        },
                    )
                    BracketReadoutRow(
                        label = "NET",
                        value = networkReadout,
                    )
                    BracketReadoutRow(
                        label = "ALM",
                        value = alarmReadout,
                    )
                    BracketReadoutRow(
                        label = "ALERTS",
                        value = alertsReadout,
                        valueColor = if (unreadCount > 0) palette.highlight else palette.secondaryText,
                    )
                }
            }
        }
    }
}

@Composable
private fun LockScreenArcDock(
    isCharging: Boolean,
    isDreamMode: Boolean,
    unlockResetNonce: Int,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography

    val infiniteTransition = rememberInfiniteTransition(label = "lock_dock_charging_glow")
    val chargingGlow by if (isCharging) {
        infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "lock_dock_glow_pulse",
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
                        color = if (isCharging) {
                            accent.copy(alpha = 0.75f + 0.25f * chargingGlow)
                        } else {
                            hairline
                        },
                        style = bridgeStroke,
                    )

                    drawPath(
                        path = centerAccent,
                        color = if (isCharging) highlight else accent.copy(alpha = 0.55f),
                        style = centerAccentStroke,
                    )
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                text = if (isDreamMode) "HOLD TO WAKE" else "HOLD TO UNLOCK",
                style = typography.ticker.copy(
                    color = palette.secondaryText,
                    letterSpacing = 1.6.sp,
                ),
            )
            Spacer(modifier = Modifier.height(10.dp))
            LockHoldButton(
                unlockResetNonce = unlockResetNonce,
                onUnlock = onUnlock,
            )
        }
    }
}

@Composable
private fun LockHoldButton(
    unlockResetNonce: Int,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val holdProgress = remember { Animatable(0f) }

    LaunchedEffect(unlockResetNonce) {
        if (unlockResetNonce > 0) {
            holdProgress.snapTo(0f)
        }
    }

    Box(
        modifier = modifier
            .size(68.dp)
            .clip(CircleShape)
            .testTag("lock_unlock_button")
            .semantics {
                contentDescription = "Hold to unlock"
                role = Role.Button
            }
            .pointerInput(onUnlock) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    var completed = false
                    val holdJob = scope.launch {
                        holdProgress.snapTo(0f)
                        holdProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = UNLOCK_HOLD_DURATION_MS,
                                easing = LinearEasing,
                            ),
                        )
                        completed = true
                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        onUnlock()
                    }
                    waitForUpOrCancellation(pass = PointerEventPass.Main)
                    if (!completed) {
                        holdJob.cancel()
                        scope.launch {
                            holdProgress.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(durationMillis = 180),
                            )
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(68.dp)) {
            val progress = holdProgress.value.coerceIn(0f, 1f)
            val outerStroke = 1.5.dp.toPx()
            val progressStroke = 3.dp.toPx()
            val ringRadius = (size.minDimension * 0.5f) - progressStroke

            drawCircle(
                color = palette.cardFill,
                radius = ringRadius,
            )
            drawCircle(
                color = if (progress > 0f) palette.accent else palette.inactiveRing,
                radius = ringRadius,
                style = Stroke(width = outerStroke),
            )

            if (progress > 0f) {
                drawArc(
                    color = palette.highlight,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = Offset(
                        (size.width - ringRadius * 2f) * 0.5f,
                        (size.height - ringRadius * 2f) * 0.5f,
                    ),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = Stroke(width = progressStroke, cap = StrokeCap.Square),
                )
            }

            drawCircle(
                color = palette.hairlineBorder,
                radius = 10.dp.toPx(),
                style = Stroke(width = 1.2.dp.toPx()),
            )
            drawCircle(
                color = if (progress > 0f) palette.highlight else palette.accent,
                radius = 3.5.dp.toPx(),
            )
        }
    }
}

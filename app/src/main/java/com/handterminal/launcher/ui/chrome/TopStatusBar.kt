package com.handterminal.launcher.ui.chrome

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.domain.model.DeviceStatus
import com.handterminal.launcher.ui.theme.TerminalTheme

/**
 * Top HUD bar displaying battery fill bar and `[XX%]` on the left, paired with three geometric
 * glyphs (network, signal, power), a solid square marker, and a JetBrains Mono clock on the right.
 * Intentionally omits device model names and transient action toast banners.
 */
@Composable
fun TopStatusBar(
    deviceStatus: DeviceStatus,
    clockText: String,
    modifier: Modifier = Modifier,
    unreadCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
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
            .windowInsetsPadding(
                WindowInsets.displayCutout
                    .union(WindowInsets.statusBars)
                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .height(28.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            modifier = Modifier
                .weight(1f)
                .widthIn(min = 72.dp),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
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

        Spacer(
            modifier = Modifier
                .weight(1f)
                .widthIn(min = 72.dp),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Network glyph
            Canvas(
                modifier = Modifier
                    .size(13.dp)
                    .semantics { contentDescription = "Network glyph" },
            ) {
                val color = if (hasNetwork) palette.primaryText else palette.inactiveRing
                val stroke = 1.2.dp.toPx()
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                drawLine(color, Offset(cx, 1.dp.toPx()), Offset(size.width - 1.dp.toPx(), cy), strokeWidth = stroke)
                drawLine(color, Offset(size.width - 1.dp.toPx(), cy), Offset(cx, size.height - 1.dp.toPx()), strokeWidth = stroke)
                drawLine(color, Offset(cx, size.height - 1.dp.toPx()), Offset(1.dp.toPx(), cy), strokeWidth = stroke)
                drawLine(color, Offset(1.dp.toPx(), cy), Offset(cx, 1.dp.toPx()), strokeWidth = stroke)
                if (hasNetwork) {
                    drawCircle(color = palette.accent, radius = 1.8.dp.toPx(), center = Offset(cx, cy))
                }
            }

            // Signal bars glyph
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

            // Power glyph
            Canvas(
                modifier = Modifier
                    .size(13.dp)
                    .semantics { contentDescription = "Power glyph" },
            ) {
                val color = palette.secondaryText
                val stroke = 1.3.dp.toPx()
                val pad = 2.dp.toPx()
                drawArc(
                    color = color,
                    startAngle = -50f,
                    sweepAngle = 280f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = Size(size.width - pad * 2f, size.height - pad * 2f),
                    style = Stroke(width = stroke, cap = StrokeCap.Square),
                )
                drawLine(
                    color = color,
                    start = Offset(size.width * 0.5f, 1.dp.toPx()),
                    end = Offset(size.width * 0.5f, size.height * 0.52f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Square,
                )
            }

            // Solid square marker
            Canvas(modifier = Modifier.size(5.dp)) {
                drawRect(color = palette.accent)
            }

            Spacer(modifier = Modifier.width(2.dp))

            val alertBorder = if (unreadCount > 0) palette.accent else palette.hairlineBorder
            val alertTextColor = if (unreadCount > 0) palette.accent else palette.secondaryText
            BasicText(
                text = if (unreadCount > 0) "ALERTS [$unreadCount]" else "ALERTS",
                style = typography.ticker.copy(
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    color = alertTextColor,
                ),
                modifier = Modifier
                    .testTag("top_alerts_badge")
                    .clip(RoundedCornerShape(3.dp))
                    .border(1.dp, alertBorder, RoundedCornerShape(3.dp))
                    .background(if (unreadCount > 0) palette.accent.copy(alpha = 0.12f) else palette.baseSurface.copy(alpha = 0.3f))
                    .semantics { contentDescription = "Open notifications" }
                    .clickable(role = Role.Button, onClick = onOpenNotifications)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            )

            Spacer(modifier = Modifier.width(2.dp))

            BasicText(
                text = clockText,
                style = typography.monoValue.copy(color = palette.primaryText),
            )
        }
    }
}

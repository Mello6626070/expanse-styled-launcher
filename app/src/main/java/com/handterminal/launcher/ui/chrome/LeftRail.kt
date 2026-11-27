package com.handterminal.launcher.ui.chrome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.ui.theme.TerminalTheme

private fun screenLabel(screen: ScreenView): String = when (screen) {
    ScreenView.HOME -> "Home"
    ScreenView.MAP -> "Map"
    ScreenView.WEATHER -> "Weather"
    ScreenView.DRAWER -> "App Drawer"
    ScreenView.NOTIFICATIONS -> "Notifications"
    ScreenView.CONTROLS -> "Controls"
}

/**
 * 52dp collapsible left navigation rail holding only the six 38dp circular view-switcher buttons
 * and a right-edge active caret pip when `focusZone == FocusZone.RAIL`.
 */
@Composable
fun LeftRail(
    activeScreen: ScreenView,
    focusZone: FocusZone,
    unreadCount: Int,
    sidebarsOpen: Boolean,
    onSelectScreen: (ScreenView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography

    AnimatedVisibility(
        visible = sidebarsOpen,
        enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
        exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .testTag("left_rail")
                .width(52.dp)
                .fillMaxHeight()
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ScreenView.entries.forEach { screen ->
                val isSelected = screen == activeScreen
                val showCaret = isSelected && focusZone == FocusZone.RAIL
                val ringColor = if (isSelected) palette.accent else palette.inactiveRing
                val iconColor = if (isSelected) palette.primaryText else palette.secondaryText
                val label = screenLabel(screen)

                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 38.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .semantics { contentDescription = label }
                            .clickable(role = Role.Tab) { onSelectScreen(screen) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.size(38.dp)) {
                            if (isSelected) {
                                drawCircle(color = palette.accent.copy(alpha = 0.14f))
                            }
                            drawCircle(
                                color = ringColor,
                                style = Stroke(width = if (isSelected) 1.5.dp.toPx() else 1.dp.toPx()),
                            )
                            drawRailGlyph(screen = screen, color = iconColor)
                        }
                    }

                    if (screen == ScreenView.NOTIFICATIONS && unreadCount > 0) {
                        val badgeText = if (unreadCount > 9) "9+" else unreadCount.toString()
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = (-3).dp, y = (-2).dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                text = badgeText,
                                style = typography.ticker.copy(
                                    fontSize = 8.sp,
                                    lineHeight = 9.sp,
                                    color = palette.baseSurface,
                                ),
                            )
                        }
                    }

                    if (showCaret) {
                        Canvas(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(width = 5.dp, height = 8.dp),
                        ) {
                            val caret = Path().apply {
                                moveTo(0f, 0f)
                                lineTo(size.width, size.height * 0.5f)
                                lineTo(0f, size.height)
                                close()
                            }
                            drawPath(path = caret, color = palette.accent)
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawRailGlyph(screen: ScreenView, color: Color) {
    val stroke = 1.35.dp.toPx()
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val r = 6.5.dp.toPx()

    when (screen) {
        ScreenView.HOME -> {
            val house = Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + r, cy - r * 0.1f)
                lineTo(cx + r * 0.72f, cy - r * 0.1f)
                lineTo(cx + r * 0.72f, cy + r)
                lineTo(cx - r * 0.72f, cy + r)
                lineTo(cx - r * 0.72f, cy - r * 0.1f)
                lineTo(cx - r, cy - r * 0.1f)
                close()
            }
            drawPath(path = house, color = color, style = Stroke(width = stroke))
        }

        ScreenView.MAP -> {
            val diamond = Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + r * 0.85f, cy)
                lineTo(cx, cy + r)
                lineTo(cx - r * 0.85f, cy)
                close()
            }
            drawPath(path = diamond, color = color, style = Stroke(width = stroke))
            drawCircle(color = color, radius = 1.8.dp.toPx(), center = Offset(cx, cy))
        }

        ScreenView.WEATHER -> {
            drawCircle(
                color = color,
                radius = r * 0.45f,
                center = Offset(cx, cy - r * 0.1f),
                style = Stroke(width = stroke),
            )
            drawLine(
                color = color,
                start = Offset(cx - r, cy + r * 0.65f),
                end = Offset(cx + r, cy + r * 0.65f),
                strokeWidth = stroke,
                cap = StrokeCap.Square,
            )
            drawLine(
                color = color,
                start = Offset(cx, cy - r),
                end = Offset(cx, cy - r * 0.72f),
                strokeWidth = stroke,
                cap = StrokeCap.Square,
            )
        }

        ScreenView.DRAWER -> {
            val cell = 2.6.dp.toPx()
            val gap = 2.8.dp.toPx()
            for (row in 0..1) {
                for (col in 0..1) {
                    val left = cx - gap * 0.5f - cell + col * (cell + gap)
                    val top = cy - gap * 0.5f - cell + row * (cell + gap)
                    drawRect(
                        color = color,
                        topLeft = Offset(left, top),
                        size = Size(cell, cell),
                    )
                }
            }
        }

        ScreenView.NOTIFICATIONS -> {
            val bell = Path().apply {
                moveTo(cx - r * 0.75f, cy + r * 0.45f)
                lineTo(cx - r * 0.5f, cy - r * 0.45f)
                lineTo(cx, cy - r * 0.85f)
                lineTo(cx + r * 0.5f, cy - r * 0.45f)
                lineTo(cx + r * 0.75f, cy + r * 0.45f)
                close()
            }
            drawPath(path = bell, color = color, style = Stroke(width = stroke))
            drawLine(
                color = color,
                start = Offset(cx - r * 0.3f, cy + r * 0.85f),
                end = Offset(cx + r * 0.3f, cy + r * 0.85f),
                strokeWidth = stroke,
                cap = StrokeCap.Square,
            )
        }

        ScreenView.CONTROLS -> {
            val topY = cy - r * 0.45f
            val botY = cy + r * 0.45f
            drawLine(color, Offset(cx - r, topY), Offset(cx + r, topY), strokeWidth = stroke)
            drawLine(color, Offset(cx - r, botY), Offset(cx + r, botY), strokeWidth = stroke)
            drawCircle(color = color, radius = 2.dp.toPx(), center = Offset(cx - r * 0.35f, topY))
            drawCircle(color = color, radius = 2.dp.toPx(), center = Offset(cx + r * 0.35f, botY))
        }
    }
}

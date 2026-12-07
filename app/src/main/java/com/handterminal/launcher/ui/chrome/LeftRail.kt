package com.handterminal.launcher.ui.chrome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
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
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherTool
import com.handterminal.launcher.domain.model.RailItem
import com.handterminal.launcher.ui.theme.TerminalTheme

/**
 * 52dp collapsible left sidebar displaying a variable number of apps, shortcuts, custom intents,
 * and launcher tools belonging to the active category.
 */
@Composable
fun LeftRail(
    railItems: List<RailItem>,
    railFocusIdx: Int,
    activeToolOverlay: LauncherTool?,
    focusZone: FocusZone,
    unreadCount: Int,
    sidebarsOpen: Boolean,
    onActivateRailItem: (RailItem) -> Unit,
    modifier: Modifier = Modifier,
    apps: List<AppEntry> = emptyList(),
    getCachedIcon: (AppEntry) -> ImageBitmap? = { null },
    loadIcon: suspend (AppEntry) -> ImageBitmap? = { null },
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
                .verticalScroll(rememberScrollState())
                .padding(top = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Top),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            railItems.forEachIndexed { index, item ->
                val isToolActive = item is RailItem.OpenTool && item.tool == activeToolOverlay
                val isFocused = focusZone == FocusZone.RAIL && index == railFocusIdx
                val isSelected = isFocused || isToolActive
                val ringColor = when {
                    isSelected -> palette.accent
                    item is RailItem.OpenTool -> palette.accent.copy(alpha = 0.55f)
                    else -> palette.inactiveRing
                }
                val iconColor = if (isSelected) palette.primaryText else palette.secondaryText

                Box(
                    modifier = Modifier.size(width = 48.dp, height = 38.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .semantics { contentDescription = item.label }
                            .clickable(role = Role.Button) { onActivateRailItem(item) },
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
                            if (item is RailItem.OpenTool) {
                                drawToolGlyph(tool = item.tool, color = iconColor)
                            } else if (item is RailItem.RunIntent) {
                                drawIntentGlyph(color = iconColor)
                            }
                        }

                        if (item is RailItem.LaunchApp || item is RailItem.LaunchShortcut) {
                            val pkg = when (item) {
                                is RailItem.LaunchApp -> item.packageName
                                is RailItem.LaunchShortcut -> item.packageName
                                else -> ""
                            }
                            val act = if (item is RailItem.LaunchApp) item.activityName else ""
                            val targetApp = remember(pkg, act, apps) {
                                apps.firstOrNull { it.packageName == pkg }
                                    ?: AppEntry(packageName = pkg, activityName = act, label = item.label)
                            }
                            var icon by remember(targetApp.packageName, targetApp.activityName) {
                                mutableStateOf(getCachedIcon(targetApp))
                            }
                            LaunchedEffect(targetApp.packageName, targetApp.activityName) {
                                if (icon == null) {
                                    icon = loadIcon(targetApp)
                                }
                            }
                            if (icon != null) {
                                Image(
                                    bitmap = icon!!,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                            } else {
                                val badge = item.label.trim().take(2).uppercase().ifBlank { "AP" }
                                BasicText(
                                    text = badge,
                                    style = typography.ticker.copy(
                                        fontSize = 10.sp,
                                        lineHeight = 11.sp,
                                        color = iconColor,
                                    ),
                                )
                            }
                        }
                    }

                    if (item is RailItem.OpenTool && item.tool == LauncherTool.NOTIFICATIONS && unreadCount > 0) {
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

                    if (isFocused) {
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

private fun DrawScope.drawIntentGlyph(color: Color) {
    val stroke = 1.3.dp.toPx()
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val r = 5.5.dp.toPx()
    val path = Path().apply {
        moveTo(cx + r * 0.2f, cy - r)
        lineTo(cx - r * 0.65f, cy + r * 0.08f)
        lineTo(cx + r * 0.05f, cy + r * 0.08f)
        lineTo(cx - r * 0.2f, cy + r)
        lineTo(cx + r * 0.65f, cy - r * 0.08f)
        lineTo(cx - r * 0.05f, cy - r * 0.08f)
        close()
    }
    drawPath(path, color = color, style = Stroke(width = stroke))
}

private fun DrawScope.drawToolGlyph(tool: LauncherTool, color: Color) {
    val stroke = 1.35.dp.toPx()
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val r = 6.dp.toPx()

    when (tool) {
        LauncherTool.ALL_APPS -> {
            val cell = 2.4.dp.toPx()
            val gap = 2.6.dp.toPx()
            for (row in 0..1) {
                for (col in 0..1) {
                    val left = cx - gap * 0.5f - cell + col * (cell + gap)
                    val top = cy - gap * 0.5f - cell + row * (cell + gap)
                    drawRect(color = color, topLeft = Offset(left, top), size = Size(cell, cell), style = Stroke(width = stroke))
                }
            }
        }

        LauncherTool.NOTIFICATIONS -> {
            drawRect(color = color, topLeft = Offset(cx - r * 0.78f, cy - r * 0.62f), size = Size(r * 1.56f, r * 1.24f), style = Stroke(width = stroke))
            drawLine(color, Offset(cx - r * 0.78f, cy - r * 0.62f), Offset(cx, cy + r * 0.08f), strokeWidth = stroke)
            drawLine(color, Offset(cx + r * 0.78f, cy - r * 0.62f), Offset(cx, cy + r * 0.08f), strokeWidth = stroke)
        }

        LauncherTool.CONTROLS, LauncherTool.SETTINGS -> {
            val yOffsets = listOf(-r * 0.58f, 0f, r * 0.58f)
            val knobs = listOf(cx - r * 0.35f, cx + r * 0.35f, cx - r * 0.1f)
            yOffsets.forEachIndexed { idx, dy ->
                val y = cy + dy
                drawLine(color, Offset(cx - r * 0.85f, y), Offset(cx + r * 0.85f, y), strokeWidth = stroke, cap = StrokeCap.Square)
                drawCircle(color = color, radius = 1.8.dp.toPx(), center = Offset(knobs[idx], y))
            }
        }

        LauncherTool.FOCUS_TIMER -> {
            drawCircle(color = color, radius = r * 0.85f, center = Offset(cx, cy), style = Stroke(width = stroke))
            drawLine(color, Offset(cx, cy), Offset(cx, cy - r * 0.5f), strokeWidth = stroke, cap = StrokeCap.Square)
            drawLine(color, Offset(cx, cy), Offset(cx + r * 0.4f, cy), strokeWidth = stroke, cap = StrokeCap.Square)
        }

        LauncherTool.SCRATCHPAD -> {
            drawRect(color = color, topLeft = Offset(cx - r * 0.7f, cy - r * 0.8f), size = Size(r * 1.4f, r * 1.6f), style = Stroke(width = stroke))
            drawLine(color, Offset(cx - r * 0.35f, cy - r * 0.25f), Offset(cx + r * 0.35f, cy - r * 0.25f), strokeWidth = stroke)
            drawLine(color, Offset(cx - r * 0.35f, cy + r * 0.25f), Offset(cx + r * 0.35f, cy + r * 0.25f), strokeWidth = stroke)
        }

        LauncherTool.NAV_MAP -> {
            drawCircle(color = color, radius = r * 0.85f, center = Offset(cx, cy), style = Stroke(width = stroke))
            drawCircle(color = color, radius = 1.6.dp.toPx(), center = Offset(cx, cy))
        }

        LauncherTool.WEB_SEARCH -> {
            drawCircle(color = color, radius = r * 0.62f, center = Offset(cx - r * 0.15f, cy - r * 0.15f), style = Stroke(width = stroke))
            drawLine(color, Offset(cx + r * 0.3f, cy + r * 0.3f), Offset(cx + r * 0.85f, cy + r * 0.85f), strokeWidth = stroke, cap = StrokeCap.Square)
        }

        LauncherTool.STORAGE_VIEW -> {
            drawRect(color = color, topLeft = Offset(cx - r * 0.8f, cy - r * 0.6f), size = Size(r * 1.6f, r * 1.2f), style = Stroke(width = stroke))
            drawLine(color, Offset(cx - r * 0.8f, cy), Offset(cx + r * 0.8f, cy), strokeWidth = stroke)
        }

        LauncherTool.WEATHER_DRAWER -> {
            val diamond = Path().apply {
                moveTo(cx, cy - r * 0.85f)
                lineTo(cx + r * 0.85f, cy)
                lineTo(cx, cy + r * 0.85f)
                lineTo(cx - r * 0.85f, cy)
                close()
            }
            drawPath(diamond, color = color, style = Stroke(width = stroke))
        }

        LauncherTool.CATEGORY_EDITOR -> {
            drawLine(color, Offset(cx - r * 0.7f, cy), Offset(cx + r * 0.7f, cy), strokeWidth = stroke, cap = StrokeCap.Square)
            drawLine(color, Offset(cx, cy - r * 0.7f), Offset(cx, cy + r * 0.7f), strokeWidth = stroke, cap = StrokeCap.Square)
        }
    }
}

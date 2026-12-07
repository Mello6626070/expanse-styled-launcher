package com.handterminal.launcher.ui.chrome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherCategory
import com.handterminal.launcher.ui.theme.TerminalTheme

/**
 * 52dp collapsible left sidebar displaying the ordered category rings (Home, Comms, Web, Social,
 * Media, Files, Nav, Life, Sys, Apps).
 */
@Composable
fun LeftRail(
    categories: List<LauncherCategory>,
    activeCategoryId: String,
    focusZone: FocusZone,
    sidebarsOpen: Boolean,
    onSelectCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val visibleCategories = categories.filter { it.visible }.ifEmpty { categories }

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
                .padding(top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Top),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            visibleCategories.forEach { category ->
                val isSelected = category.id == activeCategoryId
                val isFocused = focusZone == FocusZone.RAIL && isSelected
                val ringColor = when {
                    isSelected -> palette.accent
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
                            .semantics { contentDescription = "Category ${category.label}" }
                            .clickable(role = Role.Tab) { onSelectCategory(category.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.size(38.dp)) {
                            if (isSelected) {
                                drawCircle(color = palette.accent.copy(alpha = if (isFocused) 0.22f else 0.14f))
                            }
                            drawCircle(
                                color = ringColor,
                                style = Stroke(width = if (isSelected) 1.5.dp.toPx() else 1.dp.toPx()),
                            )
                            drawCategoryGlyph(iconKey = category.iconKey, color = iconColor)
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawCategoryGlyph(iconKey: String, color: Color) {
    val s = 1.35.dp.toPx()
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val r = 6.dp.toPx()

    when (iconKey.lowercase()) {
        "home" -> {
            val house = Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + r, cy - r * 0.1f)
                lineTo(cx + r * 0.7f, cy - r * 0.1f)
                lineTo(cx + r * 0.7f, cy + r)
                lineTo(cx - r * 0.7f, cy + r)
                lineTo(cx - r * 0.7f, cy - r * 0.1f)
                lineTo(cx - r, cy - r * 0.1f)
                close()
            }
            drawPath(house, color = color, style = Stroke(width = s))
        }

        "comms" -> {
            drawRect(color = color, topLeft = Offset(cx - r, cy - r * 0.65f), size = Size(r * 2f, r * 1.3f), style = Stroke(width = s))
            drawLine(color, Offset(cx - r, cy - r * 0.65f), Offset(cx, cy + r * 0.1f), strokeWidth = s)
            drawLine(color, Offset(cx + r, cy - r * 0.65f), Offset(cx, cy + r * 0.1f), strokeWidth = s)
        }

        "social" -> {
            val diamond = Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + r, cy)
                lineTo(cx, cy + r)
                lineTo(cx - r, cy)
                close()
            }
            drawPath(diamond, color = color, style = Stroke(width = s))
        }

        "media" -> {
            val tri = Path().apply {
                moveTo(cx - r * 0.55f, cy - r * 0.8f)
                lineTo(cx + r * 0.85f, cy)
                lineTo(cx - r * 0.55f, cy + r * 0.8f)
                close()
            }
            drawPath(tri, color = color, style = Stroke(width = s))
        }

        "web" -> {
            drawCircle(color = color, radius = r, center = Offset(cx, cy), style = Stroke(width = s))
            drawLine(color, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = s)
            drawLine(color, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = s)
        }

        "files" -> {
            drawRect(color = color, topLeft = Offset(cx - r * 0.85f, cy - r * 0.7f), size = Size(r * 1.7f, r * 1.4f), style = Stroke(width = s))
            drawLine(color, Offset(cx - r * 0.45f, cy - r * 0.2f), Offset(cx + r * 0.45f, cy - r * 0.2f), strokeWidth = s)
            drawLine(color, Offset(cx - r * 0.45f, cy + r * 0.25f), Offset(cx + r * 0.25f, cy + r * 0.25f), strokeWidth = s)
        }

        "nav" -> {
            drawCircle(color = color, radius = r * 0.85f, center = Offset(cx, cy), style = Stroke(width = s))
            drawCircle(color = color, radius = 1.6.dp.toPx(), center = Offset(cx, cy))
        }

        "system" -> {
            drawRect(color = color, topLeft = Offset(cx - r * 0.8f, cy - r * 0.8f), size = Size(r * 1.6f, r * 1.6f), style = Stroke(width = s))
            drawCircle(color = color, radius = 1.8.dp.toPx(), center = Offset(cx, cy))
        }

        "finance" -> {
            drawLine(color, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = s)
            drawRect(color = color, topLeft = Offset(cx - r * 0.65f, cy - r * 0.55f), size = Size(r * 1.3f, r * 1.1f), style = Stroke(width = s))
        }

        "all_apps" -> {
            val cell = 2.4.dp.toPx()
            val gap = 2.6.dp.toPx()
            for (row in 0..1) {
                for (col in 0..1) {
                    val left = cx - gap * 0.5f - cell + col * (cell + gap)
                    val top = cy - gap * 0.5f - cell + row * (cell + gap)
                    drawRect(color = color, topLeft = Offset(left, top), size = Size(cell, cell), style = Stroke(width = s))
                }
            }
        }

        else -> {
            drawCircle(color = color, radius = r * 0.8f, center = Offset(cx, cy), style = Stroke(width = s))
        }
    }
}

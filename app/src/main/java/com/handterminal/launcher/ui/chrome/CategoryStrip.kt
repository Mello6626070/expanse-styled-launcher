package com.handterminal.launcher.ui.chrome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherCategory
import com.handterminal.launcher.ui.theme.TerminalTheme

/**
 * Horizontal collapsible category strip mounted directly above the bottom [ArcDock],
 * displaying geometric category glyphs and a trailing `+` button to edit categories.
 */
@Composable
fun CategoryStrip(
    categories: List<LauncherCategory>,
    activeCategoryId: String,
    focusZone: FocusZone,
    sidebarsOpen: Boolean,
    onSelectCategory: (String) -> Unit,
    onEditCategories: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val visibleCategories = categories.filter { it.visible }.ifEmpty { categories }
    val stripFocused = focusZone == FocusZone.CATEGORY_STRIP

    AnimatedVisibility(
        visible = sidebarsOpen,
        enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
        modifier = modifier,
    ) {
        LazyRow(
            modifier = Modifier
                .testTag("category_strip")
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 2.dp)
                .border(
                    width = 1.dp,
                    color = if (stripFocused) palette.accent else palette.hairlineBorder,
                    shape = RoundedCornerShape(4.dp),
                )
                .background(palette.baseSurface.copy(alpha = 0.85f), RoundedCornerShape(4.dp)),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(visibleCategories, key = { it.id }) { category ->
                val isSelected = category.id == activeCategoryId
                val fg = if (isSelected) palette.accent else palette.secondaryText
                val bg = if (isSelected) palette.accent.copy(alpha = 0.14f) else Color.Transparent
                val borderColor = if (isSelected) palette.accent.copy(alpha = 0.65f) else Color.Transparent

                Column(
                    modifier = Modifier
                        .widthIn(min = 38.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(bg)
                        .border(1.dp, borderColor, RoundedCornerShape(4.dp))
                        .semantics { contentDescription = "Category ${category.label}" }
                        .clickable(role = Role.Tab) { onSelectCategory(category.id) }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Canvas(modifier = Modifier.size(14.dp)) {
                        drawCategoryGlyph(iconKey = category.iconKey, color = fg)
                    }
                    BasicText(
                        text = category.label.take(6).uppercase(),
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        style = typography.ticker.copy(
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            color = fg,
                        ),
                    )
                }
            }

            item(key = "__edit_categories__") {
                Column(
                    modifier = Modifier
                        .widthIn(min = 34.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .semantics { contentDescription = "Edit categories" }
                        .clickable(role = Role.Button, onClick = onEditCategories)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Canvas(modifier = Modifier.size(14.dp)) {
                        val s = 1.4.dp.toPx()
                        val cx = size.width * 0.5f
                        val cy = size.height * 0.5f
                        val r = 4.5.dp.toPx()
                        drawLine(palette.secondaryText, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = s, cap = StrokeCap.Square)
                        drawLine(palette.secondaryText, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = s, cap = StrokeCap.Square)
                    }
                    BasicText(
                        text = "EDIT",
                        maxLines = 1,
                        style = typography.ticker.copy(
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            color = palette.secondaryText,
                        ),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawCategoryGlyph(iconKey: String, color: Color) {
    val s = 1.3.dp.toPx()
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val r = 5.dp.toPx()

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

        else -> {
            drawCircle(color = color, radius = r * 0.8f, center = Offset(cx, cy), style = Stroke(width = s))
        }
    }
}

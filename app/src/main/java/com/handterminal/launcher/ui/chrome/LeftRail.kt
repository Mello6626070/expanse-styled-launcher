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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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

/** Ordered icon keys supported by [LeftRail] and selectable in `CategoryEditorScreen`. */
val CategoryIconKeys = listOf(
    "home" to "HOME",
    "comms" to "COMMS",
    "web" to "WEB",
    "media" to "MEDIA",
    "system" to "SYS",
    "all_apps" to "APPS",
    "social" to "SOCIAL",
    "finance" to "FINANCE",
    "files" to "FILES",
    "nav" to "NAV",
)

/**
 * 52dp collapsible left sidebar displaying the ordered category rings (Home, Comms, Net, Media,
 * Sys, Apps, plus any user-added categories).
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
    val stroke = Stroke(width = s, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val r = 6.2.dp.toPx()

    when (iconKey.lowercase()) {
        "home" -> {
            val house = Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + r, cy - r * 0.1f)
                lineTo(cx + r * 0.72f, cy - r * 0.1f)
                lineTo(cx + r * 0.72f, cy + r * 0.9f)
                lineTo(cx - r * 0.72f, cy + r * 0.9f)
                lineTo(cx - r * 0.72f, cy - r * 0.1f)
                lineTo(cx - r, cy - r * 0.1f)
                close()
            }
            drawPath(house, color = color, style = stroke)
            drawRect(
                color = color,
                topLeft = Offset(cx - r * 0.22f, cy + r * 0.25f),
                size = Size(r * 0.44f, r * 0.65f),
                style = stroke,
            )
        }

        "comms" -> {
            val bubble = Path().apply {
                moveTo(cx - r * 0.75f, cy - r * 0.7f)
                lineTo(cx + r * 0.75f, cy - r * 0.7f)
                quadraticTo(cx + r, cy - r * 0.7f, cx + r, cy - r * 0.4f)
                lineTo(cx + r, cy + r * 0.25f)
                quadraticTo(cx + r, cy + r * 0.55f, cx + r * 0.75f, cy + r * 0.55f)
                lineTo(cx - r * 0.2f, cy + r * 0.55f)
                lineTo(cx - r * 0.7f, cy + r * 0.95f)
                lineTo(cx - r * 0.65f, cy + r * 0.55f)
                lineTo(cx - r * 0.75f, cy + r * 0.55f)
                quadraticTo(cx - r, cy + r * 0.55f, cx - r, cy + r * 0.25f)
                lineTo(cx - r, cy - r * 0.4f)
                quadraticTo(cx - r, cy - r * 0.7f, cx - r * 0.75f, cy - r * 0.7f)
                close()
            }
            drawPath(bubble, color = color, style = stroke)
        }

        "web" -> {
            drawCircle(color = color, radius = r, center = Offset(cx, cy), style = stroke)
            drawLine(color, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = s)
            val meridian = Path().apply {
                moveTo(cx, cy - r)
                quadraticTo(cx + r * 0.6f, cy, cx, cy + r)
                moveTo(cx, cy - r)
                quadraticTo(cx - r * 0.6f, cy, cx, cy + r)
            }
            drawPath(meridian, color = color, style = stroke)
        }

        "media" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(cx - r, cy - r * 0.78f),
                size = Size(r * 2f, r * 1.56f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                style = stroke,
            )
            val tri = Path().apply {
                moveTo(cx - r * 0.28f, cy - r * 0.42f)
                lineTo(cx + r * 0.45f, cy)
                lineTo(cx - r * 0.28f, cy + r * 0.42f)
                close()
            }
            drawPath(tri, color = color, style = stroke)
        }

        "system" -> {
            val topY = cy - r * 0.6f
            val midY = cy
            val botY = cy + r * 0.6f
            drawLine(color, Offset(cx - r * 0.9f, topY), Offset(cx + r * 0.9f, topY), strokeWidth = s, cap = StrokeCap.Round)
            drawCircle(color = color, radius = 1.6.dp.toPx(), center = Offset(cx - r * 0.35f, topY))

            drawLine(color, Offset(cx - r * 0.9f, midY), Offset(cx + r * 0.9f, midY), strokeWidth = s, cap = StrokeCap.Round)
            drawCircle(color = color, radius = 1.6.dp.toPx(), center = Offset(cx + r * 0.35f, midY))

            drawLine(color, Offset(cx - r * 0.9f, botY), Offset(cx + r * 0.9f, botY), strokeWidth = s, cap = StrokeCap.Round)
            drawCircle(color = color, radius = 1.6.dp.toPx(), center = Offset(cx - r * 0.1f, botY))
        }

        "all_apps" -> {
            val dot = 1.5.dp.toPx()
            val step = 4.2.dp.toPx()
            for (row in -1..1) {
                for (col in -1..1) {
                    drawRect(
                        color = color,
                        topLeft = Offset(cx + col * step - dot * 0.5f, cy + row * step - dot * 0.5f),
                        size = Size(dot, dot),
                    )
                }
            }
        }

        "social" -> {
            drawCircle(color = color, radius = r * 0.36f, center = Offset(cx - r * 0.25f, cy - r * 0.38f), style = stroke)
            val shoulders = Path().apply {
                moveTo(cx - r * 0.85f, cy + r * 0.78f)
                quadraticTo(cx - r * 0.25f, cy + r * 0.05f, cx + r * 0.35f, cy + r * 0.78f)
            }
            drawPath(shoulders, color = color, style = stroke)
            drawCircle(color = color, radius = r * 0.28f, center = Offset(cx + r * 0.45f, cy - r * 0.25f), style = stroke)
            val secondShoulder = Path().apply {
                moveTo(cx + r * 0.35f, cy + r * 0.25f)
                quadraticTo(cx + r * 0.75f, cy + r * 0.32f, cx + r * 0.9f, cy + r * 0.78f)
            }
            drawPath(secondShoulder, color = color, style = stroke)
        }

        "files" -> {
            val folder = Path().apply {
                moveTo(cx - r * 0.9f, cy - r * 0.65f)
                lineTo(cx - r * 0.2f, cy - r * 0.65f)
                lineTo(cx, cy - r * 0.38f)
                lineTo(cx + r * 0.9f, cy - r * 0.38f)
                lineTo(cx + r * 0.9f, cy + r * 0.72f)
                lineTo(cx - r * 0.9f, cy + r * 0.72f)
                close()
            }
            drawPath(folder, color = color, style = stroke)
        }

        "nav" -> {
            val pin = Path().apply {
                moveTo(cx, cy + r * 0.95f)
                quadraticTo(cx - r * 0.8f, cy + r * 0.1f, cx - r * 0.65f, cy - r * 0.3f)
                quadraticTo(cx, cy - r * 1.05f, cx + r * 0.65f, cy - r * 0.3f)
                quadraticTo(cx + r * 0.8f, cy + r * 0.1f, cx, cy + r * 0.95f)
                close()
            }
            drawPath(pin, color = color, style = stroke)
            drawCircle(color = color, radius = 1.6.dp.toPx(), center = Offset(cx, cy - r * 0.2f))
        }

        "finance" -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(cx - r * 0.9f, cy - r * 0.62f),
                size = Size(r * 1.8f, r * 1.24f),
                cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                style = stroke,
            )
            drawLine(color, Offset(cx - r * 0.9f, cy - r * 0.18f), Offset(cx + r * 0.9f, cy - r * 0.18f), strokeWidth = s)
        }

        else -> {
            drawCircle(color = color, radius = r * 0.78f, center = Offset(cx, cy), style = stroke)
            drawCircle(color = color, radius = 1.5.dp.toPx(), center = Offset(cx, cy))
        }
    }
}

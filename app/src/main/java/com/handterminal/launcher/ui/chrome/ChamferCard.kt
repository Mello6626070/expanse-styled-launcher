package com.handterminal.launcher.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.handterminal.launcher.ui.theme.TerminalTheme
import kotlin.math.min

/** Builds a 45-degree chamfered rectangle path for cards and badges. */
fun buildChamferRectPath(width: Float, height: Float, chamferPx: Float): Path {
    val path = Path()
    if (width <= 0f || height <= 0f) return path
    val c = min(chamferPx, min(width, height) * 0.4f)
    path.moveTo(0f, c)
    path.lineTo(c, 0f)
    path.lineTo(width - c, 0f)
    path.lineTo(width, c)
    path.lineTo(width, height - c)
    path.lineTo(width - c, height)
    path.lineTo(c, height)
    path.lineTo(0f, height - c)
    path.close()
    return path
}

/** 45-degree chamfered container [Shape]. */
data class ChamferShape(private val chamfer: Dp = 10.dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val chamferPx = with(density) { chamfer.toPx() }
        return Outline.Generic(buildChamferRectPath(size.width, size.height, chamferPx))
    }
}

/**
 * Matte OLED chamfered card with `cardFill`, 1dp `hairlineBorder` (tinted to `accent` when
 * [focused] is true), and an optional uppercase Chakra Petch header bar.
 */
@Composable
fun ChamferCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    focused: Boolean = false,
    chamfer: Dp = 10.dp,
    headerTrailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val borderColor = if (focused) palette.accent else palette.hairlineBorder

    Column(
        modifier = modifier
            .drawWithCache {
                val chamferPx = chamfer.toPx()
                val strokePx = 1.dp.toPx()
                val outlinePath = buildChamferRectPath(size.width, size.height, chamferPx)
                val fillColor = palette.cardFill
                val stroke = Stroke(width = strokePx)
                onDrawBehind {
                    drawPath(path = outlinePath, color = fillColor)
                    drawPath(path = outlinePath, color = borderColor, style = stroke)
                }
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (title != null || headerTrailing != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (title != null) {
                    BasicText(
                        text = title.uppercase(),
                        style = typography.sectionHeader.copy(
                            color = if (focused) palette.accent else palette.secondaryText,
                        ),
                        maxLines = 2,
                        softWrap = true,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = if (headerTrailing != null) 8.dp else 0.dp),
                    )
                }
                if (headerTrailing != null) {
                    headerTrailing()
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .height(1.dp)
                    .background(palette.hairlineBorder),
            )
        }
        content()
    }
}

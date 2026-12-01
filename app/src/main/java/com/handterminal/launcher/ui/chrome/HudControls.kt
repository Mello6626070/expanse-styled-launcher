package com.handterminal.launcher.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.ui.theme.TerminalTheme

/** Compact chamfered action chip used across HUD screens and headers. */
@Composable
fun TerminalChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    tint: Color? = null,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val shape = remember { ChamferShape(6.dp) }
    val activeColor = tint ?: palette.accent
    val borderColor = if (active) activeColor else palette.hairlineBorder
    val fillColor = if (active) activeColor.copy(alpha = 0.14f) else palette.cardFill
    val textColor = tint ?: if (active) activeColor else palette.primaryText

    Box(
        modifier = modifier
            .background(fillColor, shape)
            .border(1.dp, borderColor, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = typography.monoValue.copy(
                fontSize = 10.5.sp,
                letterSpacing = 0.2.sp,
                color = textColor,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Label-value telemetry row with right-aligned bracketed readout. */
@Composable
fun BracketReadoutRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color? = null,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = label,
            style = typography.monoLabel,
            maxLines = 2,
            softWrap = true,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(end = 8.dp),
        )
        BasicText(
            text = "[$value]",
            style = typography.monoValue.copy(
                color = valueColor ?: palette.primaryText,
            ),
            maxLines = 2,
            softWrap = true,
        )
    }
}

/** Inline non-blocking permission prompt row rendered inside feature cards. */
@Composable
fun GrantAccessRow(
    message: String,
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val shape = remember { ChamferShape(6.dp) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.baseSurface.copy(alpha = 0.7f), shape)
            .border(1.dp, palette.hairlineBorder, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            BasicText(
                text = message,
                style = typography.monoLabel.copy(color = palette.secondaryText),
            )
        }
        TerminalChip(
            label = "[GRANT ACCESS]",
            onClick = onGrantClick,
            active = true,
        )
    }
}

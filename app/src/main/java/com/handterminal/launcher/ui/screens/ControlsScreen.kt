package com.handterminal.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.ui.chrome.ChamferCard
import com.handterminal.launcher.ui.chrome.ChamferShape
import com.handterminal.launcher.ui.chrome.GrantAccessRow
import com.handterminal.launcher.ui.chrome.TerminalChip
import com.handterminal.launcher.ui.theme.TerminalTheme
import kotlin.math.roundToInt

/**
 * Quick-settings Controls viewport aligned 1:1 with `ThumbstickReducer` rows `0..7`:
 * 0: BRIGHTNESS (+ AUTO), 1: VOLUME (+ MEDIA/RING), 2: INTERNET, 3: BLUETOOTH,
 * 4: FLASHLIGHT, 5: DO NOT DISTURB, 6: SOUND MODE, 7: AUTO-ROTATE.
 */
@Composable
fun ControlsScreen(
    uiState: LauncherUiState,
    onBrightnessChange: (Int) -> Unit,
    onToggleAutoBrightness: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    onCycleVolumeChannel: () -> Unit,
    onOpenInternetPanel: () -> Unit,
    onOpenBluetoothPanel: () -> Unit,
    onToggleFlashlight: () -> Unit,
    onToggleDnd: () -> Unit,
    onCycleSoundMode: () -> Unit,
    onToggleAutoRotate: () -> Unit,
    onRequestWriteSettings: () -> Unit,
    onRequestDndAccess: () -> Unit,
    onRequestBluetoothAccess: () -> Unit,
    modifier: Modifier = Modifier,
    onCycleScreenTimeout: () -> Unit = {},
    onOpenLocationSettings: () -> Unit = {},
    onOpenBatterySaverSettings: () -> Unit = {},
    onOpenAirplaneSettings: () -> Unit = {},
    onOpenHotspotSettings: () -> Unit = {},
    onOpenDisplaySettings: () -> Unit = {},
    onOpenSystemSettings: () -> Unit = {},
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val controls = uiState.controls
    val contentFocused = uiState.focusZone == FocusZone.CONTENT
    val focusRow = uiState.controlsFocusIdx

    fun isRowFocused(row: Int): Boolean = contentFocused && focusRow == row

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicText(
            text = "CONTROLS",
            style = typography.sectionHeader.copy(color = palette.primaryText),
        )

        // Display & Audio card (rows 0 and 1)
        ChamferCard(
            modifier = Modifier.fillMaxWidth(),
            title = "DISPLAY & AUDIO",
            focused = isRowFocused(0) || isRowFocused(1),
        ) {
            // Row 0: Brightness
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("controls_row_0")
                    .semantics { selected = isRowFocused(0) },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = "BRIGHTNESS [${controls.brightnessPercent}%]",
                        style = typography.monoValue.copy(
                            color = if (isRowFocused(0)) palette.accent else palette.primaryText,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    TerminalChip(
                        label = if (controls.autoBrightness) "[AUTO ON]" else "[AUTO]",
                        onClick = onToggleAutoBrightness,
                        active = controls.autoBrightness,
                    )
                }
                TerminalProgressSlider(
                    percent = controls.brightnessPercent,
                    focused = isRowFocused(0),
                    onPercentChange = onBrightnessChange,
                    modifier = Modifier.testTag("controls_brightness_slider"),
                )
                if (controls.writeSettingsPermissionMissing) {
                    GrantAccessRow(
                        message = "MODIFY SETTINGS REQUIRED FOR BRIGHTNESS",
                        onGrantClick = onRequestWriteSettings,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Row 1: Volume
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("controls_row_1")
                    .semantics { selected = isRowFocused(1) },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = "VOLUME [${controls.volumePercent}%]",
                        style = typography.monoValue.copy(
                            color = if (isRowFocused(1)) palette.accent else palette.primaryText,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    TerminalChip(
                        label = "[${controls.volumeChannel.name}]",
                        onClick = onCycleVolumeChannel,
                        active = true,
                    )
                }
                TerminalProgressSlider(
                    percent = controls.volumePercent,
                    focused = isRowFocused(1),
                    onPercentChange = onVolumeChange,
                    modifier = Modifier.testTag("controls_volume_slider"),
                )
            }
        }

        // Connectivity card (rows 2 and 3)
        ChamferCard(
            modifier = Modifier.fillMaxWidth(),
            title = "CONNECTIVITY",
            focused = isRowFocused(2) || isRowFocused(3),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ControlPanelRow(
                    label = "INTERNET",
                    summary = controls.internetSummary,
                    focused = isRowFocused(2),
                    onClick = onOpenInternetPanel,
                    modifier = Modifier.testTag("controls_row_2"),
                )

                ControlPanelRow(
                    label = "BLUETOOTH",
                    summary = controls.bluetoothSummary,
                    focused = isRowFocused(3),
                    onClick = onOpenBluetoothPanel,
                    modifier = Modifier.testTag("controls_row_3"),
                )

                if (controls.bluetoothPermissionMissing) {
                    GrantAccessRow(
                        message = "BLUETOOTH CONNECT NEEDED FOR DEVICE STATUS",
                        onGrantClick = onRequestBluetoothAccess,
                    )
                }
            }
        }

        // Quick Toggles 2x2 grid (rows 4..7)
        ChamferCard(
            modifier = Modifier.fillMaxWidth(),
            title = "QUICK TOGGLES",
            focused = focusRow in 4..7 && contentFocused,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickToggleTile(
                        label = "FLASHLIGHT",
                        status = when {
                            !controls.flashlightAvailable -> "UNAVAILABLE"
                            controls.flashlightOn -> "ON"
                            else -> "OFF"
                        },
                        active = controls.flashlightOn,
                        focused = isRowFocused(4),
                        enabled = controls.flashlightAvailable,
                        onClick = onToggleFlashlight,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("controls_row_4"),
                    )

                    QuickToggleTile(
                        label = "DO NOT DISTURB",
                        status = if (controls.dndEnabled) "ON" else "OFF",
                        active = controls.dndEnabled,
                        focused = isRowFocused(5),
                        enabled = true,
                        onClick = onToggleDnd,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("controls_row_5"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickToggleTile(
                        label = "SOUND MODE",
                        status = controls.soundMode.name,
                        active = controls.soundMode.name == "SOUND",
                        focused = isRowFocused(6),
                        enabled = true,
                        onClick = onCycleSoundMode,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("controls_row_6"),
                    )

                    QuickToggleTile(
                        label = "AUTO-ROTATE",
                        status = if (controls.autoRotate) "ON" else "OFF",
                        active = controls.autoRotate,
                        focused = isRowFocused(7),
                        enabled = true,
                        onClick = onToggleAutoRotate,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("controls_row_7"),
                    )
                }

                if (controls.dndPermissionMissing) {
                    GrantAccessRow(
                        message = "NOTIFICATION POLICY ACCESS FOR DND",
                        onGrantClick = onRequestDndAccess,
                    )
                }
            }
        }

        // System & Power card
        ChamferCard(
            modifier = Modifier.fillMaxWidth(),
            title = "SYSTEM & POWER",
            focused = false,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickToggleTile(
                        label = "TIMEOUT",
                        status = controls.screenTimeoutLabel,
                        active = false,
                        focused = false,
                        enabled = true,
                        onClick = onCycleScreenTimeout,
                        modifier = Modifier.weight(1f),
                    )
                    QuickToggleTile(
                        label = "BATTERY",
                        status = "${uiState.deviceStatus.batteryPercent}%",
                        active = uiState.deviceStatus.isCharging,
                        focused = false,
                        enabled = true,
                        onClick = onOpenBatterySaverSettings,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickToggleTile(
                        label = "LOCATION",
                        status = if (uiState.locationPermissionGranted) "GPS" else "CFG",
                        active = uiState.locationPermissionGranted,
                        focused = false,
                        enabled = true,
                        onClick = onOpenLocationSettings,
                        modifier = Modifier.weight(1f),
                    )
                    QuickToggleTile(
                        label = "HOTSPOT",
                        status = "OPEN",
                        active = false,
                        focused = false,
                        enabled = true,
                        onClick = onOpenHotspotSettings,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickToggleTile(
                        label = "AIRPLANE",
                        status = "OPEN",
                        active = false,
                        focused = false,
                        enabled = true,
                        onClick = onOpenAirplaneSettings,
                        modifier = Modifier.weight(1f),
                    )
                    QuickToggleTile(
                        label = "DISPLAY",
                        status = "CFG",
                        active = false,
                        focused = false,
                        enabled = true,
                        onClick = onOpenDisplaySettings,
                        modifier = Modifier.weight(1f),
                    )
                }
                ControlPanelRow(
                    label = "ANDROID SETTINGS",
                    summary = "OPEN",
                    focused = false,
                    onClick = onOpenSystemSettings,
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun TerminalProgressSlider(
    percent: Int,
    focused: Boolean,
    onPercentChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minPercent: Int = 0,
    maxPercent: Int = 100,
) {
    val palette = TerminalTheme.palette
    val shape = remember { ChamferShape(4.dp) }
    var widthPx by remember { mutableIntStateOf(1) }
    val clamped = percent.coerceIn(minPercent, maxPercent)
    val span = (maxPercent - minPercent).coerceAtLeast(1)
    val fraction = ((clamped - minPercent) / span.toFloat()).coerceIn(0f, 1f)

    fun pctFromX(x: Float): Int {
        val ratio = (x / widthPx.toFloat()).coerceIn(0f, 1f)
        return (minPercent + ratio * span).roundToInt().coerceIn(minPercent, maxPercent)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .background(palette.baseSurface.copy(alpha = 0.78f), shape)
            .border(
                width = 1.dp,
                color = if (focused) palette.accent else palette.hairlineBorder,
                shape = shape,
            )
            .pointerInput(minPercent, maxPercent) {
                detectTapGestures { offset -> onPercentChange(pctFromX(offset.x)) }
            }
            .pointerInput(minPercent, maxPercent) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onPercentChange(pctFromX(change.position.x))
                }
            }
            .padding(3.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                .background(if (focused) palette.highlight else palette.accent),
        )
    }
}

@Composable
private fun ControlPanelRow(
    label: String,
    summary: String,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val shape = remember { ChamferShape(6.dp) }
    val borderColor = if (focused) palette.accent else palette.hairlineBorder

    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { selected = focused }
            .background(palette.baseSurface.copy(alpha = 0.65f), shape)
            .border(1.dp, borderColor, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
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
                text = label,
                style = typography.monoValue.copy(
                    color = if (focused) palette.accent else palette.primaryText,
                ),
                maxLines = 2,
                softWrap = true,
            )
            BasicText(
                text = summary,
                style = typography.monoLabel,
                maxLines = 2,
                softWrap = true,
            )
        }
        BasicText(
            text = "PANEL >",
            style = typography.monoLabel.copy(color = palette.accent),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun QuickToggleTile(
    label: String,
    status: String,
    active: Boolean,
    focused: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val shape = remember { ChamferShape(6.dp) }
    val borderColor = when {
        focused -> palette.accent
        active -> palette.accent.copy(alpha = 0.65f)
        else -> palette.hairlineBorder
    }
    val fillColor = if (active) palette.accent.copy(alpha = 0.14f) else palette.baseSurface.copy(alpha = 0.65f)

    Column(
        modifier = modifier
            .semantics { selected = focused }
            .background(fillColor, shape)
            .border(1.dp, borderColor, shape)
            .clickable(enabled = enabled, role = Role.Switch, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = label,
            style = typography.monoLabel.copy(
                fontSize = 10.sp,
                letterSpacing = 0.2.sp,
                color = if (focused) palette.accent else palette.secondaryText,
            ),
            maxLines = 2,
            softWrap = true,
        )
        BasicText(
            text = "[$status]",
            style = typography.monoValue.copy(
                fontSize = 11.sp,
                letterSpacing = 0.2.sp,
                color = when {
                    !enabled -> palette.secondaryText
                    active -> palette.accent
                    else -> palette.primaryText
                },
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

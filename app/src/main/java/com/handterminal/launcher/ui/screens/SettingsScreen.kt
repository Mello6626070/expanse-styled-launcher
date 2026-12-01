package com.handterminal.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.handterminal.launcher.data.apps.IconPackInfo
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.DockAction
import com.handterminal.launcher.domain.model.IconMode
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.ui.chrome.ChamferCard
import com.handterminal.launcher.ui.chrome.ChamferShape
import com.handterminal.launcher.ui.chrome.TerminalChip
import com.handterminal.launcher.ui.theme.TerminalTheme
import kotlin.math.roundToInt

private enum class DockSlotPicker {
    LEFT,
    RIGHT,
}

/**
 * Full launcher configuration view opened from App Drawer's header gear button.
 * Covers theme presets, scrim & HUD toggles, icon modes/packs, dock slot bindings,
 * hidden apps management, weather units/city, and the optional system permissions hub.
 */
@Composable
fun SettingsScreen(
    uiState: LauncherUiState,
    installedIconPacks: List<IconPackInfo>,
    onClose: () -> Unit,
    onBackdropScrimChange: (Float) -> Unit,
    onToggleNotchContour: (Boolean) -> Unit,
    onToggleAmbientWash: (Boolean) -> Unit,
    onToggleHomeMapBackdrop: (Boolean) -> Unit,
    onSelectIconMode: (IconMode) -> Unit,
    onSelectIconPack: (String?) -> Unit,
    onToggleIconPackMonoTint: (Boolean) -> Unit,
    onSetLeftDockAction: (DockAction) -> Unit,
    onSetRightDockAction: (DockAction) -> Unit,
    onUnhidePackage: (String) -> Unit,
    onSetUseFahrenheit: (Boolean) -> Unit,
    onSetManualWeatherCity: (String) -> Unit,
    onRequestNotificationAccess: () -> Unit,
    onRequestDndAccess: () -> Unit,
    onRequestWriteSettings: () -> Unit,
    onRequestBluetoothAccess: () -> Unit,
    onRequestLocationAccess: () -> Unit,
    onRequestAccessibilityAccess: () -> Unit,
    onOpenDefaultLauncher: () -> Unit,
    modifier: Modifier = Modifier,
    overlayAccessGranted: Boolean = false,
    onSetLockScreenEnabled: (Boolean) -> Unit = {},
    onRequestOverlayAccess: () -> Unit = {},
    onOpenDreamSettings: () -> Unit = {},
    onPreviewLockScreen: () -> Unit = {},
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val settings = uiState.settings
    var cityDraft by remember(settings.manualWeatherCity) { mutableStateOf(settings.manualWeatherCity) }
    var activeDockPicker by remember { mutableStateOf<DockSlotPicker?>(null) }

    Box(modifier = modifier.fillMaxSize().testTag("settings_screen")) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TerminalChip(
                    label = "< BACK",
                    onClick = onClose,
                    modifier = Modifier.testTag("settings_back_button"),
                )
                BasicText(
                    text = "SETTINGS",
                    style = typography.sectionHeader.copy(color = palette.primaryText),
                )
            }

            // Backdrop & HUD
            ChamferCard(modifier = Modifier.fillMaxWidth(), title = "APPEARANCE") {
                val scrimPct = (settings.backdropScrim * 100f).roundToInt().coerceIn(45, 100)
                BasicText(text = "BACKDROP SCRIM [$scrimPct%]", style = typography.monoLabel)
                Spacer(modifier = Modifier.height(4.dp))
                TerminalProgressSlider(
                    percent = scrimPct,
                    minPercent = 45,
                    maxPercent = 100,
                    focused = false,
                    onPercentChange = { pct -> onBackdropScrimChange(pct / 100f) },
                )

                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsToggleRow(
                        label = "NOTCH CONTOUR",
                        enabled = settings.notchContourEnabled,
                        onToggle = { onToggleNotchContour(!settings.notchContourEnabled) },
                    )
                    SettingsToggleRow(
                        label = "AMBIENT WASH",
                        enabled = settings.ambientWashEnabled,
                        onToggle = { onToggleAmbientWash(!settings.ambientWashEnabled) },
                    )
                    SettingsToggleRow(
                        label = "HOME MAP BACKDROP",
                        enabled = settings.homeMapBackdrop,
                        onToggle = { onToggleHomeMapBackdrop(!settings.homeMapBackdrop) },
                    )
                }
            }

            // Icons & Icon Packs
            ChamferCard(modifier = Modifier.fillMaxWidth(), title = "APP ICONS") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconMode.entries.forEach { mode ->
                        val label = when (mode) {
                            IconMode.MONOCHROME_RING -> "MONO"
                            IconMode.ICON_PACK -> "PACK"
                            IconMode.ORIGINAL_COLOR -> "ORIGINAL"
                        }
                        TerminalChip(
                            label = label,
                            onClick = { onSelectIconMode(mode) },
                            active = settings.iconMode == mode,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (settings.iconMode == IconMode.ICON_PACK) {
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        label = "MONOCHROME PACK TINT",
                        enabled = settings.iconPackMonochromeTint,
                        onToggle = { onToggleIconPackMonoTint(!settings.iconPackMonochromeTint) },
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (installedIconPacks.isEmpty()) {
                        BasicText(
                            text = "NO ICON PACKS INSTALLED",
                            style = typography.monoLabel,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            installedIconPacks.forEach { pack ->
                                SettingsActionRow(
                                    label = pack.label.uppercase(),
                                    trailing = if (settings.iconPackPackage == pack.packageName) "[ACTIVE]" else "SELECT",
                                    highlighted = settings.iconPackPackage == pack.packageName,
                                    onClick = { onSelectIconPack(pack.packageName) },
                                )
                            }
                        }
                    }
                }
            }

            // Dock Actions
            ChamferCard(modifier = Modifier.fillMaxWidth(), title = "ARC DOCK SLOTS") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsActionRow(
                        label = "LEFT DOCK",
                        trailing = dockActionLabel(settings.leftDockAction),
                        highlighted = false,
                        onClick = { activeDockPicker = DockSlotPicker.LEFT },
                    )
                    SettingsActionRow(
                        label = "RIGHT DOCK",
                        trailing = dockActionLabel(settings.rightDockAction),
                        highlighted = false,
                        onClick = { activeDockPicker = DockSlotPicker.RIGHT },
                    )
                }
            }

            // Hidden Apps
            ChamferCard(modifier = Modifier.fillMaxWidth(), title = "HIDDEN APPS") {
                if (settings.hiddenPackages.isEmpty()) {
                    BasicText(text = "NO HIDDEN APPS", style = typography.monoLabel)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        settings.hiddenPackages.sorted().forEach { pkg ->
                            val label = uiState.apps.firstOrNull { it.packageName == pkg }?.label ?: pkg
                            SettingsActionRow(
                                label = label,
                                trailing = "[UNHIDE]",
                                highlighted = false,
                                onClick = { onUnhidePackage(pkg) },
                            )
                        }
                    }
                }
            }

            // Weather
            ChamferCard(modifier = Modifier.fillMaxWidth(), title = "WEATHER") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TerminalChip(
                        label = "CELSIUS",
                        onClick = { onSetUseFahrenheit(false) },
                        active = !settings.useFahrenheit,
                        modifier = Modifier.weight(1f),
                    )
                    TerminalChip(
                        label = "FAHRENHEIT",
                        onClick = { onSetUseFahrenheit(true) },
                        active = settings.useFahrenheit,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                val shape = remember { ChamferShape(6.dp) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(palette.baseSurface.copy(alpha = 0.72f), shape)
                            .border(1.dp, palette.hairlineBorder, shape)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        if (cityDraft.isEmpty()) {
                            BasicText(text = "MANUAL CITY (OPTIONAL)...", style = typography.monoLabel)
                        }
                        BasicTextField(
                            value = cityDraft,
                            onValueChange = { cityDraft = it },
                            singleLine = true,
                            textStyle = typography.monoValue,
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    TerminalChip(
                        label = "SAVE",
                        onClick = { onSetManualWeatherCity(cityDraft) },
                        active = true,
                    )
                }
            }

            // Lockscreen & Standby
            ChamferCard(modifier = Modifier.fillMaxWidth(), title = "LOCKSCREEN & STANDBY") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsToggleRow(
                        label = "KEYGUARD COMPANION",
                        enabled = settings.lockScreenEnabled,
                        onToggle = { onSetLockScreenEnabled(!settings.lockScreenEnabled) },
                    )
                    SettingsActionRow(
                        label = "OVERLAY ACCESS",
                        trailing = if (overlayAccessGranted) "[GRANTED]" else "[GRANT]",
                        highlighted = !overlayAccessGranted,
                        onClick = onRequestOverlayAccess,
                    )
                    SettingsActionRow(
                        label = "SCREENSAVER",
                        trailing = "[OPEN]",
                        highlighted = false,
                        onClick = onOpenDreamSettings,
                    )
                    SettingsActionRow(
                        label = "PREVIEW LOCKSCREEN",
                        trailing = "[LAUNCH]",
                        highlighted = false,
                        onClick = onPreviewLockScreen,
                    )
                }
            }

            // Optional Permissions Hub
            ChamferCard(modifier = Modifier.fillMaxWidth(), title = "PERMISSIONS & SYSTEM") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsActionRow(
                        label = "NOTIFICATION ACCESS",
                        trailing = if (uiState.notificationAccessGranted) "[GRANTED]" else "[GRANT]",
                        highlighted = !uiState.notificationAccessGranted,
                        onClick = onRequestNotificationAccess,
                    )
                    SettingsActionRow(
                        label = "DO NOT DISTURB POLICY",
                        trailing = if (!uiState.controls.dndPermissionMissing) "[GRANTED]" else "[GRANT]",
                        highlighted = uiState.controls.dndPermissionMissing,
                        onClick = onRequestDndAccess,
                    )
                    SettingsActionRow(
                        label = "MODIFY SYSTEM SETTINGS",
                        trailing = if (!uiState.controls.writeSettingsPermissionMissing) "[GRANTED]" else "[GRANT]",
                        highlighted = uiState.controls.writeSettingsPermissionMissing,
                        onClick = onRequestWriteSettings,
                    )
                    SettingsActionRow(
                        label = "BLUETOOTH CONNECT",
                        trailing = if (!uiState.controls.bluetoothPermissionMissing) "[GRANTED]" else "[GRANT]",
                        highlighted = uiState.controls.bluetoothPermissionMissing,
                        onClick = onRequestBluetoothAccess,
                    )
                    SettingsActionRow(
                        label = "LOCATION ACCESS",
                        trailing = if (uiState.locationPermissionGranted) "[GRANTED]" else "[GRANT]",
                        highlighted = !uiState.locationPermissionGranted,
                        onClick = onRequestLocationAccess,
                    )
                    SettingsActionRow(
                        label = "ACCESSIBILITY GESTURES",
                        trailing = if (uiState.accessibilityEnabled) "[ENABLED]" else "[ENABLE]",
                        highlighted = !uiState.accessibilityEnabled,
                        onClick = onRequestAccessibilityAccess,
                    )
                    SettingsActionRow(
                        label = "SET DEFAULT LAUNCHER",
                        trailing = ">",
                        highlighted = false,
                        onClick = onOpenDefaultLauncher,
                    )
                }
            }
        }

        activeDockPicker?.let { slot ->
            DockActionPickerModal(
                slotLabel = if (slot == DockSlotPicker.LEFT) "LEFT DOCK" else "RIGHT DOCK",
                apps = uiState.apps,
                onDismiss = { activeDockPicker = null },
                onSelect = { action ->
                    if (slot == DockSlotPicker.LEFT) {
                        onSetLeftDockAction(action)
                    } else {
                        onSetRightDockAction(action)
                    }
                    activeDockPicker = null
                },
            )
        }
    }
}

@Composable
private fun DockActionPickerModal(
    slotLabel: String,
    apps: List<AppEntry>,
    onDismiss: () -> Unit,
    onSelect: (DockAction) -> Unit,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.baseSurface.copy(alpha = 0.88f))
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        ChamferCard(
            modifier = Modifier.fillMaxSize(),
            title = "ASSIGN $slotLabel",
            focused = true,
            headerTrailing = {
                TerminalChip(label = "CLOSE", onClick = onDismiss)
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(text = "LAUNCHER SCREENS", style = typography.sectionHeader)
                ScreenView.entries.forEach { screen ->
                    SettingsActionRow(
                        label = "OPEN ${screen.name}",
                        trailing = "[SCREEN]",
                        highlighted = false,
                        onClick = { onSelect(DockAction.OpenScreen(screen)) },
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                BasicText(text = "APPLICATIONS", style = typography.sectionHeader)
                apps.forEach { app ->
                    SettingsActionRow(
                        label = app.label,
                        trailing = "[APP]",
                        highlighted = false,
                        onClick = {
                            onSelect(
                                DockAction.LaunchApp(
                                    packageName = app.packageName,
                                    activityName = app.activityName,
                                    label = app.label.uppercase(),
                                ),
                            )
                        },
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    SettingsActionRow(
        label = label,
        trailing = if (enabled) "[ON]" else "[OFF]",
        highlighted = enabled,
        onClick = onToggle,
    )
}

@Composable
private fun SettingsActionRow(
    label: String,
    trailing: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val shape = remember { ChamferShape(6.dp) }
    val borderColor = if (highlighted) palette.accent else palette.hairlineBorder

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.baseSurface.copy(alpha = 0.65f), shape)
            .border(1.dp, borderColor, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = label,
            style = typography.monoValue,
            maxLines = 2,
            softWrap = true,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        )
        BasicText(
            text = trailing,
            style = typography.monoLabel.copy(
                color = if (highlighted) palette.accent else palette.secondaryText,
                textAlign = TextAlign.End,
            ),
            maxLines = 2,
            softWrap = true,
            modifier = Modifier.widthIn(max = 160.dp),
        )
    }
}

private fun dockActionLabel(action: DockAction): String = when (action) {
    is DockAction.LaunchApp -> action.label.ifBlank { action.packageName }.uppercase()
    is DockAction.OpenScreen -> "SCREEN · ${action.screen.name}"
    is DockAction.OpenTool -> "TOOL · ${action.tool.name}"
    is DockAction.OpenCategory -> "CAT · ${action.categoryId.uppercase()}"
}

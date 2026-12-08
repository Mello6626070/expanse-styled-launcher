package com.handterminal.launcher.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.data.map.LocationFix
import com.handterminal.launcher.data.map.MapStyleConfig
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.CategoryModule
import com.handterminal.launcher.domain.model.LauncherCategory
import com.handterminal.launcher.domain.model.LauncherTool
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.NotificationItem
import com.handterminal.launcher.ui.chrome.BracketReadoutRow
import com.handterminal.launcher.ui.chrome.ChamferCard
import com.handterminal.launcher.ui.chrome.TerminalChip
import com.handterminal.launcher.ui.theme.TerminalTheme
import java.util.Locale

/**
 * Composable center workspace rendering the active [LauncherCategory]'s ordered [CategoryModule]
 * blocks inside the chamfered terminal viewport.
 */
@Composable
fun CategoryWorkspaceScreen(
    category: LauncherCategory,
    uiState: LauncherUiState,
    clockText: String,
    dateText: String,
    onToggleDeviceCard: () -> Unit,
    onExpandNotifications: () -> Unit,
    onDismissNotification: (String) -> Unit,
    onOpenNotification: (NotificationItem) -> Unit,
    onReplyNotification: (String, String) -> Boolean = { _, _ -> true },
    onRequestNotificationAccess: () -> Unit,
    onRequestAudioVisualizerAccess: () -> Unit = {},
    onMediaPrevious: () -> Unit,
    onMediaPlayPause: () -> Unit,
    onMediaNext: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    onToggleFocusTimer: () -> Unit,
    onResetFocusTimer: () -> Unit,
    onSetFocusTimerMinutes: (Int) -> Unit,
    onUpdateScratchpad: (String) -> Unit,
    onOpenWebQuery: (String) -> Unit,
    onAddBookmark: (String, String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onOpenTool: (LauncherTool) -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onSetAppCategories: (String, Set<String>) -> Unit,
    getCachedIcon: (AppEntry) -> ImageBitmap?,
    loadIcon: suspend (AppEntry) -> ImageBitmap?,
    modifier: Modifier = Modifier,
    isWaveformPaused: Boolean = false,
    locationFix: LocationFix? = null,
    onOpenInMaps: (Double, Double) -> Unit = { _, _ -> },
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val scrollState = rememberScrollState()

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("category_workspace_${category.id}")
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = category.label.uppercase(),
                style = typography.sectionHeader.copy(color = palette.accent),
            )
            if (category.autoDnd) {
                BasicText(
                    text = if (uiState.controls.dndPermissionMissing) "[GRANT DND]" else "[AUTO DND]",
                    style = typography.ticker.copy(color = palette.secondaryText),
                )
            }
        }

        category.modules.forEach { module ->
            when (module) {
                CategoryModule.CLOCK_HEADER -> {
                    ChamferCard(chamfer = 8.dp) {
                        BasicText(
                            text = clockText,
                            style = typography.clockDisplay.copy(color = palette.primaryText),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            BasicText(
                                text = dateText,
                                style = typography.ticker.copy(color = palette.secondaryText),
                            )
                            uiState.deviceStatus.nextAlarm?.let { alarm ->
                                BasicText(
                                    text = "[ALM $alarm]",
                                    style = typography.ticker.copy(color = palette.accent),
                                )
                            }
                        }
                    }
                }

                CategoryModule.DEVICE_TELEMETRY -> {
                    val device = uiState.deviceStatus
                    val modelHeader = device.modelName.trim().ifBlank { "HANDHELD" }.uppercase()
                    ChamferCard(
                        title = "DEVICE · $modelHeader",
                        modifier = Modifier.clickable(onClick = onToggleDeviceCard),
                        headerTrailing = {
                            BasicText(
                                text = if (device.expanded) "[-]" else "[+]",
                                style = typography.ticker.copy(color = palette.accent),
                            )
                        },
                    ) {
                        BracketReadoutRow("BATTERY", "${device.batteryPercent}%")
                        if (device.expanded) {
                            BracketReadoutRow("NETWORK", device.networkSummary.uppercase())
                            BracketReadoutRow("STORAGE", device.storageSummary)
                            BracketReadoutRow("MEMORY", device.memorySummary)
                        }
                    }
                }

                CategoryModule.PRIORITY_ALERTS -> {
                    ChamferCard(
                        title = "NOTIFICATIONS",
                        headerTrailing = {
                            TerminalChip(
                                label = "ALL >",
                                onClick = onExpandNotifications,
                            )
                        },
                    ) {
                        if (!uiState.notificationAccessGranted) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BasicText(
                                    text = "NOTIFICATION ACCESS REQUIRED",
                                    style = typography.ticker.copy(color = palette.secondaryText),
                                )
                                TerminalChip(label = "GRANT", active = true, onClick = onRequestNotificationAccess)
                            }
                        } else {
                            NotificationRowsBlock(
                                items = uiState.notifications.take(3),
                                emptyText = "NO ACTIVE ALERTS",
                                onOpen = onOpenNotification,
                                onDismiss = onDismissNotification,
                                onReply = onReplyNotification,
                            )
                        }
                    }
                }

                CategoryModule.CATEGORY_NOTIFICATIONS -> {
                    ChamferCard(
                        title = "${category.label.uppercase()} ALERTS",
                        headerTrailing = {
                            TerminalChip(label = "ALL >", onClick = onExpandNotifications)
                        },
                    ) {
                        if (!uiState.notificationAccessGranted) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BasicText(
                                    text = "NOTIFICATION ACCESS REQUIRED",
                                    style = typography.ticker.copy(color = palette.secondaryText),
                                )
                                TerminalChip(label = "GRANT", active = true, onClick = onRequestNotificationAccess)
                            }
                        } else {
                            NotificationRowsBlock(
                                items = uiState.categoryNotifications.take(8),
                                emptyText = "NO ${category.label.uppercase()} ALERTS",
                                onOpen = onOpenNotification,
                                onDismiss = onDismissNotification,
                                onReply = onReplyNotification,
                            )
                        }
                    }
                }

                CategoryModule.ACTIVE_MEDIA -> {
                    val media = uiState.media
                    if (media != null) {
                        ActiveMediaCard(
                            media = media,
                            focused = false,
                            isWaveformPaused = isWaveformPaused,
                            onPrevious = onMediaPrevious,
                            onPlayPause = onMediaPlayPause,
                            onNext = onMediaNext,
                            visualizerBands = uiState.visualizerBands,
                            visualizerPermissionGranted = uiState.audioVisualizerPermissionGranted,
                            onRequestVisualizerAccess = onRequestAudioVisualizerAccess,
                        )
                    } else if (category.id != com.handterminal.launcher.domain.model.DefaultCategories.HOME_ID) {
                        ChamferCard(
                            title = "ACTIVE MEDIA",
                            headerTrailing = {
                                BasicText(
                                    text = "[IDLE]",
                                    style = typography.ticker.copy(color = palette.secondaryText),
                                )
                            },
                        ) {
                            BasicText(
                                text = "NO ACTIVE MEDIA SESSION",
                                style = typography.ticker.copy(color = palette.secondaryText),
                            )
                        }
                    }
                }

                CategoryModule.MEDIA_VOLUME -> {
                    val vol = uiState.controls.volumePercent.coerceIn(0, 100)
                    ChamferCard(
                        title = "MEDIA VOLUME",
                        headerTrailing = {
                            BasicText(
                                text = "[$vol%]",
                                style = typography.ticker.copy(color = palette.accent),
                            )
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TerminalChip(label = "-10", onClick = { onVolumeChange((vol - 10).coerceAtLeast(0)) })
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(8.dp)
                                    .border(1.dp, palette.hairlineBorder)
                                    .background(palette.baseSurface),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(vol / 100f)
                                        .height(8.dp)
                                        .background(palette.accent),
                                )
                            }
                            TerminalChip(label = "+10", onClick = { onVolumeChange((vol + 10).coerceAtMost(100)) })
                        }
                    }
                }

                CategoryModule.FOCUS_TIMER -> {
                    FocusTimerModuleCard(
                        uiState = uiState,
                        onToggle = onToggleFocusTimer,
                        onReset = onResetFocusTimer,
                        onSetMinutes = onSetFocusTimerMinutes,
                    )
                }

                CategoryModule.SCRATCHPAD -> {
                    ScratchpadModuleCard(
                        text = uiState.settings.scratchpadText,
                        onUpdate = onUpdateScratchpad,
                    )
                }

                CategoryModule.WEB_SEARCH_BOOKMARKS -> {
                    WebSearchModuleCard(
                        bookmarks = uiState.settings.webBookmarks,
                        onSearch = onOpenWebQuery,
                        onAddBookmark = onAddBookmark,
                        onRemoveBookmark = onRemoveBookmark,
                    )
                }

                CategoryModule.STORAGE_SUMMARY -> {
                    ChamferCard(
                        title = "STORAGE",
                        headerTrailing = {
                            TerminalChip(
                                label = "OPEN >",
                                onClick = { onOpenTool(LauncherTool.STORAGE_VIEW) },
                            )
                        },
                    ) {
                        BracketReadoutRow("CAPACITY", uiState.deviceStatus.storageSummary)
                    }
                }

                CategoryModule.HARDWARE_CONTROLS -> {
                    val c = uiState.controls
                    ChamferCard(
                        title = "HARDWARE CONTROLS",
                        headerTrailing = {
                            TerminalChip(
                                label = "OPEN >",
                                onClick = { onOpenTool(LauncherTool.CONTROLS) },
                            )
                        },
                    ) {
                        BracketReadoutRow("BRIGHTNESS", "${c.brightnessPercent}%")
                        BracketReadoutRow("VOLUME", "${c.volumePercent}%")
                        BracketReadoutRow("WI-FI", c.internetSummary)
                        BracketReadoutRow("DND", if (c.dndEnabled) "ON" else "OFF")
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TerminalChip(label = "CTRL", onClick = { onOpenTool(LauncherTool.CONTROLS) })
                            TerminalChip(label = "CATS", onClick = { onOpenTool(LauncherTool.CATEGORY_EDITOR) })
                            TerminalChip(label = "SET", onClick = { onOpenTool(LauncherTool.SETTINGS) })
                        }
                    }
                }

                CategoryModule.NAV_PREVIEW -> {
                    val context = LocalContext.current
                    val mapAvailable = remember(context) { MapStyleConfig.ensureInitialized(context) }
                    val centerLat = locationFix?.latitude ?: MapStyleConfig.DEFAULT_LATITUDE
                    val centerLon = locationFix?.longitude ?: MapStyleConfig.DEFAULT_LONGITUDE
                    val areaLabel = locationFix?.areaLabel ?: "OFFLINE GRID"

                    ChamferCard(
                        title = "NAV · MAP",
                        headerTrailing = {
                            TerminalChip(
                                label = "OPEN IN MAPS >",
                                active = true,
                                onClick = { onOpenInMaps(centerLat, centerLon) },
                            )
                        },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .border(1.dp, palette.hairlineBorder, RoundedCornerShape(4.dp))
                                .background(palette.baseSurface),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (mapAvailable) {
                                MapLibreViewHost(
                                    latitude = centerLat,
                                    longitude = centerLon,
                                    locationFix = locationFix,
                                    locationPermissionGranted = uiState.locationPermissionGranted,
                                    accentColorArgb = palette.accent.toArgb(),
                                    recenterNonce = 0,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                OfflineCoordinateGrid(modifier = Modifier.fillMaxSize())
                            }
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawCircle(
                                    color = palette.accent,
                                    radius = 3.5.dp.toPx(),
                                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicText(
                                text = areaLabel.uppercase(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = typography.monoLabel.copy(color = palette.primaryText),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                            )
                            BasicText(
                                text = String.format(Locale.US, "%.4f, %.4f", centerLat, centerLon),
                                maxLines = 1,
                                softWrap = false,
                                style = typography.ticker.copy(color = palette.secondaryText),
                            )
                        }
                    }

                    val weather = uiState.weather
                    val tempText = weather?.let { w ->
                        if (uiState.settings.useFahrenheit) "${(w.temperatureC * 9 / 5 + 32).toInt()}°F" else "${w.temperatureC.toInt()}°C"
                    } ?: "--"
                    val condText = weather?.conditionLabel?.uppercase() ?: "NO DATA"
                    val windText = weather?.let { w -> "${w.windKmh.toInt()} KM/H" } ?: "--"
                    val humidityText = weather?.let { w -> "${w.humidityPercent}%" } ?: "--"
                    val pressureText = weather?.pressureHpa?.let { "$it HPA" } ?: "-- HPA"
                    ChamferCard(
                        title = "WEATHER",
                        headerTrailing = weather?.locationLabel?.takeIf { it.isNotBlank() }?.let { loc ->
                            {
                                BasicText(
                                    text = loc.uppercase(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = typography.ticker.copy(color = palette.accent),
                                    modifier = Modifier.widthIn(max = 140.dp),
                                )
                            }
                        },
                    ) {
                        BracketReadoutRow("TEMP", tempText)
                        BracketReadoutRow("COND", condText)
                        BracketReadoutRow("WIND", windText)
                        BracketReadoutRow("HUMIDITY", humidityText)
                        BracketReadoutRow("PRESSURE", pressureText)
                    }
                }

                CategoryModule.CATEGORY_APPS -> {
                    CategoryAppsCard(
                        title = "${category.label.uppercase()} APPS",
                        apps = uiState.categoryApps,
                        onLaunchApp = onLaunchApp,
                        getCachedIcon = getCachedIcon,
                        loadIcon = loadIcon,
                    )
                }

                CategoryModule.PINNED_APPS,
                CategoryModule.NAV_MAP,
                CategoryModule.ALL_APPS,
                -> Unit
            }
        }
        }
    }
}

@Composable
private fun NotificationRowsBlock(
    items: List<NotificationItem>,
    emptyText: String,
    onOpen: (NotificationItem) -> Unit,
    onDismiss: (String) -> Unit,
    onReply: (String, String) -> Boolean,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    if (items.isEmpty()) {
        BasicText(
            text = emptyText,
            style = typography.ticker.copy(color = palette.secondaryText),
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { item ->
            HomeNotificationSummaryRow(
                item = item,
                onOpen = { onOpen(item) },
                onDismiss = { onDismiss(item.key) },
                onReply = { text -> onReply(item.key, text) },
            )
        }
    }
}

@Composable
private fun FocusTimerModuleCard(
    uiState: LauncherUiState,
    onToggle: () -> Unit,
    onReset: () -> Unit,
    onSetMinutes: (Int) -> Unit,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val timer = uiState.focusTimer
    val mins = timer.remainingSeconds / 60
    val secs = timer.remainingSeconds % 60
    val formatted = String.format(Locale.US, "%02d:%02d", mins, secs)

    ChamferCard(
        title = "FOCUS TIMER",
        headerTrailing = {
            BasicText(
                text = if (timer.isRunning) "[RUNNING]" else "[PAUSED]",
                style = typography.ticker.copy(color = palette.accent),
            )
        },
    ) {
        BasicText(
            text = formatted,
            style = typography.clockDisplay.copy(fontSize = 26.sp, color = palette.primaryText),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TerminalChip(label = if (timer.isRunning) "PAUSE" else "START", active = true, onClick = onToggle)
            TerminalChip(label = "RESET", onClick = onReset)
            TerminalChip(label = "15M", onClick = { onSetMinutes(15) })
            TerminalChip(label = "25M", onClick = { onSetMinutes(25) })
        }
    }
}

@Composable
private fun ScratchpadModuleCard(
    text: String,
    onUpdate: (String) -> Unit,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    var draft by remember(text) { mutableStateOf(text) }

    ChamferCard(
        title = "SCRATCHPAD",
        headerTrailing = {
            TerminalChip(
                label = "CLR",
                onClick = {
                    draft = ""
                    onUpdate("")
                },
            )
        },
    ) {
        BasicTextField(
            value = draft,
            onValueChange = {
                draft = it
                onUpdate(it)
            },
            textStyle = typography.body.copy(color = palette.primaryText, fontSize = 12.sp),
            cursorBrush = SolidColor(palette.accent),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.hairlineBorder, RoundedCornerShape(4.dp))
                .padding(8.dp),
            decorationBox = { inner ->
                if (draft.isEmpty()) {
                    BasicText(
                        text = "TYPE QUICK NOTES...",
                        style = typography.ticker.copy(color = palette.secondaryText),
                    )
                }
                inner()
            },
        )
    }
}

@Composable
private fun WebSearchModuleCard(
    bookmarks: List<com.handterminal.launcher.domain.model.WebBookmark>,
    onSearch: (String) -> Unit,
    onAddBookmark: (String, String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    var query by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var bmLabel by remember { mutableStateOf("") }
    var bmUrl by remember { mutableStateOf("") }

    ChamferCard(
        title = "WEB SEARCH & LINKS",
        headerTrailing = {
            TerminalChip(label = if (adding) "CLOSE" else "+ LINK", onClick = { adding = !adding })
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = typography.body.copy(color = palette.primaryText, fontSize = 12.sp),
                cursorBrush = SolidColor(palette.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    onSearch(query)
                    query = ""
                }),
                modifier = Modifier
                    .weight(1f)
                    .border(1.dp, palette.hairlineBorder, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        BasicText("SEARCH WEB OR URL...", style = typography.ticker.copy(color = palette.secondaryText))
                    }
                    inner()
                },
            )
            TerminalChip(
                label = "GO",
                active = true,
                onClick = {
                    onSearch(query)
                    query = ""
                },
            )
        }

        if (adding) {
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicTextField(
                    value = bmLabel,
                    onValueChange = { bmLabel = it },
                    singleLine = true,
                    textStyle = typography.body.copy(color = palette.primaryText, fontSize = 11.sp),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, palette.hairlineBorder, RoundedCornerShape(4.dp))
                        .padding(6.dp),
                    decorationBox = { inner ->
                        if (bmLabel.isEmpty()) BasicText("LABEL", style = typography.ticker.copy(color = palette.secondaryText))
                        inner()
                    },
                )
                BasicTextField(
                    value = bmUrl,
                    onValueChange = { bmUrl = it },
                    singleLine = true,
                    textStyle = typography.body.copy(color = palette.primaryText, fontSize = 11.sp),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, palette.hairlineBorder, RoundedCornerShape(4.dp))
                        .padding(6.dp),
                    decorationBox = { inner ->
                        if (bmUrl.isEmpty()) BasicText("HTTPS://...", style = typography.ticker.copy(color = palette.secondaryText))
                        inner()
                    },
                )
                TerminalChip(
                    label = "SAVE LINK",
                    active = true,
                    onClick = {
                        onAddBookmark(bmLabel, bmUrl)
                        bmLabel = ""
                        bmUrl = ""
                        adding = false
                    },
                )
            }
        }

        if (bookmarks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                bookmarks.forEach { bm ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(
                            text = bm.label.uppercase(),
                            style = typography.body.copy(color = palette.primaryText, fontSize = 11.sp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSearch(bm.url) },
                        )
                        TerminalChip(label = "DEL", onClick = { onRemoveBookmark(bm.id) })
                    }
                }
            }
        }
    }
}



@Composable
private fun CategoryAppsCard(
    title: String,
    apps: List<AppEntry>,
    onLaunchApp: (AppEntry) -> Unit,
    getCachedIcon: (AppEntry) -> ImageBitmap?,
    loadIcon: suspend (AppEntry) -> ImageBitmap?,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography

    ChamferCard(
        title = title,
        headerTrailing = {
            BasicText(
                text = "${apps.size} APPS",
                style = typography.ticker.copy(color = palette.secondaryText),
            )
        },
    ) {
        if (apps.isEmpty()) {
            BasicText(
                text = "NO APPS ASSIGNED",
                style = typography.ticker.copy(color = palette.secondaryText),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                apps.chunked(3).forEach { rowApps ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowApps.forEach { app ->
                            var icon by remember(app.packageName, app.activityName) {
                                mutableStateOf(getCachedIcon(app))
                            }
                            LaunchedEffect(app.packageName, app.activityName) {
                                if (icon == null) {
                                    icon = loadIcon(app)
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, palette.hairlineBorder, RoundedCornerShape(4.dp))
                                    .background(palette.baseSurface.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                                    .clickable(role = Role.Button) { onLaunchApp(app) }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, palette.accent.copy(alpha = 0.5f), CircleShape)
                                        .background(palette.accent.copy(alpha = 0.1f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (icon != null) {
                                        Image(
                                            bitmap = icon!!,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape),
                                        )
                                    } else {
                                        BasicText(
                                            text = app.label.take(2).uppercase(),
                                            style = typography.monoLabel.copy(color = palette.highlight),
                                        )
                                    }
                                }
                                BasicText(
                                    text = app.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = typography.ticker.copy(
                                        color = palette.primaryText,
                                        textAlign = TextAlign.Center,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        repeat(3 - rowApps.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

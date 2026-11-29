package com.handterminal.launcher.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.domain.AppCategoryClassifier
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
    onRequestNotificationAccess: () -> Unit,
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
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val scrollState = rememberScrollState()
    var assigningApp by remember { mutableStateOf<AppEntry?>(null) }

    Column(
        modifier = modifier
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
                        NotificationRowsBlock(
                            items = uiState.categoryNotifications.take(5),
                            emptyText = "NO ${category.label.uppercase()} ALERTS",
                            onOpen = onOpenNotification,
                            onDismiss = onDismissNotification,
                        )
                    }
                }

                CategoryModule.ACTIVE_MEDIA -> {
                    val media = uiState.media
                    ChamferCard(
                        title = "ACTIVE MEDIA",
                        headerTrailing = {
                            BasicText(
                                text = if (media?.isPlaying == true) "[PLAYING]" else "[IDLE]",
                                style = typography.ticker.copy(color = palette.accent),
                            )
                        },
                    ) {
                        if (media == null) {
                            BasicText(
                                text = "NO ACTIVE MEDIA SESSION",
                                style = typography.ticker.copy(color = palette.secondaryText),
                            )
                        } else {
                            BasicText(
                                text = media.title.ifBlank { "UNTITLED" },
                                style = typography.cardTitle.copy(color = palette.primaryText),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (media.artist.isNotBlank()) {
                                BasicText(
                                    text = media.artist,
                                    style = typography.ticker.copy(color = palette.secondaryText),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TerminalChip(label = "PREV", onClick = onMediaPrevious)
                                TerminalChip(
                                    label = if (media.isPlaying) "PAUSE" else "PLAY",
                                    active = true,
                                    onClick = onMediaPlayPause,
                                )
                                TerminalChip(label = "NEXT", onClick = onMediaNext)
                            }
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
                    ChamferCard(title = "STORAGE") {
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
                    }
                }

                CategoryModule.PINNED_APPS,
                CategoryModule.CATEGORY_APPS,
                -> {
                    val apps = if (module == CategoryModule.PINNED_APPS) {
                        uiState.categoryApps.take(8)
                    } else {
                        uiState.categoryApps
                    }
                    ChamferCard(
                        title = "${category.label.uppercase()} APPS (${apps.size})",
                        headerTrailing = {
                            TerminalChip(
                                label = "ALL >",
                                onClick = { onOpenTool(LauncherTool.ALL_APPS) },
                            )
                        },
                    ) {
                        if (apps.isEmpty()) {
                            BasicText(
                                text = "NO APPS ASSIGNED · LONG-PRESS IN ALL APPS",
                                style = typography.ticker.copy(color = palette.secondaryText),
                            )
                        } else {
                            CategoryAppGrid(
                                apps = apps,
                                onLaunchApp = onLaunchApp,
                                onLongPressApp = { assigningApp = it },
                                getCachedIcon = getCachedIcon,
                                loadIcon = loadIcon,
                            )
                        }
                    }
                }

                CategoryModule.NAV_MAP -> Unit
            }
        }
    }

    assigningApp?.let { app ->
        val assigned = AppCategoryClassifier.categoriesFor(app, uiState.settings.appCategoryOverrides)
        AppCategoryAssignDialog(
            app = app,
            categories = uiState.settings.categories,
            assignedIds = assigned,
            onToggleCategory = { catId ->
                val next = if (catId in assigned) assigned - catId else assigned + catId
                onSetAppCategories(app.packageName, next)
            },
            onDismiss = { assigningApp = null },
        )
    }
}

@Composable
private fun NotificationRowsBlock(
    items: List<NotificationItem>,
    emptyText: String,
    onOpen: (NotificationItem) -> Unit,
    onDismiss: (String) -> Unit,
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onOpen(item) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = item.appLabel.uppercase(),
                        style = typography.ticker.copy(color = palette.accent),
                        maxLines = 1,
                    )
                    BasicText(
                        text = item.title.ifBlank { item.text },
                        style = typography.body.copy(color = palette.primaryText, fontSize = 11.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TerminalChip(label = "CLR", onClick = { onDismiss(item.key) })
            }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryAppGrid(
    apps: List<AppEntry>,
    onLaunchApp: (AppEntry) -> Unit,
    onLongPressApp: (AppEntry) -> Unit,
    getCachedIcon: (AppEntry) -> ImageBitmap?,
    loadIcon: suspend (AppEntry) -> ImageBitmap?,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val rows = apps.chunked(4)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { rowApps ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rowApps.forEach { app ->
                    var icon by remember(app.packageName) { mutableStateOf(getCachedIcon(app)) }
                    LaunchedEffect(app.packageName) {
                        if (icon == null) icon = loadIcon(app)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .combinedClickable(
                                onClick = { onLaunchApp(app) },
                                onLongClick = { onLongPressApp(app) },
                            )
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .border(1.dp, palette.inactiveRing, CircleShape)
                                .background(palette.baseSurface),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (icon != null) {
                                Image(
                                    bitmap = icon!!,
                                    contentDescription = app.label,
                                    modifier = Modifier.size(26.dp),
                                )
                            } else {
                                BasicText(
                                    text = app.label.take(2).uppercase(),
                                    style = typography.ticker.copy(color = palette.accent),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        BasicText(
                            text = app.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = typography.ticker.copy(fontSize = 9.sp, color = palette.primaryText),
                        )
                    }
                }
                repeat(4 - rowApps.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** Inline selector to toggle which categories an [AppEntry] belongs to. */
@Composable
fun AppCategoryAssignDialog(
    app: AppEntry,
    categories: List<LauncherCategory>,
    assignedIds: Set<String>,
    onToggleCategory: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography

    ChamferCard(
        title = "CATEGORIES · ${app.label.uppercase()}",
        headerTrailing = {
            TerminalChip(label = "DONE", active = true, onClick = onDismiss)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.filter { it.id != "home" }.chunked(3).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    row.forEach { cat ->
                        val active = cat.id in assignedIds
                        TerminalChip(
                            label = cat.label.uppercase(),
                            active = active,
                            onClick = { onToggleCategory(cat.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(3 - row.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
            BasicText(
                text = "TAP TO ASSIGN OR REMOVE CATEGORY TAGS",
                style = typography.ticker.copy(color = palette.secondaryText),
            )
        }
    }
}

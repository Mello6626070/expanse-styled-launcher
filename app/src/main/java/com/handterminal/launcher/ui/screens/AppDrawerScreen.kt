package com.handterminal.launcher.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.AppShortcutItem
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.ui.chrome.ChamferCard
import com.handterminal.launcher.ui.chrome.ChamferShape
import com.handterminal.launcher.ui.theme.TerminalTheme
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private val ALPHABET_INDEX = ('A'..'Z').toList()
private const val GRID_COLUMNS = 4

/**
 * Computes the first index in [apps] matching [letter], or the nearest following section when
 * [letter] has no direct entries. Returns `null` when [apps] is empty.
 */
fun findScrollIndexForLetter(
    apps: List<AppEntry>,
    letter: Char,
): Int? {
    if (apps.isEmpty()) return null
    val target = letter.uppercaseChar()
    val exactOrAfter = apps.indexOfFirst { entry ->
        val first = entry.label.trim().firstOrNull()?.uppercaseChar() ?: '#'
        first >= target
    }
    return if (exactOrAfter >= 0) exactOrAfter else apps.lastIndex
}

/**
 * Center viewport App Drawer featuring `< HOME` chip, live `SEARCH APPS...` input, compact
 * `OPEN SETTINGS` gear trigger, 4-column alphabetical grid with thumbstick focus outline,
 * right-edge A-Z quick scrubber, and a long-press chamfered action sheet.
 */
@Composable
fun AppDrawerScreen(
    uiState: LauncherUiState,
    onSearchQueryChange: (String) -> Unit,
    onNavigateHome: () -> Unit,
    onOpenSettings: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onPinLeftDock: (AppEntry) -> Unit,
    onPinRightDock: (AppEntry) -> Unit,
    onLaunchShortcut: (AppShortcutItem) -> Unit,
    onToggleHideApp: (AppEntry) -> Unit,
    onOpenAppInfo: (AppEntry) -> Unit,
    onUninstallApp: (AppEntry) -> Unit,
    modifier: Modifier = Modifier,
    requestSearchFocus: Boolean = false,
    onSearchFocusHandled: () -> Unit = {},
    onSetAppCategories: (String, Set<String>) -> Unit = { _, _ -> },
    showBackButton: Boolean = true,
    getCachedIcon: (AppEntry) -> ImageBitmap? = { null },
    loadIcon: suspend (AppEntry) -> ImageBitmap? = { null },
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val searchFocusRequester = remember { FocusRequester() }
    var longPressedApp by remember { mutableStateOf<AppEntry?>(null) }
    var scrubbingLetter by remember { mutableStateOf<Char?>(null) }

    val apps = uiState.filteredApps
    val isContentFocused = uiState.focusZone == FocusZone.CONTENT
    val focusedIdx = uiState.drawerFocusIdx

    LaunchedEffect(requestSearchFocus) {
        if (requestSearchFocus) {
            runCatching { searchFocusRequester.requestFocus() }
            onSearchFocusHandled()
        }
    }

    LaunchedEffect(isContentFocused, focusedIdx, apps.size) {
        if (isContentFocused && apps.isNotEmpty() && focusedIdx in apps.indices) {
            gridState.animateScrollToItem(focusedIdx)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header row: < HOME chip and APP DRAWER title + count
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showBackButton) {
                    ActionChip(
                        label = "< HOME",
                        onClick = onNavigateHome,
                        modifier = Modifier.testTag("drawer_home_chip"),
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = "APP DRAWER",
                        style = typography.sectionHeader.copy(color = palette.primaryText),
                        maxLines = 1,
                        softWrap = false,
                    )
                    BasicText(
                        text = "[${apps.size}]",
                        style = typography.monoLabel.copy(color = palette.accent),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            // Search bar + compact Settings gear button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchInputBar(
                    query = uiState.drawerSearchQuery,
                    onQueryChange = onSearchQueryChange,
                    focusRequester = searchFocusRequester,
                    modifier = Modifier.weight(1f),
                )

                SettingsGearButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("open_settings_button"),
                )
            }

            // Main 4-column grid + right-edge A-Z scrubber
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (apps.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ChamferCard(title = "NO MATCHES") {
                            BasicText(
                                text = if (uiState.drawerSearchQuery.isBlank()) {
                                    "NO LAUNCHABLE APPS"
                                } else {
                                    "NO APPS MATCH '${uiState.drawerSearchQuery.uppercase()}'"
                                },
                                style = typography.monoLabel,
                            )
                        }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxSize()) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(GRID_COLUMNS),
                            state = gridState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("drawer_app_grid"),
                            contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(
                                items = apps,
                                key = { _, app -> "${app.packageName}/${app.activityName}" },
                            ) { index, app ->
                                val tileFocused = isContentFocused && index == focusedIdx
                                DrawerAppTile(
                                    app = app,
                                    focused = tileFocused,
                                    iconCacheKey = Triple(
                                        uiState.settings.iconMode,
                                        uiState.settings.iconPackPackage,
                                        uiState.settings.iconPackMonochromeTint,
                                    ),
                                    getCachedIcon = getCachedIcon,
                                    loadIcon = loadIcon,
                                    onClick = { onLaunchApp(app) },
                                    onLongClick = { longPressedApp = app },
                                )
                            }
                        }

                        AlphabetScrubber(
                            activeLetter = scrubbingLetter,
                            onSelectLetter = { letter ->
                                scrubbingLetter = letter
                                findScrollIndexForLetter(apps, letter)?.let { targetIdx ->
                                    scope.launch { gridState.scrollToItem(targetIdx) }
                                }
                            },
                            onScrubEnd = { scrubbingLetter = null },
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(start = 2.dp)
                                .testTag("drawer_az_scrubber"),
                        )
                    }
                }

                if (scrubbingLetter != null) {
                    ChamferCard(
                        focused = true,
                        chamfer = 8.dp,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 26.dp),
                    ) {
                        BasicText(
                            text = scrubbingLetter.toString(),
                            style = typography.cardTitle.copy(
                                fontSize = 18.sp,
                                color = palette.accent,
                            ),
                        )
                    }
                }
            }
        }

        longPressedApp?.let { targetApp ->
            val isHidden = targetApp.packageName in uiState.settings.hiddenPackages
            AppActionSheet(
                app = targetApp,
                isHidden = isHidden,
                onDismiss = { longPressedApp = null },
                onPinLeftDock = {
                    onPinLeftDock(targetApp)
                    longPressedApp = null
                },
                onPinRightDock = {
                    onPinRightDock(targetApp)
                    longPressedApp = null
                },
                onLaunchShortcut = { shortcut ->
                    onLaunchShortcut(shortcut)
                    longPressedApp = null
                },
                onToggleHide = {
                    onToggleHideApp(targetApp)
                    longPressedApp = null
                },
                onOpenAppInfo = {
                    onOpenAppInfo(targetApp)
                    longPressedApp = null
                },
                onUninstall = {
                    onUninstallApp(targetApp)
                    longPressedApp = null
                },
                categories = uiState.settings.categories,
                assignedCategoryIds = com.handterminal.launcher.domain.AppCategoryClassifier.categoriesFor(
                    targetApp,
                    uiState.settings.appCategoryOverrides,
                ),
                onToggleCategory = { catId ->
                    val current = com.handterminal.launcher.domain.AppCategoryClassifier.categoriesFor(
                        targetApp,
                        uiState.settings.appCategoryOverrides,
                    )
                    val next = if (catId in current) current - catId else current + catId
                    onSetAppCategories(targetApp.packageName, next)
                },
            )
        }
    }
}

@Composable
private fun SearchInputBar(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val shape = remember { ChamferShape(8.dp) }

    Row(
        modifier = modifier
            .height(36.dp)
            .background(palette.cardFill, shape)
            .border(1.dp, palette.hairlineBorder, shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                BasicText(
                    text = "SEARCH APPS...",
                    style = typography.monoLabel.copy(color = palette.secondaryText),
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = typography.monoValue.copy(color = palette.primaryText),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("drawer_search_input"),
            )
        }

        if (query.isNotEmpty()) {
            BasicText(
                text = "CLR",
                style = typography.monoLabel.copy(color = palette.accent),
                modifier = Modifier
                    .clickable(role = Role.Button) { onQueryChange("") }
                    .padding(horizontal = 2.dp),
            )
        }
    }
}

@Composable
private fun SettingsGearButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val shape = remember { ChamferShape(8.dp) }

    Box(
        modifier = modifier
            .size(36.dp)
            .background(palette.cardFill, shape)
            .border(1.dp, palette.hairlineBorder, shape)
            .semantics { contentDescription = "OPEN SETTINGS" }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val ringRadius = size.minDimension * 0.27f
            val toothInner = size.minDimension * 0.34f
            val toothOuter = size.minDimension * 0.45f
            val stroke = 1.4.dp.toPx()

            drawCircle(
                color = palette.primaryText,
                radius = ringRadius,
                center = Offset(cx, cy),
                style = Stroke(width = stroke),
            )

            for (i in 0 until 6) {
                val angle = Math.toRadians((i * 60).toDouble())
                val start = Offset(
                    x = cx + (toothInner * cos(angle)).toFloat(),
                    y = cy + (toothInner * sin(angle)).toFloat(),
                )
                val end = Offset(
                    x = cx + (toothOuter * cos(angle)).toFloat(),
                    y = cy + (toothOuter * sin(angle)).toFloat(),
                )
                drawLine(
                    color = palette.primaryText,
                    start = start,
                    end = end,
                    strokeWidth = stroke,
                    cap = StrokeCap.Square,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerAppTile(
    app: AppEntry,
    focused: Boolean,
    iconCacheKey: Any,
    getCachedIcon: (AppEntry) -> ImageBitmap?,
    loadIcon: suspend (AppEntry) -> ImageBitmap?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val tileShape = remember { ChamferShape(8.dp) }

    val iconBitmap by produceState<ImageBitmap?>(
        initialValue = getCachedIcon(app),
        key1 = app.packageName,
        key2 = app.activityName,
        key3 = iconCacheKey,
    ) {
        value = loadIcon(app)
    }

    Column(
        modifier = modifier
            .then(
                if (focused) {
                    Modifier
                        .background(palette.accent.copy(alpha = 0.12f), tileShape)
                        .border(1.dp, palette.accent, tileShape)
                } else {
                    Modifier
                },
            )
            .semantics { selected = focused }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier.size(42.dp),
            contentAlignment = Alignment.Center,
        ) {
            val loaded = iconBitmap
            if (loaded != null) {
                Image(
                    bitmap = loaded,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(32.dp),
                )
            } else {
                val monogram = app.label.trim().take(2).uppercase().ifEmpty { "AP" }
                BasicText(
                    text = monogram,
                    style = typography.monoValue.copy(
                        fontSize = 11.sp,
                        color = if (focused) palette.accent else palette.primaryText,
                    ),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        BasicText(
            text = app.label,
            style = typography.monoLabel.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
                color = if (focused) palette.accent else palette.primaryText,
                textAlign = TextAlign.Center,
            ),
            maxLines = 2,
            softWrap = true,
        )
    }
}

@Composable
private fun AlphabetScrubber(
    activeLetter: Char?,
    onSelectLetter: (Char) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    var scrubberHeightPx by remember { mutableIntStateOf(0) }

    fun letterAtOffset(y: Float): Char {
        if (scrubberHeightPx <= 0) return ALPHABET_INDEX.first()
        val fraction = (y / scrubberHeightPx.toFloat()).coerceIn(0f, 0.9999f)
        val index = (fraction * ALPHABET_INDEX.size).toInt().coerceIn(0, ALPHABET_INDEX.lastIndex)
        return ALPHABET_INDEX[index]
    }

    Column(
        modifier = modifier
            .width(18.dp)
            .onSizeChanged { scrubberHeightPx = it.height }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onSelectLetter(letterAtOffset(offset.y))
                    onScrubEnd()
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { offset -> onSelectLetter(letterAtOffset(offset.y)) },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        onSelectLetter(letterAtOffset(change.position.y))
                    },
                    onDragEnd = onScrubEnd,
                    onDragCancel = onScrubEnd,
                )
            },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ALPHABET_INDEX.forEach { letter ->
            val isActive = activeLetter == letter
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = letter.toString(),
                    style = typography.ticker.copy(
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        color = if (isActive) palette.accent else palette.secondaryText,
                    ),
                )
            }
        }
    }
}

@Composable
private fun AppActionSheet(
    app: AppEntry,
    isHidden: Boolean,
    onDismiss: () -> Unit,
    onPinLeftDock: () -> Unit,
    onPinRightDock: () -> Unit,
    onLaunchShortcut: (AppShortcutItem) -> Unit,
    onToggleHide: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onUninstall: () -> Unit,
    categories: List<com.handterminal.launcher.domain.model.LauncherCategory> = emptyList(),
    assignedCategoryIds: Set<String> = emptySet(),
    onToggleCategory: (String) -> Unit = {},
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.baseSurface.copy(alpha = 0.80f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .padding(16.dp)
            .testTag("app_action_sheet"),
        contentAlignment = Alignment.Center,
    ) {
        ChamferCard(
            title = app.label,
            focused = true,
            headerTrailing = {
                ActionChip(label = "CLOSE", onClick = onDismiss)
            },
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                BasicText(
                    text = app.packageName,
                    style = typography.monoLabel,
                    softWrap = true,
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActionChip(
                        label = "LEFT DOCK",
                        onClick = onPinLeftDock,
                        accent = true,
                        modifier = Modifier.weight(1f),
                    )
                    ActionChip(
                        label = "RIGHT DOCK",
                        onClick = onPinRightDock,
                        accent = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (app.shortcuts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    BasicText(
                        text = "SHORTCUTS",
                        style = typography.sectionHeader,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        app.shortcuts.forEach { shortcut ->
                            SheetRowButton(
                                label = shortcut.shortLabel.uppercase(),
                                trailing = ">",
                                onClick = { onLaunchShortcut(shortcut) },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SheetRowButton(
                        label = if (isHidden) "UNHIDE FROM DRAWER" else "HIDE FROM DRAWER",
                        trailing = if (isHidden) "[SHOW]" else "[HIDE]",
                        onClick = onToggleHide,
                    )
                    SheetRowButton(
                        label = "APP INFO",
                        trailing = ">",
                        onClick = onOpenAppInfo,
                    )
                    if (!app.isSystemApp) {
                        SheetRowButton(
                            label = "UNINSTALL",
                            trailing = "[DEL]",
                            tint = palette.alert,
                            onClick = onUninstall,
                        )
                    }
                    if (categories.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        BasicText(
                            text = "CATEGORIES",
                            style = typography.sectionHeader,
                        )
                        categories.filter {
                            it.id != com.handterminal.launcher.domain.model.DefaultCategories.HOME_ID &&
                                it.id != com.handterminal.launcher.domain.model.DefaultCategories.ALL_APPS_ID
                        }.chunked(3).forEach { rowCats ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                rowCats.forEach { cat ->
                                    ActionChip(
                                        label = cat.label,
                                        onClick = { onToggleCategory(cat.id) },
                                        accent = cat.id in assignedCategoryIds,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(3 - rowCats.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val shape = remember { ChamferShape(6.dp) }
    val borderColor = if (accent) palette.accent else palette.hairlineBorder
    val textColor = if (accent) palette.accent else palette.primaryText

    Box(
        modifier = modifier
            .background(palette.cardFill, shape)
            .border(1.dp, borderColor, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = typography.monoValue.copy(fontSize = 11.sp, color = textColor),
            maxLines = 2,
            softWrap = true,
        )
    }
}

@Composable
private fun SheetRowButton(
    label: String,
    trailing: String,
    onClick: () -> Unit,
    tint: Color? = null,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val shape = remember { ChamferShape(6.dp) }
    val textColor = tint ?: palette.primaryText

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.baseSurface.copy(alpha = 0.65f), shape)
            .border(1.dp, palette.hairlineBorder, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = label,
            style = typography.monoValue.copy(fontSize = 11.sp, color = textColor),
            maxLines = 2,
            softWrap = true,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        )
        BasicText(
            text = trailing,
            style = typography.monoLabel.copy(
                fontSize = 11.sp,
                color = tint ?: palette.secondaryText,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

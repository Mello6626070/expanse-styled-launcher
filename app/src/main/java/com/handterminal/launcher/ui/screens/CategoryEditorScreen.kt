package com.handterminal.launcher.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.domain.model.CategoryModule
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.LauncherCategory
import com.handterminal.launcher.domain.model.RailItem
import com.handterminal.launcher.ui.chrome.CategoryIconKeys
import com.handterminal.launcher.ui.chrome.ChamferCard
import com.handterminal.launcher.ui.chrome.TerminalChip
import com.handterminal.launcher.ui.theme.TerminalTheme

/**
 * Interactive category manager allowing users to add, rename, reorder, show/hide,
 * assign modules, toggle theme/auto-DND, and add custom `RunIntent` sidebar hooks.
 */
@Composable
fun CategoryEditorScreen(
    categories: List<LauncherCategory>,
    onSaveCategories: (List<LauncherCategory>) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    var editingId by remember { mutableStateOf<String?>(null) }
    var newLabel by remember { mutableStateOf("") }
    var intentLabel by remember { mutableStateOf("") }
    var intentUri by remember { mutableStateOf("") }
    var intentPkg by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("category_editor_screen")
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ChamferCard(
            title = "CATEGORY EDITOR",
            headerTrailing = {
                TerminalChip(label = "CLOSE", active = true, onClick = onClose)
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = newLabel,
                    onValueChange = { newLabel = it },
                    singleLine = true,
                    textStyle = typography.body.copy(color = palette.primaryText, fontSize = 12.sp),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, palette.hairlineBorder, RoundedCornerShape(4.dp))
                        .padding(8.dp),
                    decorationBox = { inner ->
                        if (newLabel.isEmpty()) {
                            BasicText("NEW CATEGORY NAME...", style = typography.ticker.copy(color = palette.secondaryText))
                        }
                        inner()
                    },
                )
                TerminalChip(
                    label = "+ ADD",
                    active = true,
                    onClick = {
                        val trimmed = newLabel.trim()
                        if (trimmed.isNotBlank()) {
                            val slug = "cat_${System.currentTimeMillis()}"
                            val created = LauncherCategory(
                                id = slug,
                                label = trimmed.uppercase(),
                                iconKey = "custom",
                                modules = emptyList(),
                            )
                            onSaveCategories(categories + created)
                            newLabel = ""
                            editingId = slug
                        }
                    },
                )
            }
        }

        categories.forEachIndexed { index, cat ->
            val isExpanded = editingId == cat.id
            ChamferCard(
                title = "${index + 1}. ${cat.label.uppercase()}",
                headerTrailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (index > 0) {
                            TerminalChip(
                                label = "UP",
                                onClick = {
                                    val mutable = categories.toMutableList()
                                    val moved = mutable.removeAt(index)
                                    mutable.add(index - 1, moved)
                                    onSaveCategories(mutable)
                                },
                            )
                        }
                        if (cat.id != DefaultCategories.HOME_ID) {
                            TerminalChip(
                                label = if (cat.visible) "HIDE" else "SHOW",
                                active = !cat.visible,
                                onClick = {
                                    onSaveCategories(
                                        categories.map { if (it.id == cat.id) it.copy(visible = !it.visible) else it },
                                    )
                                },
                            )
                        }
                        TerminalChip(
                            label = if (isExpanded) "DONE" else "EDIT",
                            active = isExpanded,
                            onClick = { editingId = if (isExpanded) null else cat.id },
                        )
                    }
                },
            ) {
                if (!isExpanded) {
                    BasicText(
                        text = "${cat.modules.size} MODULES · ${cat.railItems.size} PINNED RAIL",
                        style = typography.ticker.copy(color = palette.secondaryText),
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TerminalChip(
                                label = if (cat.autoDnd) "AUTO DND: ON" else "AUTO DND: OFF",
                                active = cat.autoDnd,
                                onClick = {
                                    onSaveCategories(
                                        categories.map { if (it.id == cat.id) it.copy(autoDnd = !it.autoDnd) else it },
                                    )
                                },
                            )
                        }

                        BasicText("ICON", style = typography.sectionHeader)
                        CategoryIconKeys.chunked(3).forEach { rowIcons ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                rowIcons.forEach { (key, label) ->
                                    TerminalChip(
                                        label = label,
                                        active = cat.iconKey == key,
                                        onClick = {
                                            onSaveCategories(
                                                categories.map { if (it.id == cat.id) it.copy(iconKey = key) else it },
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(3 - rowIcons.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        BasicText("MODULES", style = typography.sectionHeader)
                        listOf(
                            CategoryModule.FOCUS_TIMER,
                            CategoryModule.SCRATCHPAD,
                            CategoryModule.WEB_SEARCH_BOOKMARKS,
                            CategoryModule.CATEGORY_NOTIFICATIONS,
                            CategoryModule.ACTIVE_MEDIA,
                            CategoryModule.STORAGE_SUMMARY,
                        ).chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                pair.forEach { mod ->
                                    val enabled = mod in cat.modules
                                    TerminalChip(
                                        label = mod.name,
                                        active = enabled,
                                        onClick = {
                                            val updatedMods = if (enabled) cat.modules - mod else cat.modules + mod
                                            onSaveCategories(
                                                categories.map { if (it.id == cat.id) it.copy(modules = updatedMods) else it },
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        BasicText("ADD CUSTOM INTENT / LINK TO SIDEBAR", style = typography.sectionHeader)
                        BasicTextField(
                            value = intentLabel,
                            onValueChange = { intentLabel = it },
                            singleLine = true,
                            textStyle = typography.body.copy(color = palette.primaryText, fontSize = 11.sp),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, palette.hairlineBorder, RoundedCornerShape(4.dp))
                                .padding(6.dp),
                            decorationBox = { inner ->
                                if (intentLabel.isEmpty()) BasicText("LABEL (E.G. SCRIPT)", style = typography.ticker.copy(color = palette.secondaryText))
                                inner()
                            },
                        )
                        BasicTextField(
                            value = intentUri,
                            onValueChange = { intentUri = it },
                            singleLine = true,
                            textStyle = typography.body.copy(color = palette.primaryText, fontSize = 11.sp),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, palette.hairlineBorder, RoundedCornerShape(4.dp))
                                .padding(6.dp),
                            decorationBox = { inner ->
                                if (intentUri.isEmpty()) BasicText("URI OR ACTION (E.G. HTTPS://...)", style = typography.ticker.copy(color = palette.secondaryText))
                                inner()
                            },
                        )
                        BasicTextField(
                            value = intentPkg,
                            onValueChange = { intentPkg = it },
                            singleLine = true,
                            textStyle = typography.body.copy(color = palette.primaryText, fontSize = 11.sp),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, palette.hairlineBorder, RoundedCornerShape(4.dp))
                                .padding(6.dp),
                            decorationBox = { inner ->
                                if (intentPkg.isEmpty()) BasicText("OPTIONAL PACKAGE (E.G. COM.TERMUX)", style = typography.ticker.copy(color = palette.secondaryText))
                                inner()
                            },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TerminalChip(
                                label = "+ ADD RAIL INTENT",
                                active = true,
                                onClick = {
                                    if (intentLabel.isNotBlank() && intentUri.isNotBlank()) {
                                        val item = RailItem.RunIntent(
                                            label = intentLabel.trim().uppercase(),
                                            uriOrAction = intentUri.trim(),
                                            packageName = intentPkg.trim(),
                                        )
                                        onSaveCategories(
                                            categories.map { if (it.id == cat.id) it.copy(railItems = it.railItems + item) else it },
                                        )
                                        intentLabel = ""
                                        intentUri = ""
                                        intentPkg = ""
                                    }
                                },
                            )
                            if (cat.id !in DefaultCategories.defaults().map { it.id }) {
                                TerminalChip(
                                    label = "DELETE CATEGORY",
                                    onClick = {
                                        onSaveCategories(categories.filterNot { it.id == cat.id })
                                        editingId = null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

package com.handterminal.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.NotificationFilter
import com.handterminal.launcher.domain.model.NotificationItem
import com.handterminal.launcher.ui.chrome.ChamferCard
import com.handterminal.launcher.ui.chrome.ChamferShape
import com.handterminal.launcher.ui.chrome.GrantAccessRow
import com.handterminal.launcher.ui.chrome.TerminalChip
import com.handterminal.launcher.ui.theme.TerminalTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val NOTIF_TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

/**
 * Center viewport Notifications screen featuring `ALL` / `APPS` / `SYSTEM` filter strip,
 * `CLEAR ALL` button, scrollable chamfered notification cards with thumbstick focus selection,
 * inline reply capabilities for messages, and an inline `[GRANT ACCESS]` fallback when notification
 * listener access is disabled.
 */
@Composable
fun NotificationsScreen(
    uiState: LauncherUiState,
    onSelectFilter: (NotificationFilter) -> Unit,
    onDismissNotification: (String) -> Unit,
    onClearAllNotifications: () -> Unit,
    onOpenNotification: (NotificationItem) -> Unit,
    onRequestNotificationAccess: () -> Unit,
    modifier: Modifier = Modifier,
    onReplyNotification: (String, String) -> Boolean = { _, _ -> true },
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val listState = rememberLazyListState()
    val filtered = uiState.filteredNotifications
    val contentFocused = uiState.focusZone == FocusZone.CONTENT
    val focusedIdx = uiState.notificationFocusIdx
    var replyingKey by remember { mutableStateOf<String?>(null) }
    var replyText by remember { mutableStateOf("") }

    LaunchedEffect(contentFocused, focusedIdx, filtered.size) {
        if (contentFocused && filtered.isNotEmpty() && focusedIdx in filtered.indices) {
            listState.animateScrollToItem(focusedIdx)
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "NOTIFICATIONS",
                    style = typography.sectionHeader.copy(color = palette.primaryText),
                    maxLines = 1,
                    softWrap = false,
                )
                BasicText(
                    text = "[${filtered.size}]",
                    style = typography.monoLabel.copy(color = palette.accent),
                    maxLines = 1,
                    softWrap = false,
                )
            }

            TerminalChip(
                label = "CLEAR ALL",
                onClick = onClearAllNotifications,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NotificationFilter.entries.forEach { filter ->
                TerminalChip(
                    label = filter.name,
                    onClick = { onSelectFilter(filter) },
                    active = uiState.notificationFilter == filter,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (!uiState.notificationAccessGranted) {
                ChamferCard(
                    modifier = Modifier.fillMaxWidth(),
                    title = "PERMISSION REQUIRED",
                ) {
                    GrantAccessRow(
                        message = "ENABLE NOTIFICATION LISTENER TO READ AND DISMISS ALERTS",
                        onGrantClick = onRequestNotificationAccess,
                    )
                }
            } else if (filtered.isEmpty()) {
                ChamferCard(
                    modifier = Modifier.fillMaxWidth(),
                    title = "INBOX",
                ) {
                    BasicText(
                        text = "NO ACTIVE NOTIFICATIONS",
                        style = typography.monoLabel,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        items = filtered,
                        key = { _, item -> item.key },
                    ) { index, item ->
                        val cardFocused = contentFocused && index == focusedIdx
                        val isReplying = replyingKey == item.key
                        val timestamp = if (item.timestampMs > 0L) {
                            Instant.ofEpochMilli(item.timestampMs)
                                .atZone(ZoneId.systemDefault())
                                .format(NOTIF_TIME_FORMATTER)
                        } else {
                            ""
                        }
                        val headerTag = buildString {
                            append(item.appLabel.uppercase())
                            if (item.isSystem) append(" [SYS]")
                            if (timestamp.isNotEmpty()) append(" $timestamp")
                        }

                        ChamferCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("notification_card_${item.key}")
                                .semantics { selected = cardFocused }
                                .clickable(role = Role.Button) { onOpenNotification(item) },
                            title = headerTag,
                            focused = cardFocused,
                            headerTrailing = {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (item.canReply) {
                                        TerminalChip(
                                            label = if (isReplying) "CLOSE" else "REPLY",
                                            onClick = {
                                                replyingKey = if (isReplying) null else item.key
                                                replyText = ""
                                            },
                                            modifier = Modifier.testTag("notif_reply_${item.key}"),
                                        )
                                    }
                                    TerminalChip(
                                        label = "CLR",
                                        onClick = { onDismissNotification(item.key) },
                                        modifier = Modifier.testTag("notif_clr_${item.key}"),
                                    )
                                }
                            },
                        ) {
                            BasicText(
                                text = item.title,
                                style = typography.cardTitle,
                                maxLines = 3,
                                softWrap = true,
                            )
                            if (item.text.isNotBlank()) {
                                Spacer(modifier = Modifier.height(3.dp))
                                BasicText(
                                    text = item.text,
                                    style = typography.body.copy(color = palette.secondaryText),
                                    softWrap = true,
                                )
                            }
                            if (isReplying) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(palette.baseSurface, ChamferShape(4.dp))
                                        .border(1.dp, palette.accent, ChamferShape(4.dp))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {}
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (replyText.isEmpty()) {
                                            BasicText(
                                                text = "TYPE REPLY...",
                                                style = typography.monoLabel.copy(color = palette.secondaryText),
                                            )
                                        }
                                        BasicTextField(
                                            value = replyText,
                                            onValueChange = { replyText = it },
                                            singleLine = true,
                                            textStyle = typography.monoValue.copy(color = palette.primaryText),
                                            cursorBrush = SolidColor(palette.accent),
                                            keyboardOptions = KeyboardOptions(
                                                capitalization = KeyboardCapitalization.Sentences,
                                                imeAction = ImeAction.Send,
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onSend = {
                                                    if (replyText.isNotBlank() && onReplyNotification(item.key, replyText.trim())) {
                                                        replyingKey = null
                                                        replyText = ""
                                                    }
                                                },
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("notif_reply_input_${item.key}"),
                                        )
                                    }
                                    TerminalChip(
                                        label = "SEND",
                                        active = replyText.isNotBlank(),
                                        onClick = {
                                            if (replyText.isNotBlank() && onReplyNotification(item.key, replyText.trim())) {
                                                replyingKey = null
                                                replyText = ""
                                            }
                                        },
                                        modifier = Modifier.testTag("notif_reply_send_${item.key}"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

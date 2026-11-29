package com.handterminal.launcher.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.MediaState
import com.handterminal.launcher.domain.model.NotificationItem
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.ui.chrome.BracketReadoutRow
import com.handterminal.launcher.ui.chrome.ChamferCard
import com.handterminal.launcher.ui.chrome.ChamferShape
import com.handterminal.launcher.ui.chrome.GrantAccessRow
import com.handterminal.launcher.ui.chrome.TerminalChip
import com.handterminal.launcher.ui.theme.TerminalTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private const val MAX_HOME_NOTIFICATIONS = 3
private const val WAVEFORM_BAR_COUNT = 18

/**
 * Primary Home viewport hosting the clock/date card, collapsible DEVICE telemetry card,
 * NOTIFICATIONS summary card, dynamic Active Media card, and vertical/double-tap gestures.
 */
@Composable
fun HomeScreen(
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
    onSwipeUpOpenDrawer: () -> Unit,
    onDoubleTapLockScreen: () -> Unit,
    modifier: Modifier = Modifier,
    isWaveformPaused: Boolean = false,
    onReplyNotification: (String, String) -> Boolean = { _, _ -> true },
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val scrollState = rememberScrollState()
    val swipeThresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
    val contentFocused = uiState.focusZone == FocusZone.CONTENT

    val gestureConnection = remember(swipeThresholdPx) {
        object : NestedScrollConnection {
            var accumulatedY = 0f
            var firedThisGesture = false

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && !firedThisGesture) {
                    accumulatedY += available.y
                    if (accumulatedY < -swipeThresholdPx) {
                        firedThisGesture = true
                        onSwipeUpOpenDrawer()
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!firedThisGesture) {
                    if (accumulatedY < -swipeThresholdPx * 0.5f || available.y < -600f) {
                        firedThisGesture = true
                        onSwipeUpOpenDrawer()
                    }
                }
                accumulatedY = 0f
                firedThisGesture = false
                return Velocity.Zero
            }
        }
    }

    val device = uiState.deviceStatus
    val modelHeader = device.modelName.trim().ifBlank { "HANDHELD" }.uppercase()

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen_root")
            .nestedScroll(gestureConnection)
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { onDoubleTapLockScreen() })
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Clock & date card
            ChamferCard(
                modifier = Modifier.fillMaxWidth(),
                focused = contentFocused && uiState.media == null,
            ) {
                BasicText(
                    text = clockText,
                    style = typography.clockDisplay,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = dateText,
                        style = typography.monoLabel.copy(color = palette.primaryText),
                        maxLines = 2,
                        softWrap = true,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        device.nextAlarm?.let { alarm ->
                            BasicText(
                                text = "[ALM $alarm]",
                                style = typography.monoValue.copy(color = palette.accent),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        BasicText(
                            text = "[${device.networkSummary}]",
                            style = typography.monoLabel,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Collapsible DEVICE card
            ChamferCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onToggleDeviceCard),
                title = "DEVICE · $modelHeader",
                headerTrailing = {
                    BasicText(
                        text = if (device.expanded) "[-]" else "[+]",
                        style = typography.monoValue.copy(color = palette.accent),
                    )
                },
            ) {
                if (device.expanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        val batteryText = if (device.isCharging) {
                            "${device.batteryPercent}% CHG"
                        } else {
                            "${device.batteryPercent}%"
                        }
                        val batteryColor = if (device.batteryPercent <= 15 && !device.isCharging) {
                            palette.alert
                        } else {
                            palette.primaryText
                        }
                        BracketReadoutRow(
                            label = "BATTERY",
                            value = batteryText,
                            valueColor = batteryColor,
                        )
                        BracketReadoutRow(
                            label = "NETWORK",
                            value = device.networkSummary,
                        )
                        BracketReadoutRow(
                            label = "STORAGE",
                            value = device.storageSummary,
                        )
                        BracketReadoutRow(
                            label = "MEMORY",
                            value = device.memorySummary,
                        )
                    }
                } else {
                    BasicText(
                        text = "TAP TO EXPAND TELEMETRY",
                        style = typography.monoLabel,
                    )
                }
            }

            // NOTIFICATIONS summary card
            ChamferCard(
                modifier = Modifier.fillMaxWidth(),
                title = "NOTIFICATIONS",
                headerTrailing = {
                    TerminalChip(
                        label = "EXPAND >",
                        onClick = onExpandNotifications,
                    )
                },
            ) {
                if (!uiState.notificationAccessGranted) {
                    GrantAccessRow(
                        message = "NOTIFICATION ACCESS REQUIRED",
                        onGrantClick = onRequestNotificationAccess,
                    )
                } else if (uiState.notifications.isEmpty()) {
                    BasicText(
                        text = "NO ACTIVE NOTIFICATIONS",
                        style = typography.monoLabel,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.notifications.take(MAX_HOME_NOTIFICATIONS).forEach { item ->
                            key(item.key) {
                                HomeNotificationSummaryRow(
                                    item = item,
                                    onOpen = { onOpenNotification(item) },
                                    onDismiss = { onDismissNotification(item.key) },
                                    onReply = { text -> onReplyNotification(item.key, text) },
                                )
                            }
                        }
                    }
                }
            }

            // Dynamic Active Media card
            uiState.media?.let { media ->
                ActiveMediaCard(
                    media = media,
                    focused = contentFocused,
                    isWaveformPaused = isWaveformPaused || uiState.activeScreen != ScreenView.HOME,
                    onPrevious = onMediaPrevious,
                    onPlayPause = onMediaPlayPause,
                    onNext = onMediaNext,
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
internal fun HomeNotificationSummaryRow(
    item: NotificationItem,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onReply: (String) -> Boolean,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val shape = remember { ChamferShape(6.dp) }
    var isReplying by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_notif_row_${item.key}")
            .background(palette.baseSurface.copy(alpha = 0.65f), shape)
            .border(1.dp, palette.hairlineBorder, shape)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                BasicText(
                    text = "${item.appLabel.uppercase()} · ${item.title}",
                    style = typography.monoValue.copy(fontSize = 11.sp),
                    maxLines = 2,
                    softWrap = true,
                )
                if (item.text.isNotBlank()) {
                    BasicText(
                        text = item.text,
                        style = typography.monoLabel,
                        maxLines = 3,
                        softWrap = true,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (item.canReply) {
                    TerminalChip(
                        label = if (isReplying) "CLOSE" else "REPLY",
                        onClick = {
                            isReplying = !isReplying
                            replyText = ""
                        },
                        modifier = Modifier.testTag("home_notif_reply_${item.key}"),
                    )
                }
                TerminalChip(
                    label = "CLR",
                    onClick = onDismiss,
                    modifier = Modifier.testTag("home_notif_clr_${item.key}"),
                )
            }
        }

        if (isReplying) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.baseSurface, ChamferShape(4.dp))
                    .border(1.dp, palette.accent, ChamferShape(4.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                                if (replyText.isNotBlank() && onReply(replyText.trim())) {
                                    isReplying = false
                                    replyText = ""
                                }
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_notif_reply_input_${item.key}"),
                    )
                }
                TerminalChip(
                    label = "SEND",
                    active = replyText.isNotBlank(),
                    onClick = {
                        if (replyText.isNotBlank() && onReply(replyText.trim())) {
                            isReplying = false
                            replyText = ""
                        }
                    },
                    modifier = Modifier.testTag("home_notif_reply_send_${item.key}"),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ActiveMediaCard(
    media: MediaState,
    focused: Boolean,
    isWaveformPaused: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    visualizerBands: List<Float> = emptyList(),
    visualizerPermissionGranted: Boolean = true,
    onRequestVisualizerAccess: () -> Unit = {},
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val animateBars = media.isPlaying && !isWaveformPaused

    val phase = if (animateBars) {
        val transition = rememberInfiniteTransition(label = "media_waveform")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "media_phase",
        )
        value
    } else {
        0.7f
    }

    ChamferCard(
        modifier = Modifier.fillMaxWidth(),
        title = "ACTIVE MEDIA",
        focused = focused,
        headerTrailing = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!visualizerPermissionGranted) {
                    TerminalChip(
                        label = "LIVE VIS",
                        onClick = onRequestVisualizerAccess,
                    )
                }
                BasicText(
                    text = if (media.isPlaying) "[PLAYING]" else "[PAUSED]",
                    style = typography.monoLabel.copy(
                        color = if (media.isPlaying) palette.accent else palette.secondaryText,
                    ),
                )
            }
        },
    ) {
        BasicText(
            text = media.title,
            style = typography.cardTitle,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .fillMaxWidth()
                .basicMarquee(),
        )
        if (media.artist.isNotBlank()) {
            BasicText(
                text = media.artist,
                style = typography.monoLabel,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .testTag("media_waveform"),
        ) {
            val gap = 3.dp.toPx()
            val barWidth = ((size.width - gap * (WAVEFORM_BAR_COUNT - 1)) / WAVEFORM_BAR_COUNT)
                .coerceAtLeast(2f)
            val tipHeight = 2.dp.toPx()
            for (i in 0 until WAVEFORM_BAR_COUNT) {
                val factor = when {
                    animateBars && visualizerBands.size >= WAVEFORM_BAR_COUNT ->
                        visualizerBands[i].coerceIn(0.10f, 1.0f)
                    animateBars -> {
                        val wave = sin(phase + i * 0.55f) * 0.5f + 0.5f
                        0.22f + 0.78f * abs(wave)
                    }
                    else -> 0.14f + (i % 4) * 0.05f
                }
                val barHeight = (size.height * factor).coerceAtLeast(tipHeight * 2f)
                val x = i * (barWidth + gap)
                val top = size.height - barHeight
                drawRect(
                    color = palette.primaryText.copy(alpha = 0.72f),
                    topLeft = Offset(x, top + tipHeight),
                    size = Size(barWidth, (barHeight - tipHeight).coerceAtLeast(1f)),
                )
                drawRect(
                    color = palette.accent,
                    topLeft = Offset(x, top),
                    size = Size(barWidth, tipHeight),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TerminalChip(
                label = "PREV",
                onClick = onPrevious,
                modifier = Modifier.weight(1f),
            )
            TerminalChip(
                label = if (media.isPlaying) "PAUSE" else "PLAY",
                onClick = onPlayPause,
                active = media.isPlaying,
                modifier = Modifier
                    .weight(1f)
                    .testTag("home_media_play_pause"),
            )
            TerminalChip(
                label = "NEXT",
                onClick = onNext,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

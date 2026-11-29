package com.handterminal.launcher.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.handterminal.launcher.domain.model.DeviceStatus
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.MediaState
import com.handterminal.launcher.domain.model.NotificationFilter
import com.handterminal.launcher.domain.model.NotificationItem
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.ui.theme.TerminalTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h915dp")
class HomeAndNotificationsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleNotifications = listOf(
        NotificationItem(
            key = "n1",
            packageName = "com.example.chat",
            appLabel = "Signal",
            title = "Naomi",
            text = "Reactor telemetry nominal",
            timestampMs = 1_700_000_000_000L,
            isSystem = false,
            canReply = true,
        ),
        NotificationItem(
            key = "n2",
            packageName = "android",
            appLabel = "Android System",
            title = "Charging",
            text = "Fast charging",
            timestampMs = 1_700_000_060_000L,
            isSystem = true,
            isOngoing = true,
        ),
    )

    @Test
    fun homeScreenDisplaysTelemetryClockNotificationsMediaAndGestures() {
        var expandedClicked = false
        var dismissedKey: String? = null
        var deviceToggled = false
        var mediaPlayed = false
        var swipedUp = false
        var swipedDown = false
        var doubleTapped = false

        val state = LauncherUiState(
            activeScreen = ScreenView.HOME,
            deviceStatus = DeviceStatus(
                modelName = "Pixel 9 Pro",
                batteryPercent = 84,
                isCharging = true,
                networkSummary = "5G",
                storageSummary = "64/128 GB",
                memorySummary = "4.2/8.0 GB",
                nextAlarm = "07:00",
                expanded = true,
            ),
            notifications = sampleNotifications,
            notificationAccessGranted = true,
            media = MediaState(
                title = "Belter Anthem",
                artist = "Ceres Radio",
                isPlaying = true,
            ),
        )

        composeRule.setContent {
            TerminalTheme {
                HomeScreen(
                    uiState = state,
                    clockText = "06:28",
                    dateText = "SAT 28 NOV 2026",
                    onToggleDeviceCard = { deviceToggled = true },
                    onExpandNotifications = { expandedClicked = true },
                    onDismissNotification = { dismissedKey = it },
                    onOpenNotification = {},
                    onRequestNotificationAccess = {},
                    onMediaPrevious = {},
                    onMediaPlayPause = { mediaPlayed = true },
                    onMediaNext = {},
                    onSwipeUpOpenDrawer = { swipedUp = true },
                    onDoubleTapLockScreen = { doubleTapped = true },
                )
            }
        }

        composeRule.onNodeWithText("06:28").assertIsDisplayed()
        composeRule.onNodeWithText("SAT 28 NOV 2026").assertIsDisplayed()
        composeRule.onNodeWithText("[ALM 07:00]").assertIsDisplayed()
        composeRule.onNodeWithText("DEVICE · PIXEL 9 PRO").assertIsDisplayed()
        composeRule.onNodeWithText("[64/128 GB]").assertIsDisplayed()
        composeRule.onNodeWithText("[4.2/8.0 GB]").assertIsDisplayed()
        composeRule.onNodeWithText("Belter Anthem").assertIsDisplayed()
        composeRule.onNodeWithText("Ceres Radio").assertIsDisplayed()

        composeRule.onNodeWithText("DEVICE · PIXEL 9 PRO").performClick()
        assertTrue(deviceToggled)

        composeRule.onNodeWithText("EXPAND >").performClick()
        assertTrue(expandedClicked)

        composeRule.onNodeWithTag("home_notif_clr_n1").performClick()
        assertEquals("n1", dismissedKey)

        composeRule.onNodeWithTag("home_media_play_pause").performClick()
        assertTrue(mediaPlayed)

        composeRule.onNodeWithTag("home_screen_root").performTouchInput { swipeUp() }
        assertTrue(swipedUp)

        composeRule.onNodeWithTag("home_screen_root").performTouchInput {
            doubleClick(position = center.copy(y = bottom - 16f))
        }
        assertTrue(doubleTapped)
    }

    @Test
    fun homeAndNotificationsShowGrantAccessWhenListenerPermissionMissing() {
        var grantRequested = false

        val state = LauncherUiState(
            activeScreen = ScreenView.NOTIFICATIONS,
            notificationAccessGranted = false,
            notifications = emptyList(),
        )

        composeRule.setContent {
            TerminalTheme {
                NotificationsScreen(
                    uiState = state,
                    onSelectFilter = {},
                    onDismissNotification = {},
                    onClearAllNotifications = {},
                    onOpenNotification = {},
                    onRequestNotificationAccess = { grantRequested = true },
                )
            }
        }

        composeRule.onNodeWithText("[GRANT ACCESS]").assertIsDisplayed()
        composeRule.onNodeWithText("[GRANT ACCESS]").performClick()
        assertTrue(grantRequested)
    }

    @Test
    fun notificationsScreenFiltersClearsAndHighlightsFocusedCard() {
        var selectedFilter: NotificationFilter? = null
        var clearedAll = false
        var openedKey: String? = null
        var dismissedKey: String? = null

        val state = LauncherUiState(
            activeScreen = ScreenView.NOTIFICATIONS,
            focusZone = FocusZone.CONTENT,
            notificationFocusIdx = 0,
            notificationFilter = NotificationFilter.APPS,
            notificationAccessGranted = true,
            notifications = sampleNotifications,
        )

        composeRule.setContent {
            TerminalTheme {
                NotificationsScreen(
                    uiState = state,
                    onSelectFilter = { selectedFilter = it },
                    onDismissNotification = { dismissedKey = it },
                    onClearAllNotifications = { clearedAll = true },
                    onOpenNotification = { openedKey = it.key },
                    onRequestNotificationAccess = {},
                )
            }
        }

        composeRule.onNodeWithText("Naomi").assertIsDisplayed()
        composeRule.onNodeWithText("Charging").assertDoesNotExist()
        composeRule.onNodeWithTag("notification_card_n1").assertIsSelected()

        composeRule.onNodeWithText("SYSTEM").performClick()
        assertEquals(NotificationFilter.SYSTEM, selectedFilter)

        composeRule.onNodeWithTag("notification_card_n1").performClick()
        assertEquals("n1", openedKey)

        composeRule.onNodeWithTag("notif_clr_n1").performClick()
        assertEquals("n1", dismissedKey)

        composeRule.onNodeWithText("CLEAR ALL").performClick()
        assertTrue(clearedAll)
    }

    @Test
    fun notificationsScreenAllowsInlineReplyToMessage() {
        var repliedKey: String? = null
        var repliedText: String? = null

        val state = LauncherUiState(
            activeScreen = ScreenView.NOTIFICATIONS,
            focusZone = FocusZone.CONTENT,
            notificationFocusIdx = 0,
            notificationFilter = NotificationFilter.ALL,
            notificationAccessGranted = true,
            notifications = sampleNotifications,
        )

        composeRule.setContent {
            TerminalTheme {
                NotificationsScreen(
                    uiState = state,
                    onSelectFilter = {},
                    onDismissNotification = {},
                    onClearAllNotifications = {},
                    onOpenNotification = {},
                    onRequestNotificationAccess = {},
                    onReplyNotification = { key, text ->
                        repliedKey = key
                        repliedText = text
                        true
                    },
                )
            }
        }

        composeRule.onNodeWithTag("notif_reply_n1").performClick()
        composeRule.onNodeWithTag("notif_reply_input_n1").performTextInput("Copy that Naomi")
        composeRule.onNodeWithTag("notif_reply_send_n1").performClick()

        assertEquals("n1", repliedKey)
        assertEquals("Copy that Naomi", repliedText)
    }

    @Test
    fun homeScreenAllowsInlineReplyAndOpeningNotification() {
        var openedItem: NotificationItem? = null
        var repliedKey: String? = null
        var repliedText: String? = null

        val state = LauncherUiState(
            activeScreen = ScreenView.HOME,
            notifications = sampleNotifications,
            notificationAccessGranted = true,
        )

        composeRule.setContent {
            TerminalTheme {
                HomeScreen(
                    uiState = state,
                    clockText = "12:00",
                    dateText = "SAT 28 NOV 2026",
                    onToggleDeviceCard = {},
                    onExpandNotifications = {},
                    onDismissNotification = {},
                    onOpenNotification = { openedItem = it },
                    onRequestNotificationAccess = {},
                    onMediaPrevious = {},
                    onMediaPlayPause = {},
                    onMediaNext = {},
                    onSwipeUpOpenDrawer = {},
                    onDoubleTapLockScreen = {},
                    onReplyNotification = { key, text ->
                        repliedKey = key
                        repliedText = text
                        true
                    },
                )
            }
        }

        composeRule.onNodeWithTag("home_notif_reply_n1").performClick()
        composeRule.onNodeWithTag("home_notif_reply_input_n1").performTextInput("Understood")
        composeRule.onNodeWithTag("home_notif_reply_send_n1").performClick()

        assertEquals("n1", repliedKey)
        assertEquals("Understood", repliedText)

        composeRule.onNodeWithTag("home_notif_row_n1").performClick()
        assertEquals("n1", openedItem?.key)
        assertEquals("com.example.chat", openedItem?.packageName)
    }
}

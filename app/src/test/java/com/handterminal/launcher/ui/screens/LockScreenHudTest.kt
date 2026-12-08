package com.handterminal.launcher.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.handterminal.launcher.domain.model.DeviceStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h915dp")
class LockScreenHudTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersMinimalRedactedTelemetryInLockedMode() {
        composeRule.setContent {
            LockScreenHud(
                deviceStatus = DeviceStatus(
                    batteryPercent = 84,
                    isCharging = false,
                    networkSummary = "WIFI",
                    signalBars = 4,
                    nextAlarm = "07:00",
                ),
                clockText = "17:16",
                dateText = "TUE 01 DEC 2026",
                unreadCount = 3,
                isDreamMode = false,
                onUnlock = {},
            )
        }

        composeRule.onNodeWithText("[LOCKED]").assertIsDisplayed()
        composeRule.onNodeWithText("17:16").assertIsDisplayed()
        composeRule.onNodeWithText("TUE 01 DEC 2026").assertIsDisplayed()
        composeRule.onNodeWithText("[84%]").assertIsDisplayed()
        composeRule.onNodeWithText("[84% · STANDBY]").assertIsDisplayed()
        composeRule.onNodeWithText("[WIFI · 4/4]").assertIsDisplayed()
        composeRule.onNodeWithText("[07:00]").assertIsDisplayed()
        composeRule.onNodeWithText("[3 PENDING]").assertIsDisplayed()
        composeRule.onNodeWithText("SWIPE UP TO UNLOCK").assertIsDisplayed()
        composeRule.onNodeWithTag("lock_unlock_button").assertDoesNotExist()
    }

    @Test
    fun rendersDreamModeTagsAndClearAlerts() {
        composeRule.setContent {
            LockScreenHud(
                deviceStatus = DeviceStatus(
                    batteryPercent = 92,
                    isCharging = true,
                    networkSummary = "OFFLINE",
                    signalBars = 0,
                    nextAlarm = null,
                ),
                clockText = "23:45",
                dateText = "TUE 01 DEC 2026",
                unreadCount = 0,
                isDreamMode = true,
                onUnlock = {},
            )
        }

        composeRule.onNodeWithText("[DOCKED]").assertIsDisplayed()
        composeRule.onNodeWithText("SCREENSAVER // DOCKED").assertIsDisplayed()
        composeRule.onNodeWithText("[92% · CHARGING]").assertIsDisplayed()
        composeRule.onNodeWithText("[OFFLINE]").assertIsDisplayed()
        composeRule.onNodeWithText("[NONE]").assertIsDisplayed()
        composeRule.onNodeWithText("[CLEAR]").assertIsDisplayed()
        composeRule.onNodeWithText("SWIPE UP TO WAKE").assertIsDisplayed()
    }

    @Test
    fun swipeUpToUnlockRequiresThreshold() {
        var unlockCount = 0
        composeRule.setContent {
            LockScreenHud(
                deviceStatus = DeviceStatus(batteryPercent = 80),
                clockText = "12:00",
                dateText = "TUE 01 DEC 2026",
                unreadCount = 0,
                isDreamMode = false,
                onUnlock = { unlockCount++ },
            )
        }

        val hud = composeRule.onNodeWithTag("lock_screen_hud")

        // Short upward swipe (< 72.dp) should not unlock.
        hud.performTouchInput {
            swipeUp(
                startY = centerY,
                endY = centerY - 40.dp.toPx(),
                durationMillis = 150,
            )
        }
        assertEquals(0, unlockCount)

        // Downward swipe should not unlock.
        hud.performTouchInput {
            swipeDown(
                startY = centerY,
                endY = centerY + 100.dp.toPx(),
                durationMillis = 150,
            )
        }
        assertEquals(0, unlockCount)

        // Full upward swipe (>= 72.dp) should trigger onUnlock once.
        hud.performTouchInput {
            swipeUp(
                startY = centerY,
                endY = centerY - 120.dp.toPx(),
                durationMillis = 150,
            )
        }
        assertEquals(1, unlockCount)
    }

    @Test
    fun unlockResetNonceAllowsRetryAfterCancel() {
        var unlockCount = 0
        var resetNonce by mutableIntStateOf(0)
        composeRule.setContent {
            LockScreenHud(
                deviceStatus = DeviceStatus(batteryPercent = 80),
                clockText = "12:00",
                dateText = "TUE 01 DEC 2026",
                unreadCount = 0,
                isDreamMode = false,
                unlockResetNonce = resetNonce,
                onUnlock = { unlockCount++ },
            )
        }

        val hud = composeRule.onNodeWithTag("lock_screen_hud")
        val clockNode = composeRule.onNodeWithText("12:00")
        val baselineTop = clockNode.fetchSemanticsNode().boundsInRoot.top

        hud.performTouchInput {
            down(center)
            moveBy(Offset(0f, -120.dp.toPx()))
        }
        composeRule.waitForIdle()
        assertEquals(1, unlockCount)
        assertTrue(clockNode.fetchSemanticsNode().boundsInRoot.top < baselineTop)

        resetNonce++
        composeRule.waitForIdle()
        assertEquals(baselineTop, clockNode.fetchSemanticsNode().boundsInRoot.top, 0.5f)

        hud.performTouchInput { up() }
        composeRule.waitForIdle()

        hud.performTouchInput {
            swipeUp(
                startY = centerY,
                endY = centerY - 120.dp.toPx(),
                durationMillis = 150,
            )
        }
        assertEquals(2, unlockCount)
    }

    @Test
    fun interruptedSnapBackDoesNotLowerThreshold() {
        composeRule.mainClock.autoAdvance = false
        var unlockCount = 0
        composeRule.setContent {
            LockScreenHud(
                deviceStatus = DeviceStatus(batteryPercent = 80),
                clockText = "12:00",
                dateText = "TUE 01 DEC 2026",
                unreadCount = 0,
                isDreamMode = false,
                onUnlock = { unlockCount++ },
            )
        }
        composeRule.mainClock.advanceTimeByFrame()

        val hud = composeRule.onNodeWithTag("lock_screen_hud")

        // Start a short upward swipe (< 72.dp) and release to trigger 180ms snap-back.
        hud.performTouchInput {
            down(center)
            moveBy(Offset(0f, -60.dp.toPx()))
            up()
        }
        composeRule.mainClock.advanceTimeBy(30L)
        assertEquals(0, unlockCount)

        // Immediately start another short upward swipe (< 72.dp) mid-snap-back; must not unlock.
        hud.performTouchInput {
            down(center)
            moveBy(Offset(0f, -60.dp.toPx()))
            up()
        }
        composeRule.mainClock.advanceTimeByFrame()
        assertEquals(0, unlockCount)
    }
}

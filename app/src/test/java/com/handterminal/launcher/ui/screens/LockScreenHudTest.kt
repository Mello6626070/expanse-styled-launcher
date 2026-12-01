package com.handterminal.launcher.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import com.handterminal.launcher.domain.model.DeviceStatus
import org.junit.Assert.assertEquals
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
        composeRule.onNodeWithText("HOLD TO UNLOCK").assertIsDisplayed()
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
        composeRule.onNodeWithText("HOLD TO WAKE").assertIsDisplayed()
    }

    @Test
    fun holdToUnlockRequiresFullDuration() {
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

        val button = composeRule.onNodeWithTag("lock_unlock_button")

        // Early release at 200ms should not unlock.
        button.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(200L)
        button.performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(250L)
        assertEquals(0, unlockCount)

        // Holding >= 500ms should trigger onUnlock once.
        button.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(600L)
        assertEquals(1, unlockCount)

        button.performTouchInput { up() }
        composeRule.mainClock.advanceTimeByFrame()
        assertEquals(1, unlockCount)
    }
}

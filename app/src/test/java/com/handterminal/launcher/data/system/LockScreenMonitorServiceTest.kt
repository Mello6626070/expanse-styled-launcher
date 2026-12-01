package com.handterminal.launcher.data.system

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenMonitorServiceTest {

    @Test
    fun shouldLaunchLockScreenOnlyWhenAllGuardsPass() {
        assertTrue(
            shouldLaunchLockScreenOnScreenOff(
                enabled = true,
                canDrawOverlays = true,
                isDreaming = false,
                isInCall = false,
            ),
        )
        assertFalse(
            shouldLaunchLockScreenOnScreenOff(
                enabled = false,
                canDrawOverlays = true,
                isDreaming = false,
                isInCall = false,
            ),
        )
        assertFalse(
            shouldLaunchLockScreenOnScreenOff(
                enabled = true,
                canDrawOverlays = false,
                isDreaming = false,
                isInCall = false,
            ),
        )
        assertFalse(
            shouldLaunchLockScreenOnScreenOff(
                enabled = true,
                canDrawOverlays = true,
                isDreaming = true,
                isInCall = false,
            ),
        )
        assertFalse(
            shouldLaunchLockScreenOnScreenOff(
                enabled = true,
                canDrawOverlays = true,
                isDreaming = false,
                isInCall = true,
            ),
        )
    }
}

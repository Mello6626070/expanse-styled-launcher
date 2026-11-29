package com.handterminal.launcher.data.comms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioVisualizerMonitorTest {

    @Test
    fun computeFftBandsProducesExpectedBarCountAndScalesWithEnergy() {
        val silentFft = ByteArray(128)
        val silentBands = AudioVisualizerMonitor.computeFftBands(silentFft, barCount = 24)
        assertEquals(24, silentBands.size)
        assertTrue(silentBands.all { it in 0.10f..0.20f })

        val loudFft = ByteArray(128)
        loudFft[2] = 90
        loudFft[3] = 40
        val loudBands = AudioVisualizerMonitor.computeFftBands(loudFft, barCount = 24, previous = silentBands)
        assertEquals(24, loudBands.size)
        assertTrue(loudBands[0] > silentBands[0])
        assertTrue(loudBands.all { it in 0.10f..1.0f })
    }
}

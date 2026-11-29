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

    @Test
    fun computeWaveformBandsScalesAmplitudeFromCenter128() {
        val flat = ByteArray(128) { 128.toByte() }
        val flatBands = AudioVisualizerMonitor.computeWaveformBands(flat, barCount = 24)
        assertEquals(24, flatBands.size)
        assertTrue(flatBands.all { it <= 0.14f })

        val loud = ByteArray(128) { 128.toByte() }
        loud[0] = 240.toByte()
        val loudBands = AudioVisualizerMonitor.computeWaveformBands(loud, barCount = 24, previous = flatBands)
        assertTrue(loudBands[0] > flatBands[0])
    }
}

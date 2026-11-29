package com.handterminal.launcher.data.comms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln

/**
 * Captures real-time FFT and waveform spectrum data from Android's global audio output mix
 * (`sessionId = 0`) via [Visualizer] when `RECORD_AUDIO` permission is granted and media plays.
 * Emits an empty list until live non-zero audio data arrives so the UI can fall back cleanly.
 */
class AudioVisualizerMonitor(
    private val context: Context,
) {
    private val _bands = MutableStateFlow<List<Float>>(emptyList())
    val bands: StateFlow<List<Float>> = _bands.asStateFlow()

    private val _hasPermission = MutableStateFlow(checkPermission())
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    private var visualizer: Visualizer? = null
    private var receivedFftSignal = false

    fun refreshPermission(): Boolean {
        val granted = checkPermission()
        _hasPermission.value = granted
        if (!granted) {
            stop()
        }
        return granted
    }

    fun start() {
        if (!refreshPermission()) return
        if (visualizer != null) return

        receivedFftSignal = false
        runCatching {
            val range = Visualizer.getCaptureSizeRange()
            val captureSize = range[1].coerceAtMost(256).coerceAtLeast(range[0])
            val vis = Visualizer(0).apply {
                enabled = false
                this.captureSize = captureSize
                runCatching { scalingMode = Visualizer.SCALING_MODE_NORMALIZED }
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int,
                        ) {
                            if (receivedFftSignal || waveform == null || waveform.isEmpty()) return
                            val waveBands = computeWaveformBands(waveform, BAR_COUNT, _bands.value)
                            if (waveBands.any { it > 0.14f }) {
                                _bands.value = waveBands
                            }
                        }

                        override fun onFftDataCapture(
                            visualizer: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int,
                        ) {
                            if (fft == null || fft.size < 4) return
                            val fftBands = computeFftBands(fft, BAR_COUNT, _bands.value)
                            if (fftBands.any { it > 0.14f }) {
                                receivedFftSignal = true
                                _bands.value = fftBands
                            }
                        }
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    true,
                    true,
                )
                enabled = true
            }
            visualizer = vis
            Log.d("AudioVisualizer", "Started Visualizer(0) captureSize=$captureSize")
        }.onFailure {
            Log.w("AudioVisualizer", "Visualizer(0) failed", it)
            stop()
        }
    }

    fun stop() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
        receivedFftSignal = false
        _bands.value = emptyList()
    }

    private fun checkPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val BAR_COUNT = 24
        private val MAX_LOG_MAG = ln(1.0 + 90.0).toFloat()

        /** Converts raw Android [Visualizer] FFT bytes into smoothed `0f..1f` bar magnitudes. */
        fun computeFftBands(
            fft: ByteArray,
            barCount: Int = BAR_COUNT,
            previous: List<Float> = emptyList(),
        ): List<Float> {
            val binCount = (fft.size / 2).coerceAtLeast(1)
            val useableBins = (binCount / 2).coerceAtLeast(1)
            return List(barCount) { barIdx ->
                val startBin = (barIdx * useableBins / barCount).coerceIn(1, binCount - 1)
                val endBin = (((barIdx + 1) * useableBins / barCount).coerceAtLeast(startBin + 1))
                    .coerceAtMost(binCount)
                var peakMag = 0f
                for (bin in startBin until endBin) {
                    val reIdx = bin * 2
                    val imIdx = reIdx + 1
                    if (imIdx >= fft.size) break
                    val re = fft[reIdx].toDouble()
                    val im = fft[imIdx].toDouble()
                    val mag = hypot(re, im).toFloat()
                    if (mag > peakMag) peakMag = mag
                }
                val normalized = (ln(1.0 + peakMag.toDouble()).toFloat() / MAX_LOG_MAG)
                    .coerceIn(0.10f, 1.0f)
                val prev = previous.getOrElse(barIdx) { 0.12f }
                (normalized * 0.65f + prev * 0.35f).coerceIn(0.10f, 1.0f)
            }
        }

        /** Converts raw unsigned 8-bit PCM waveform bytes (centered at 128) into smoothed `0f..1f` bars. */
        fun computeWaveformBands(
            waveform: ByteArray,
            barCount: Int = BAR_COUNT,
            previous: List<Float> = emptyList(),
        ): List<Float> {
            val step = (waveform.size / barCount).coerceAtLeast(1)
            return List(barCount) { barIdx ->
                val start = (barIdx * step).coerceIn(0, waveform.lastIndex)
                val end = ((start + step).coerceAtMost(waveform.size))
                var peak = 0
                for (i in start until end) {
                    val amp = abs((waveform[i].toInt() and 0xFF) - 128)
                    if (amp > peak) peak = amp
                }
                val normalized = (0.10f + (peak / 96f) * 0.90f).coerceIn(0.10f, 1.0f)
                val prev = previous.getOrElse(barIdx) { 0.12f }
                (normalized * 0.65f + prev * 0.35f).coerceIn(0.10f, 1.0f)
            }
        }
    }
}

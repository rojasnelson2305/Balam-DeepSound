package com.example.music.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Equalizer
import android.media.audiofx.Visualizer
import androidx.core.content.ContextCompat
import com.example.music.data.EqPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.hypot
import kotlin.math.ln

data class AudioEffectsState(
    val audioSessionId: Int = 0,
    val eqSupported: Boolean = true,
    val eqAttached: Boolean = false,
    val eqStatusMessage: String? = null,
    val eqMinLevelMb: Int = -1500,
    val eqMaxLevelMb: Int = 1500,
    val eqBandLabels: List<String> = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz"),
    val visualizerSupported: Boolean = true,
    val visualizerActive: Boolean = false,
    val visualizerPermissionGranted: Boolean = false,
    val visualizerStatusMessage: String? = null,
    val spectrumBars: List<Float> = emptyList(),
    val waveformSamples: List<Float> = emptyList(),
)

/**
 * Manages real Android [Equalizer] and [Visualizer] instances tied to the active Media3 audio session.
 * Never fabricates fake random bars when audio capture is disabled, denied, or unsupported.
 */
class AudioEffectsController(private val context: Context) {

    private val targetCenterHz = listOf(60, 230, 910, 3600, 14000)

    private var equalizer: Equalizer? = null
    private var visualizer: Visualizer? = null
    private var mappedBandIndices: List<Short> = emptyList()

    private var lastSessionId: Int = 0
    private var eqEnabled: Boolean = false
    private var eqBandsMb: List<Int> = EqPreset.NORMAL.bandLevelsMb
    private var visualizerRequested: Boolean = false
    private var isPlaying: Boolean = false

    private val _state = MutableStateFlow(
        AudioEffectsState(
            visualizerPermissionGranted = hasRecordAudioPermission(),
        ),
    )
    val state: StateFlow<AudioEffectsState> = _state.asStateFlow()

    fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun onPermissionChanged() {
        val granted = hasRecordAudioPermission()
        _state.update { it.copy(visualizerPermissionGranted = granted) }
        syncVisualizer()
    }

    fun attachAudioSession(sessionId: Int) {
        if (sessionId <= 0 || sessionId == lastSessionId) return
        lastSessionId = sessionId
        releaseEqualizer()
        releaseVisualizer()
        _state.update { it.copy(audioSessionId = sessionId) }
        attachEqualizer(sessionId)
        syncVisualizer()
    }

    fun setPlayingState(playing: Boolean) {
        isPlaying = playing
        if (!playing) {
            _state.update { it.copy(spectrumBars = emptyList(), waveformSamples = emptyList()) }
        }
        syncVisualizer()
    }

    fun applyEqualizerConfig(enabled: Boolean, bandsMb: List<Int>) {
        eqEnabled = enabled
        eqBandsMb = if (bandsMb.size == 5) bandsMb else EqPreset.NORMAL.bandLevelsMb
        val eq = equalizer
        if (eq == null) {
            if (lastSessionId > 0) attachEqualizer(lastSessionId)
            return
        }
        runCatching {
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            eq.enabled = eqEnabled
            mappedBandIndices.forEachIndexed { logicalIndex, deviceBand ->
                val level = eqBandsMb.getOrElse(logicalIndex) { 0 }.coerceIn(minMb, maxMb).toShort()
                eq.setBandLevel(deviceBand, level)
            }
            _state.update { it.copy(eqAttached = true, eqStatusMessage = null) }
        }.onFailure {
            _state.update {
                it.copy(
                    eqAttached = false,
                    eqStatusMessage = "El ecualizador no está disponible para este dispositivo de salida.",
                )
            }
        }
    }

    fun setVisualizerEnabled(enabled: Boolean) {
        visualizerRequested = enabled
        syncVisualizer()
    }

    private fun attachEqualizer(sessionId: Int) {
        try {
            val eq = Equalizer(0, sessionId)
            val numBands = eq.numberOfBands.toInt()
            if (numBands <= 0) {
                eq.release()
                _state.update {
                    it.copy(
                        eqSupported = false,
                        eqAttached = false,
                        eqStatusMessage = "Este dispositivo no expone bandas de ecualización por hardware.",
                    )
                }
                return
            }

            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()

            val mapped = targetCenterHz.map { targetHz ->
                var bestIdx: Short = 0
                var bestDiff = Double.MAX_VALUE
                for (i in 0 until numBands) {
                    val centerHz = eq.getCenterFreq(i.toShort()) / 1000.0
                    val diff = kotlin.math.abs(ln(centerHz.coerceAtLeast(1.0)) - ln(targetHz.toDouble()))
                    if (diff < bestDiff) {
                        bestDiff = diff
                        bestIdx = i.toShort()
                    }
                }
                bestIdx
            }

            equalizer = eq
            mappedBandIndices = mapped
            _state.update {
                it.copy(
                    eqSupported = true,
                    eqAttached = true,
                    eqStatusMessage = null,
                    eqMinLevelMb = minMb,
                    eqMaxLevelMb = maxMb,
                )
            }
            applyEqualizerConfig(eqEnabled, eqBandsMb)
        } catch (_: Throwable) {
            equalizer = null
            mappedBandIndices = emptyList()
            _state.update {
                it.copy(
                    eqSupported = false,
                    eqAttached = false,
                    eqStatusMessage = "El ecualizador real no es compatible con este dispositivo o emulador.",
                )
            }
        }
    }

    private fun syncVisualizer() {
        val granted = hasRecordAudioPermission()
        if (!visualizerRequested) {
            releaseVisualizer()
            _state.update {
                it.copy(
                    visualizerActive = false,
                    visualizerPermissionGranted = granted,
                    visualizerStatusMessage = null,
                    spectrumBars = emptyList(),
                    waveformSamples = emptyList(),
                )
            }
            return
        }
        if (!granted) {
            releaseVisualizer()
            _state.update {
                it.copy(
                    visualizerActive = false,
                    visualizerPermissionGranted = false,
                    visualizerStatusMessage = "Concede el permiso de audio para capturar la señal real del reproductor.",
                    spectrumBars = emptyList(),
                    waveformSamples = emptyList(),
                )
            }
            return
        }
        if (lastSessionId <= 0 || !isPlaying) {
            releaseVisualizer()
            _state.update {
                it.copy(
                    visualizerActive = false,
                    visualizerPermissionGranted = true,
                    visualizerStatusMessage = if (!isPlaying) "Reproduce una canción para ver el espectro en vivo." else null,
                    spectrumBars = emptyList(),
                    waveformSamples = emptyList(),
                )
            }
            return
        }
        if (visualizer != null) {
            runCatching { visualizer?.enabled = true }
            _state.update {
                it.copy(
                    visualizerActive = true,
                    visualizerSupported = true,
                    visualizerStatusMessage = null,
                )
            }
            return
        }

        try {
            val sizeRange = Visualizer.getCaptureSizeRange()
            val captureSize = 256.coerceIn(sizeRange[0], sizeRange[1])
            val vis = Visualizer(lastSessionId).apply {
                this.captureSize = captureSize
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            v: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int,
                        ) {
                            if (waveform == null || waveform.isEmpty()) return
                            val samples = downsampleWaveform(waveform, 64)
                            _state.update { it.copy(waveformSamples = samples) }
                        }

                        override fun onFftDataCapture(
                            v: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int,
                        ) {
                            if (fft == null || fft.size < 4) return
                            val bars = computeSpectrumBars(fft, 32)
                            _state.update { it.copy(spectrumBars = bars) }
                        }
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    true,
                    true,
                )
                enabled = true
            }
            visualizer = vis
            _state.update {
                it.copy(
                    visualizerSupported = true,
                    visualizerActive = true,
                    visualizerPermissionGranted = true,
                    visualizerStatusMessage = null,
                )
            }
        } catch (_: Throwable) {
            visualizer = null
            _state.update {
                it.copy(
                    visualizerSupported = false,
                    visualizerActive = false,
                    visualizerStatusMessage = "El visualizador de espectro real no está soportado en este dispositivo.",
                    spectrumBars = emptyList(),
                    waveformSamples = emptyList(),
                )
            }
        }
    }

    private fun downsampleWaveform(waveform: ByteArray, targetCount: Int): List<Float> {
        val result = ArrayList<Float>(targetCount)
        val step = (waveform.size.toFloat() / targetCount).coerceAtLeast(1f)
        for (i in 0 until targetCount) {
            val idx = (i * step).toInt().coerceIn(0, waveform.lastIndex)
            val centered = (waveform[idx].toInt() and 0xFF) - 128
            result.add((centered / 128f).coerceIn(-1f, 1f))
        }
        return result
    }

    private fun computeSpectrumBars(fft: ByteArray, barCount: Int): List<Float> {
        val bins = fft.size / 2
        val result = ArrayList<Float>(barCount)
        val maxUsableBin = (bins * 0.7f).toInt().coerceAtLeast(barCount)
        for (i in 0 until barCount) {
            val start = (i * maxUsableBin) / barCount
            val end = (((i + 1) * maxUsableBin) / barCount).coerceAtLeast(start + 1).coerceAtMost(bins)
            var sum = 0f
            var count = 0
            for (k in start until end) {
                val rIdx = k * 2
                val iIdx = rIdx + 1
                if (iIdx < fft.size) {
                    val real = fft[rIdx].toFloat()
                    val imag = fft[iIdx].toFloat()
                    sum += hypot(real, imag)
                    count++
                }
            }
            val avg = if (count > 0) sum / count else 0f
            val normalized = (ln(1f + avg) / ln(1f + 90f)).coerceIn(0f, 1f)
            result.add(normalized)
        }
        return result
    }

    private fun releaseEqualizer() {
        runCatching { equalizer?.release() }
        equalizer = null
        mappedBandIndices = emptyList()
    }

    private fun releaseVisualizer() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
    }

    fun release() {
        releaseVisualizer()
        releaseEqualizer()
        lastSessionId = 0
    }
}

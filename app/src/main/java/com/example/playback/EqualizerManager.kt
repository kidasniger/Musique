package com.example.playback

import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqualizerState(
    val isHardwareSupported: Boolean = true,
    val enabled: Boolean = false,
    val currentPreset: Int = 0,
    val presetNames: List<String> = listOf("Flat", "Warm", "Acoustic", "Vocal", "Deep Bass", "Night"),
    val bandLevels: List<Int> = listOf(0, 0, 0, 0, 0),
    val bandFreqLabels: List<String> = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz"),
    val minBandLevelMb: Int = -1500,
    val maxBandLevelMb: Int = 1500
)

class EqualizerManager {
    private var equalizer: Equalizer? = null
    private var currentSessionId: Int = 0

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    private val builtInPresets = listOf(
        listOf(0, 0, 0, 0, 0),
        listOf(350, 200, 0, 150, 250),
        listOf(200, 100, 150, 250, 300),
        listOf(-150, 100, 450, 350, 100),
        listOf(650, 400, 50, -100, -150),
        listOf(250, 100, -100, 150, -200)
    )

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId == 0) return
        if (audioSessionId == currentSessionId && equalizer != null) return
        release()
        currentSessionId = audioSessionId
        runCatching {
            val eq = Equalizer(0, audioSessionId)
            equalizer = eq
            val bands = eq.numberOfBands.toInt().coerceAtLeast(1)
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            val labels = (0 until minOf(bands, 5)).map { idx ->
                val hz = eq.getCenterFreq(idx.toShort()) / 1000
                if (hz >= 1000) "${hz / 1000}kHz" else "${hz}Hz"
            }
            val current = _state.value
            eq.enabled = current.enabled
            applyLevelsToHardware(eq, current.bandLevels, minMb, maxMb)
            _state.value = current.copy(
                isHardwareSupported = true,
                bandFreqLabels = if (labels.size == 5) labels else current.bandFreqLabels,
                minBandLevelMb = minMb,
                maxBandLevelMb = maxMb
            )
        }.onFailure {
            _state.value = _state.value.copy(isHardwareSupported = false)
        }
    }

    fun restorePreferences(enabled: Boolean, preset: Int, bands: List<Int>) {
        val safeBands = if (bands.size == 5) bands else listOf(0, 0, 0, 0, 0)
        _state.value = _state.value.copy(
            enabled = enabled,
            currentPreset = preset.coerceIn(0, builtInPresets.lastIndex),
            bandLevels = safeBands
        )
        equalizer?.let { eq ->
            runCatching {
                eq.enabled = enabled
                applyLevelsToHardware(eq, safeBands, _state.value.minBandLevelMb, _state.value.maxBandLevelMb)
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(enabled = enabled)
        runCatching { equalizer?.enabled = enabled }
    }

    fun selectPreset(presetIndex: Int) {
        val idx = presetIndex.coerceIn(0, builtInPresets.lastIndex)
        val bands = builtInPresets[idx]
        _state.value = _state.value.copy(currentPreset = idx, bandLevels = bands)
        equalizer?.let { eq ->
            runCatching {
                applyLevelsToHardware(eq, bands, _state.value.minBandLevelMb, _state.value.maxBandLevelMb)
            }
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val current = _state.value
        if (bandIndex !in 0..4) return
        val clamped = levelMb.coerceIn(current.minBandLevelMb, current.maxBandLevelMb)
        val updated = current.bandLevels.toMutableList().apply { this[bandIndex] = clamped }
        _state.value = current.copy(bandLevels = updated)
        equalizer?.let { eq ->
            runCatching {
                if (bandIndex < eq.numberOfBands.toInt()) {
                    eq.setBandLevel(bandIndex.toShort(), clamped.toShort())
                }
            }
        }
    }

    private fun applyLevelsToHardware(eq: Equalizer, levels: List<Int>, minMb: Int, maxMb: Int) {
        val count = minOf(eq.numberOfBands.toInt(), levels.size)
        for (i in 0 until count) {
            val clamped = levels[i].coerceIn(minMb, maxMb)
            eq.setBandLevel(i.toShort(), clamped.toShort())
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        equalizer = null
        currentSessionId = 0
    }
}

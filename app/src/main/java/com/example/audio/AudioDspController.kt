package com.example.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import com.example.model.AudioEngineState
import com.example.model.EqBandState
import com.example.model.EqPreset
import kotlin.math.roundToInt

/**
 * Manages real Android hardware audio DSP effects (Equalizer, BassBoost, Virtualizer, LoudnessEnhancer)
 * bound safely to the active playback audioSessionId.
 */
class AudioDspController {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentSessionId: Int = -1

    private var pendingState: AudioEngineState = AudioEngineState()

    fun attachToSession(sessionId: Int, currentState: AudioEngineState): AudioEngineState {
        pendingState = currentState
        if (sessionId <= 0) return currentState
        if (sessionId == currentSessionId && equalizer != null) {
            applyAll(currentState)
            return currentState
        }

        releaseEffects()
        currentSessionId = sessionId

        var eqAvailable = false
        var bassAvailable = false
        var virtAvailable = false
        var loudAvailable = false
        var bands = currentState.eqBands

        runCatching {
            val eq = Equalizer(0, sessionId)
            val numBands = eq.numberOfBands.toInt()
            val minMb = eq.bandLevelRange[0].toInt()
            val maxMb = eq.bandLevelRange[1].toInt()
            bands = List(numBands) { idx ->
                val centerHz = (eq.getCenterFreq(idx.toShort()) / 1000).coerceAtLeast(20)
                val existingLevel = currentState.eqBands.getOrNull(idx)?.levelMb ?: 0
                EqBandState(
                    index = idx,
                    centerFreqHz = centerHz,
                    levelMb = existingLevel.coerceIn(minMb, maxMb),
                    minLevelMb = minMb,
                    maxLevelMb = maxMb
                )
            }
            eq.enabled = currentState.dspEnabled
            bands.forEach { b ->
                runCatching { eq.setBandLevel(b.index.toShort(), b.levelMb.toShort()) }
            }
            equalizer = eq
            eqAvailable = true
        }

        runCatching {
            val bb = BassBoost(0, sessionId)
            if (bb.strengthSupported) {
                bb.setStrength(currentState.bassBoostStrength.coerceIn(0, 1000).toShort())
                bb.enabled = currentState.dspEnabled
                bassBoost = bb
                bassAvailable = true
            } else {
                bb.release()
            }
        }

        runCatching {
            val virt = Virtualizer(0, sessionId)
            if (virt.strengthSupported) {
                virt.setStrength(currentState.virtualizerStrength.coerceIn(0, 1000).toShort())
                virt.enabled = currentState.dspEnabled
                virtualizer = virt
                virtAvailable = true
            } else {
                virt.release()
            }
        }

        runCatching {
            val le = LoudnessEnhancer(sessionId)
            le.setTargetGain(currentState.loudnessGainMb.coerceIn(0, 1200))
            le.enabled = currentState.dspEnabled
            loudnessEnhancer = le
            loudAvailable = true
        }

        val updated = currentState.copy(
            eqBands = bands,
            hardwareEqAvailable = eqAvailable,
            hardwareBassAvailable = bassAvailable,
            hardwareVirtualizerAvailable = virtAvailable,
            hardwareLoudnessAvailable = loudAvailable
        )
        pendingState = updated
        return updated
    }

    fun applyAll(state: AudioEngineState) {
        pendingState = state
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = state.dspEnabled
                state.eqBands.forEach { band ->
                    if (band.index < eq.numberOfBands) {
                        eq.setBandLevel(
                            band.index.toShort(),
                            band.levelMb.coerceIn(band.minLevelMb, band.maxLevelMb).toShort()
                        )
                    }
                }
            }
        }
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = state.dspEnabled
                bb.setStrength(state.bassBoostStrength.coerceIn(0, 1000).toShort())
            }
        }
        runCatching {
            virtualizer?.let { virt ->
                virt.enabled = state.dspEnabled
                virt.setStrength(state.virtualizerStrength.coerceIn(0, 1000).toShort())
            }
        }
        runCatching {
            loudnessEnhancer?.let { le ->
                le.enabled = state.dspEnabled
                le.setTargetGain(state.loudnessGainMb.coerceIn(0, 1200))
            }
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        runCatching {
            equalizer?.let { eq ->
                if (bandIndex < eq.numberOfBands) {
                    val range = eq.bandLevelRange
                    val clamped = levelMb.coerceIn(range[0].toInt(), range[1].toInt())
                    eq.setBandLevel(bandIndex.toShort(), clamped.toShort())
                }
            }
        }
    }

    fun mapPresetToBands(preset: EqPreset, bands: List<EqBandState>): List<EqBandState> {
        val src = preset.curveNorm
        if (bands.isEmpty() || src.isEmpty()) return bands
        return bands.mapIndexed { idx, band ->
            val pos = if (bands.size == 1) 0f else idx.toFloat() / (bands.size - 1)
            val srcPos = pos * (src.size - 1)
            val low = srcPos.toInt().coerceIn(0, src.size - 1)
            val high = (low + 1).coerceIn(0, src.size - 1)
            val frac = srcPos - low
            val norm = src[low] + (src[high] - src[low]) * frac
            val maxGain = minOf(1200, band.maxLevelMb) // cap preset excursion cleanly at ±12 dB
            val targetMb = (norm * maxGain).roundToInt().coerceIn(band.minLevelMb, band.maxLevelMb)
            band.copy(levelMb = targetMb)
        }
    }

    fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
        currentSessionId = -1
    }
}

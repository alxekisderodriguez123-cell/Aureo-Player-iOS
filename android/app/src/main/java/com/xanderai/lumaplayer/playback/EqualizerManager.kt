package com.xanderai.lumaplayer.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import com.xanderai.lumaplayer.data.model.EqualizerState

object EqualizerPresets {
    val bandFrequencies = listOf("60", "170", "310", "600", "1k", "3k", "6k", "12k", "14k", "16k")

    val presets: Map<String, List<Int>> = linkedMapOf(
        "Normal" to listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        "Pop" to listOf(-150, 150, 350, 450, 300, -100, -150, 100, 250, 300),
        "Rock" to listOf(500, 350, 150, -150, -250, 100, 350, 500, 550, 500),
        "Jazz" to listOf(350, 250, 100, 200, -200, -150, 100, 250, 350, 400),
        "Clásico" to listOf(450, 350, 200, 100, -100, -50, 200, 350, 400, 450),
        "Electrónica" to listOf(600, 450, 150, 0, -200, 200, 350, 550, 650, 600),
        "Personalizado" to listOf(100, 250, 450, 300, 150, 250, 400, 550, 450, 350)
    )
}

class EqualizerManager {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var currentSessionId: Int = 0
    private var lastAppliedState = EqualizerState()

    fun attachToSession(audioSessionId: Int, state: EqualizerState) {
        if (audioSessionId <= 0) return
        if (currentSessionId == audioSessionId && equalizer != null) {
            applyState(state)
            return
        }
        release()
        currentSessionId = audioSessionId
        runCatching {
            equalizer = Equalizer(0, audioSessionId)
        }
        runCatching {
            bassBoost = BassBoost(0, audioSessionId)
        }
        runCatching {
            virtualizer = Virtualizer(0, audioSessionId)
        }
        applyState(state)
    }

    fun applyState(state: EqualizerState) {
        lastAppliedState = state
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = state.enabled
                val bandCount = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minMb = range[0].toInt()
                val maxMb = range[1].toInt()
                for (hwBand in 0 until bandCount) {
                    val ratio = hwBand.toFloat() / (bandCount - 1).coerceAtLeast(1)
                    val uiIdx = (ratio * (state.bandLevelsMb.size - 1)).toInt()
                        .coerceIn(0, state.bandLevelsMb.lastIndex)
                    val targetMb = state.bandLevelsMb[uiIdx].coerceIn(minMb, maxMb)
                    eq.setBandLevel(hwBand.toShort(), targetMb.toShort())
                }
            }
        }
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = state.enabled && state.bassBoostStrength > 0
                if (bb.strengthSupported) {
                    bb.setStrength(state.bassBoostStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
        runCatching {
            virtualizer?.let { virt ->
                virt.enabled = state.enabled && state.virtualizerStrength > 0
                if (virt.strengthSupported) {
                    virt.setStrength(state.virtualizerStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        currentSessionId = 0
    }
}

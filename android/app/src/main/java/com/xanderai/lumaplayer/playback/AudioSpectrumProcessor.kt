package com.xanderai.lumaplayer.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class AudioVisualizerFrame(
    val spectrumBands: FloatArray = FloatArray(32) { 0f },
    val waveformSamples: FloatArray = FloatArray(64) { 0f },
    val energy: Float = 0f,
    val bassEnergy: Float = 0f,
    val midEnergy: Float = 0f,
    val trebleEnergy: Float = 0f
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AudioVisualizerFrame) return false
        return energy == other.energy &&
            bassEnergy == other.bassEnergy &&
            midEnergy == other.midEnergy &&
            trebleEnergy == other.trebleEnergy &&
            spectrumBands.contentEquals(other.spectrumBands) &&
            waveformSamples.contentEquals(other.waveformSamples)
    }

    override fun hashCode(): Int {
        var result = spectrumBands.contentHashCode()
        result = 31 * result + waveformSamples.contentHashCode()
        result = 31 * result + energy.hashCode()
        result = 31 * result + bassEnergy.hashCode()
        result = 31 * result + midEnergy.hashCode()
        result = 31 * result + trebleEnergy.hashCode()
        return result
    }
}

@OptIn(UnstableApi::class)
class AudioSpectrumSink : TeeAudioProcessor.AudioBufferSink {

    private val _visualizerFrame = MutableStateFlow(AudioVisualizerFrame())
    val visualizerFrame: StateFlow<AudioVisualizerFrame> = _visualizerFrame.asStateFlow()

    private var sampleRateHz = 44100
    private var channelCount = 2
    private var encoding = C.ENCODING_PCM_16BIT

    private val fftSize = 512
    private val real = FloatArray(fftSize)
    private val imag = FloatArray(fftSize)
    private val hannWindow = FloatArray(fftSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
    }
    private val smoothedBands = FloatArray(32) { 0f }
    private var lastEmitNs = 0L

    @Volatile
    var visualizerActive: Boolean = false

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        this.sampleRateHz = sampleRateHz
        this.channelCount = channelCount.coerceAtLeast(1)
        this.encoding = encoding
        smoothedBands.fill(0f)
        _visualizerFrame.value = AudioVisualizerFrame()
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!visualizerActive) return
        val now = System.nanoTime()
        if (now - lastEmitNs < 28_000_000L) return // ~35 FPS UI cap
        lastEmitNs = now

        val copy = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val remaining = copy.remaining()
        if (remaining < 64) return

        val waveOut = FloatArray(64)
        real.fill(0f)
        imag.fill(0f)

        var sampleIndex = 0
        var sumSq = 0f

        if (encoding == C.ENCODING_PCM_16BIT) {
            val totalShorts = remaining / 2
            val step = (totalShorts / channelCount / fftSize).coerceAtLeast(1)
            var pos = 0
            while (pos + channelCount - 1 < totalShorts && sampleIndex < fftSize) {
                var mono = 0f
                for (ch in 0 until channelCount) {
                    val s = copy.getShort((pos + ch) * 2).toFloat() / 32768f
                    mono += s
                }
                mono /= channelCount
                real[sampleIndex] = mono * hannWindow[sampleIndex]
                sumSq += mono * mono
                if (sampleIndex < 64) {
                    waveOut[sampleIndex] = mono.coerceIn(-1f, 1f)
                }
                sampleIndex++
                pos += step * channelCount
            }
        } else if (encoding == C.ENCODING_PCM_FLOAT) {
            val totalFloats = remaining / 4
            val step = (totalFloats / channelCount / fftSize).coerceAtLeast(1)
            var pos = 0
            while (pos + channelCount - 1 < totalFloats && sampleIndex < fftSize) {
                var mono = 0f
                for (ch in 0 until channelCount) {
                    mono += copy.getFloat((pos + ch) * 4)
                }
                mono /= channelCount
                real[sampleIndex] = mono * hannWindow[sampleIndex]
                sumSq += mono * mono
                if (sampleIndex < 64) {
                    waveOut[sampleIndex] = mono.coerceIn(-1f, 1f)
                }
                sampleIndex++
                pos += step * channelCount
            }
        } else {
            return
        }

        if (sampleIndex < 32) return
        fft(real, imag)

        val bandCount = 32
        val halfBins = fftSize / 2
        val bands = FloatArray(bandCount)
        var bassSum = 0f
        var midSum = 0f
        var trebleSum = 0f
        for (b in 0 until bandCount) {
            // Logarithmic bin grouping for natural musical spectrum
            val lowRatio = b.toFloat() / bandCount
            val highRatio = (b + 1).toFloat() / bandCount
            val startBin = (1 + (lowRatio * lowRatio * (halfBins - 2)).toInt()).coerceIn(1, halfBins - 1)
            val endBin = (startBin + 1 + ((highRatio * highRatio - lowRatio * lowRatio) * halfBins).toInt())
                .coerceIn(startBin + 1, halfBins)

            var magSum = 0f
            for (k in startBin until endBin) {
                val mag = sqrt(real[k] * real[k] + imag[k] * imag[k])
                magSum += mag
            }
            val avgMag = magSum / (endBin - startBin)
            val dbNorm = (ln(1f + avgMag * 2.4f) / 3.8f).coerceIn(0f, 1f)
            val target = min(1f, dbNorm * (1f + b * 0.018f))
            val prev = smoothedBands[b]
            val smoothed = if (target > prev) prev * 0.35f + target * 0.65f else prev * 0.72f + target * 0.28f
            smoothedBands[b] = smoothed
            bands[b] = smoothed

            when {
                b < 7 -> bassSum += smoothed
                b < 20 -> midSum += smoothed
                else -> trebleSum += smoothed
            }
        }

        val rms = sqrt(sumSq / sampleIndex).coerceIn(0f, 1f)
        _visualizerFrame.value = AudioVisualizerFrame(
            spectrumBands = bands,
            waveformSamples = waveOut,
            energy = rms,
            bassEnergy = (bassSum / 7f).coerceIn(0f, 1f),
            midEnergy = (midSum / 13f).coerceIn(0f, 1f),
            trebleEnergy = (trebleSum / 12f).coerceIn(0f, 1f)
        )
    }

    fun reset() {
        smoothedBands.fill(0f)
        _visualizerFrame.value = AudioVisualizerFrame()
    }

    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = (-2.0 * PI / len)
            val wlenRe = cos(ang).toFloat()
            val wlenIm = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var wRe = 1f
                var wIm = 0f
                for (k in 0 until len / 2) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val idx = i + k + len / 2
                    val vRe = re[idx] * wRe - im[idx] * wIm
                    val vIm = re[idx] * wIm + im[idx] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[idx] = uRe - vRe
                    im[idx] = uIm - vIm
                    val nextWRe = wRe * wlenRe - wIm * wlenIm
                    wIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}

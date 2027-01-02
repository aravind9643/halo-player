package io.aravind9643.vxplayer.feature.player.engine

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Real-time 10-band parametric biquad equalizer with preamp volume boost and soft-clipping limiter.
 */
@OptIn(UnstableApi::class)
class EqualizerProcessor : BaseAudioProcessor() {

    private data class Params(
        val eqEnabled: Boolean = false,
        val bandsDb: FloatArray = FloatArray(BAND_COUNT),
        val preampDb: Float = 0f,
    )

    @Volatile
    private var params = Params()

    private var sampleRate = 48000.0
    private var channelCount = 2
    private var encoding = C.ENCODING_PCM_16BIT

    // Biquad coefficients [band][b0, b1, b2, a1, a2]
    private val coeffs = Array(BAND_COUNT) { doubleArrayOf(1.0, 0.0, 0.0, 0.0, 0.0) }
    // State [band][channel][z1, z2]
    private var states = Array(BAND_COUNT) { Array(2) { doubleArrayOf(0.0, 0.0) } }
    private var activeCoeffsVersion = -1
    @Volatile
    private var targetCoeffsVersion = 0

    fun update(eqEnabled: Boolean, bandsDb: List<Float>, preampDb: Float) {
        val copy = FloatArray(BAND_COUNT) { idx ->
            bandsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
        }
        params = Params(
            eqEnabled = eqEnabled,
            bandsDb = copy,
            preampDb = preampDb.coerceIn(-6f, 24f),
        )
        targetCoeffsVersion++
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> {
                sampleRate = inputAudioFormat.sampleRate.toDouble().coerceAtLeast(8000.0)
                channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
                encoding = inputAudioFormat.encoding
                states = Array(BAND_COUNT) { Array(channelCount) { doubleArrayOf(0.0, 0.0) } }
                activeCoeffsVersion = -1
                inputAudioFormat
            }
            else -> AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val snap = params
        val needsProcessing = snap.eqEnabled || snap.preampDb != 0f
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        if (!needsProcessing) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val ver = targetCoeffsVersion
        if (ver != activeCoeffsVersion) {
            recomputeCoefficients(snap)
            activeCoeffsVersion = ver
        }

        val linearGain = 10.0.pow(snap.preampDb / 20.0).toFloat()
        val out = replaceOutputBuffer(remaining)

        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val sampleCount = remaining / 2
                var ch = 0
                for (i in 0 until sampleCount) {
                    var x = inputBuffer.short.toFloat() / 32768f
                    if (snap.eqEnabled) {
                        x = applyBiquadChain(x, ch)
                    }
                    x *= linearGain
                    x = softClip(x)
                    out.putShort((x * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    ch = (ch + 1) % channelCount
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                val sampleCount = remaining / 4
                var ch = 0
                for (i in 0 until sampleCount) {
                    var x = inputBuffer.float
                    if (snap.eqEnabled) {
                        x = applyBiquadChain(x, ch)
                    }
                    x *= linearGain
                    out.putFloat(softClip(x))
                    ch = (ch + 1) % channelCount
                }
            }
        }
        out.flip()
    }

    override fun onFlush() {
        clearStates()
    }

    override fun onReset() {
        clearStates()
        activeCoeffsVersion = -1
    }

    private fun clearStates() {
        for (b in 0 until BAND_COUNT) {
            for (c in states[b].indices) {
                states[b][c][0] = 0.0
                states[b][c][1] = 0.0
            }
        }
    }

    private fun applyBiquadChain(input: Float, ch: Int): Float {
        var y = input.toDouble()
        for (b in 0 until BAND_COUNT) {
            val c = coeffs[b]
            val z = states[b][ch]
            val out = c[0] * y + z[0]
            z[0] = c[1] * y - c[3] * out + z[1]
            z[1] = c[2] * y - c[4] * out
            y = out
        }
        return y.toFloat()
    }

    private fun recomputeCoefficients(snap: Params) {
        val fs = sampleRate
        for (b in 0 until BAND_COUNT) {
            val freq = BAND_FREQUENCIES_HZ[b].coerceAtMost(fs * 0.45)
            val gainDb = snap.bandsDb[b]
            if (kotlin.math.abs(gainDb) < 0.05f) {
                coeffs[b][0] = 1.0
                coeffs[b][1] = 0.0
                coeffs[b][2] = 0.0
                coeffs[b][3] = 0.0
                coeffs[b][4] = 0.0
                continue
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / fs
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val q = if (b == 0 || b == BAND_COUNT - 1) 0.707 else 1.41
            val alpha = sinW0 / (2.0 * q)

            val b0 = 1.0 + alpha * a
            val b1 = -2.0 * cosW0
            val b2 = 1.0 - alpha * a
            val a0 = 1.0 + alpha / a
            val a1 = -2.0 * cosW0
            val a2 = 1.0 - alpha / a

            coeffs[b][0] = b0 / a0
            coeffs[b][1] = b1 / a0
            coeffs[b][2] = b2 / a0
            coeffs[b][3] = a1 / a0
            coeffs[b][4] = a2 / a0
        }
    }

    private fun softClip(sample: Float): Float {
        return when {
            sample > 0.92f || sample < -0.92f -> tanh(sample.toDouble()).toFloat()
            else -> sample
        }
    }

    companion object {
        const val BAND_COUNT = 10
        val BAND_FREQUENCIES_HZ = doubleArrayOf(
            31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0,
        )
        val BAND_LABELS = arrayOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    }
}

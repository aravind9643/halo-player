package io.aravind9643.vxplayer.feature.player.engine

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import io.aravind9643.vxplayer.data.model.ChannelMode

/**
 * Channel routing, bass boost and night mode (dynamic range compression), applied before the equalizer.
 *
 * Night mode squeezes 4:1 above −22 dB with +5 dB make-up gain, 5 ms attack and 120 ms release.
 */
@OptIn(UnstableApi::class)
class DspProcessor : BaseAudioProcessor() {
    private data class Params(
        val channels: ChannelMode = ChannelMode.AUTO,
        val bass: Float = 0f,
        val night: Boolean = false,
    )

    @Volatile
    private var params = Params()

    private var frame = FloatArray(2)
    private var mixed = FloatArray(2)
    private var shelf = DoubleArray(5)
    private var shelfState = Array(2) { DoubleArray(2) }
    private var shelfBass = -1f
    private var reductionDb = 0f

    fun update(channels: ChannelMode, bass: Float, night: Boolean) {
        params = Params(channels, bass.coerceIn(0f, 1f), night)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val inputs = inputAudioFormat.channelCount
        val outputs = if (params.channels != ChannelMode.AUTO && inputs > 2) 2 else inputs
        return AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, outputs, inputAudioFormat.encoding)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // Media3 also sends its shared empty buffer, which would then be copied onto itself and throw.
        if (!inputBuffer.hasRemaining()) return
        val inputs = inputAudioFormat.channelCount
        val outputs = outputAudioFormat.channelCount
        val float = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val sampleBytes = if (float) 4 else 2
        val frames = inputBuffer.remaining() / (inputs * sampleBytes)
        val snap = params
        if (inputs == outputs && snap == Params()) {
            replaceOutputBuffer(inputBuffer.remaining()).put(inputBuffer).flip()
            return
        }
        val out = replaceOutputBuffer(frames * outputs * sampleBytes)
        prepareShelf(snap.bass)
        val rate = inputAudioFormat.sampleRate
        val attack = exp(-1.0 / (0.005 * rate)).toFloat()
        val release = exp(-1.0 / (0.120 * rate)).toFloat()
        val makeup = 10f.pow(MAKEUP_DB / 20f)

        repeat(frames) {
            for (c in 0 until inputs) {
                frame[c] = if (float) inputBuffer.float else inputBuffer.short / 32768f
            }
            route(frame, inputs, mixed, outputs, snap.channels)
            if (snap.bass > 0f) {
                for (c in 0 until outputs) mixed[c] = shelve(mixed[c], c)
            }
            if (snap.night) {
                var peak = 0f
                for (c in 0 until outputs) peak = maxOf(peak, abs(mixed[c]))
                val target = compressionDb(peak)
                val k = if (target > reductionDb) attack else release
                reductionDb = target + k * (reductionDb - target)
                val gain = makeup * 10f.pow(-reductionDb / 20f)
                for (c in 0 until outputs) mixed[c] *= gain
            }
            for (c in 0 until outputs) {
                if (float) out.putFloat(mixed[c])
                else out.putShort((mixed[c] * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    override fun onFlush() {
        frame = FloatArray(maxOf(inputAudioFormat.channelCount, 2))
        mixed = FloatArray(maxOf(outputAudioFormat.channelCount, 2))
        shelfState = Array(maxOf(outputAudioFormat.channelCount, 2)) { DoubleArray(2) }
        shelfBass = -1f
        reductionDb = 0f
    }

    /** Low shelf at 90 Hz with up to 9 dB of lift. */
    private fun prepareShelf(bass: Float) {
        if (bass == shelfBass) return
        shelfBass = bass
        val a = 10.0.pow(bass * 9.0 / 40.0)
        val w = 2.0 * PI * 90.0 / inputAudioFormat.sampleRate
        val cosW = cos(w)
        val alpha = sin(w) / 2.0 * sqrt(2.0)
        val root = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1) + (a - 1) * cosW + root
        shelf[0] = a * ((a + 1) - (a - 1) * cosW + root) / a0
        shelf[1] = 2 * a * ((a - 1) - (a + 1) * cosW) / a0
        shelf[2] = a * ((a + 1) - (a - 1) * cosW - root) / a0
        shelf[3] = -2 * ((a - 1) + (a + 1) * cosW) / a0
        shelf[4] = ((a + 1) + (a - 1) * cosW - root) / a0
    }

    private fun shelve(input: Float, channel: Int): Float {
        val z = shelfState[channel]
        val y = shelf[0] * input + z[0]
        z[0] = shelf[1] * input - shelf[3] * y + z[1]
        z[1] = shelf[2] * input - shelf[4] * y
        return y.toFloat()
    }

    companion object {
        private const val THRESHOLD_DB = -22f
        private const val RATIO = 4f
        private const val MAKEUP_DB = 5f

        /** How many dB night mode takes off a signal with this peak. */
        fun compressionDb(peak: Float): Float {
            if (peak <= 1e-5f) return 0f
            val over = 20f * log10(peak) - THRESHOLD_DB
            return if (over <= 0f) 0f else over * (1f - 1f / RATIO)
        }

        fun route(input: FloatArray, inputs: Int, out: FloatArray, outputs: Int, mode: ChannelMode) {
            if (outputs == inputs && (mode == ChannelMode.AUTO || mode == ChannelMode.STEREO || inputs != 2)) {
                for (c in 0 until outputs) out[c] = input[c]
                return
            }
            var left = input[0]
            var right = if (inputs > 1) input[1] else input[0]
            if (inputs > 2) {
                val center = input[2] * 0.707f
                left += center
                right += center
                // Android order after the centre: LFE (skipped), back left, back right, side left, side right.
                var c = 4
                while (c + 1 < inputs) {
                    left += input[c] * 0.707f
                    right += input[c + 1] * 0.707f
                    c += 2
                }
                left *= 0.6f
                right *= 0.6f
            }
            when (mode) {
                ChannelMode.MONO -> {
                    out[0] = (left + right) * 0.5f
                    out[1] = out[0]
                }
                ChannelMode.LEFT -> {
                    out[0] = left
                    out[1] = left
                }
                ChannelMode.RIGHT -> {
                    out[0] = right
                    out[1] = right
                }
                else -> {
                    out[0] = left
                    out[1] = right
                }
            }
        }
    }
}

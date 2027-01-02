package io.aravind9643.vxplayer.feature.player.engine

import android.media.MediaFormat
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import kotlin.math.abs
import kotlin.math.roundToInt

/** Watches the times of the frames that go on screen. Many files do not say how many there are in a second. */
@OptIn(UnstableApi::class)
internal class FrameClock : VideoFrameMetadataListener {
    /** When the picture on screen belongs, or -1 before the first one. */
    @Volatile
    var shownUs = -1L
        private set

    @Volatile
    var fps = 0f
        private set

    private val gaps = ArrayDeque<Long>()

    override fun onVideoFrameAboutToBeRendered(presentationTimeUs: Long, releaseTimeNs: Long, format: Format, mediaFormat: MediaFormat?) = saw(presentationTimeUs)

    fun saw(timeUs: Long) {
        val gap = timeUs - shownUs
        val known = shownUs >= 0
        shownUs = timeUs
        // A seek, or a frame that was left out.
        if (!known || gap !in 4_000L..200_000L) return gaps.clear()
        gaps.addLast(gap)
        if (gaps.size < ENOUGH) return
        fps = standardRate(1_000_000f * gaps.size / gaps.sum())
        gaps.clear()
    }

    fun reset() {
        shownUs = -1L
        fps = 0f
        gaps.clear()
    }

    /** Where to seek so that the frame after or before the one on screen shows. A seek shows the first frame at or after its target. */
    fun stepTargetMs(forward: Boolean, positionMs: Long, knownFps: Float): Long {
        val gapUs = 1_000_000f / (fps.takeIf { it > 0f } ?: knownFps.takeIf { it > 0f } ?: 25f)
        val fromUs = shownUs.takeIf { it >= 0 && abs(it / 1000 - positionMs) < 1_000 } ?: (positionMs * 1000)
        // One and a half frames back lands between the two frames before, and the later of them is the one wanted.
        return if (forward) fromUs / 1000 + 1 else ((fromUs - gapUs * 1.5f) / 1000).toLong().coerceAtLeast(0L)
    }

    companion object {
        private const val ENOUGH = 48
        private val STANDARD = floatArrayOf(23.976f, 24f, 25f, 29.97f, 30f, 48f, 50f, 59.94f, 60f, 120f)

        /** File times are rounded to milliseconds, so an average is close to the real rate without being it. */
        fun standardRate(measured: Float): Float = STANDARD.minBy { abs(it - measured) }.takeIf { abs(it - measured) / it < 0.0008f }
            ?: STANDARD.minBy { abs(it - measured) }.takeIf { abs(it - measured) / it < 0.004f } ?: ((measured * 100).roundToInt() / 100f)
    }
}

/**
 * The screen rate that shows every frame for the same time, or null when none does. Rates from 48 up, so that the
 * controls stay smooth, and the lowest of those, which needs the least power.
 */
internal fun matchingRefreshRate(rates: List<Float>, fps: Float): Float? {
    if (fps < 10f) return null
    return rates.filter { rate ->
        val times = rate / fps
        rate >= 47.5f && times > 0.99f && abs(times - times.roundToInt()) < 0.006f * times
    }.minOrNull()
}

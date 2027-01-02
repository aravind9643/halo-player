package io.aravind9643.vxplayer.feature.player.engine

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Tracks

/**
 * Two readers can open a file. Media3's is quicker to start and seek, FFmpeg's knows many more file types. A file
 * starts with the likelier one and moves to the other, once, when that one cannot make sense of it.
 */
internal class Containers {
    /** What was missing with the first reader, for the files that moved to the other. */
    private val swapped = mutableMapOf<String, Missing?>()

    /** Files the first reader plays in part and the other not at all. Part of a file is better than nothing. */
    private val settled = mutableSetOf<String>()

    /** A picture or sound that cannot be played. The format is null when the reader does not even know its name. */
    data class Missing(val type: Int, val format: Format?)

    fun usesFfmpeg(uri: String, extension: String) = (extension in FFMPEG_FIRST) != (uri in swapped)

    /** True when the other reader should have a go. After both have failed the next attempt starts afresh. */
    fun swap(uri: String, because: Missing? = null): Boolean {
        if (uri in settled) return false
        if (uri in swapped) {
            val playedInPart = swapped.remove(uri) != null
            if (playedInPart) settled += uri
            return playedInPart
        }
        swapped[uri] = because
        return true
    }

    /** What is missing now. FFmpeg leaves out tracks it does not know, so what the first reader said still counts. */
    fun missing(uri: String, tracks: Tracks, expectsPicture: Boolean): Missing? {
        val before = swapped[uri]?.takeIf { !tracks.isTypeSupported(it.type, true) }
        return before ?: findMissing(tracks, expectsPicture)
    }

    companion object {
        /** Types Media3 has no reader for. */
        val FFMPEG_FIRST = setOf(
            "wmv", "asf", "wma", "rm", "rmvb", "ra", "mxf", "nut", "nuv", "nsv", "wtv", "dv", "roq", "bik", "smk", "vc1",
            "aiff", "aif", "ape", "tta", "wv", "mpc", "tak", "dsf", "caf", "w64", "dts", "thd",
        )

        fun isUnreadable(errorCode: Int) = errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED

        fun findMissing(tracks: Tracks, expectsPicture: Boolean): Missing? {
            if (tracks.isEmpty) return null
            for (type in listOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)) {
                if (tracks.containsType(type) && !tracks.isTypeSupported(type, true)) {
                    return Missing(type, tracks.groups.first { it.type == type }.getTrackFormat(0))
                }
            }
            return if (expectsPicture && !tracks.containsType(C.TRACK_TYPE_VIDEO)) Missing(C.TRACK_TYPE_VIDEO, null) else null
        }
    }
}

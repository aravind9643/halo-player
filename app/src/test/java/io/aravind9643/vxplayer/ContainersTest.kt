package io.aravind9643.vxplayer

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import io.aravind9643.vxplayer.feature.player.engine.Containers

@RunWith(RobolectricTestRunner::class)
class ContainersTest {
    private fun track(mime: String, playable: Boolean) = Tracks.Group(
        TrackGroup(mime, Format.Builder().setSampleMimeType(mime).build()), false,
        intArrayOf(if (playable) C.FORMAT_HANDLED else C.FORMAT_UNSUPPORTED_SUBTYPE), booleanArrayOf(playable),
    )

    private val h264 = track("video/avc", true)
    private val aac = track("audio/mp4a-latm", true)
    private val divx3 = track("video/mp43", false)

    @Test
    fun eachReaderGetsOneTry() {
        val files = Containers()
        assertFalse(files.usesFfmpeg("a", "avi"))
        assertTrue(files.usesFfmpeg("b", "wmv"))
        assertTrue(files.swap("a"))
        assertTrue(files.usesFfmpeg("a", "avi"))
        assertTrue(files.swap("b"))
        assertFalse(files.usesFfmpeg("b", "wmv"))
        assertFalse("both failed", files.swap("a"))
        assertFalse("and the next time begins again", files.usesFfmpeg("a", "avi"))
    }

    @Test
    fun missingPartsAreFound() {
        assertNull(Containers.findMissing(Tracks(listOf(h264, aac)), true))
        assertNull("a silent video is fine", Containers.findMissing(Tracks(listOf(h264)), true))
        assertNull("so is a song", Containers.findMissing(Tracks(listOf(aac)), false))
        assertNull("nothing is known yet", Containers.findMissing(Tracks.EMPTY, true))
        assertEquals("video/mp43", Containers.findMissing(Tracks(listOf(divx3, aac)), true)?.format?.sampleMimeType)
        assertEquals(Containers.Missing(C.TRACK_TYPE_VIDEO, null), Containers.findMissing(Tracks(listOf(aac)), true))
        assertEquals(C.TRACK_TYPE_AUDIO, Containers.findMissing(Tracks(listOf(h264, track("audio/x", false))), true)?.type)
    }

    /** FFmpeg leaves unknown tracks out, and the name the first reader gave must not be lost with them. */
    @Test
    fun theNameSurvivesTheSwitch() {
        val files = Containers()
        files.swap("a", files.missing("a", Tracks(listOf(divx3, aac)), true))
        assertEquals("video/mp43", files.missing("a", Tracks(listOf(aac)), true)?.format?.sampleMimeType)
        assertNull("it helped", files.missing("a", Tracks(listOf(h264, aac)), true))
    }

    /** Sound alone from the first reader is better than an error from the second. */
    @Test
    fun aFileThatPlaysInPartGoesBack() {
        val files = Containers()
        assertTrue(files.swap("a", files.missing("a", Tracks(listOf(divx3, aac)), true)))
        assertTrue("back to the first", files.swap("a"))
        assertFalse(files.usesFfmpeg("a", "avi"))
        assertFalse("and there it stays", files.swap("a", Containers.Missing(C.TRACK_TYPE_VIDEO, null)))
        assertEquals("video/mp43", files.missing("a", Tracks(listOf(divx3, aac)), true)?.format?.sampleMimeType)
    }

    @Test
    fun onlyUnreadableFilesSwitch() {
        assertTrue(Containers.isUnreadable(PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED))
        assertFalse(Containers.isUnreadable(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND))
        assertFalse(Containers.isUnreadable(PlaybackException.ERROR_CODE_DECODING_FAILED))
    }
}

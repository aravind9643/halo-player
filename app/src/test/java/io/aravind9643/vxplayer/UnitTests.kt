package io.aravind9643.vxplayer

import io.aravind9643.core.format.formatDuration
import io.aravind9643.core.format.formatFileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import io.aravind9643.vxplayer.data.local.VaultSecurity
import io.aravind9643.vxplayer.data.local.VideoLibraryScanner
import io.aravind9643.vxplayer.data.model.SortOrder
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.feature.player.engine.SubtitleParser

class UnitTests {

    @Test
    fun formatDuration_handlesMinutesAndHours() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("0:45", formatDuration(45_000L))
        assertEquals("12:05", formatDuration((12 * 60 + 5) * 1000L))
        assertEquals("1:02:03", formatDuration((3600 + 120 + 3) * 1000L))
    }

    @Test
    fun formatFileSize_formatsReadableUnits() {
        assertEquals("0 B", formatFileSize(0L))
        assertEquals("512 B", formatFileSize(512L))
        assertEquals("1.0 KB", formatFileSize(1024L))
        assertEquals("1.5 MB", formatFileSize((1.5 * 1024 * 1024).toLong()))
        assertEquals("2.0 GB", formatFileSize(2L * 1024 * 1024 * 1024))
    }

    @Test
    fun subtitleParser_parsesSrtAndFindsActiveCue() {
        val srt = """
            1
            00:00:01,000 --> 00:00:04,500
            <i>Hello</i>, VX!

            2
            00:00:05,000 --> 00:00:08,000
            Second line here.
        """.trimIndent()

        val cues = SubtitleParser.parseRawContent(srt)
        assertEquals(2, cues.size)
        assertEquals("Hello, VX!", cues[0].text)
        assertEquals(1_000L, cues[0].startMs)
        assertEquals(4_500L, cues[0].endMs)

        assertEquals("Hello, VX!", SubtitleParser.findActiveCue(cues, 2_000L, 0L))
        assertEquals("", SubtitleParser.findActiveCue(cues, 4_800L, 0L))
        assertEquals("Second line here.", SubtitleParser.findActiveCue(cues, 6_000L, 0L))
        // Positive delay shifts cue later in timeline
        assertEquals("Hello, VX!", SubtitleParser.findActiveCue(cues, 3_000L, 1_500L))
    }

    @Test
    fun subtitleParser_parsesWebVttShortTimecode() {
        val vtt = """
            WEBVTT

            00:02.250 --> 00:05.000
            Welcome to Material 3 Expressive
        """.trimIndent()

        val cues = SubtitleParser.parseRawContent(vtt)
        assertEquals(1, cues.size)
        assertEquals(2_250L, cues[0].startMs)
        assertEquals(5_000L, cues[0].endMs)
        assertEquals("Welcome to Material 3 Expressive", cues[0].text)
    }

    @Test
    fun subtitleParser_parsesAssDialogueStrippingTags() {
        val ass = """
            [Script Info]
            Title: Test

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:03.20,0:00:07.80,Default,,0,0,0,,{\an8\b1}First\NSecond
        """.trimIndent()

        val cues = SubtitleParser.parseRawContent(ass)
        assertEquals(1, cues.size)
        assertEquals(3_200L, cues[0].startMs)
        assertEquals(7_800L, cues[0].endMs)
        assertEquals("First\nSecond", cues[0].text)
    }

    @Test
    fun libraryScanner_groupsFoldersAndSortsVideos() {
        val v1 = VideoItem(1, "Bravo", "b.mp4", "content://1", "Movies", "Movies", 120_000L, 500L, 3840, 2160, "video/mp4", 10L, 10L)
        val v2 = VideoItem(2, "Alpha", "a.mp4", "content://2", "Movies", "Movies", 300_000L, 1200L, 1920, 1080, "video/mp4", 30L, 30L)
        val v3 = VideoItem(3, "Clip", "c.mp4", "content://3", "Clips", "Clips", 45_000L, 200L, 1280, 720, "video/mp4", 20L, 20L)

        val folders = VideoLibraryScanner.groupIntoFolders(listOf(v1, v2, v3))
        assertEquals(2, folders.size)
        assertEquals("Clips", folders[0].name)
        assertEquals("Movies", folders[1].name)
        assertEquals(2, folders[1].count)
        assertEquals("4K", v1.resolutionBadge)
        assertEquals("1080p", v2.resolutionBadge)
        assertEquals("720p", v3.resolutionBadge)

        assertEquals(listOf("Alpha", "Bravo", "Clip"), VideoLibraryScanner.sortVideos(listOf(v1, v2, v3), SortOrder.NAME_ASC).map { it.title })
        assertEquals(listOf("Alpha", "Clip", "Bravo"), VideoLibraryScanner.sortVideos(listOf(v1, v2, v3), SortOrder.DATE_DESC).map { it.title })
        assertEquals(listOf("Alpha", "Bravo", "Clip"), VideoLibraryScanner.sortVideos(listOf(v1, v2, v3), SortOrder.DURATION_DESC).map { it.title })
        assertTrue(VideoLibraryScanner.sortVideos(listOf(v1, v2, v3), SortOrder.SIZE_DESC).first().title == "Alpha")
    }

    @Test
    fun vaultSecurity_saltedHashIsDeterministicAndSaltSensitive() {
        val saltA = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val saltB = byteArrayOf(9, 8, 7, 6, 5, 4, 3, 2)
        val h1 = VaultSecurity.hashPin("4321", saltA)
        val h2 = VaultSecurity.hashPin("4321", saltA)
        val h3 = VaultSecurity.hashPin("4321", saltB)
        val h4 = VaultSecurity.hashPin("1234", saltA)

        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
        assertNotEquals(h1, h4)
    }
}

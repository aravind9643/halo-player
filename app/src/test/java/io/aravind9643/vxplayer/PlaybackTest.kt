package io.aravind9643.vxplayer

import org.junit.Assert.assertFalse
import androidx.media3.common.C
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Duration
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.ChannelMode
import io.aravind9643.vxplayer.data.model.DecoderMode
import io.aravind9643.vxplayer.data.model.EqualizerState
import io.aravind9643.vxplayer.data.model.ExitBehavior
import io.aravind9643.vxplayer.data.model.LoopMode
import io.aravind9643.vxplayer.data.model.RememberScope
import io.aravind9643.vxplayer.data.model.SubtitleCue
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.feature.player.engine.skipParameters
import io.aravind9643.vxplayer.service.SessionPlayer

/** Plays real files through the app's own player. Uncompressed sound needs no device decoder, so it runs here. */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
class PlaybackTest {
    private val app = ApplicationProvider.getApplicationContext<VxPlayerApplication>()

    @After
    fun close() = app.player.close()

    @Test
    fun plays_withDefaultSettings() = play(channels = 2, AppSettings())

    @Test
    fun plays_mono() = play(channels = 1, AppSettings())

    @Test
    fun plays_withSoundEffects() = play(
        channels = 2,
        AppSettings(equalizer = EqualizerState(enabled = true, bandGainsDb = List(10) { 3f }, bassBoost = 0.5f, nightMode = true, channelMode = ChannelMode.MONO)),
    )

    @Test
    fun plays_surroundAsStereo() = play(channels = 6, AppSettings(equalizer = EqualizerState(channelMode = ChannelMode.STEREO)))

    @Test
    fun plays_withHardwareOnly() = play(channels = 2, AppSettings(decoderMode = DecoderMode.HW_ONLY))

    @Test
    fun plays_withFfmpegPreferred() = play(channels = 2, AppSettings(decoderMode = DecoderMode.SW_PREFER, preferSoftwareAudio = true))

    @Test
    fun plays_fasterWithDelayedSound() = play(channels = 2, AppSettings(defaultSpeed = 1.5f, audioDelayMs = 200))

    @Test
    fun plays_onAfterSkipping() = play(channels = 2, AppSettings()) {
        app.player.seekBy(1_000)
        assertTrue("Did not move: ${app.player.exoPlayer!!.currentPosition} ms", app.player.exoPlayer!!.currentPosition >= 1_000)
    }

    @Test
    fun skips_useKeyframesButNeverGoTheWrongWay() {
        val s = 1_000_000L
        val forward = skipParameters(10_000)
        val back = skipParameters(-10_000)
        // From 0:20 forward to 0:30: a keyframe nearby is used.
        assertEquals(29 * s, forward.resolveSeekPositionUs(30 * s, 29 * s, 39 * s))
        assertEquals(34 * s, forward.resolveSeekPositionUs(30 * s, 24 * s, 34 * s))
        // Only the keyframe it started from, or one far ahead: about 0:30 all the same.
        assertEquals(28_500_000L, forward.resolveSeekPositionUs(30 * s, 20 * s, 40 * s))
        // From 0:20 back to 0:10: never stuck where it started, never far past the target.
        assertEquals(14 * s, back.resolveSeekPositionUs(10 * s, 4 * s, 14 * s))
        assertEquals(8 * s, back.resolveSeekPositionUs(10 * s, 0, 20 * s))
    }

    @Test
    fun next_goesRoundWhenTheQueueRepeats() = play(channels = 2, AppSettings()) {
        val twin = app.player.state.value.currentVideo!!.let { it.copy(id = 2, uriString = it.uriString + "?2") }
        app.player.enqueue(listOf(twin), next = false)
        app.player.setLoopMode(LoopMode.ALL)
        app.player.moveQueueItem(1, 0)
        assertEquals("on the last one", 1, app.player.state.value.queueIndex)
        assertTrue(app.player.hasNext)
        app.player.playNext()
        assertEquals(0, app.player.state.value.queueIndex)
        app.player.playPrevious()
        app.player.playQueueItem(1)
        app.player.setLoopMode(LoopMode.OFF)
        app.player.seekTo(1_000)
    }

    @Test
    fun decoderSwitch_keepsSubtitlesOff() = play(channels = 2, AppSettings()) {
        app.player.disableSubtitles()
        val before = app.player.exoPlayer
        app.repository.updateSettings { it.copy(decoderMode = DecoderMode.SW_PREFER) }
        shadowOf(Looper.getMainLooper()).idle()
        val after = app.player.exoPlayer!!
        assertTrue("a new player was made", after !== before)
        assertTrue(C.TRACK_TYPE_TEXT in after.trackSelectionParameters.disabledTrackTypes)
    }

    /** A finger dragged to the end and back is looking around, not watching. */
    @Test
    fun scrubbing_keepsPlayingAndNeverEndsTheVideo() = play(channels = 2, AppSettings()) {
        val twin = app.player.state.value.currentVideo!!.let { it.copy(id = 2, uriString = it.uriString + "?2") }
        app.player.enqueue(listOf(twin), next = false)
        val player = app.player.exoPlayer!!
        for (at in listOf(400L, 900L, 2_000L, 1_200L)) {
            app.player.scrubTo(at)
            repeat(60) {
                shadowOf(Looper.getMainLooper()).idle()
                ShadowSystemClock.advanceBy(Duration.ofMillis(10))
                Thread.sleep(2)
            }
            assertTrue(player.isScrubbingModeEnabled)
            assertTrue("still playing to the viewer", app.player.state.value.isPlaying)
            assertFalse("no spinner", app.player.state.value.isBuffering)
            assertEquals("same video", 0, app.player.state.value.queueIndex)
        }
        app.player.endScrub(1_200)
        assertFalse(player.isScrubbingModeEnabled)
        assertTrue("${player.currentPosition}", player.currentPosition in 1_100..1_300)
        app.player.setLoopMode(LoopMode.OFF)
        app.repository.updateSettings { it.copy(autoPlayNext = false) }
    }

    @Test
    fun boost_endsWithItsSetting() = play(channels = 2, AppSettings()) {
        app.player.setBoostPercent(150)
        assertEquals(150, app.player.state.value.boostLevelPercent)
        app.repository.updateSettings { it.copy(volumeBoostEnabled = false) }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(100, app.player.state.value.boostLevelPercent)
        app.player.seekTo(1_000)
    }

    @Test
    fun failingDecoder_showsAnErrorWhereFfmpegIsMissing() = play(channels = 2, AppSettings()) {
        // FFmpeg's library only loads on Android, so here the step has to be declined and the error shown.
        val before = app.player.playerFlow.value
        val listener = app.player.javaClass.getDeclaredField("playerListener").apply { isAccessible = true }.get(app.player) as Player.Listener
        listener.onPlayerError(PlaybackException("broken", null, PlaybackException.ERROR_CODE_DECODING_FAILED))
        assertEquals(before, app.player.playerFlow.value)
        assertTrue(app.player.state.value.errorMessage!!.contains("could not decode"))
    }

    @Test
    fun twoSubtitles_showAtOnce() = play(channels = 2, AppSettings()) {
        app.player.setExternalSubtitles("a.srt", listOf(SubtitleCue(0, 900, "One"), SubtitleCue(1_200, 1_900, "Two")))
        app.player.setSecondSubtitles("b.srt", listOf(SubtitleCue(0, 1_900, "Eins")))
        app.player.pause()
        app.player.seekTo(100)
        fun wait() = repeat(60) {
            shadowOf(Looper.getMainLooper()).idle()
            ShadowSystemClock.advanceBy(Duration.ofMillis(10))
            Thread.sleep(2)
        }
        wait()
        assertEquals("Eins", app.player.secondText.value)
        assertTrue(app.player.jumpToLine(next = true))
        assertEquals(1_200L, app.player.exoPlayer!!.currentPosition)
        assertFalse(app.player.jumpToLine(next = true))
        app.player.clearSecondSubtitles()
        wait()
        assertEquals("", app.player.secondText.value)
        app.player.play()
    }

    @Test
    fun mute_canBeLifted() = play(channels = 2, AppSettings()) {
        app.player.toggleMute()
        assertEquals(0f, app.player.exoPlayer!!.volume)
        app.player.setMuted(false)
        assertEquals(1f, app.player.exoPlayer!!.volume)
        app.player.seekTo(1_000)
    }

    /** What the notification, a headset and the lock screen can do. */
    @Test
    fun session_canSkip() = play(channels = 2, AppSettings()) {
        val twin = app.player.state.value.currentVideo!!.let { it.copy(id = 2, uriString = it.uriString + "?2") }
        app.player.enqueue(listOf(twin), next = false)
        val session = SessionPlayer(app.player.exoPlayer!!, app.player)
        val told = mutableListOf<Player.Commands>()
        session.addListener(object : Player.Listener {
            override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
                told += availableCommands
            }
        })
        assertTrue(session.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
        session.pause()
        assertFalse(app.player.exoPlayer!!.playWhenReady)
        session.play()
        session.seekToNext()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("next moves along VX Player's own queue", 1, app.player.state.value.queueIndex)
        session.seekToPrevious()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, app.player.state.value.queueIndex)
        assertTrue("$told", told.all { it.contains(Player.COMMAND_SEEK_TO_NEXT) })
        app.player.seekTo(1_000)
    }

    /** A song is always sound only, and must not leave the next video without its picture. */
    @Test
    fun songs_startOver_andVideosKeepTheirPicture() {
        app.repository.updateSettings { AppSettings(rememberSpeed = RememberScope.GLOBAL, savedSpeed = 1.5f) }
        val file = File(app.cacheDir, "song.wav").apply { writeBytes(wav(2)) }
        val uri = "file://" + file.absolutePath.replace('\\', '/').let { if (it.startsWith("/")) it else "/$it" }
        val song = VideoItem(1, "Song", file.name, uri, "::music", "Artist", 200_000, file.length(), 0, 0, "audio/wav", 0, 0, album = "Album")
        val video = song.copy(id = 2, title = "Video", uriString = "$uri?v", mimeType = "video/mp4", folderPath = "/Movies")
        app.repository.history.update(uri) { it.copy(positionMs = 90_000, durationMs = 200_000) }
        app.player.open(song, listOf(song, video))
        val first = app.player.state.value
        assertTrue(first.isAudioOnly)
        assertEquals("songs start over", 0L, first.positionMs)
        assertEquals("the speed for videos is not for songs", 1f, first.playbackSpeed)
        assertEquals("Album", app.player.exoPlayer!!.mediaMetadata.albumTitle)
        app.player.setPlaybackSpeed(1.25f)
        assertEquals(1.5f, app.repository.settings.value.savedSpeed)
        app.player.toggleShuffle()
        app.player.open(song, listOf(song, video))
        assertTrue("shuffle stays on for the next song", app.player.state.value.isShuffled)
        app.player.playNext()
        assertEquals("Video", app.player.state.value.currentVideo!!.title)
        assertFalse("the picture is back", app.player.state.value.isAudioOnly)
        assertEquals(1.5f, app.player.state.value.playbackSpeed)
    }

    private fun play(channels: Int, settings: AppSettings, onReady: (() -> Unit)? = null) {
        app.repository.updateSettings { settings.copy(exitBehavior = ExitBehavior.PAUSE) }
        val file = File(app.cacheDir, "tone-$channels.wav").apply { writeBytes(wav(channels)) }
        val item = VideoItem(1, "Tone", file.name, "file://${file.absolutePath.replace('\\', '/').let { if (it.startsWith("/")) it else "/$it" }}", file.parent!!, "Test", 2_000, file.length(), 0, 0, "video/mp4", 0, 0)
        app.player.open(item, listOf(item))
        var player = app.player.exoPlayer!!
        var failure: PlaybackException? = null
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                failure = error
            }
        })
        var pending = onReady
        val deadline = System.nanoTime() + 15_000_000_000
        while (failure == null && player.playbackState != Player.STATE_ENDED && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (player.playbackState == Player.STATE_READY) {
                pending?.let {
                    it()
                    player = app.player.exoPlayer!!
                }
                pending = null
            }
            ShadowSystemClock.advanceBy(Duration.ofMillis(10))
            Thread.sleep(2)
        }
        failure?.let { throw AssertionError("Playback failed: ${it.errorCodeName}", it) }
        assertTrue("Stuck in state ${player.playbackState} at ${player.currentPosition} ms", player.playbackState == Player.STATE_ENDED)
    }

    /** Two seconds of 16-bit 48 kHz sound. */
    private fun wav(channels: Int): ByteArray {
        val frames = 96_000
        val size = frames * channels * 2
        return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16)
            putShort(1).putShort(channels.toShort()).putInt(48_000).putInt(48_000 * channels * 2)
            putShort((channels * 2).toShort()).putShort(16).put("data".toByteArray()).putInt(size)
            repeat(frames * channels) { putShort((it % 2_000).toShort()) }
        }.array()
    }
}

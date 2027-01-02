package io.aravind9643.vxplayer.data.remote.cast

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale
import io.aravind9643.vxplayer.data.model.SubtitleCue
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.data.remote.network.ComputerFinder
import io.aravind9643.vxplayer.feature.player.engine.PlayerController
import io.aravind9643.vxplayer.service.TvService

/** What plays on the TV right now. */
data class TvState(
    val device: TvDevice, val title: String, val isPlaying: Boolean = false, val starting: Boolean = true,
    val positionMs: Long = 0L, val durationMs: Long = 0L, val volume: Int? = null,
)

data class TvSearch(val running: Boolean = false, val devices: List<TvDevice>? = null)

/** Plays the open video on a TV, with the phone as the remote control. */
@OptIn(UnstableApi::class)
class TvCaster(private val context: Context, private val player: PlayerController) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<TvState?>(null)
    val state: StateFlow<TvState?> = _state.asStateFlow()
    private val _search = MutableStateFlow(TvSearch())
    val search: StateFlow<TvSearch> = _search.asStateFlow()

    /** One thing to tell the viewer, cleared once it was shown. */
    val message = MutableStateFlow<String?>(null)

    private var server: MediaServer? = null
    private var watching: Job? = null
    private var searching: Job? = null
    private val line = Mutex()

    fun find() {
        searching?.cancel()
        searching = scope.launch {
            _search.update { it.copy(running = true) }
            val found = Dlna.discover(ComputerFinder.homeAddress())
            _search.value = TvSearch(false, found)
        }
    }

    fun start(device: TvDevice, lines: List<SubtitleCue>) {
        val now = player.state.value
        val video = now.currentVideo ?: return
        val from = player.exoPlayer?.currentPosition ?: now.positionMs
        end()
        player.pause()
        _state.value = TvState(device, video.title, positionMs = from, durationMs = now.durationMs)
        // Without this Android would put the app to sleep with the screen, and the TV would stop.
        runCatching { context.startForegroundService(Intent(context, TvService::class.java)) }
        watching = scope.launch {
            try {
                begin(device, video, lines)
                if (from > 5_000) seekOnceReady(device, from)
                watch(device)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message.value = if (e is IOException) "${device.name} did not take this video" else "This video cannot play on ${device.name}"
                finish()
            }
        }
    }

    private suspend fun begin(device: TvDevice, video: VideoItem, lines: List<SubtitleCue>) = tv {
        val uri = Uri.parse(video.uriString)
        val type = typeOf(video)
        val direct = uri.scheme == "http" || uri.scheme == "https"
        val home = ComputerFinder.homeAddress()?.hostAddress ?: throw IOException("No Wi-Fi")
        val server = MediaServer(player.dataSources).also { server = it }
        val root = "http://$home:${server.port}"
        val url = if (direct) video.uriString else root + server.share(uri, type, video.extension)
        val text = if (lines.isEmpty()) null else root + server.share(toSrt(lines).toByteArray(), "text/srt", "srt")
        // Some TVs refuse a new video while an old one is open. Others complain that there is nothing to stop.
        runCatching { Dlna.stop(device) }
        Dlna.load(device, url, video.title, type, text)
        Dlna.play(device)
    }

    /** A TV can only jump once it knows the video. */
    private suspend fun seekOnceReady(device: TvDevice, positionMs: Long) {
        repeat(20) {
            if (runCatching { tv { Dlna.status(device) } }.getOrNull() == "PLAYING") {
                runCatching { tv { Dlna.seek(device, positionMs) } }
                return
            }
            delay(500)
        }
    }

    private suspend fun watch(device: TvDevice) {
        var failures = 0
        var played = false
        var waited = 0
        _state.update { it?.copy(volume = runCatching { tv { Dlna.volume(device) } }.getOrNull()) }
        while (true) {
            try {
                val status = tv { Dlna.status(device) }
                val at = tv { Dlna.position(device) }
                failures = 0
                if (status == "PLAYING" || status == "PAUSED_PLAYBACK") played = true
                val ended = status == "STOPPED" || status == "NO_MEDIA_PRESENT"
                if (ended && played) {
                    message.value = "Stopped on ${device.name}"
                    return finish()
                }
                if (ended && ++waited > 20) throw IOException("The TV never began")
                _state.update { s ->
                    s?.copy(
                        isPlaying = status == "PLAYING", starting = !played || status == "TRANSITIONING",
                        positionMs = if (at.positionMs > 0 && System.currentTimeMillis() > steadyUntil) at.positionMs else s.positionMs,
                        durationMs = at.durationMs.takeIf { it > 0 } ?: s.durationMs,
                    )
                }
            } catch (e: IOException) {
                if (!played && waited > 20) throw e
                // One lost answer is nothing. Many in a row mean that the TV is off.
                if (++failures >= 8) throw e
            }
            delay(1_000)
        }
    }

    /** After a jump the TV goes on reporting the old place for a moment. */
    private var steadyUntil = 0L

    fun togglePlay() {
        val now = _state.value ?: return
        _state.update { it?.copy(isPlaying = !now.isPlaying) }
        command { if (now.isPlaying) Dlna.pause(now.device) else Dlna.play(now.device) }
    }

    fun seekTo(positionMs: Long) {
        val now = _state.value ?: return
        val target = positionMs.coerceIn(0L, now.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE)
        steadyUntil = System.currentTimeMillis() + 2_500
        _state.update { it?.copy(positionMs = target) }
        command { Dlna.seek(now.device, target) }
    }

    fun setVolume(percent: Int) {
        val now = _state.value ?: return
        if (now.volume == null || percent == now.volume) return
        _state.update { it?.copy(volume = percent) }
        command { Dlna.setVolume(now.device, percent) }
    }

    private fun command(block: () -> Unit) {
        scope.launch {
            try {
                tv(block)
            } catch (_: IOException) {
                message.value = "The TV did not answer"
            }
        }
    }

    /** Commands go out one after the other: many TVs lose track otherwise. */
    private suspend fun <T> tv(block: () -> T): T = withContext(Dispatchers.IO) { line.withLock { block() } }

    /** Back to the phone, at the place the TV had reached. */
    fun stop() {
        val device = _state.value?.device ?: return
        scope.launch { runCatching { tv { Dlna.stop(device) } } }
        finish()
    }

    private fun finish() {
        val at = _state.value?.positionMs
        end()
        if (at != null && at > 0) player.seekTo(at)
    }

    private fun end() {
        watching?.cancel()
        watching = null
        server?.close()
        server = null
        if (_state.value != null) context.stopService(Intent(context, TvService::class.java))
        _state.value = null
    }

    companion object {
        /** TVs are strict about the type and refuse "video/\*". */
        internal fun typeOf(video: VideoItem): String {
            if (!video.mimeType.endsWith("*")) return video.mimeType
            return when (val extension = video.extension) {
                "mkv" -> "video/x-matroska"
                "ts", "m2ts", "mts" -> "video/mp2t"
                "avi" -> "video/x-msvideo"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: if (video.isAudio) "audio/mpeg" else "video/mp4"
            }
        }

        internal fun toSrt(lines: List<SubtitleCue>) = lines.withIndex().joinToString("\n") { (i, l) -> "${i + 1}\n${stamp(l.startMs)} --> ${stamp(l.endMs)}\n${l.text}\n" }

        private fun stamp(ms: Long) = "%02d:%02d:%02d,%03d".format(Locale.ROOT, ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, ms % 1000)
    }
}

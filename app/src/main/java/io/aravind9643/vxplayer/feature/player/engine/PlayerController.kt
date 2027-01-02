package io.aravind9643.vxplayer.feature.player.engine

import kotlin.math.abs
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.Util
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.common.MimeTypes
import androidx.media3.extractor.metadata.Chapter
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegLibrary
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegMediaSourceFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegSubtitleExtractorsFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.SubtitleRenderingMode
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.withFfmpegSubtitles
import io.github.anilbeesetti.nextlib.media3ext.renderer.subtitleDelayMilliseconds
import io.github.anilbeesetti.nextlib.media3ext.renderer.subtitleSpeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.TreeSet
import io.aravind9643.vxplayer.data.local.HistoryStore
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.AspectRatioMode
import io.aravind9643.vxplayer.data.model.Bookmark
import io.aravind9643.vxplayer.data.model.ChapterMark
import io.aravind9643.vxplayer.data.model.DecoderMode
import io.aravind9643.vxplayer.data.model.ExitBehavior
import io.aravind9643.vxplayer.data.model.LoopMode
import io.aravind9643.vxplayer.data.model.OrientationMode
import io.aravind9643.vxplayer.data.model.PlaybackStats
import io.aravind9643.vxplayer.data.model.PlaybackUiState
import io.aravind9643.vxplayer.data.model.RememberScope
import io.aravind9643.vxplayer.data.model.ResumeMode
import io.aravind9643.vxplayer.data.model.SubtitleCue
import io.aravind9643.vxplayer.data.model.TrackOption
import io.aravind9643.vxplayer.data.model.VideoFilterSettings
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.data.model.VideoRecord
import io.aravind9643.vxplayer.data.model.boostPercentToDb
import io.aravind9643.vxplayer.data.repository.AppRepository
import io.aravind9643.vxplayer.service.MediaSessionBridge
import io.aravind9643.vxplayer.service.PlaybackService
import io.aravind9643.vxplayer.service.SessionPlayer

/** Owns the player, the queue and everything remembered about a video. Lives as long as the app process. */
@OptIn(UnstableApi::class)
class PlayerController(context: Context, private val repository: AppRepository) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val equalizer = EqualizerProcessor()
    private val dsp = DspProcessor()

    @Volatile
    private var audioDelayUs = 0L

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _cues = MutableStateFlow<List<Cue>>(emptyList())
    val cues: StateFlow<List<Cue>> = _cues.asStateFlow()

    private val _secondText = MutableStateFlow("")
    /** What the second subtitle file says right now. */
    val secondText: StateFlow<String> = _secondText.asStateFlow()

    private val _player = MutableStateFlow<ExoPlayer?>(null)
    val playerFlow: StateFlow<ExoPlayer?> = _player.asStateFlow()
    val exoPlayer: ExoPlayer? get() = _player.value

    val hasNext: Boolean
        get() = _state.value.let { it.queueIndex < it.queue.lastIndex || it.loopMode == LoopMode.ALL }

    private val settings: AppSettings get() = repository.settings.value
    private var appliedSettings: AppSettings? = null
    private var externalCues: List<SubtitleCue> = emptyList()
    private var externalFile: Uri? = null
    private var secondCues: List<SubtitleCue> = emptyList()
    /** Start times of the lines a track inside the video has shown so far. Those still to come are not known. */
    private val seenLines = TreeSet<Long>()
    private val frameClock = FrameClock()
    private var externalAudio: Uri? = null
    private var unshuffledQueue: List<VideoItem> = emptyList()
    private var pendingTrackRestore = false
    private var sidecarJob: Job? = null
    private var sessionLink: ListenableFuture<MediaController>? = null
    private var lastTickMs = 0L
    private var lastSaveMs = 0L

    init {
        scope.launch { repository.settings.collect(::onSettingsChanged) }
    }

    // region Player events

    private val ticker = object : Runnable {
        override fun run() {
            val player = exoPlayer ?: return
            tick(player)
            mainHandler.postDelayed(this, if (player.isPlaying) 200L else 500L)
        }
    }

    private fun tick(player: ExoPlayer) {
        val s = _state.value
        val pos = player.currentPosition.coerceAtLeast(0L)
        val a = s.abRepeatA
        val b = s.abRepeatB
        if (a != null && b != null && pos >= b && !player.isScrubbingModeEnabled) player.seekTo(a)

        if (s.sleepTimerEndMs != null && System.currentTimeMillis() >= s.sleepTimerEndMs) {
            player.pause()
            _state.update { it.copy(sleepTimerEndMs = null) }
        }
        if (drawsFileAsText) showExternalCue(pos)
        if (secondCues.isNotEmpty()) _secondText.value = lineAt(secondCues, pos)
        if (s.stats.frameRate <= 0f && frameClock.fps > 0f) _state.update { it.copy(stats = it.stats.copy(frameRate = frameClock.fps)) }

        val now = SystemClock.elapsedRealtime()
        if (player.isPlaying) {
            val video = s.currentVideo
            val elapsed = (now - lastTickMs).coerceIn(0L, 1_000L)
            if (video != null && now - lastSaveMs >= SAVE_EVERY_MS) {
                lastSaveMs = now
                saveProgress(extraWatchedMs = pendingWatchedMs + elapsed)
                pendingWatchedMs = 0L
            } else {
                pendingWatchedMs += elapsed
            }
        }
        lastTickMs = now
        _state.update {
            it.copy(
                positionMs = pos,
                durationMs = durationOf(player),
                bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                isPlaying = player.isPlaying || heldByScrub(player),
                isBuffering = player.playbackState == Player.STATE_BUFFERING && !player.isScrubbingModeEnabled,
            )
        }
    }

    private var pendingWatchedMs = 0L

    /** The player stops while a finger looks for a place, yet to the viewer it is still playing. */
    private fun heldByScrub(player: ExoPlayer) = player.isScrubbingModeEnabled && player.playWhenReady

    private fun durationOf(player: Player): Long =
        player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: _state.value.currentVideo?.durationMs ?: 0L

    private fun showExternalCue(positionMs: Long) {
        val text = if (_state.value.subtitlesDisabled) "" else lineAt(externalCues, positionMs)
        val shown = _cues.value.firstOrNull()?.text?.toString().orEmpty()
        if (text != shown) _cues.value = if (text.isEmpty()) emptyList() else listOf(Cue.Builder().setText(text).build())
    }

    private fun lineAt(cues: List<SubtitleCue>, positionMs: Long): String {
        val style = settings.subtitleStyle
        return SubtitleParser.findActiveCue(cues, (positionMs * style.speed).toLong(), style.delayMs)
    }

    /** The FFmpeg library draws styled subtitles itself. Without it, or when the viewer prefers their own look, they are plain text. */
    private val drawsStyles get() = settings.subtitleStyle.keepEmbeddedStyle && FfmpegLibrary.isAvailable()

    /** The lines of the opened subtitle file with the delay someone set, for a TV that draws them itself. */
    val fileLines: List<SubtitleCue>
        get() = externalCues.map { it.copy(startMs = (it.startMs + settings.subtitleStyle.delayMs).coerceAtLeast(0), endMs = (it.endMs + settings.subtitleStyle.delayMs).coerceAtLeast(0)) }

    /** The opened file when it is one that libass should draw the way its author meant it. */
    private val styledFile: Uri? get() = externalFile?.takeIf { drawsStyles && externalCues.isNotEmpty() }
    private val drawsFileAsText get() = externalCues.isNotEmpty() && styledFile == null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val held = exoPlayer?.let(::heldByScrub) == true
            _state.update { it.copy(isPlaying = isPlaying || held) }
            if (!isPlaying && !held) saveProgress()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> {
                    _state.update { it.copy(isBuffering = false, errorMessage = null) }
                    refreshTrackInfo()
                }
                Player.STATE_BUFFERING -> if (exoPlayer?.isScrubbingModeEnabled != true) _state.update { it.copy(isBuffering = true) }
                // Dragging to the very end is not watching to the end.
                Player.STATE_ENDED -> if (exoPlayer?.isScrubbingModeEnabled != true) onEnded()
                else -> Unit
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            val video = _state.value.currentVideo
            if (video != null && !video.isStream && !tracks.isEmpty) {
                val missing = containers.missing(video.uriString, tracks, expectsPicture = !video.isAudio)
                val player = exoPlayer
                if (missing != null && player != null && !containers.usesFfmpeg(video.uriString, video.extension) &&
                    tryOtherReader(player, video, missing)
                ) return
                _state.update { it.copy(formatNotice = missing?.let(::describe)) }
            }
            if (pendingTrackRestore && !tracks.isEmpty) {
                pendingTrackRestore = false
                restoreTracks()
            }
            refreshTrackInfo()
        }

        override fun onCues(cueGroup: CueGroup) {
            if (drawsFileAsText) return
            _cues.value = cueGroup.cues
            if (externalCues.isEmpty() && cueGroup.cues.isNotEmpty()) noteLine(cueGroup.presentationTimeUs / 1000)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width <= 0 || videoSize.height <= 0) return
            _state.update {
                it.copy(
                    videoWidth = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt(),
                    videoHeight = videoSize.height,
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            saveProgress()
            val player = exoPlayer
            val video = _state.value.currentVideo
            if (player != null && video != null && Containers.isUnreadable(error.errorCode) && tryOtherReader(player, video)) return
            if (video != null && error.errorCode in DECODER_ERRORS && tryFfmpegDecoder(video)) return
            _state.update { it.copy(isBuffering = false, isPlaying = false, errorMessage = describe(error)) }
        }
    }

    private val statsListener = object : AnalyticsListener {
        private fun edit(change: (PlaybackStats) -> PlaybackStats) =
            _state.update { it.copy(stats = change(it.stats)) }

        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long,
        ) = edit { it.copy(videoDecoder = decoderName) }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long,
        ) = edit { it.copy(audioDecoder = decoderName) }

        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime, format: Format, decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) = edit {
            it.copy(
                videoFormat = "${format.width}×${format.height} " + friendlyCodec(format.sampleMimeType, format.codecs),
                frameRate = format.frameRate.coerceAtLeast(0f),
                videoBitrate = format.bitrate.coerceAtLeast(0),
                color = when (format.colorInfo?.colorTransfer) {
                    C.COLOR_TRANSFER_ST2084 -> "HDR (PQ)"
                    C.COLOR_TRANSFER_HLG -> "HDR (HLG)"
                    else -> "SDR"
                },
            )
        }

        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime, format: Format, decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) = edit {
            it.copy(audioFormat = friendlyCodec(format.sampleMimeType, format.codecs) + " · ${format.channelCount} ch · ${format.sampleRate} Hz")
        }

        override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) =
            edit { it.copy(droppedFrames = it.droppedFrames + droppedFrames) }
    }

    private val containers = Containers()

    /** The file the device's own decoders failed on. FFmpeg plays it until another one is opened. */
    private var softwareFor: String? = null

    private fun tryFfmpegDecoder(video: VideoItem): Boolean {
        if (settings.decoderMode != DecoderMode.AUTO || softwareFor == video.uriString || !FfmpegLibrary.isAvailable()) return false
        softwareFor = video.uriString
        rebuildPlayer()
        return true
    }

    /** Opens the same file at the same place with the other reader. False when that is not possible or was already done. */
    private fun tryOtherReader(player: ExoPlayer, video: VideoItem, because: Containers.Missing? = null): Boolean {
        if (!FfmpegLibrary.isAvailable() || isPlaylist(video) || !containers.swap(video.uriString, because)) return false
        pendingTrackRestore = true
        prepare(player, video, player.currentPosition, player.playWhenReady)
        return true
    }

    /** HLS, DASH and the like are lists of pieces, which only Media3 reads. */
    private fun isPlaylist(video: VideoItem) =
        video.mimeType.startsWith("application/") || Util.inferContentType(Uri.parse(video.uriString)) != C.CONTENT_TYPE_OTHER

    private fun describe(missing: Containers.Missing): String {
        val name = missing.format?.let { friendlyCodec(it.sampleMimeType, it.codecs) }?.ifBlank { null }
        val what = if (missing.type == C.TRACK_TYPE_VIDEO) "picture" else "sound"
        return if (name == null) "No $what that VX Player can play" else "No $what: $name is not supported"
    }

    private fun describe(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "This file is no longer there."
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "VX Player is not allowed to read this file."
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "The connection failed. Check your network."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> "VX Player cannot read this file. It may be damaged or in an unusual format."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
            "This device could not decode the video. Try the FFmpeg decoder in Settings."
        else -> error.localizedMessage ?: error.errorCodeName
    }

    private fun onEnded() {
        val s = _state.value
        saveProgress()
        when {
            s.sleepAfterCurrent -> _state.update { it.copy(sleepAfterCurrent = false) }
            s.loopMode == LoopMode.ONE -> {
                exoPlayer?.seekTo(0L)
                exoPlayer?.play()
            }
            s.loopMode == LoopMode.ALL -> playNext(wrapAround = true)
            settings.autoPlayNext || s.currentVideo?.isAudio == true -> playNext()
        }
    }

    // endregion
    // region Building the player

    private fun ensurePlayer(): ExoPlayer = exoPlayer ?: buildPlayer().also {
        _player.value = it
        mainHandler.removeCallbacks(ticker)
        mainHandler.post(ticker)
    }

    /** Recreates the player in place, for settings that only take effect when decoders are created. */
    private fun rebuildPlayer() {
        val old = exoPlayer ?: return
        val position = old.currentPosition
        val play = old.playWhenReady
        val video = _state.value.currentVideo
        // Chosen languages and "subtitles off" live in the player, so they have to move to the new one.
        val tracks = old.trackSelectionParameters
        releasePlayer()
        val fresh = ensurePlayer()
        fresh.trackSelectionParameters = tracks
        _state.update { it.copy(errorMessage = null) }
        if (video != null) {
            pendingTrackRestore = true
            fresh.setTextDisabled(drawsFileAsText || _state.value.subtitlesDisabled)
            prepare(fresh, video, position, play)
            publishSession(video)
        }
    }

    val dataSources = PlayerDataSourceFactory(appContext, repository.servers)

    private fun buildPlayer(): ExoPlayer {
        val s = settings
        applyAudioEffects(s)
        val renderers = object : NextRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                val sink = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(dsp, equalizer))
                    .build()
                // Reporting an earlier audio clock makes the picture wait, so sound comes out ahead by that much.
                return object : ForwardingAudioSink(sink) {
                    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
                        val position = super.getCurrentPositionUs(sourceEnded)
                        return if (position == AudioSink.CURRENT_POSITION_NOT_SET) position else position + audioDelayUs
                    }
                }
            }

            override fun buildAudioRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
                enableDecoderFallback: Boolean,
                audioSink: AudioSink,
                eventHandler: Handler,
                eventListener: androidx.media3.exoplayer.audio.AudioRendererEventListener,
                out: java.util.ArrayList<androidx.media3.exoplayer.Renderer>,
            ) = super.buildAudioRenderers(
                context,
                if (s.preferSoftwareAudio) EXTENSION_RENDERER_MODE_PREFER else extensionRendererMode,
                mediaCodecSelector, enableDecoderFallback, audioSink, eventHandler, eventListener, out,
            )
        }.apply {
            setExtensionRendererMode(
                when (if (softwareFor != null && s.decoderMode == DecoderMode.AUTO) DecoderMode.SW_PREFER else s.decoderMode) {
                    DecoderMode.AUTO -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                    DecoderMode.HW_ONLY -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
                    DecoderMode.SW_PREFER -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                },
            )
            setEnableDecoderFallback(true)
        }
        return ExoPlayer.Builder(appContext, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSources))
            .setLoadControl(buildAdaptiveLoadControl(appContext))
            .setAudioAttributes(AUDIO_ATTRIBUTES, s.pauseOnFocusLoss)
            .setHandleAudioBecomingNoisy(s.pauseOnDisconnect)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .apply {
                addListener(playerListener)
                addAnalyticsListener(statsListener)
                setVideoFrameMetadataListener(frameClock)
                volume = if (_state.value.isMuted) 0f else 1f
                playbackParameters = PlaybackParameters(_state.value.playbackSpeed)
            }.also(::applySubtitleTiming)
    }

    private fun buildAdaptiveLoadControl(context: Context): DefaultLoadControl {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        val gb = 1024L * 1024L * 1024L
        val highRam = info.totalMem >= 6L * gb
        val targetBytes = when {
            highRam -> 96 * 1024 * 1024
            info.totalMem >= 4L * gb -> 64 * 1024 * 1024
            else -> 24 * 1024 * 1024
        }
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                if (highRam) 5_000 else 3_000,
                if (highRam) 20_000 else 12_000,
                250,
                500,
            )
            .setBackBuffer(if (highRam) 8_000 else 4_000, true)
            .setTargetBufferBytes(targetBytes)
            .setPrioritizeTimeOverSizeThresholds(highRam)
            .build()
    }

    private fun onSettingsChanged(next: AppSettings) {
        val old = appliedSettings
        appliedSettings = next
        // A boost must not outlive the setting that allows it.
        _state.update { it.copy(boostLevelPercent = it.boostLevelPercent.coerceAtMost(highestBoost(next))) }
        applyAudioEffects(next)
        val player = exoPlayer ?: return
        applySubtitleTiming(player)
        if (old == null) return
        if (old.pauseOnFocusLoss != next.pauseOnFocusLoss) player.setAudioAttributes(AUDIO_ATTRIBUTES, next.pauseOnFocusLoss)
        if (old.pauseOnDisconnect != next.pauseOnDisconnect) player.setHandleAudioBecomingNoisy(next.pauseOnDisconnect)
        val downmixChanged = (old.equalizer.channelMode.ordinal == 0) != (next.equalizer.channelMode.ordinal == 0) &&
            _state.value.audioChannels > 2
        if (old.decoderMode != next.decoderMode || old.preferSoftwareAudio != next.preferSoftwareAudio || downmixChanged ||
            (old.subtitleStyle.keepEmbeddedStyle != next.subtitleStyle.keepEmbeddedStyle && FfmpegLibrary.isAvailable())
        ) {
            rebuildPlayer()
        }
    }

    private fun applyAudioEffects(s: AppSettings) {
        audioDelayUs = s.audioDelayMs * 1_000L
        dsp.update(s.equalizer.channelMode, s.equalizer.bassBoost, s.equalizer.nightMode)
        equalizer.update(
            eqEnabled = s.equalizer.enabled,
            bandsDb = s.equalizer.bandGainsDb,
            preampDb = s.equalizer.preampGainDb + boostPercentToDb(_state.value.boostLevelPercent),
        )
    }

    private fun applySubtitleTiming(player: ExoPlayer) {
        runCatching {
            player.subtitleDelayMilliseconds = settings.subtitleStyle.delayMs
            player.subtitleSpeed = settings.subtitleStyle.speed
        }
    }

    // endregion
    // region Opening videos

    /** [startMs] overrides the remembered position. */
    fun open(video: VideoItem, queue: List<VideoItem>, startMs: Long? = null, audioOnly: Boolean = false, shuffle: Boolean? = null) {
        val s = settings
        val before = _state.value
        // From one song to another, repeat and shuffle stay as they were set.
        val moreMusic = video.isAudio && before.currentVideo?.isAudio == true
        soundOnly = audioOnly
        val list = queue.ifEmpty { listOf(video) }
        unshuffledQueue = list
        val mix = shuffle ?: ((s.rememberLoop && s.savedShuffle) || (moreMusic && before.isShuffled))
        val ordered = if (mix) shuffled(list, video) else list
        _state.update {
            it.copy(
                queue = ordered,
                isShuffled = mix,
                loopMode = if (s.rememberLoop) s.savedLoopMode else if (moreMusic) before.loopMode else LoopMode.OFF,
                orientationMode = s.orientationMode,
                isAudioOnly = audioOnly || video.isAudio,
                isLocked = false,
                isKidsLocked = false,
                isPopup = false,
                sleepTimerEndMs = null,
                sleepAfterCurrent = false,
            )
        }
        start(video, ordered.indexOfFirst { it.uriString == video.uriString }.coerceAtLeast(0), startMs, mayAsk = true)
    }

    /** The user asked for sound without the picture. Unlike [PlaybackUiState.isAudioOnly] it does not change when a song is played. */
    private var soundOnly = false

    private fun start(video: VideoItem, index: Int, startMs: Long?, mayAsk: Boolean) {
        saveProgress()
        val song = video.isAudio
        // Songs start over; recordings of a talk or a book go on where they were left.
        val resumes = !song || video.durationMs >= LONG_AUDIO_MS
        val musicSpeed = _state.value.takeIf { it.currentVideo?.isAudio == true }?.playbackSpeed ?: 1f
        pendingWatchedMs = 0L
        val s = settings
        val record = repository.historyFor(video)[video.uriString]
        val remembered = record?.positionMs?.takeIf { it > 0L && !HistoryStore.isFinished(it, record.durationMs) } ?: 0L
        val ask = startMs == null && mayAsk && !song && s.resumeMode == ResumeMode.ASK && remembered > 0L
        val position = startMs ?: if (s.resumeMode == ResumeMode.START || !resumes) 0L else remembered
        val speed = if (song) musicSpeed else when (s.rememberSpeed) {
            RememberScope.OFF -> null
            RememberScope.GLOBAL -> s.savedSpeed
            RememberScope.FOLDER -> repository.prefs.folderSpeed(video.folderPath).takeUnless { repository.isPrivate(video) }
            RememberScope.VIDEO -> record?.speed
        } ?: s.defaultSpeed

        forgetSubtitleFile()
        clearSecondSubtitles()
        seenLines.clear()
        frameClock.reset()
        externalAudio = null
        pendingTrackRestore = true
        if (softwareFor != null && softwareFor != video.uriString) {
            softwareFor = null
            releasePlayer()
        }
        val player = ensurePlayer()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverrides()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setPreferredAudioLanguage(s.preferredAudioLanguage.ifBlank { null })
            .setPreferredTextLanguage(s.preferredSubtitleLanguage.ifBlank { null })
            .build()
        _state.update {
            it.copy(
                currentVideo = video,
                queueIndex = index,
                positionMs = position,
                durationMs = video.durationMs,
                playbackSpeed = speed,
                aspectRatioMode = record?.aspect?.takeIf { s.rememberDisplay } ?: AspectRatioMode.FIT,
                zoom = record?.zoom?.takeIf { s.rememberDisplay } ?: 1f,
                videoWidth = video.width,
                videoHeight = video.height,
                hasVideo = !video.isAudio,
                isAudioOnly = soundOnly || song,
                externalSubtitleName = null,
                subtitleFiles = emptyList(),
                externalAudioName = null,
                subtitlesDisabled = false,
                abRepeatA = null,
                abRepeatB = null,
                chapters = emptyList(),
                errorMessage = null,
                resumePromptMs = if (ask) remembered else null,
                stats = PlaybackStats(),
            )
        }
        player.playbackParameters = PlaybackParameters(speed)
        prepare(player, video, position, play = !ask)
        publishSession(video)
        if (s.saveHistory) {
            repository.historyFor(video).update(video.uriString) {
                it.copy(
                    title = video.title, folder = video.folderName, isStream = video.isStream,
                    lastPlayedMs = System.currentTimeMillis(), playCount = it.playCount + 1,
                )
            }
            if (!repository.isPrivate(video) && !video.isStream && !song) repository.prefs.saveLastPlayedUri(video.uriString)
        }
        if (s.autoLoadSubtitles && !video.isAudio) loadSidecar(video)
    }

    private fun loadSidecar(video: VideoItem) {
        sidecarJob = scope.launch {
            val files = repository.sidecarsOf(appContext, video)
            if (_state.value.currentVideo != video) return@launch
            _state.update { it.copy(subtitleFiles = files.map { f -> f.toString() }) }
            val language = settings.preferredSubtitleLanguage
            val file = files.firstOrNull { language.isNotBlank() && it.lastPathSegment.orEmpty().substringBeforeLast('.').endsWith(".$language", true) }
                ?: files.firstOrNull() ?: return@launch
            val cues = SubtitleParser.parseFromUri(appContext, file)
            if (cues.isNotEmpty() && _state.value.currentVideo == video && !_state.value.subtitlesDisabled) {
                setExternalSubtitles(file.lastPathSegment.orEmpty(), cues, file)
            }
        }
    }

    private fun prepare(player: ExoPlayer, video: VideoItem, positionMs: Long, play: Boolean) {
        val item = MediaItem.Builder()
            .setUri(Uri.parse(video.uriString))
            .setMimeType(video.mimeType.takeIf { it.startsWith("application/") })
            .setMediaMetadata(MediaMetadata.Builder().setTitle(video.title).setArtist(video.artist).setAlbumTitle(video.album.ifBlank { null }).build())
            .setSubtitleConfigurations(
                listOfNotNull(
                    styledFile?.let {
                        MediaItem.SubtitleConfiguration.Builder(it).setId(STYLED_ID).setMimeType(MimeTypes.TEXT_SSA).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
                    },
                ),
            )
            .build()
        // libass only reads UTF-8.
        val asUtf8 = { script: ByteArray -> SubtitleParser.decodeText(script).toByteArray() }
        val factory = if (drawsStyles) {
            DefaultMediaSourceFactory(appContext, FfmpegSubtitleExtractorsFactory()).setDataSourceFactory(dataSources)
                .withFfmpegSubtitles(dataSources, DefaultSubtitleParserFactory(), asUtf8)
        } else {
            DefaultMediaSourceFactory(dataSources)
        }
        val withFfmpeg = FfmpegLibrary.isAvailable() && !isPlaylist(video) && containers.usesFfmpeg(video.uriString, video.extension)
        val picture = if (withFfmpeg) {
            FfmpegMediaSourceFactory(dataSources).createMediaSource(
                item, if (drawsStyles) SubtitleRenderingMode.FFMPEG else SubtitleRenderingMode.MEDIA3, DefaultSubtitleParserFactory(), asUtf8,
            )
        } else {
            factory.createMediaSource(item)
        }
        val source = externalAudio?.let { MergingMediaSource(true, true, picture, factory.createMediaSource(MediaItem.fromUri(it))) } ?: picture
        _state.update { it.copy(formatNotice = null) }
        player.setMediaSource(source, positionMs.coerceAtLeast(0L))
        player.prepare()
        player.playWhenReady = play
    }

    fun answerResumePrompt(resume: Boolean) {
        _state.update { it.copy(resumePromptMs = null) }
        if (!resume) seekTo(0L)
        play()
    }

    fun retry() {
        _state.update { it.copy(errorMessage = null) }
        exoPlayer?.prepare()
        exoPlayer?.play()
    }

    /** Stops playback and forgets the current video. */
    fun close() {
        saveProgress()
        repository.flush()
        forgetSubtitleFile()
        clearSecondSubtitles()
        endSession()
        mainHandler.removeCallbacks(ticker)
        releasePlayer()
        _state.value = PlaybackUiState(isMuted = _state.value.isMuted, filterSettings = _state.value.filterSettings)
    }

    private fun releasePlayer() {
        val player = exoPlayer ?: return
        _player.value = null
        player.removeListener(playerListener)
        player.removeAnalyticsListener(statsListener)
        player.release()
    }

    // endregion
    // region Transport

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        when {
            player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING) -> player.pause()
            player.playbackState == Player.STATE_ENDED -> {
                player.seekTo(0L)
                player.play()
            }
            else -> player.play()
        }
    }

    fun play() {
        exoPlayer?.play()
    }

    fun pause() {
        exoPlayer?.pause()
    }

    /**
     * Exact by default, which means decoding every frame since the keyframe before it and can take seconds.
     * [accept] allows a keyframe close by instead, and that shows almost at once.
     */
    fun seekTo(positionMs: Long, accept: SeekParameters = SeekParameters.EXACT) {
        val player = exoPlayer ?: return
        val end = _state.value.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, end)
        player.setSeekParameters(accept)
        player.seekTo(target)
        // The player handles these in order, so this only affects later seeks, such as from the notification.
        player.setSeekParameters(SeekParameters.EXACT)
        _state.update { it.copy(positionMs = target) }
    }

    /** For a finger on the seek bar, which cannot tell a second or two apart. */
    fun seekNear(positionMs: Long) = seekTo(positionMs, NEARBY)

    /**
     * Shows the picture at [positionMs] while the finger is still moving. Each one is the nearest keyframe, which needs no
     * other frames, and the player skips requests it cannot keep up with. [endScrub] has to follow.
     */
    fun scrubTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val s = _state.value
        if (!settings.seekPreview || s.isAudioOnly || s.currentVideo?.isStream != false || s.durationMs <= 0L) return
        if (!player.isScrubbingModeEnabled) {
            player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
            player.isScrubbingModeEnabled = true
        }
        val target = positionMs.coerceIn(0L, (s.durationMs - 500L).coerceAtLeast(0L))
        player.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    /** The finger let go at [positionMs]. */
    fun endScrub(positionMs: Long) {
        exoPlayer?.takeIf { it.isScrubbingModeEnabled }?.isScrubbingModeEnabled = false
        seekNear(positionMs)
    }

    /** Shows the very next or previous picture. */
    fun stepFrame(forward: Boolean) {
        val player = exoPlayer ?: return
        player.pause()
        seekTo(frameClock.stepTargetMs(forward, player.currentPosition, _state.value.stats.frameRate))
    }

    /** Goes to the line of text after this one, or back to the start of this one and then the one before. False when there is none to go to. */
    fun jumpToLine(next: Boolean): Boolean {
        val player = exoPlayer ?: return false
        val style = settings.subtitleStyle
        val starts = if (externalCues.isEmpty()) seenLines.toList() else externalCues.map { ((it.startMs + style.delayMs) / style.speed).toLong() }
        seekTo(SubtitleParser.lineStart(starts, player.currentPosition, next) ?: return false)
        return true
    }

    private fun noteLine(startMs: Long) {
        val pos = exoPlayer?.currentPosition ?: return
        val at = startMs.takeIf { it in pos - 20_000..pos + 1_000 } ?: pos
        // Coming back to a line must not list it twice.
        if (seenLines.subSet(at - 400, at + 400).isEmpty()) seenLines += at
    }

    private var lastSkipMs = 0L

    fun seekBy(deltaMs: Long) {
        val now = SystemClock.elapsedRealtime()
        // Several in a row mean "further on", so the picture coming at once counts for more than the exact second.
        val hurried = now - lastSkipMs < 800L
        lastSkipMs = now
        exoPlayer?.let { seekTo(it.currentPosition + deltaMs, skipParameters(deltaMs, hurried)) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val value = speed.coerceIn(0.25f, 4f)
        exoPlayer?.playbackParameters = PlaybackParameters(value)
        _state.update { it.copy(playbackSpeed = value) }
        // What suits a song says nothing about videos.
        val video = _state.value.currentVideo?.takeUnless { it.isAudio } ?: return
        when (settings.rememberSpeed) {
            RememberScope.OFF -> Unit
            RememberScope.GLOBAL -> repository.updateSettings { it.copy(savedSpeed = value) }
            RememberScope.FOLDER -> if (!repository.isPrivate(video)) repository.prefs.saveFolderSpeed(video.folderPath, value)
            RememberScope.VIDEO -> remember(video) { it.copy(speed = value) }
        }
    }

    /** Speeds up while a finger is held down, without touching the remembered speed. */
    fun holdSpeed(speed: Float?) {
        exoPlayer?.playbackParameters = PlaybackParameters(speed ?: _state.value.playbackSpeed)
    }

    fun playNext(wrapAround: Boolean = false) {
        val s = _state.value
        val index = when {
            s.queueIndex < s.queue.lastIndex -> s.queueIndex + 1
            (wrapAround || s.loopMode == LoopMode.ALL) && s.queue.isNotEmpty() -> 0
            else -> return
        }
        // Looping a single finished video must start over rather than resume at its end.
        start(s.queue[index], index, startMs = if (s.queue.size == 1) 0L else null, mayAsk = false)
    }

    fun playPrevious() {
        val s = _state.value
        if ((exoPlayer?.currentPosition ?: 0L) > 4_000L || s.queueIndex <= 0) return seekTo(0L)
        start(s.queue[s.queueIndex - 1], s.queueIndex - 1, startMs = null, mayAsk = false)
    }

    fun playQueueItem(index: Int) {
        val video = _state.value.queue.getOrNull(index) ?: return
        start(video, index, startMs = null, mayAsk = false)
    }

    fun moveQueueItem(from: Int, to: Int) {
        _state.update { s ->
            if (from !in s.queue.indices || to !in s.queue.indices) return@update s
            val list = s.queue.toMutableList().apply { add(to, removeAt(from)) }
            s.copy(queue = list, queueIndex = list.indexOfFirst { it.uriString == s.currentVideo?.uriString })
        }
    }

    fun removeQueueItem(index: Int) {
        _state.update { s ->
            if (index == s.queueIndex || index !in s.queue.indices) return@update s
            val list = s.queue.toMutableList().apply { removeAt(index) }
            s.copy(queue = list, queueIndex = list.indexOfFirst { it.uriString == s.currentVideo?.uriString })
        }
    }

    /** Adds videos right after the current one, or at the end. Returns false when nothing is playing. */
    fun enqueue(videos: List<VideoItem>, next: Boolean): Boolean {
        if (_state.value.currentVideo == null) return false
        _state.update { s ->
            val fresh = videos.filter { it.uriString != s.currentVideo?.uriString }
            val rest = s.queue.filter { q -> fresh.none { it.uriString == q.uriString } }
            val at = if (next) rest.indexOfFirst { it.uriString == s.currentVideo?.uriString } + 1 else rest.size
            val list = rest.take(at) + fresh + rest.drop(at)
            s.copy(queue = list, queueIndex = list.indexOfFirst { it.uriString == s.currentVideo?.uriString })
        }
        unshuffledQueue = unshuffledQueue + videos.filter { it !in unshuffledQueue }
        return true
    }

    fun toggleShuffle() {
        _state.update { s ->
            val current = s.currentVideo ?: return@update s
            val list = if (s.isShuffled) unshuffledQueue else shuffled(s.queue, current)
            s.copy(
                queue = list,
                isShuffled = !s.isShuffled,
                queueIndex = list.indexOfFirst { it.uriString == current.uriString }.coerceAtLeast(0),
            )
        }
        val on = _state.value.isShuffled
        if (settings.rememberLoop) repository.updateSettings { it.copy(savedShuffle = on) }
    }

    private fun shuffled(list: List<VideoItem>, first: VideoItem) =
        listOf(first) + list.filter { it.uriString != first.uriString }.shuffled()

    fun setLoopMode(mode: LoopMode) {
        _state.update { it.copy(loopMode = mode) }
        if (settings.rememberLoop) repository.updateSettings { it.copy(savedLoopMode = mode) }
    }

    fun cycleLoopMode() = setLoopMode(LoopMode.entries[(_state.value.loopMode.ordinal + 1) % LoopMode.entries.size])

    // endregion
    // region Picture

    fun setAspectRatioMode(mode: AspectRatioMode) {
        _state.update { it.copy(aspectRatioMode = mode, zoom = 1f) }
        if (settings.rememberDisplay) remember { it.copy(aspect = mode, zoom = null) }
    }

    fun cycleAspectRatio() {
        val now = _state.value
        val own = if (now.videoWidth > 0 && now.videoHeight > 0) now.videoWidth.toFloat() / now.videoHeight else 0f
        // The video's own shape looks just like Fit, and a press that changes nothing seems broken.
        val choices = AspectRatioMode.entries.filter { it.name in settings.enabledAspects && (it.ratio == null || abs(it.ratio - own) > 0.02f) }
            .ifEmpty { listOf(AspectRatioMode.FIT) }
        setAspectRatioMode(choices[(choices.indexOf(now.aspectRatioMode) + 1) % choices.size])
    }

    fun setZoom(zoom: Float) = _state.update { it.copy(zoom = zoom.coerceIn(0.5f, 4f)) }

    fun saveZoom() {
        val zoom = _state.value.zoom
        if (settings.rememberDisplay) remember { it.copy(zoom = zoom.takeIf { z -> z != 1f }) }
    }

    fun toggleMirror() = _state.update { it.copy(isMirrored = !it.isMirrored) }
    fun rotatePicture() = _state.update { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
    fun setOrientationMode(mode: OrientationMode) = _state.update { it.copy(orientationMode = mode) }
    /** With [forKids] it takes more than a tap to undo. */
    fun setLocked(locked: Boolean, forKids: Boolean = false) = _state.update { it.copy(isLocked = locked, isKidsLocked = locked && forKids) }
    fun setAudioOnly(on: Boolean) {
        soundOnly = on
        _state.update { it.copy(isAudioOnly = on || it.currentVideo?.isAudio == true) }
    }
    fun toggleStats() = _state.update { it.copy(showStats = !it.showStats) }
    fun setPopup(on: Boolean) = _state.update { it.copy(isPopup = on) }
    fun updateFilterSettings(filter: VideoFilterSettings) = _state.update { it.copy(filterSettings = filter) }

    // endregion
    // region Tracks

    private fun trackKey(option: TrackOption) = "${option.language}|${option.label}|${option.trackIndex}|${option.groupIndex}"

    fun selectTrack(option: TrackOption, rememberIt: Boolean = true) {
        val player = exoPlayer ?: return
        val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(group.type, false)
            .clearOverridesOfType(group.type)
            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex)))
            .build()
        if (group.type == C.TRACK_TYPE_TEXT) {
            forgetSubtitleFile()
            _state.update { it.copy(subtitlesDisabled = false, externalSubtitleName = null) }
        }
        if (rememberIt && settings.rememberTracks) {
            when (group.type) {
                C.TRACK_TYPE_AUDIO -> remember { it.copy(audioTrack = trackKey(option)) }
                C.TRACK_TYPE_TEXT -> remember { it.copy(subtitleTrack = trackKey(option)) }
                else -> Unit
            }
        }
        refreshTrackInfo()
    }

    private fun restoreTracks() {
        refreshTrackInfo()
        if (externalAudio != null) {
            // Merged sources number their track groups, and the added file is source 1.
            val groups = exoPlayer?.currentTracks?.groups.orEmpty()
            _state.value.audioTracks.lastOrNull { groups.getOrNull(it.groupIndex)?.mediaTrackGroup?.id?.startsWith("1:") == true }
                ?.let { selectTrack(it, rememberIt = false) }
        }
        if (styledFile != null) selectStyledFile()
        val video = _state.value.currentVideo ?: return
        if (!settings.rememberTracks) return
        val record = repository.historyFor(video)[video.uriString] ?: return
        if (externalAudio == null) {
            _state.value.audioTracks.firstOrNull { trackKey(it) == record.audioTrack }?.let { selectTrack(it, rememberIt = false) }
        }
        // A file that is already open was chosen after this was remembered.
        if (externalCues.isNotEmpty()) return
        if (record.subtitleTrack == SUBTITLES_OFF) {
            disableSubtitles(rememberIt = false)
        } else {
            _state.value.subtitleTracks.firstOrNull { trackKey(it) == record.subtitleTrack }
                ?.let { selectTrack(it, rememberIt = false) }
        }
    }

    private fun selectStyledFile() {
        val player = exoPlayer ?: return
        val group = player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_TEXT && isStyledFile(it.getTrackFormat(0)) } ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(0)))
            .build()
    }

    /** Merged sources put their number in front of the name. */
    private fun isStyledFile(format: Format) = format.id?.endsWith(STYLED_ID) == true

    private fun forgetSubtitleFile() {
        sidecarJob?.cancel()
        externalCues = emptyList()
        externalFile = null
        _cues.value = emptyList()
    }

    fun disableSubtitles(rememberIt: Boolean = true) {
        exoPlayer?.setTextDisabled(true)
        forgetSubtitleFile()
        clearSecondSubtitles()
        _state.update { it.copy(subtitlesDisabled = true, externalSubtitleName = null) }
        if (rememberIt && settings.rememberTracks) remember { it.copy(subtitleTrack = SUBTITLES_OFF) }
        refreshTrackInfo()
    }

    private fun ExoPlayer.setTextDisabled(disabled: Boolean) {
        trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disabled).build()
    }

    /** [file] is where the [cues] came from. ASS files are then drawn with their own fonts, colors and movement. */
    fun setExternalSubtitles(name: String, cues: List<SubtitleCue>, file: Uri? = null) {
        val player = exoPlayer ?: return
        val video = _state.value.currentVideo ?: return
        externalCues = cues
        externalFile = file?.takeIf { name.substringAfterLast('.').lowercase() in STYLED_FILES }
        _cues.value = emptyList()
        _state.update { it.copy(externalSubtitleName = name, subtitlesDisabled = false) }
        player.setTextDisabled(drawsFileAsText)
        if (styledFile != null) {
            pendingTrackRestore = true
            prepare(player, video, player.currentPosition, player.playWhenReady)
        }
    }

    /** Lines that show at the top, for watching in two languages at once. */
    fun setSecondSubtitles(name: String, cues: List<SubtitleCue>) {
        secondCues = cues
        _state.update { it.copy(secondSubtitleName = name) }
    }

    fun clearSecondSubtitles() {
        secondCues = emptyList()
        _secondText.value = ""
        _state.update { it.copy(secondSubtitleName = null) }
    }

    fun setExternalAudio(name: String, uri: Uri) {
        val player = exoPlayer ?: return
        val video = _state.value.currentVideo ?: return
        externalAudio = uri
        pendingTrackRestore = true
        _state.update { it.copy(externalAudioName = name) }
        prepare(player, video, player.currentPosition, player.playWhenReady)
    }

    private fun readChapters(tracks: Tracks): List<ChapterMark> {
        val found = tracks.groups.flatMap { group ->
            (0 until group.length).flatMap { t ->
                val metadata = group.getTrackFormat(t).metadata
                (0 until (metadata?.length() ?: 0)).mapNotNull { metadata!!.get(it) as? Chapter }
            }
        }
        return found.filterNot { it.isHidden }
            .distinctBy { it.startTimeMs }
            .sortedBy { it.startTimeMs }
            .mapIndexed { i, c -> ChapterMark(c.startTimeMs, c.endTimeMs, c.title?.value?.ifBlank { null } ?: "Chapter ${i + 1}") }
    }

    // endregion
    // region Sound, loops, timers, bookmarks

    private fun highestBoost(s: AppSettings) = if (s.volumeBoostEnabled) s.maxBoostPercent else 100

    fun setBoostPercent(percent: Int) {
        val value = percent.coerceIn(100, highestBoost(settings))
        if (value == _state.value.boostLevelPercent) return
        _state.update { it.copy(boostLevelPercent = value) }
        applyAudioEffects(settings)
    }

    fun toggleMute() = setMuted(!_state.value.isMuted)

    fun setMuted(muted: Boolean) {
        exoPlayer?.volume = if (muted) 0f else 1f
        _state.update { it.copy(isMuted = muted) }
    }

    /** First press marks A, the second marks B and starts looping, the third clears both. */
    fun cycleAbRepeat() {
        val pos = exoPlayer?.currentPosition ?: return
        _state.update {
            when {
                it.abRepeatA == null -> it.copy(abRepeatA = pos)
                it.abRepeatB == null && pos > it.abRepeatA + 500L -> it.copy(abRepeatB = pos)
                it.abRepeatB == null -> it.copy(abRepeatA = pos)
                else -> it.copy(abRepeatA = null, abRepeatB = null)
            }
        }
    }

    fun setSleepTimerMinutes(minutes: Int?) = _state.update {
        it.copy(sleepTimerEndMs = minutes?.let { m -> System.currentTimeMillis() + m * 60_000L }, sleepAfterCurrent = false)
    }

    fun setSleepAfterCurrent(enabled: Boolean) = _state.update { it.copy(sleepAfterCurrent = enabled, sleepTimerEndMs = null) }

    fun addBookmark(label: String) {
        val pos = exoPlayer?.currentPosition ?: return
        remember { r -> r.copy(bookmarks = (r.bookmarks.filter { it.positionMs != pos } + Bookmark(pos, label)).sortedBy { it.positionMs }) }
    }

    fun removeBookmark(bookmark: Bookmark) = remember { it.copy(bookmarks = it.bookmarks - bookmark) }

    private fun remember(
        video: VideoItem? = _state.value.currentVideo,
        change: (VideoRecord) -> VideoRecord,
    ) {
        video ?: return
        repository.historyFor(video).update(video.uriString) { change(it.copy(title = video.title, folder = video.folderName)) }
    }

    fun saveProgress(extraWatchedMs: Long = 0L) {
        val video = _state.value.currentVideo ?: return
        val player = exoPlayer ?: return
        if (video.isStream || !settings.saveHistory || player.playbackState == Player.STATE_IDLE) return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = durationOf(player)
        val finished = player.playbackState == Player.STATE_ENDED || HistoryStore.isFinished(pos, dur)
        repository.historyFor(video).update(video.uriString) {
            it.copy(
                positionMs = if (finished || pos < 1_500L) 0L else pos,
                durationMs = dur,
                watched = finished || (it.watched && pos < 1_500L),
                watchedMs = it.watchedMs + extraWatchedMs,
                lastPlayedMs = System.currentTimeMillis(),
            )
        }
    }

    // endregion
    // region Media session

    private fun publishSession(video: VideoItem) {
        val player = exoPlayer ?: return
        if (repository.isPrivate(video) || (settings.exitBehavior == ExitBehavior.PAUSE && !_state.value.isAudioOnly)) {
            endSession()
        } else {
            startSession(player)
        }
    }

    private var sessionPlayer: SessionPlayer? = null

    private fun startSession(player: ExoPlayer) {
        val shared = sessionPlayer?.takeIf { it.source === player } ?: SessionPlayer(player, this).also { sessionPlayer = it }
        MediaSessionBridge.publish(shared)
        if (sessionLink == null) {
            // Connecting a controller starts the service; Media3 then posts and removes the notification itself.
            sessionLink = MediaController.Builder(
                appContext, SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java)),
            ).buildAsync()
        }
    }

    private fun endSession() {
        sessionLink?.let(MediaController::releaseFuture)
        sessionLink = null
        MediaSessionBridge.publish(null)
        _state.update { it.copy(isBackgroundAudio = false) }
    }

    /** Keeps sound going after the player screen closes. Returns false for private videos. */
    fun continueInBackground(): Boolean {
        val video = _state.value.currentVideo ?: return false
        val player = exoPlayer ?: return false
        if (repository.isPrivate(video)) return false
        startSession(player)
        _state.update { it.copy(isBackgroundAudio = true) }
        return true
    }

    fun returnToForeground() = _state.update { it.copy(isBackgroundAudio = false) }

    // endregion

    private fun refreshTrackInfo() {
        val player = exoPlayer ?: return
        val videoTracks = mutableListOf<TrackOption>()
        val audioTracks = mutableListOf<TrackOption>()
        val subTracks = mutableListOf<TrackOption>()
        var videoCodec = ""
        var audioCodec = ""
        var channels = 0
        var sampleRate = 0

        player.currentTracks.groups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val fmt = group.getTrackFormat(tIdx)
                val selected = group.isTrackSelected(tIdx)
                val lang = fmt.language?.uppercase().orEmpty()
                val label = fmt.label?.takeIf { it.isNotBlank() }
                    ?: lang.ifBlank { "Track ${tIdx + 1}" }
                val codecName = friendlyCodec(fmt.sampleMimeType, fmt.codecs)
                when (group.type) {
                    C.TRACK_TYPE_VIDEO -> {
                        val detail = buildString {
                            if (fmt.width > 0 && fmt.height > 0) append("${fmt.width}×${fmt.height}")
                            if (codecName.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(codecName)
                            }
                        }
                        if (selected) videoCodec = codecName
                        videoTracks.add(TrackOption("v-$gIdx-$tIdx", gIdx, tIdx, label, detail, lang, selected))
                    }
                    C.TRACK_TYPE_AUDIO -> {
                        val chLabel = when (fmt.channelCount) {
                            1 -> "Mono"
                            2 -> "Stereo"
                            6 -> "5.1"
                            8 -> "7.1"
                            else -> if (fmt.channelCount > 0) "${fmt.channelCount}ch" else ""
                        }
                        val detail = listOf(codecName, chLabel, if (fmt.sampleRate > 0) "${fmt.sampleRate / 1000} kHz" else "")
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                        if (selected) {
                            audioCodec = codecName
                            channels = fmt.channelCount
                            sampleRate = fmt.sampleRate
                        }
                        audioTracks.add(TrackOption("a-$gIdx-$tIdx", gIdx, tIdx, label, detail, lang, selected))
                    }
                    // The opened file is listed by its name instead.
                    C.TRACK_TYPE_TEXT -> if (!isStyledFile(fmt)) {
                        subTracks.add(
                            TrackOption("s-$gIdx-$tIdx", gIdx, tIdx, label, codecName.ifBlank { "Subtitle" }, lang, selected),
                        )
                    }
                }
            }
        }
        val textDisabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT) &&
            externalCues.isEmpty()

        _state.update {
            it.copy(
                hasVideo = videoTracks.isNotEmpty(),
                chapters = readChapters(player.currentTracks),
                videoTracks = videoTracks,
                audioTracks = audioTracks,
                subtitleTracks = subTracks,
                subtitlesDisabled = textDisabled,
                videoCodec = videoCodec,
                audioCodec = audioCodec,
                audioChannels = channels,
                audioSampleRate = sampleRate,
            )
        }
    }

    private fun friendlyCodec(mime: String?, codecs: String?): String {
        val m = mime?.lowercase().orEmpty()
        // FFmpeg's own formats come under the name of their decoder.
        if ("/x-ffmpeg-" in m) return OLD_FORMATS[m.substringAfter("/x-ffmpeg-")] ?: m.substringAfter("/x-ffmpeg-").uppercase()
        return when {
            m.contains("hevc") || m.contains("h265") -> "HEVC / H.265"
            m.contains("avc") || m.contains("h264") -> "AVC / H.264"
            m.contains("av01") || m.contains("av1") -> "AV1"
            m.contains("vp9") -> "VP9"
            m.contains("vp8") -> "VP8"
            m == "video/mp4v-es" -> "MPEG-4"
            m == "video/mpeg2" -> "MPEG-2"
            m == "video/mp43" -> "DivX 3"
            m == "video/mp42" -> "MPEG-4 v2"
            m == "video/3gpp" -> "H.263"
            m == "video/mpeg" -> "MPEG-1"
            m.contains("wmv") -> "WMV"
            m.contains("wma") -> "WMA"
            m == "audio/mpeg" -> "MP3"
            m.contains("mpeg-l") -> "MP2"
            m.contains("dolby-vision") -> "Dolby Vision"
            m.contains("true-hd") -> "Dolby TrueHD"
            m.contains("eac3") -> "Dolby E-AC-3"
            m.contains("ac3") -> "Dolby AC-3"
            m.contains("dts") -> "DTS"
            m.contains("aac") || m.contains("mp4a") -> "AAC"
            m.contains("opus") -> "Opus"
            m.contains("flac") -> "FLAC"
            m.contains("vorbis") -> "Vorbis"
            m.contains("subrip") -> "SRT"
            m.contains("webvtt") -> "WebVTT"
            m.contains("ssa") || m.contains("ass") -> "ASS/SSA"
            !codecs.isNullOrBlank() -> codecs.uppercase()
            else -> m.substringAfter('/').uppercase()
        }
    }

    private companion object {
        val OLD_FORMATS = mapOf(
            "mpeg4" to "MPEG-4 (Xvid, DivX)", "wmv3" to "WMV 9", "vc1" to "VC-1", "wmv1" to "WMV 7", "msmpeg4" to "DivX 3", "msmpeg4v2" to "MPEG-4 v2", "flv" to "Flash video",
            "rv10" to "RealVideo 1", "rv20" to "RealVideo G2", "rv30" to "RealVideo 8", "rv40" to "RealVideo 9", "svq1" to "Sorenson", "svq3" to "Sorenson 3",
            "theora" to "Theora", "mjpeg" to "Motion JPEG", "wmav1" to "WMA 1", "wmapro" to "WMA Pro", "wmalossless" to "WMA Lossless",
            "wmavoice" to "WMA Voice", "cook" to "RealAudio",
        )
        private val NEARBY = SeekParameters(1_000_000, 2_000_000)

        /** Everything that says a decoder would not start or gave up. */
        private val DECODER_ERRORS = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED..PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED

        const val SAVE_EVERY_MS = 5_000L
        private const val LONG_AUDIO_MS = 20 * 60_000L
        const val SUBTITLES_OFF = "off"
        const val STYLED_ID = "vx-styled-file"
        val STYLED_FILES = setOf("ass", "ssa")
        val AUDIO_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
    }
}

/**
 * How far from its target a skip may land to hit a keyframe. With no keyframe that close, the player goes to the
 * early edge of this range, so that edge is kept near the target.
 */
@OptIn(UnstableApi::class)
internal fun skipParameters(deltaMs: Long, hurried: Boolean = false): SeekParameters {
    val stepUs = abs(deltaMs) * 1000
    if (hurried) return if (deltaMs >= 0) SeekParameters(stepUs / 2, stepUs) else SeekParameters(stepUs, stepUs / 2)
    return if (deltaMs >= 0) SeekParameters(stepUs * 15 / 100, stepUs * 60 / 100) else SeekParameters(stepUs * 20 / 100, stepUs * 50 / 100)
}

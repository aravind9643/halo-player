package io.aravind9643.vxplayer.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class PlaybackUiState(
    val currentVideo: VideoItem? = null,
    val queue: List<VideoItem> = emptyList(),
    val queueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val loopMode: LoopMode = LoopMode.OFF,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val orientationMode: OrientationMode = OrientationMode.AUTO,
    val isLocked: Boolean = false,
    val isKidsLocked: Boolean = false,
    val isBackgroundAudio: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoCodec: String = "",
    val audioCodec: String = "",
    val audioChannels: Int = 0,
    val audioSampleRate: Int = 0,
    val videoTracks: List<TrackOption> = emptyList(),
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesDisabled: Boolean = false,
    val externalSubtitleName: String? = null,
    val secondSubtitleName: String? = null,
    /** Addresses of the subtitle files that lie next to the video. */
    val subtitleFiles: List<String> = emptyList(),
    val abRepeatA: Long? = null,
    val abRepeatB: Long? = null,
    val sleepTimerEndMs: Long? = null,
    val sleepAfterCurrent: Boolean = false,
    val filterSettings: VideoFilterSettings = VideoFilterSettings(),
    val errorMessage: String? = null,
    /** Says which part of the file cannot be played, while the rest does. */
    val formatNotice: String? = null,
    val boostLevelPercent: Int = 100,
    val isMuted: Boolean = false,
    val isShuffled: Boolean = false,
    val isAudioOnly: Boolean = false,
    val isMirrored: Boolean = false,
    val rotationDegrees: Int = 0,
    val isPopup: Boolean = false,
    val zoom: Float = 1f,
    val hasVideo: Boolean = true,
    val externalAudioName: String? = null,
    val chapters: List<ChapterMark> = emptyList(),
    val resumePromptMs: Long? = null,
    val stats: PlaybackStats = PlaybackStats(),
    val showStats: Boolean = false,
)

@Immutable
data class PlaybackStats(
    val videoDecoder: String = "",
    val audioDecoder: String = "",
    val videoFormat: String = "",
    val audioFormat: String = "",
    val frameRate: Float = 0f,
    val videoBitrate: Int = 0,
    val droppedFrames: Int = 0,
    val color: String = "",
)

/** Turns an amplitude percentage (100 = unchanged) into decibels. */
fun boostPercentToDb(percent: Int): Float =
    if (percent <= 100) 0f else (20.0 * kotlin.math.log10(percent / 100.0)).toFloat()

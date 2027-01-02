package io.aravind9643.vxplayer.data.model

import androidx.compose.runtime.Immutable
import java.util.Locale
import io.aravind9643.vxplayer.data.local.VideoLibraryScanner

@Immutable
data class VideoItem(
    val id: Long,
    val title: String,
    val displayName: String,
    val uriString: String,
    val folderPath: String,
    val folderName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val dateAddedSec: Long,
    val dateModifiedSec: Long,
    val isStream: Boolean = false,
    // Songs only.
    val album: String = "",
    val albumId: Long = 0L,
    val trackNumber: Int = 0,
    val musicFolder: String = "",
) {
    val isAudio: Boolean get() = mimeType.startsWith("audio/")

    /** Songs keep their artist where videos keep their folder. */
    val artist: String get() = folderName
    val isPrivate: Boolean get() = folderPath == VAULT_FOLDER
    val extension: String get() = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)

    val resolutionBadge: String
        get() = when {
            maxOf(width, height) >= 3840 -> "4K"
            maxOf(width, height) >= 2560 -> "2K"
            maxOf(width, height) >= 1920 -> "1080p"
            maxOf(width, height) >= 1280 -> "720p"
            width > 0 && height > 0 -> "${minOf(width, height)}p"
            isStream -> "STREAM"
            else -> ""
        }

    companion object {
        const val VAULT_FOLDER = "::vault"
    }
}

@Immutable
data class VideoFolder(
    val path: String,
    val name: String,
    val videos: List<VideoItem>,
    val totalDurationMs: Long,
    val totalSizeBytes: Long,
) {
    val count: Int get() = videos.size
    val newestSec: Long get() = videos.maxOfOrNull { it.dateAddedSec } ?: 0L
}

@Immutable
data class VideoPlaylist(
    val id: String,
    val name: String,
    val videoUris: List<String>,
    val createdAtMs: Long,
) {
    companion object {
        const val WATCH_LATER = "watch-later"

        // Filled automatically from the library; never stored.
        const val FAVORITES = "auto:favorites"
        const val MOST_PLAYED = "auto:most-played"
        const val RECENT = "auto:recent"

        val AUTOMATIC = listOf(
            VideoPlaylist(FAVORITES, "Favorites", emptyList(), 0L),
            VideoPlaylist(MOST_PLAYED, "Most played", emptyList(), 0L),
            VideoPlaylist(RECENT, "Recently added", emptyList(), 0L),
        )
    }
}

@Immutable
data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

@Immutable
data class TrackOption(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val detail: String,
    val language: String,
    val isSelected: Boolean,
)

@Immutable
data class Bookmark(val positionMs: Long, val label: String)

@Immutable
data class ChapterMark(val startMs: Long, val endMs: Long, val title: String)

/** Everything VX Player remembers about one video. */
@Immutable
data class VideoRecord(
    val uri: String,
    val title: String = "",
    val folder: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lastPlayedMs: Long = 0L,
    val playCount: Int = 0,
    val watchedMs: Long = 0L,
    val watched: Boolean = false,
    val isStream: Boolean = false,
    val speed: Float? = null,
    val aspect: AspectRatioMode? = null,
    val zoom: Float? = null,
    val audioTrack: String? = null,
    val subtitleTrack: String? = null,
    val bookmarks: List<Bookmark> = emptyList(),
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    /** Songs from the device keep out of the video history and statistics. */
    val isSong: Boolean get() = (uri.startsWith("content://media/") && "/audio/" in uri) ||
        (uri.startsWith("halonet:") && VideoLibraryScanner.isSoundFile(uri))
    val inProgress: Boolean get() = positionMs > 0L && !watched
}

@Immutable
data class SavedStream(val url: String, val title: String, val favorite: Boolean = false)

package io.aravind9643.vxplayer.app

import android.content.IntentSender
import android.net.Uri
import io.aravind9643.vxplayer.data.local.BinnedFile
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.LibraryTab
import io.aravind9643.vxplayer.data.model.QuickFilter
import io.aravind9643.vxplayer.data.model.VideoFolder
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.data.model.VideoPlaylist
import io.aravind9643.vxplayer.data.model.VideoRecord
import io.aravind9643.vxplayer.data.remote.network.NetworkEntry
import io.aravind9643.vxplayer.data.remote.network.NetworkServer

/** Full-screen pages that sit on top of the tabs. */
enum class Page { SETTINGS, HISTORY, VAULT, MEDIA_MANAGER, STREAMS, STATISTICS, BIN, NETWORK }

/** An open folder on a server. [trail] holds the path and name of each folder on the way to it. */
data class NetworkPlace(
    val server: NetworkServer, val trail: List<Pair<String, String>>, val entries: List<NetworkEntry> = emptyList(),
    val loading: Boolean = true, val error: String? = null,
)

/** Things only the activity can do. */
sealed interface UiEvent {
    data class AskConsent(val sender: IntentSender) : UiEvent
    data object AskWritePermission : UiEvent
    data class Share(val uris: List<Uri>, val mimeType: String) : UiEvent
}

data class MainUiState(
    val settings: AppSettings = AppSettings(),
    val activeTab: LibraryTab = LibraryTab.VIDEOS,
    val page: Page? = null,
    val selectedFolderPath: String? = null,
    val selectedPlaylistId: String? = null,
    val showPlayer: Boolean = false,
    /** The tour, shown the first time and again from Settings. */
    val showIntro: Boolean = false,
    val isScanning: Boolean = false,
    val hasStoragePermission: Boolean = false,
    val searchQuery: String = "",
    val quickFilter: QuickFilter = QuickFilter.ALL,
    val selection: Set<String> = emptySet(),
    val allVideos: List<VideoItem> = emptyList(),
    /** Every video the library may show, before search. */
    val libraryVideos: List<VideoItem> = emptyList(),
    val visibleVideos: List<VideoItem> = emptyList(),
    val folders: List<VideoFolder> = emptyList(),
    val music: List<VideoItem> = emptyList(),
    /** False until the first look for songs has finished. */
    val musicLoaded: Boolean = false,
    val records: Map<String, VideoRecord> = emptyMap(),
    val lastPlayed: VideoItem? = null,
    val favorites: Set<String> = emptySet(),
    val playlists: List<VideoPlaylist> = emptyList(),
    val vaultVideos: List<VideoItem> = emptyList(),
    val bin: List<BinnedFile> = emptyList(),
    val network: NetworkPlace? = null,
    val searchingNetwork: Boolean = false,
    /** Null until someone has looked. */
    val foundComputers: List<NetworkServer>? = null,
    val hasVaultPin: Boolean = false,
    val hasRecoveryCode: Boolean = false,
    val isVaultUnlocked: Boolean = false,
    val isBiometricEnabled: Boolean = false,
    /** A new recovery code, shown until the user says they saved it. */
    val recoveryCode: String? = null,
    val busyMessage: String? = null,
    val statusMessage: String? = null,
) {
    val selectedFolder: VideoFolder? get() = folders.firstOrNull { it.path == selectedFolderPath }
    val history: List<VideoRecord>
        get() = records.values.filter { it.lastPlayedMs > 1L && it.playCount > 0 && !it.isSong }.sortedByDescending { it.lastPlayedMs }

    fun videoFor(uri: String): VideoItem? =
        allVideos.firstOrNull { it.uriString == uri } ?: music.firstOrNull { it.uriString == uri }

    fun videosOf(playlist: VideoPlaylist): List<VideoItem> {
        val byUri = libraryVideos.associateBy { it.uriString }
        return when (playlist.id) {
            VideoPlaylist.FAVORITES -> libraryVideos.filter { it.uriString in favorites }
            VideoPlaylist.MOST_PLAYED -> records.values.filter { it.playCount > 1 }
                .sortedByDescending { it.playCount }.mapNotNull { byUri[it.uri] }.take(50)
            VideoPlaylist.RECENT -> libraryVideos.sortedByDescending { it.dateAddedSec }.take(50)
            else -> {
                val songs = music.associateBy { it.uriString }
                playlist.videoUris.mapNotNull { byUri[it] ?: songs[it] }
            }
        }
    }
}

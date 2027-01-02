package io.aravind9643.vxplayer.data.repository

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import io.aravind9643.vxplayer.data.local.HistoryStore
import io.aravind9643.vxplayer.data.local.VaultSecurity
import io.aravind9643.vxplayer.data.local.VaultStorage
import io.aravind9643.vxplayer.data.local.VideoLibraryScanner
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.data.prefs.AppPreferences
import io.aravind9643.vxplayer.data.remote.network.NetworkServers

/** App-wide storage shared by the screens and the player, so playback can outlive the activity. */
class AppRepository(context: Context) {
    val prefs = AppPreferences(context)
    val servers by lazy { NetworkServers(context.applicationContext) }
    val vaultSecurity = VaultSecurity(context)
    val vaultStorage = VaultStorage(context, vaultSecurity)
    val history = HistoryStore(File(context.filesDir, "history.json"))

    /** Kept inside the vault folder so private titles never reach the normal history or a backup. */
    private val vaultHistory = HistoryStore(File(context.filesDir, "${VaultStorage.FOLDER_NAME}/.history.json"))

    private val _settings = MutableStateFlow(prefs.loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        if (next == _settings.value) return
        _settings.value = next
        prefs.saveSettings(next)
    }

    fun reloadSettings() {
        _settings.value = prefs.loadSettings()
    }

    /** Subtitle files that lie next to the video, on this phone or on the server it comes from. */
    suspend fun sidecarsOf(context: Context, video: VideoItem): List<Uri> {
        val uri = Uri.parse(video.uriString)
        if (uri.scheme != NetworkServers.SCHEME) return VideoLibraryScanner.findSidecarSubtitles(context, video).map(Uri::fromFile)
        return withContext(Dispatchers.IO) {
            runCatching {
                val server = servers.all.value.first { it.id == uri.authority }
                servers.files(server).list(NetworkServers.pathOf(uri).substringBeforeLast('/', ""))
                    .filter { !it.isFolder && VideoLibraryScanner.isSidecarOf(it.name, video.displayName) }.sortedBy { it.name.length }.map { NetworkServers.uriFor(server, it) }
            }.getOrDefault(emptyList())
        }
    }

    fun isPrivate(video: VideoItem): Boolean = video.isPrivate

    fun historyFor(video: VideoItem): HistoryStore = if (isPrivate(video)) vaultHistory else history

    fun forgetPrivate(uris: Collection<String>) = vaultHistory.forget(uris)

    fun flush() {
        history.flush()
        if (vaultHistory.records.value.isNotEmpty()) vaultHistory.flush()
    }
}

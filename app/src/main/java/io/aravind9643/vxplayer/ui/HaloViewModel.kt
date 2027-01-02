package io.aravind9643.vxplayer.ui

import android.content.pm.PackageManager
import android.Manifest
import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.aravind9643.vxplayer.HaloApplication
import io.aravind9643.vxplayer.data.AppIconSwitcher
import io.aravind9643.vxplayer.data.AudioSaver
import io.aravind9643.vxplayer.data.BinnedFile
import io.aravind9643.vxplayer.data.HomeShortcuts
import io.aravind9643.vxplayer.data.RecycleBin
import io.aravind9643.vxplayer.data.FileOpResult
import io.aravind9643.vxplayer.data.HistoryStore
import io.aravind9643.vxplayer.data.MediaFileOps
import io.aravind9643.vxplayer.data.OnlineSubtitle
import io.aravind9643.vxplayer.data.OpenSubtitlesClient
import io.aravind9643.vxplayer.data.UnlockResult
import io.aravind9643.vxplayer.data.VideoLibraryScanner
import io.aravind9643.vxplayer.data.VideoThumbnailCache
import io.aravind9643.vxplayer.data.network.ComputerFinder
import io.aravind9643.vxplayer.data.network.NetworkEntry
import io.aravind9643.vxplayer.data.network.NetworkServer
import io.aravind9643.vxplayer.data.network.NetworkServers
import io.aravind9643.vxplayer.data.network.explainNetworkError
import io.aravind9643.vxplayer.model.AppIcon
import io.aravind9643.vxplayer.model.AppSettings
import io.aravind9643.vxplayer.model.EqualizerPreset
import io.aravind9643.vxplayer.model.ExitBehavior
import io.aravind9643.vxplayer.model.LibraryTab
import io.aravind9643.vxplayer.model.QuickFilter
import io.aravind9643.vxplayer.model.SavedStream
import io.aravind9643.vxplayer.model.SwipeAction
import io.aravind9643.vxplayer.model.VideoFolder
import io.aravind9643.vxplayer.model.VideoItem
import io.aravind9643.vxplayer.model.VideoPlaylist
import io.aravind9643.vxplayer.model.VideoRecord
import io.aravind9643.vxplayer.player.SubtitleParser
import io.aravind9643.vxplayer.tv.TvDevice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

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

data class HaloUiState(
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

class HaloViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as HaloApplication
    private val repository = app.repository
    private val prefs = repository.prefs
    private val vault = repository.vaultSecurity
    private val vaultStorage = repository.vaultStorage
    val player = app.player
    val updater = app.updater
    val lock = app.lock
    val servers = repository.servers
    val tv = app.tv
    val subtitles = OpenSubtitlesClient(application)

    private val eventChannel = Channel<UiEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()
    private var onConsent: ((Boolean) -> Unit)? = null

    private val _uiState = MutableStateFlow(
        recompute(
            HaloUiState(
                settings = repository.settings.value,
                activeTab = repository.settings.value.run { startTab.takeIf { it in visibleTabs } ?: LibraryTab.VIDEOS },
                favorites = prefs.loadFavorites(),
                playlists = prefs.loadPlaylists(),
                records = repository.history.records.value,
                hasVaultPin = vault.hasPin(),
                hasRecoveryCode = vault.hasRecoveryCode(),
                isBiometricEnabled = vault.isBiometricEnabled(),
                showIntro = app.intro.shouldShow,
            ),
        ),
    )
    val uiState: StateFlow<HaloUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.settings.collect { s -> _uiState.update { recompute(it.copy(settings = s)) } }
        }
        viewModelScope.launch {
            repository.history.records.collect { r -> _uiState.update { recompute(it.copy(records = r)) } }
        }
        viewModelScope.launch(Dispatchers.IO) { HomeShortcuts.publish(app, repository.settings.value.appIcon) }
        viewModelScope.launch {
            tv.message.collect { text ->
                text ?: return@collect
                postStatus(text)
                tv.message.value = null
            }
        }
        if (repository.settings.value.checkForUpdates) viewModelScope.launch { updater.check() }
    }

    fun finishIntro() {
        app.intro.markSeen()
        _uiState.update { it.copy(showIntro = false) }
    }

    fun replayIntro() = _uiState.update { it.copy(showIntro = true, page = null) }

    fun edit(transform: (AppSettings) -> AppSettings) {
        val before = repository.settings.value
        repository.updateSettings(transform)
        val after = repository.settings.value
        if (before.scanHiddenFolders != after.scanHiddenFolders) scanLibrary()
    }

    // region Library

    fun setHasStoragePermission(granted: Boolean) {
        val was = _uiState.value.hasStoragePermission
        _uiState.update { it.copy(hasStoragePermission = granted) }
        if (granted && !was) scanLibrary()
    }

    private fun mayReadMusic() = app.checkSelfPermission(
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE,
    ) == PackageManager.PERMISSION_GRANTED

    fun scanLibrary() {
        // Playlists can hold songs, so they are needed before the Music tab is opened.
        if (mayReadMusic()) scanMusic()
        if (!_uiState.value.hasStoragePermission) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true) }
            val listed = VideoLibraryScanner.scanDeviceVideos(app)
            val hidden = if (_uiState.value.settings.scanHiddenFolders) VideoLibraryScanner.scanHiddenVideos() else emptyList()
            _uiState.update { recompute(it.copy(allVideos = listed + hidden, isScanning = false)) }
            afterScan?.invoke()
            afterScan = null
        }
    }

    /** Waits for the library when the app was only just started from a shortcut. */
    private var afterScan: (() -> Unit)? = null

    fun scanMusic() {
        viewModelScope.launch {
            val music = VideoLibraryScanner.scanDeviceAudio(app)
            _uiState.update { it.copy(music = music, musicLoaded = true) }
        }
    }

    private fun recompute(state: HaloUiState): HaloUiState {
        val s = state.settings
        val library = state.allVideos.filter {
            it.folderPath !in s.hiddenFolders && it.extension !in s.hiddenExtensions &&
                (s.minDurationSec == 0 || it.durationMs == 0L || it.durationMs >= s.minDurationSec * 1000L)
        }
        val query = state.searchQuery.trim()
        fun matches(v: VideoItem) = query.isEmpty() || v.title.contains(query, true) ||
            v.folderName.contains(query, true) || v.displayName.contains(query, true)

        val visible = VideoLibraryScanner.sortVideos(
            library.filter { matches(it) && passes(state.quickFilter, it, state) }, s.sortOrder,
        ).sortedByDescending { it.uriString in s.pinnedVideos }
        val folders = VideoLibraryScanner.sortFolders(VideoLibraryScanner.groupIntoFolders(library), s.folderSort)
            .map { it.copy(videos = VideoLibraryScanner.sortVideos(it.videos, s.sortOrder)) }
            .sortedByDescending { it.path in s.pinnedFolders }
        val lastUri = prefs.loadLastPlayedUri()
        return state.copy(
            libraryVideos = library,
            visibleVideos = visible,
            folders = folders,
            vaultVideos = if (state.isVaultUnlocked) VideoLibraryScanner.sortVideos(vaultStorage.videos(), s.sortOrder) else emptyList(),
            lastPlayed = library.firstOrNull { it.uriString == lastUri },
            activeTab = state.activeTab.takeIf { it in s.visibleTabs } ?: LibraryTab.VIDEOS,
        )
    }

    private fun passes(filter: QuickFilter, v: VideoItem, state: HaloUiState): Boolean {
        val record = state.records[v.uriString]
        return when (filter) {
            QuickFilter.ALL -> true
            QuickFilter.UNWATCHED -> record == null || (!record.watched && record.positionMs == 0L)
            QuickFilter.IN_PROGRESS -> record?.inProgress == true
            QuickFilter.WATCHED -> record?.watched == true
            QuickFilter.FAVORITES -> v.uriString in state.favorites
            QuickFilter.UHD -> maxOf(v.width, v.height) >= 3840
            QuickFilter.SHORT -> v.durationMs in 1..300_000L
            QuickFilter.LONG -> v.durationMs >= 3_600_000L
        }
    }

    fun setActiveTab(tab: LibraryTab) {
        _uiState.update { recompute(it.copy(activeTab = tab, selectedFolderPath = null, selectedPlaylistId = null, selection = emptySet(), searchQuery = "")) }
    }

    fun openFolder(path: String?) = _uiState.update { it.copy(selectedFolderPath = path, selection = emptySet()) }
    fun openPlaylist(id: String?) = _uiState.update { it.copy(selectedPlaylistId = id, selection = emptySet()) }
    fun openPage(page: Page?) {
        // Leaving the vault locks it, so coming back always asks again.
        if (_uiState.value.page == Page.VAULT && page != Page.VAULT) lockVault()
        _uiState.update { it.copy(page = page, selection = emptySet()) }
        if (page == Page.BIN) loadBin()
    }

    fun search(query: String) = _uiState.update { recompute(it.copy(searchQuery = query)) }
    fun setQuickFilter(filter: QuickFilter) = _uiState.update { recompute(it.copy(quickFilter = filter)) }

    fun toggleSelected(video: VideoItem) = _uiState.update {
        it.copy(selection = if (video.uriString in it.selection) it.selection - video.uriString else it.selection + video.uriString)
    }

    fun select(videos: Collection<VideoItem>) = _uiState.update { it.copy(selection = videos.map { v -> v.uriString }.toSet()) }
    fun clearSelection() = _uiState.update { it.copy(selection = emptySet()) }

    // endregion
    // region Playing

    fun play(video: VideoItem, queue: List<VideoItem>, fromStart: Boolean = false, audioOnly: Boolean = false, shuffle: Boolean? = null) {
        app.popup.hide()
        _uiState.update { it.copy(showPlayer = true) }
        player.open(video, queue, startMs = if (fromStart) 0L else null, audioOnly = audioOnly, shuffle = shuffle)
    }

    fun shuffleAll(videos: List<VideoItem>) {
        // The player does the shuffling, so its shuffle button shows it and can undo it.
        videos.randomOrNull()?.let { play(it, videos, fromStart = true, shuffle = true) }
    }

    fun enqueue(videos: List<VideoItem>, next: Boolean) {
        val added = player.enqueue(videos, next)
        if (added) postStatus(if (next) "Playing next" else "Added to queue") else videos.firstOrNull()?.let { play(it, videos) }
    }

    fun playRecord(record: VideoRecord) {
        val item = _uiState.value.videoFor(record.uri)
            ?: externalItem(record.uri, record.title.ifBlank { "Video" }, record.isStream, "video/*")
        play(item, listOf(item))
    }

    private fun resumeLast() {
        if (player.state.value.currentVideo != null) return reopenPlayer()
        val resume = {
            val state = _uiState.value
            val uri = prefs.loadLastPlayedUri()
            val video = state.lastPlayed ?: state.allVideos.firstOrNull { it.uriString == uri }
            when {
                video != null -> play(video, state.folders.firstOrNull { it.path == video.folderPath }?.videos ?: listOf(video))
                else -> uri?.let { repository.history[it] }?.let(::playRecord) ?: postStatus("No video to resume yet")
            }
        }
        if (_uiState.value.allVideos.isEmpty()) afterScan = resume else resume()
    }

    fun pinFolder(folder: VideoFolder) {
        if (!HomeShortcuts.pinFolder(app, repository.settings.value.appIcon, folder.path, folder.name)) postStatus("This launcher does not take shortcuts")
    }

    fun playStream(rawUrl: String, title: String = "") {
        val url = rawUrl.trim()
        val scheme = Uri.parse(url).scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return postStatus("Enter an address that starts with http or https")
        val name = title.ifBlank { Uri.parse(url).lastPathSegment?.ifBlank { null } ?: "Network stream" }
        edit { s ->
            val old = s.streams.firstOrNull { it.url == url }
            val entry = SavedStream(url, title.ifBlank { old?.title ?: name }, old?.favorite == true)
            val rest = s.streams.filterNot { it.url == url }
            s.copy(streams = (listOf(entry) + rest).let { all -> all.filter { it.favorite } + all.filterNot { it.favorite }.take(20) })
        }
        val item = externalItem(url, name, isStream = true, mimeType = "video/*")
        play(item, listOf(item), fromStart = true)
    }

    // endregion
    // region Home network

    fun openServer(server: NetworkServer) = showNetworkFolder(NetworkPlace(server, listOf(server.path.trim('/') to server.title)))

    fun openNetworkFolder(folder: NetworkEntry) {
        val place = _uiState.value.network ?: return
        showNetworkFolder(place.copy(trail = place.trail + (folder.path to folder.name)))
    }

    fun reloadNetworkFolder() {
        _uiState.value.network?.let(::showNetworkFolder)
    }

    fun leaveNetworkFolder() {
        val place = _uiState.value.network ?: return
        if (place.trail.size > 1) return showNetworkFolder(place.copy(trail = place.trail.dropLast(1)))
        networkJob?.cancel()
        _uiState.update { it.copy(network = null) }
    }

    private var networkJob: Job? = null

    private fun showNetworkFolder(place: NetworkPlace) {
        networkJob?.cancel()
        _uiState.update { it.copy(network = place.copy(entries = emptyList(), loading = true, error = null)) }
        networkJob = viewModelScope.launch {
            val listed = caught { withContext(Dispatchers.IO) { servers.files(place.server).list(place.trail.last().first) } }
            val shown = place.copy(
                entries = listed.getOrDefault(emptyList()).filter { it.isFolder || VideoLibraryScanner.isVideoFile(it.name) || VideoLibraryScanner.isSoundFile(it.name) }
                    .sortedWith(compareByDescending<NetworkEntry> { it.isFolder }.thenBy { it.name.lowercase() }),
                loading = false, error = listed.exceptionOrNull()?.let(::explainNetworkError),
            )
            _uiState.update { it.copy(network = shown) }
        }
    }

    fun playNetworkFile(file: NetworkEntry) {
        val place = _uiState.value.network ?: return
        val sound = VideoLibraryScanner.isSoundFile(file.name)
        val queue = place.entries.filter { !it.isFolder && VideoLibraryScanner.isSoundFile(it.name) == sound }.map {
            val uri = NetworkServers.uriFor(place.server, it).toString()
            externalItem(uri, it.name, isStream = false, mimeType = if (sound) "audio/*" else "video/*")
                .copy(folderPath = "::network", folderName = place.trail.last().second, sizeBytes = it.sizeBytes, dateAddedSec = it.modifiedSec, dateModifiedSec = it.modifiedSec)
        }
        val uri = NetworkServers.uriFor(place.server, file).toString()
        play(queue.first { it.uriString == uri }, queue)
    }

    fun saveServer(server: NetworkServer) {
        servers.save(server)
        openServer(server)
    }

    fun findComputers() = viewModelScope.launch {
        _uiState.update { it.copy(searchingNetwork = true) }
        val found = ComputerFinder.find()
        _uiState.update { it.copy(searchingNetwork = false, foundComputers = found) }
    }

    // endregion
    // region Opening from outside

    fun handleIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            HomeShortcuts.RESUME -> return resumeLast()
            HomeShortcuts.OPEN_FOLDER -> {
                if (_uiState.value.showPlayer) minimizePlayer()
                openPage(null)
                setActiveTab(LibraryTab.FOLDERS)
                return openFolder(intent.getStringExtra(HomeShortcuts.EXTRA_PATH))
            }
        }
        val shared = intent.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT)
        if (shared != null) {
            Regex("""https?://\S+""").find(shared)?.let { playStream(it.value) }
            return
        }
        val data = intent.data?.takeIf { intent.action == Intent.ACTION_VIEW } ?: return
        openExternal(data, intent.type)
    }

    fun openExternal(uri: Uri, mimeType: String? = null) {
        val isStream = uri.scheme?.lowercase() in setOf("http", "https", "rtsp")
        val name = resolveDisplayName(uri) ?: "Video"
        val type = mimeType ?: runCatching { app.contentResolver.getType(uri) }.getOrNull() ?: "video/*"
        val item = externalItem(uri.toString(), name, isStream, type)
        play(item, listOf(item))
    }

    private fun externalItem(uri: String, name: String, isStream: Boolean, mimeType: String) = VideoItem(
        id = uri.hashCode().toLong(),
        title = name.substringBeforeLast('.').ifBlank { name },
        displayName = name,
        uriString = uri,
        folderPath = if (isStream) "::stream" else "::external",
        folderName = if (isStream) "Network stream" else "Opened file",
        durationMs = 0L, sizeBytes = 0L, width = 0, height = 0,
        mimeType = mimeType,
        dateAddedSec = 0L, dateModifiedSec = 0L,
        isStream = isStream,
    )

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        if (uri.scheme == "content") {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        } else {
            uri.lastPathSegment
        }
    }.getOrNull()

    /** Vault videos keep their records apart, so the player asks for the right set. */
    fun recordsFor(video: VideoItem): StateFlow<Map<String, VideoRecord>> = repository.historyFor(video).records

    fun playOnTv(device: TvDevice) {
        if (player.state.value.currentVideo?.isPrivate == true) return postStatus("Vault videos only play on this phone")
        tv.start(device, player.fileLines)
    }

    fun closePlayer() {
        tv.stop()
        player.close()
        _uiState.update { it.copy(showPlayer = false) }
    }

    /** Leaves the full-screen player with the music still going. */
    fun minimizePlayer() {
        if (player.continueInBackground()) _uiState.update { it.copy(showPlayer = false) } else closePlayer()
    }

    fun playInBackground() {
        if (player.continueInBackground()) _uiState.update { it.copy(showPlayer = false) }
        else postStatus("Vault videos do not play in the background")
    }

    fun showPopup() {
        if (app.popup.show()) _uiState.update { it.copy(showPlayer = false) }
        else postStatus("The popup player is not available for this video")
    }

    fun canShowPopup() = app.popup.canShow()

    fun reopenPlayer() {
        if (player.state.value.currentVideo == null) return
        app.popup.hide()
        player.returnToForeground()
        _uiState.update { it.copy(showPlayer = true) }
    }

    /** The app left the screen without picture-in-picture taking over. */
    fun onAppHidden() {
        player.saveProgress()
        repository.flush()
        val state = player.state.value
        if (state.currentVideo == null || state.isBackgroundAudio || state.isPopup) {
            lockVault()
            return
        }
        val keep = state.isAudioOnly || repository.settings.value.exitBehavior == ExitBehavior.BACKGROUND
        if (!keep || !player.continueInBackground()) player.pause()
        if (!_uiState.value.showPlayer) lockVault()
    }

    fun onAppShown() {
        if (_uiState.value.showPlayer) player.returnToForeground()
    }

    fun loadExternalSubtitle(uri: Uri) = viewModelScope.launch {
        val name = resolveDisplayName(uri) ?: "Subtitles"
        val cues = SubtitleParser.parseFromUri(app, uri)
        if (cues.isEmpty()) {
            postStatus("No subtitles found in $name")
        } else {
            player.setExternalSubtitles(name, cues, uri)
        }
    }

    fun loadSecondSubtitle(uri: Uri) = viewModelScope.launch {
        val name = resolveDisplayName(uri) ?: "Subtitles"
        val cues = SubtitleParser.parseFromUri(app, uri)
        if (cues.isEmpty()) postStatus("No subtitles found in $name") else player.setSecondSubtitles(name, cues)
    }

    fun loadExternalAudio(uri: Uri) = player.setExternalAudio(resolveDisplayName(uri) ?: "Audio file", uri)

    suspend fun searchSubtitles(query: String, language: String): Result<List<OnlineSubtitle>> =
        caught { subtitles.search(query, language, player.state.value.currentVideo) }

    suspend fun downloadSubtitle(subtitle: OnlineSubtitle): Result<Unit> = caught {
        val file = Uri.fromFile(subtitles.download(subtitle))
        val cues = SubtitleParser.parseFromUri(app, file)
        if (cues.isEmpty()) throw IOException("The downloaded file has no subtitles")
        player.setExternalSubtitles(subtitle.name, cues, file)
    }

    suspend fun signInToSubtitles(user: String, password: String): Result<Unit> = caught { subtitles.signIn(user, password) }

    private suspend fun <T> caught(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun saveScreenshot(bitmap: Bitmap?) {
        val current = player.state.value.currentVideo ?: return
        if (current.isPrivate) return postStatus("Screenshots are off for vault videos")
        if (bitmap == null) return postStatus("Could not take a screenshot")
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "VX_${System.currentTimeMillis()}.png")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/VX Player")
                    }
                    val uri = app.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
                    app.contentResolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }.getOrDefault(false)
            }
            if (!saved && Build.VERSION.SDK_INT < 29) eventChannel.send(UiEvent.AskWritePermission)
            postStatus(if (saved) "Screenshot saved to Pictures" else "Could not save the screenshot")
        }
    }

    /** Puts the sound of a video into the Music folder. [track] counts its sound tracks. */
    fun saveSound(video: VideoItem, track: Int = 0) {
        if (video.isPrivate) return postStatus("The sound of vault videos stays in the vault")
        if (video.isStream || !VideoThumbnailCache.isLocal(video.uriString)) return postStatus("The sound can only be saved from videos on this device")
        postStatus("Saving the sound")
        viewModelScope.launch {
            caught { AudioSaver.save(app, Uri.parse(video.uriString), video.title, track) }
                .onSuccess {
                    postStatus("$it is in your Music folder")
                    if (mayReadMusic()) scanMusic()
                }
                .onFailure {
                    if (it is SecurityException && Build.VERSION.SDK_INT < 29) eventChannel.send(UiEvent.AskWritePermission)
                    postStatus(it.message?.takeIf { _ -> it is IOException } ?: "The sound could not be saved")
                }
        }
    }

    // endregion
    // region Favorites, watched, playlists

    fun toggleFavorite(videos: List<VideoItem>) {
        val uris = videos.map { it.uriString }.toSet()
        val current = _uiState.value.favorites
        val next = if (current.containsAll(uris)) current - uris else current + uris
        prefs.saveFavorites(next)
        _uiState.update { recompute(it.copy(favorites = next)) }
    }

    fun setWatched(videos: List<VideoItem>, watched: Boolean) {
        videos.forEach { v ->
            repository.historyFor(v).update(v.uriString) {
                it.copy(title = v.title, folder = v.folderName, durationMs = v.durationMs, watched = watched, positionMs = 0L)
            }
        }
    }

    fun togglePinned(videos: List<VideoItem>) = edit {
        val uris = videos.map { v -> v.uriString }.toSet()
        it.copy(pinnedVideos = if (it.pinnedVideos.containsAll(uris)) it.pinnedVideos - uris else it.pinnedVideos + uris)
    }

    fun togglePinned(folder: VideoFolder) = edit {
        it.copy(pinnedFolders = if (folder.path in it.pinnedFolders) it.pinnedFolders - folder.path else it.pinnedFolders + folder.path)
    }

    fun hideFolder(folder: VideoFolder) {
        edit { it.copy(hiddenFolders = it.hiddenFolders + folder.path) }
        openFolder(null)
        postStatus("Folder hidden. Bring it back in Settings, Library")
    }

    fun removeFromHistory(uri: String) = repository.history.removeFromHistory(uri)
    fun clearHistory() = repository.history.clearHistory()

    private fun savePlaylists(next: List<VideoPlaylist>) {
        prefs.savePlaylists(next)
        _uiState.update { it.copy(playlists = next) }
    }

    fun createPlaylist(name: String, videos: List<VideoItem> = emptyList()) {
        val clean = name.trim().ifEmpty { return }
        savePlaylists(
            _uiState.value.playlists +
                VideoPlaylist(UUID.randomUUID().toString(), clean, videos.map { it.uriString }, System.currentTimeMillis()),
        )
    }

    fun renamePlaylist(id: String, name: String) {
        val clean = name.trim().ifEmpty { return }
        savePlaylists(_uiState.value.playlists.map { if (it.id == id) it.copy(name = clean) else it })
    }

    fun deletePlaylist(id: String) {
        savePlaylists(_uiState.value.playlists.filterNot { it.id == id })
        if (_uiState.value.selectedPlaylistId == id) openPlaylist(null)
    }

    fun addToPlaylist(id: String, videos: List<VideoItem>) {
        val uris = videos.map { it.uriString }
        val existing = _uiState.value.playlists
        val base = if (id == VideoPlaylist.WATCH_LATER && existing.none { it.id == id }) {
            existing + VideoPlaylist(id, "Watch later", emptyList(), System.currentTimeMillis())
        } else {
            existing
        }
        savePlaylists(base.map { if (it.id == id) it.copy(videoUris = (it.videoUris + uris).distinct()) else it })
        postStatus("Added to " + (base.firstOrNull { it.id == id }?.name ?: "playlist"))
    }

    fun removeFromPlaylist(id: String, uri: String) =
        savePlaylists(_uiState.value.playlists.map { if (it.id == id) it.copy(videoUris = it.videoUris - uri) else it })

    fun movePlaylistItem(id: String, uri: String, by: Int) = savePlaylists(
        _uiState.value.playlists.map { pl ->
            val from = pl.videoUris.indexOf(uri)
            val to = from + by
            if (pl.id != id || from < 0 || to !in pl.videoUris.indices) pl
            else pl.copy(videoUris = pl.videoUris.toMutableList().apply { add(to, removeAt(from)) })
        },
    )

    fun runSwipe(action: SwipeAction, video: VideoItem, requestDelete: (VideoItem) -> Unit) {
        when (action) {
            SwipeAction.NONE -> Unit
            SwipeAction.FAVORITE -> toggleFavorite(listOf(video))
            SwipeAction.WATCH_LATER -> addToPlaylist(VideoPlaylist.WATCH_LATER, listOf(video))
            SwipeAction.WATCHED -> setWatched(listOf(video), _uiState.value.records[video.uriString]?.watched != true)
            SwipeAction.PLAY_AUDIO -> play(video, listOf(video), audioOnly = true)
            SwipeAction.SHARE -> share(listOf(video))
            SwipeAction.DELETE -> requestDelete(video)
        }
    }

    fun share(videos: List<VideoItem>) {
        val uris = videos.filter { it.uriString.startsWith("content://") }.map { Uri.parse(it.uriString) }
        if (uris.isEmpty()) return postStatus("These files cannot be shared from here")
        val type = if (videos.all { it.isAudio }) "audio/*" else "video/*"
        viewModelScope.launch { eventChannel.send(UiEvent.Share(uris, type)) }
    }

    // endregion
    // region Files

    fun onConsentResult(granted: Boolean) {
        val callback = onConsent
        onConsent = null
        callback?.invoke(granted)
    }

    private fun runFileOp(
        operation: suspend (consentGiven: Boolean) -> FileOpResult,
        onDone: suspend () -> Unit,
        onStopped: suspend () -> Unit = {},
        consentGiven: Boolean = false,
    ) {
        viewModelScope.launch {
            when (val result = operation(consentGiven)) {
                FileOpResult.Done -> onDone()
                is FileOpResult.Failed -> {
                    postStatus(result.message)
                    onStopped()
                }
                is FileOpResult.NeedsConsent -> {
                    onConsent = { granted ->
                        when {
                            !granted -> viewModelScope.launch { onStopped() }
                            result.thenRetry -> runFileOp(operation, onDone, onStopped, consentGiven = true)
                            else -> viewModelScope.launch { onDone() }
                        }
                    }
                    eventChannel.send(UiEvent.AskConsent(result.sender))
                }
                FileOpResult.NeedsWritePermission -> {
                    onConsent = { granted ->
                        if (granted) runFileOp(operation, onDone, onStopped, consentGiven = true)
                        else viewModelScope.launch { onStopped() }
                    }
                    eventChannel.send(UiEvent.AskWritePermission)
                }
            }
        }
    }

    fun deleteVideos(videos: List<VideoItem>) {
        if (videos.isEmpty()) return
        clearSelection()
        val (private, shared) = videos.partition { it.isPrivate }
        if (private.isNotEmpty()) {
            vaultStorage.delete(private.map { it.uriString })
            repository.forgetPrivate(private.map { it.uriString })
            _uiState.update(::recompute)
        }
        if (shared.isEmpty()) return
        if (goesToBin(shared)) return runFileOp(
            operation = { RecycleBin.move(app, shared.map { it.uriString }, into = true) },
            onDone = {
                // Places, favorites and playlists stay, so a restored video is just as it was.
                takeOffLists(shared.map { it.uriString }.toSet())
                postStatus(if (shared.size == 1) "Moved to the bin" else "Moved ${shared.size} files to the bin")
            },
            onStopped = { scanLibrary() },
        )
        runFileOp(
            operation = { MediaFileOps.delete(app, shared.map { it.uriString }) },
            onDone = {
                forget(shared)
                postStatus(if (shared.size == 1) "Deleted" else "Deleted ${shared.size} files")
            },
            onStopped = { scanLibrary() },
        )
    }

    /** Whether deleting these can be undone for 30 days. */
    fun goesToBin(videos: List<VideoItem>) = repository.settings.value.useBin && videos.all { RecycleBin.accepts(it.uriString) }

    private fun takeOffLists(gone: Set<String>) = _uiState.update { s ->
        recompute(s.copy(allVideos = s.allVideos.filterNot { it.uriString in gone }, music = s.music.filterNot { it.uriString in gone }))
    }

    private fun loadBin() = viewModelScope.launch {
        val files = RecycleBin.list(app)
        _uiState.update { it.copy(bin = files) }
    }

    fun restoreFromBin(files: List<BinnedFile>) = runFileOp(
        operation = { RecycleBin.move(app, files.map { it.uri }, into = false) },
        onDone = {
            loadBin()
            scanLibrary()
            postStatus(if (files.size == 1) "Back in your library" else "${files.size} files are back in your library")
        },
    )

    fun deleteFromBin(files: List<BinnedFile>) = runFileOp(
        operation = { MediaFileOps.delete(app, files.map { it.uri }) },
        onDone = {
            loadBin()
            postStatus(if (files.size == 1) "Deleted for good" else "Deleted ${files.size} files for good")
        },
    )

    private fun forget(videos: List<VideoItem>) {
        val gone = videos.map { it.uriString }.toSet()
        repository.history.forget(gone)
        prefs.saveFavorites(prefs.loadFavorites() - gone)
        prefs.savePlaylists(prefs.loadPlaylists().map { it.copy(videoUris = it.videoUris - gone) })
        edit { it.copy(pinnedVideos = it.pinnedVideos - gone) }
        _uiState.update { s ->
            recompute(
                s.copy(
                    allVideos = s.allVideos.filterNot { it.uriString in gone },
                    music = s.music.filterNot { it.uriString in gone },
                    favorites = prefs.loadFavorites(),
                    playlists = prefs.loadPlaylists(),
                ),
            )
        }
    }

    fun renameVideo(video: VideoItem, input: String) {
        val name = MediaFileOps.cleanFileName(input, video.displayName) ?: return postStatus("Enter a valid name")
        runFileOp(
            operation = { consent -> MediaFileOps.rename(app, video.uriString, name, consent) },
            onDone = {
                postStatus("Renamed")
                scanLibrary()
            },
        )
    }

    fun moveToVault(videos: List<VideoItem>) {
        clearSelection()
        if (!vault.hasPin()) {
            postStatus("Set a vault PIN first")
            return openPage(Page.VAULT)
        }
        viewModelScope.launch {
            val copies = LinkedHashMap<VideoItem, String>()
            var problem: String? = null
            for ((i, video) in videos.withIndex()) {
                _uiState.update { it.copy(busyMessage = "Copying ${i + 1} of ${videos.size} to the vault") }
                try {
                    copies[video] = vaultStorage.copyIn(video)
                } catch (e: IOException) {
                    problem = e.message
                } catch (e: SecurityException) {
                    problem = "VX Player may not read ${video.displayName}"
                }
            }
            _uiState.update { it.copy(busyMessage = null) }
            problem?.let(::postStatus)
            if (copies.isEmpty()) return@launch
            suspend fun settle() {
                // Trust only what is really gone: a copy whose original still exists is taken back out.
                val (stayed, moved) = withContext(Dispatchers.IO) { copies.keys.partition(::stillExists) }
                withContext(Dispatchers.IO) { vaultStorage.delete(stayed.mapNotNull { copies[it] }) }
                moved.forEach { v ->
                    val record = repository.history[v.uriString] ?: return@forEach
                    val uri = copies.getValue(v)
                    vaultStorage.videos().firstOrNull { it.uriString == uri }
                        ?.let { repository.historyFor(it).update(uri) { _ -> record.copy(uri = uri) } }
                }
                forget(moved)
                if (problem == null) {
                    postStatus(if (stayed.isEmpty()) "Moved to the vault" else "${stayed.size} not moved: the original was kept")
                }
            }
            runFileOp(
                operation = { MediaFileOps.delete(app, copies.keys.map { it.uriString }) },
                onDone = { settle() },
                onStopped = { settle() },
            )
        }
    }

    private fun stillExists(video: VideoItem): Boolean = try {
        app.contentResolver.openFileDescriptor(Uri.parse(video.uriString), "r")?.use { true } ?: false
    } catch (_: java.io.FileNotFoundException) {
        false
    } catch (_: Exception) {
        true
    }

    fun restoreFromVault(videos: List<VideoItem>) {
        clearSelection()
        viewModelScope.launch {
            var restored = 0
            for ((i, video) in videos.withIndex()) {
                _uiState.update { it.copy(busyMessage = "Restoring ${i + 1} of ${videos.size}") }
                try {
                    vaultStorage.restore(video.uriString)
                    repository.forgetPrivate(listOf(video.uriString))
                    restored++
                } catch (e: IOException) {
                    postStatus(e.message ?: "Could not restore ${video.title}")
                } catch (e: SecurityException) {
                    if (Build.VERSION.SDK_INT < 29) eventChannel.send(UiEvent.AskWritePermission)
                    postStatus("Android did not allow writing to shared storage")
                }
            }
            _uiState.update { recompute(it.copy(busyMessage = null)) }
            if (restored == videos.size) postStatus("Back in your library")
            scanLibrary()
        }
    }

    // endregion
    // region Vault

    fun setVaultPin(pin: String) {
        val first = !vault.hasPin()
        vault.setPin(pin)
        val code = if (first || !vault.hasRecoveryCode()) vault.createRecoveryCode() else null
        _uiState.update { recompute(it.copy(hasVaultPin = true, hasRecoveryCode = true, isVaultUnlocked = true, recoveryCode = code)) }
    }

    fun newRecoveryCode() = _uiState.update { it.copy(recoveryCode = vault.createRecoveryCode(), hasRecoveryCode = true) }
    fun recoveryCodeSaved() = _uiState.update { it.copy(recoveryCode = null) }

    fun unlockVault(pin: String): UnlockResult = vault.tryPin(pin).also { if (it == UnlockResult.Success) openVault() }
    fun recoverVault(code: String): UnlockResult = vault.tryRecoveryCode(code).also { if (it == UnlockResult.Success) openVault() }
    fun openVault() = _uiState.update { recompute(it.copy(isVaultUnlocked = true)) }
    fun lockVault() = _uiState.update { recompute(it.copy(isVaultUnlocked = false, recoveryCode = null)) }

    fun setBiometric(enabled: Boolean) {
        vault.setBiometricEnabled(enabled)
        _uiState.update { it.copy(isBiometricEnabled = enabled) }
    }

    // endregion
    // region Settings

    fun applyPreset(preset: EqualizerPreset) = edit {
        val eq = it.equalizer
        it.copy(
            equalizer = if (preset == EqualizerPreset.CUSTOM) eq.copy(preset = preset, enabled = true)
            else eq.copy(enabled = true, preset = preset, bandGainsDb = preset.bandsDb.toList()),
        )
    }

    fun setAppIcon(icon: AppIcon) {
        edit { it.copy(appIcon = icon) }
        AppIconSwitcher.apply(app, icon)
    }

    fun importFont(uri: Uri) = viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                val temp = File(app.cacheDir, "font.tmp")
                app.contentResolver.openInputStream(uri)!!.use { input -> temp.outputStream().use { input.copyTo(it) } }
                requireNotNull(android.graphics.Typeface.Builder(temp).build())
                temp.copyTo(File(app.filesDir, CUSTOM_FONT), overwrite = true)
                temp.delete()
            }.isSuccess
        }
        if (ok) edit { it.copy(appFont = io.aravind9643.vxplayer.model.AppFont.CUSTOM) }
        postStatus(if (ok) "Font imported" else "That file is not a usable font")
    }

    fun exportBackup(uri: Uri) = viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                app.contentResolver.openOutputStream(uri, "wt")!!.use {
                    it.write(prefs.exportAllJson(repository.history).toByteArray())
                }
            }.isSuccess
        }
        postStatus(if (ok) "Backup saved" else "Could not save the backup")
    }

    fun importBackup(uri: Uri) = viewModelScope.launch {
        val json = withContext(Dispatchers.IO) {
            runCatching { app.contentResolver.openInputStream(uri)!!.use { it.bufferedReader().readText() } }.getOrNull()
        }
        if (json == null || !prefs.importAllJson(json, repository.history)) return@launch postStatus("That is not a VX Player backup")
        repository.reloadSettings()
        _uiState.update { recompute(it.copy(favorites = prefs.loadFavorites(), playlists = prefs.loadPlaylists())) }
        AppIconSwitcher.apply(app, repository.settings.value.appIcon)
        postStatus("Backup restored")
    }

    fun resetSettings() {
        val keep = repository.settings.value
        edit { AppSettings(streams = keep.streams, pinnedVideos = keep.pinnedVideos, pinnedFolders = keep.pinnedFolders) }
        AppIconSwitcher.apply(app, AppSettings().appIcon)
        postStatus("Settings reset")
    }

    fun clearThumbnails() {
        VideoThumbnailCache.clear()
        postStatus("Thumbnails cleared")
    }

    fun checkForUpdates() = viewModelScope.launch { updater.check() }

    // endregion

    fun postStatus(message: String) = _uiState.update { it.copy(statusMessage = message) }
    fun clearStatus() = _uiState.update { it.copy(statusMessage = null) }

    override fun onCleared() {
        val state = player.state.value
        if (!state.isBackgroundAudio && !state.isPopup) player.close()
        repository.flush()
        super.onCleared()
    }

    companion object {
        const val CUSTOM_FONT = "custom_font"
        fun isWatched(record: VideoRecord?): Boolean =
            record != null && (record.watched || HistoryStore.isFinished(record.positionMs, record.durationMs))
    }
}

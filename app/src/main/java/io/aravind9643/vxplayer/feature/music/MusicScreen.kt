@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.music

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.aravind9643.core.format.countOf
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.EmptyState
import io.aravind9643.core.ui.components.CoreTopBar
import io.aravind9643.core.ui.components.IconTile
import io.aravind9643.core.ui.components.SearchBox
import io.aravind9643.core.ui.components.TextDialog
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.app.Page
import io.aravind9643.vxplayer.data.local.MusicGroup
import io.aravind9643.vxplayer.data.local.MusicLibrary
import io.aravind9643.vxplayer.data.model.LibraryLayout
import io.aravind9643.vxplayer.data.model.MusicSort
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.data.model.VideoPlaylist
import io.aravind9643.vxplayer.feature.library.PlayAllRow
import io.aravind9643.vxplayer.ui.components.VideoCollection
import io.aravind9643.vxplayer.ui.components.VideoThumbnail

private enum class Shelf(val label: String) { SONGS("Songs"), ALBUMS("Albums"), ARTISTS("Artists"), FOLDERS("Folders"), PLAYLISTS("Playlists") }

private const val RECENT = "list:recent"
private const val MOST = "list:most"
private const val LOVED = "list:favorites"

private val listPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)

/** The Music tab: every song on the device by title, album, artist, folder and playlist. */
@Composable
fun MusicScreen(ui: MainUiState, vm: MainViewModel) {
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    var allowed by remember { mutableStateOf(context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(allowed) { if (allowed) vm.scanMusic() }

    var shelf by rememberSaveable { mutableStateOf(Shelf.SONGS) }
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    val playing by vm.player.state.collectAsStateWithLifecycle()
    val playingUri = playing.currentVideo?.uriString

    val albums = remember(ui.music) { MusicLibrary.albums(ui.music) }
    val artists = remember(ui.music) { MusicLibrary.artists(ui.music) }
    val folders = remember(ui.music) { MusicLibrary.folders(ui.music) }
    val lists = remember(ui.music, ui.playlists, ui.favorites, ui.records) { playlists(ui) }
    val open = openKey?.let { key -> (albums + artists + folders + lists).firstOrNull { it.key == key } }

    // Registered in this order so that an open album closes before a search ends.
    BackHandler(query != null) { query = null }
    BackHandler(open != null) {
        vm.clearSelection()
        openKey = null
    }
    if (open != null) {
        return GroupPage(open, ui, vm, playingUri) {
            vm.clearSelection()
            openKey = null
        }
    }

    Scaffold(
        topBar = {
            CoreTopBar("Music", subtitle = if (allowed && ui.music.isNotEmpty()) countOf(ui.music.size, "song") else null) {
                if (ui.music.isNotEmpty()) {
                    IconButton(onClick = { query = if (query == null) "" else null }) {
                        Icon(if (query == null) Icons.Rounded.Search else Icons.Rounded.Close, if (query == null) "Search music" else "End search")
                    }
                    if (shelf == Shelf.SONGS) SortButton(ui.settings.musicSort) { order -> vm.edit { it.copy(musicSort = order) } }
                }
                IconButton(onClick = { vm.openPage(Page.SETTINGS) }) { Icon(Icons.Outlined.Settings, "Settings") }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            when {
                !allowed -> EmptyState(
                    Icons.Rounded.MusicNote, "Play your music too", "VX Player needs permission to list the songs on this device.", "Allow access",
                    onAction = { launcher.launch(permission) },
                )
                ui.music.isEmpty() && !ui.musicLoaded -> Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator() }
                ui.music.isEmpty() -> EmptyState(Icons.Rounded.MusicNote, "No music found", "Songs stored on this device show up here.")
                else -> {
                    query?.let { SearchBox(it, { q -> query = q }, "Songs, artists and albums", Modifier.padding(horizontal = 16.dp, vertical = 4.dp), focus = true) }
                    PrimaryScrollableTabRow(shelf.ordinal, edgePadding = 8.dp, containerColor = MaterialTheme.colorScheme.surface) {
                        Shelf.entries.forEach { s ->
                            Tab(shelf == s, {
                                vm.clearSelection()
                                shelf = s
                            }, text = { Text(s.label, maxLines = 1) }, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val q = query.orEmpty().trim()
                    fun List<MusicGroup>.found() = if (q.isEmpty()) this else filter { it.title.contains(q, true) || it.detail.contains(q, true) }
                    when (shelf) {
                        Shelf.SONGS -> {
                            val songs = remember(ui.music, q, ui.settings.musicSort) { MusicLibrary.sort(MusicLibrary.search(ui.music, q), ui.settings.musicSort) }
                            if (songs.isEmpty()) NothingFound(q) else SongList(songs, ui, vm, playingUri)
                        }
                        Shelf.ALBUMS -> albums.found().let { found ->
                            if (found.isEmpty()) NothingFound(q) else AlbumGrid(found) { openKey = it.key }
                        }
                        Shelf.ARTISTS -> artists.found().let { found ->
                            if (found.isEmpty()) NothingFound(q) else GroupList(found, { g -> VideoThumbnail(g.songs.first().uriString, Modifier.size(48.dp).clip(CircleShape), true) }) { openKey = it.key }
                        }
                        Shelf.FOLDERS -> folders.found().let { found ->
                            if (found.isEmpty()) NothingFound(q) else GroupList(found, { IconTile(Icons.Rounded.Folder) }) { openKey = it.key }
                        }
                        Shelf.PLAYLISTS -> GroupList(lists.found(), { IconTile(iconOf(it.key)) }, first = { creating = true }) { openKey = it.key }
                    }
                }
            }
        }
    }
    if (creating) TextDialog("New playlist", "Name", "Create", onDismiss = { creating = false }) { vm.createPlaylist(it) }
}

private fun iconOf(key: String): ImageVector = when (key) {
    LOVED -> Icons.Rounded.Favorite
    RECENT -> Icons.Rounded.History
    MOST -> Icons.AutoMirrored.Rounded.TrendingUp
    else -> Icons.AutoMirrored.Rounded.PlaylistPlay
}

/** VX Player's own song lists, then every playlist that has songs or is still empty. */
private fun playlists(ui: MainUiState): List<MusicGroup> {
    val byUri = ui.music.associateBy { it.uriString }
    val played = ui.records.values.filter { it.playCount > 0 && it.uri in byUri }
    fun group(key: String, title: String, songs: List<VideoItem>) = MusicGroup(key, title, countOf(songs.size, "song"), songs)
    return listOf(
        group(LOVED, "Favorites", ui.music.filter { it.uriString in ui.favorites }),
        group(RECENT, "Recently played", played.sortedByDescending { it.lastPlayedMs }.take(50).map { byUri.getValue(it.uri) }),
        group(MOST, "Most played", played.filter { it.playCount > 1 }.sortedByDescending { it.playCount }.take(50).map { byUri.getValue(it.uri) }),
    ) + ui.playlists.filter { it.id != VideoPlaylist.WATCH_LATER }.mapNotNull { pl ->
        val songs = pl.videoUris.mapNotNull { byUri[it] }
        if (songs.isEmpty() && pl.videoUris.isNotEmpty()) null else group(pl.id, pl.name, songs)
    }
}

@Composable
private fun SortButton(order: MusicSort, onSort: (MusicSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sort songs") }
        DropdownMenu(open, { open = false }) {
            MusicSort.entries.forEach { o ->
                DropdownMenuItem(
                    { Text(o.label) },
                    {
                        open = false
                        onSort(o)
                    },
                    trailingIcon = if (o == order) ({ Icon(Icons.Rounded.Check, "Selected") }) else null,
                )
            }
        }
    }
}

@Composable
private fun NothingFound(query: String) = EmptyState(
    Icons.Rounded.Search, "Nothing found", if (query.isEmpty()) "Nothing to show here yet." else "No match for “$query” here.",
    fill = false,
)

@Composable
private fun SongList(
    songs: List<VideoItem>, ui: MainUiState, vm: MainViewModel, playingUri: String?, playlistId: String? = null, top: (@Composable () -> Unit)? = null,
) {
    VideoCollection(
        songs, ui.copy(settings = ui.settings.copy(libraryLayout = LibraryLayout.COMPACT_LIST)), vm, contentPadding = listPadding,
        playlistId = playlistId, playingUri = playingUri,
        header = {
            Column {
                top?.invoke()
                PlayAllRow({ vm.play(songs.first(), songs, fromStart = true, shuffle = false) }) { vm.shuffleAll(songs) }
            }
        },
    )
}

@Composable
private fun AlbumGrid(albums: List<MusicGroup>, onOpen: (MusicGroup) -> Unit) {
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = listPadding,
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(albums, key = { it.key }) { a ->
            Column(Modifier.animateItem().clip(MaterialTheme.shapes.large).clickable { onOpen(a) }) {
                VideoThumbnail(a.songs.first().uriString, Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.large), true)
                Text(a.title, Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    a.detail, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun GroupList(groups: List<MusicGroup>, leading: @Composable (MusicGroup) -> Unit, first: (() -> Unit)? = null, onOpen: (MusicGroup) -> Unit) {
    val extra = if (first != null) 1 else 0
    LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        if (first != null) item { ActionRow(Icons.Rounded.Add, "New playlist", 0, groups.size + 1, leading = { IconTile(Icons.Rounded.Add) }, onClick = first) }
        itemsIndexed(groups, key = { _, g -> g.key }) { i, g ->
            ActionRow(null, g.title, i + extra, groups.size + extra, Modifier.animateItem(), subtitle = g.detail, leading = { leading(g) }) { onOpen(g) }
        }
    }
}

@Composable
private fun GroupPage(group: MusicGroup, ui: MainUiState, vm: MainViewModel, playingUri: String?, onBack: () -> Unit) {
    val playlist = group.key.takeUnless { it.startsWith("album:") || it.startsWith("artist:") || it.startsWith("folder:") || it.startsWith("list:") }
    Scaffold(topBar = { CoreTopBar(group.title, onBack = onBack) }, contentWindowInsets = WindowInsets(0)) { inner ->
        Box(Modifier.padding(inner)) {
            if (group.songs.isEmpty()) {
                EmptyState(iconOf(group.key), "No songs yet", if (playlist != null) "Add songs from the menu beside each one." else "Songs show up here as you use VX Player.")
            } else {
                SongList(group.songs, ui, vm, playingUri, playlist) {
                    val minutes = group.songs.sumOf { it.durationMs } / 60_000
                    Row(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                        VideoThumbnail(group.songs.first().uriString, Modifier.size(120.dp).clip(if (group.key.startsWith("artist:")) CircleShape else MaterialTheme.shapes.large), true)
                        Column {
                            Text(group.title, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (group.key.startsWith("album:")) Text(group.detail, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                countOf(group.songs.size, "song") + " · " + if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min",
                                Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

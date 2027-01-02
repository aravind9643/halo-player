@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.playlists

import io.aravind9643.core.ui.components.IconTile
import io.aravind9643.core.ui.components.CoreTopBar
import io.aravind9643.core.format.formatFileSize
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.countOf
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.TextDialog
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.app.Page
import io.aravind9643.vxplayer.data.local.RecycleBin
import io.aravind9643.vxplayer.data.model.VideoPlaylist
import io.aravind9643.vxplayer.feature.player.components.icon
import io.aravind9643.vxplayer.ui.components.VideoThumbnail

internal fun iconOf(id: String) = when (id) {
    VideoPlaylist.FAVORITES -> Icons.Rounded.Favorite
    VideoPlaylist.MOST_PLAYED -> Icons.AutoMirrored.Rounded.TrendingUp
    VideoPlaylist.RECENT -> Icons.Rounded.NewReleases
    VideoPlaylist.WATCH_LATER -> Icons.Rounded.WatchLater
    else -> Icons.AutoMirrored.Rounded.PlaylistPlay
}

/** The Library tab: everything that is not a plain list of files, one tap away. */
@Composable
fun PlaylistsScreen(ui: MainUiState, vm: MainViewModel) {
    val open = (VideoPlaylist.AUTOMATIC + ui.playlists).firstOrNull { it.id == ui.selectedPlaylistId }
    if (open != null) return PlaylistScreen(open, ui, vm)

    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    var creating by remember { mutableStateOf(false) }
    val favorites = VideoPlaylist.AUTOMATIC.first { it.id == VideoPlaylist.FAVORITES }
    val tiles = buildList {
        add(Tile(Icons.Rounded.History, "History", countOf(ui.history.size, "video")) { vm.openPage(Page.HISTORY) })
        add(Tile(Icons.Rounded.Favorite, "Favorites", countOf(ui.videosOf(favorites).size, "video")) { vm.openPlaylist(favorites.id) })
        if (ui.settings.showVault) {
            add(Tile(Icons.Rounded.Lock, "Vault", if (ui.hasVaultPin) "Locked" else "Hide private videos") { vm.openPage(Page.VAULT) })
        }
        add(Tile(Icons.Rounded.Lan, "Home network", "Computers and NAS") { vm.openPage(Page.NETWORK) })
        add(Tile(Icons.Rounded.Podcasts, "Streams", "Play from a link") { vm.openPage(Page.STREAMS) })
        add(Tile(Icons.Rounded.Storage, "Storage", formatFileSize(ui.libraryVideos.sumOf { it.sizeBytes })) { vm.openPage(Page.MEDIA_MANAGER) })
        if (RecycleBin.isAvailable) add(Tile(Icons.Rounded.Delete, "Recycle bin", "Restore for 30 days") { vm.openPage(Page.BIN) })
    }
    val lists = VideoPlaylist.AUTOMATIC.filterNot { it.id == VideoPlaylist.FAVORITES } + ui.playlists
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            CoreTopBar("Library", scroll) {
                IconButton(onClick = { vm.openPage(Page.STATISTICS) }) { Icon(Icons.Rounded.QueryStats, "Statistics") }
                IconButton(onClick = { vm.openPage(Page.SETTINGS) }) { Icon(Icons.Outlined.Settings, "Settings") }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.padding(inner).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(tiles, key = { it.title }) { HubTile(it) }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Playlists", Modifier.weight(1f), style = MaterialTheme.typography.titleMediumEmphasized)
                        TextButton(onClick = { creating = true }) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                            Text("New playlist", Modifier.padding(start = 6.dp))
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                        lists.forEachIndexed { i, pl ->
                            val videos = ui.videosOf(pl)
                            ActionRow(
                                null, pl.name, i, lists.size, subtitle = countOf(videos.size, if (videos.any { it.isAudio }) "item" else "video"),
                                leading = {
                                    val cover = Modifier.width(80.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))
                                    if (videos.isEmpty()) {
                                        Box(cover.background(MaterialTheme.colorScheme.surfaceContainerHighest), Alignment.Center) {
                                            Icon(iconOf(pl.id), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    } else {
                                        VideoThumbnail(videos.first().uriString, cover, videos.first().isAudio)
                                    }
                                },
                            ) { vm.openPlaylist(pl.id) }
                        }
                    }
                }
            }
        }
    }
    if (creating) TextDialog("New playlist", "Name", "Create", onDismiss = { creating = false }) { vm.createPlaylist(it) }
}

private class Tile(val icon: ImageVector, val title: String, val detail: String, val open: () -> Unit)

@Composable
private fun HubTile(tile: Tile) {
    Card(
        onClick = tile.open, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(14.dp)) {
            IconTile(tile.icon)
            Text(tile.title, Modifier.padding(top = 14.dp), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
            Text(
                tile.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

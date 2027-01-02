@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.playlists

import io.aravind9643.core.ui.components.CoreTopBar
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Scaffold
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
import io.aravind9643.core.ui.components.ConfirmDialog
import io.aravind9643.core.ui.components.EmptyState
import io.aravind9643.core.ui.components.TextDialog
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.model.VideoPlaylist
import io.aravind9643.vxplayer.feature.library.PlayAllRow
import io.aravind9643.vxplayer.ui.components.VideoCollection
import io.aravind9643.vxplayer.ui.components.VideoListRow
import io.aravind9643.vxplayer.ui.components.marksOf

@Composable
internal fun PlaylistScreen(playlist: VideoPlaylist, ui: MainUiState, vm: MainViewModel) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    val videos = ui.videosOf(playlist)
    val automatic = playlist.id.startsWith("auto:")
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var ordering by remember { mutableStateOf(false) }
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            CoreTopBar(
                playlist.name, scroll, countOf(videos.size, if (videos.any { it.isAudio }) "item" else "video"), { vm.openPlaylist(null) },
                actions = {
                    if (videos.isNotEmpty()) {
                        IconButton(onClick = { vm.play(videos.first(), videos, audioOnly = true) }) { Icon(Icons.Rounded.Headphones, "Play as audio") }
                    }
                    if (!automatic) {
                        if (videos.size > 1) {
                            IconButton(onClick = { ordering = !ordering }) {
                                Icon(if (ordering) Icons.Rounded.CheckCircle else Icons.Rounded.SwapVert, if (ordering) "Done" else "Change order")
                            }
                        }
                        IconButton(onClick = { renaming = true }) { Icon(Icons.Rounded.DriveFileRenameOutline, "Rename") }
                        IconButton(onClick = { deleting = true }) { Icon(Icons.Rounded.Delete, "Delete playlist") }
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        val padding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)
        Box(Modifier.padding(inner).fillMaxSize()) {
            when {
                videos.isEmpty() -> EmptyState(
                    iconOf(playlist.id), "Nothing here yet",
                    if (automatic) "This list fills itself as you use VX Player." else "Open a video's options and choose Add to playlist.",
                )
                ordering -> LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    itemsIndexed(videos, key = { _, v -> v.uriString }) { i, v ->
                        VideoListRow(
                            v, marksOf(v, ui), ui.settings, i, videos.size, onClick = {}, onLongClick = null, onMore = null,
                            modifier = Modifier.animateItem(),
                            trailing = {
                                Row {
                                    IconButton({ vm.movePlaylistItem(playlist.id, v.uriString, -1) }, enabled = i > 0) {
                                        Icon(Icons.Rounded.KeyboardArrowUp, "Move up")
                                    }
                                    IconButton({ vm.movePlaylistItem(playlist.id, v.uriString, 1) }, enabled = i < videos.lastIndex) {
                                        Icon(Icons.Rounded.KeyboardArrowDown, "Move down")
                                    }
                                }
                            },
                        )
                    }
                }
                else -> VideoCollection(
                    videos, ui, vm, contentPadding = padding, playlistId = playlist.id,
                    header = { PlayAllRow({ vm.play(videos.first(), videos) }) { vm.shuffleAll(videos) } },
                )
            }
        }
    }
    if (renaming) TextDialog("Rename playlist", "Name", "Rename", playlist.name, onDismiss = { renaming = false }) { vm.renamePlaylist(playlist.id, it) }
    if (deleting) {
        ConfirmDialog("Delete “${playlist.name}”?", "The videos themselves stay on your device.", "Delete", { deleting = false }, icon = Icons.Rounded.Delete, destructive = true) {
            vm.deletePlaylist(playlist.id)
        }
    }
}

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.size
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.ConfirmDialog
import io.aravind9643.core.ui.components.MenuRow
import io.aravind9643.core.ui.components.MenuTitle
import io.aravind9643.core.ui.components.TextDialog
import io.aravind9643.core.format.formatFileSize
import io.aravind9643.core.format.formatDuration
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.countOf
import kotlinx.coroutines.launch
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.model.LibraryLayout
import io.aravind9643.vxplayer.data.model.SwipeAction
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.data.model.VideoPlaylist
import io.aravind9643.vxplayer.feature.player.components.icon

fun marksOf(video: VideoItem, ui: MainUiState, playingUri: String? = null): VideoMarks {
    val record = ui.records[video.uriString]
    val ageSec = System.currentTimeMillis() / 1000 - video.dateAddedSec
    return VideoMarks(
        record = record,
        isFavorite = video.uriString in ui.favorites,
        isPinned = video.uriString in ui.settings.pinnedVideos,
        isNew = ui.settings.newBadgeDays > 0 && record == null && !video.isAudio && ageSec < ui.settings.newBadgeDays * 86_400L,
        isLast = video.uriString == (playingUri ?: ui.lastPlayed?.uriString),
        isSong = video.isAudio,
        selected = video.uriString in ui.selection,
    )
}

/** What a swipe can do to a song; the rest only makes sense for videos. */
private val SONG_SWIPES = setOf(SwipeAction.FAVORITE, SwipeAction.SHARE, SwipeAction.DELETE)

private sealed interface VideoDialog {
    data class Actions(val video: VideoItem) : VideoDialog
    data class Delete(val videos: List<VideoItem>) : VideoDialog
    data class Rename(val video: VideoItem) : VideoDialog
    data class Properties(val video: VideoItem) : VideoDialog
    data class AddTo(val videos: List<VideoItem>) : VideoDialog
    data class ToVault(val videos: List<VideoItem>) : VideoDialog
    data class Batch(val videos: List<VideoItem>) : VideoDialog
}

private class SheetAction(val icon: ImageVector, val label: String, val danger: Boolean = false, val run: () -> Unit)

/** The video list or grid used by every screen, with selection, swipe actions and the options sheet. */
@Composable
fun VideoCollection(
    videos: List<VideoItem>,
    ui: MainUiState,
    vm: MainViewModel,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    playlistId: String? = null,
    queue: List<VideoItem> = videos,
    playingUri: String? = null,
    header: (@Composable () -> Unit)? = null,
) {
    var dialog by remember { mutableStateOf<VideoDialog?>(null) }
    val selecting = ui.selection.isNotEmpty()
    BackHandler(selecting) { vm.clearSelection() }

    fun click(v: VideoItem) = if (selecting) vm.toggleSelected(v) else vm.play(v, queue)

    // Android 11 and later show their own confirmation for shared files, so asking twice would be noise.
    fun requestDelete(list: List<VideoItem>) {
        val systemAsks = Build.VERSION.SDK_INT >= 30 && list.all { it.uriString.startsWith("content://media/") }
        if (systemAsks) vm.deleteVideos(list) else dialog = VideoDialog.Delete(list)
    }

    Box(modifier.fillMaxSize()) {
        val gap = ListItemDefaults.SegmentedGap
        Crossfade(ui.settings.libraryLayout == LibraryLayout.GRID, label = "layout") { grid -> if (grid) {
            LazyVerticalGrid(
                GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), contentPadding = contentPadding,
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
                items(videos, key = { it.uriString }) { v ->
                    VideoGridCard(
                        v, marksOf(v, ui), ui.settings, { click(v) }, { vm.toggleSelected(v) },
                        { dialog = VideoDialog.Actions(v) }, Modifier.animateItem(),
                    )
                }
                if (selecting) item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(72.dp)) }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(gap)) {
                if (header != null) item { header() }
                itemsIndexed(videos, key = { _, v -> v.uriString }) { i, v ->
                    fun SwipeAction.orNone() = takeIf { !v.isAudio || it in SONG_SWIPES } ?: SwipeAction.NONE
                    SwipeRow(
                        ui.settings.swipeRight.orNone(), ui.settings.swipeLeft.orNone(), enabled = !selecting && !v.isPrivate && playlistId == null,
                        onAction = { vm.runSwipe(it, v) { target -> requestDelete(listOf(target)) } },
                        modifier = Modifier.animateItem(),
                    ) {
                        VideoListRow(
                            v, marksOf(v, ui, playingUri), ui.settings, i, videos.size, { click(v) }, { vm.toggleSelected(v) },
                            { dialog = VideoDialog.Actions(v) },
                        )
                    }
                }
                if (selecting) item { Spacer(Modifier.height(72.dp)) }
            }
        } }

        val chosen = videos.filter { it.uriString in ui.selection }
        AnimatedVisibility(
            chosen.isNotEmpty(), Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it },
        ) {
            HorizontalFloatingToolbar(expanded = true) {
                IconButton(onClick = vm::clearSelection) { Icon(Icons.Rounded.Close, "Clear selection") }
                Text("${chosen.size}", Modifier.align(Alignment.CenterVertically).padding(end = 8.dp), style = MaterialTheme.typography.titleMediumEmphasized)
                IconButton(onClick = { vm.select(videos) }) { Icon(Icons.Rounded.SelectAll, "Select all") }
                if (chosen.none { it.isPrivate }) {
                    IconButton(onClick = {
                        vm.toggleFavorite(chosen)
                        vm.clearSelection()
                    }) { Icon(Icons.Rounded.Favorite, "Favorite") }
                    IconButton(onClick = { dialog = VideoDialog.AddTo(chosen) }) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist")
                    }
                } else {
                    IconButton(onClick = { vm.restoreFromVault(chosen) }) { Icon(Icons.Rounded.LockOpen, "Move back to library") }
                }
                IconButton(onClick = { requestDelete(chosen) }) { Icon(Icons.Rounded.Delete, "Delete") }
                if (chosen.none { it.isPrivate }) {
                    IconButton(onClick = { dialog = VideoDialog.Batch(chosen) }) { Icon(Icons.Rounded.MoreVert, "More") }
                }
            }
        }
    }

    val close = { dialog = null }
    val songs = videos.any { it.isAudio }
    when (val d = dialog) {
        null -> Unit
        is VideoDialog.Actions -> ActionsSheet(
            d.video.title, close, videoActions(d.video, ui, vm, playlistId, queue, { requestDelete(listOf(it)) }) { dialog = it }, d.video,
        )
        is VideoDialog.Batch -> ActionsSheet(
            "${d.videos.size} selected", close,
            listOfNotNull(
                SheetAction(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play") { vm.play(d.videos.first(), d.videos) },
                SheetAction(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue") { vm.enqueue(d.videos, next = false) },
                SheetAction(Icons.Rounded.CheckCircle, "Mark watched") { vm.setWatched(d.videos, true) }.takeUnless { songs },
                SheetAction(Icons.Rounded.RemoveCircleOutline, "Mark unwatched") { vm.setWatched(d.videos, false) }.takeUnless { songs },
                SheetAction(Icons.Rounded.PushPin, "Pin or unpin") { vm.togglePinned(d.videos) }.takeUnless { songs },
                SheetAction(Icons.Rounded.Share, "Share") { vm.share(d.videos) },
                SheetAction(Icons.Rounded.Lock, "Move to vault") { dialog = VideoDialog.ToVault(d.videos) }.takeUnless { songs },
            ),
        )
        is VideoDialog.Delete -> ConfirmDialog(
            if (d.videos.size == 1) "Delete this ${if (songs) "song" else "video"}?" else "Delete ${countOf(d.videos.size, if (songs) "song" else "video")}?",
            when {
                vm.goesToBin(d.videos) -> "It goes to the recycle bin. You can bring it back from the Library tab for 30 days.".takeIf { d.videos.size == 1 }
                    ?: "They go to the recycle bin. You can bring them back from the Library tab for 30 days."
                else -> "This removes the ${if (d.videos.size == 1) "file" else "files"} from your device for good."
            },
            "Delete", close, icon = Icons.Rounded.Delete, destructive = true,
        ) { vm.deleteVideos(d.videos) }
        is VideoDialog.Rename -> TextDialog(
            "Rename", "Name", "Rename", d.video.displayName.substringBeforeLast('.'), onDismiss = close,
        ) { vm.renameVideo(d.video, it) }
        is VideoDialog.Properties -> PropertiesDialog(d.video, ui.records[d.video.uriString], close)
        is VideoDialog.AddTo -> PlaylistPicker(d.videos, ui, vm, close)
        is VideoDialog.ToVault -> ConfirmDialog(
            "Move to the vault?",
            "The files move into VX Player's private storage, where other apps cannot see them. " +
                "Uninstalling VX Player or clearing its data deletes everything in the vault, so move videos back out first.",
            "Move", close, icon = Icons.Rounded.Lock,
        ) { vm.moveToVault(d.videos) }
    }
}

private fun videoActions(
    v: VideoItem,
    ui: MainUiState,
    vm: MainViewModel,
    playlistId: String?,
    queue: List<VideoItem>,
    delete: (VideoItem) -> Unit,
    show: (VideoDialog) -> Unit,
): List<SheetAction> {
    val one = listOf(v)
    if (v.isPrivate) {
        return listOf(
            SheetAction(Icons.Rounded.Replay, "Play from the beginning") { vm.play(v, queue, fromStart = true) },
            SheetAction(Icons.Rounded.LockOpen, "Move back to library") { vm.restoreFromVault(one) },
            SheetAction(Icons.Rounded.Info, "Properties") { show(VideoDialog.Properties(v)) },
            SheetAction(Icons.Rounded.Delete, "Delete") { delete(v) },
        )
    }
    val favorite = v.uriString in ui.favorites
    val watched = ui.records[v.uriString]?.watched == true
    val pinned = v.uriString in ui.settings.pinnedVideos
    return buildList {
        if (!v.isAudio) add(SheetAction(Icons.Rounded.Headphones, "Play as audio") { vm.play(v, queue, audioOnly = true) })
        add(SheetAction(Icons.Rounded.Replay, "Play from the beginning") { vm.play(v, queue, fromStart = true) })
        add(SheetAction(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next") { vm.enqueue(one, next = true) })
        add(SheetAction(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue") { vm.enqueue(one, next = false) })
        add(SheetAction(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist") { show(VideoDialog.AddTo(one)) })
        add(SheetAction(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (favorite) "Remove from favorites" else "Add to favorites") { vm.toggleFavorite(one) })
        if (!v.isAudio) {
            add(SheetAction(Icons.Rounded.WatchLater, "Watch later") { vm.addToPlaylist(VideoPlaylist.WATCH_LATER, one) })
            add(SheetAction(Icons.Rounded.CheckCircle, if (watched) "Mark unwatched" else "Mark watched") { vm.setWatched(one, !watched) })
            add(SheetAction(Icons.Rounded.PushPin, if (pinned) "Unpin" else "Pin to top") { vm.togglePinned(one) })
        }
        if (playlistId != null && !playlistId.startsWith("auto:")) {
            add(SheetAction(Icons.Rounded.RemoveCircleOutline, "Remove from this playlist") { vm.removeFromPlaylist(playlistId, v.uriString) })
        }
        if (!v.isAudio) {
            add(SheetAction(Icons.Rounded.Lock, "Move to vault") { show(VideoDialog.ToVault(one)) })
            add(SheetAction(Icons.Rounded.MusicNote, "Save the sound") { vm.saveSound(v) })
            add(SheetAction(Icons.Rounded.DriveFileRenameOutline, "Rename") { show(VideoDialog.Rename(v)) })
        }
        add(SheetAction(Icons.Rounded.Share, "Share") { vm.share(one) })
        add(SheetAction(Icons.Rounded.Info, "Properties") { show(VideoDialog.Properties(v)) })
        add(SheetAction(Icons.Rounded.Delete, "Delete", danger = true) { delete(v) })
    }
}

@Composable
private fun ActionsSheet(title: String, onDismiss: () -> Unit, actions: List<SheetAction>, video: VideoItem? = null) {
    // Close first: the action may open a dialog in the sheet's place.
    fun run(action: SheetAction) {
        onDismiss()
        action.run()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp)) {
            MenuTitle(title, video?.let { "${formatDuration(it.durationMs)} · ${formatFileSize(it.sizeBytes)}" })
            actions.forEach { a -> MenuRow(a.icon, a.label, if (a.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) { run(a) } }
        }
    }
}

@Composable
fun PlaylistPicker(videos: List<VideoItem>, ui: MainUiState, vm: MainViewModel, onDismiss: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        TextDialog("New playlist", "Name", "Create", onDismiss = onDismiss) {
            vm.createPlaylist(it, videos)
            vm.clearSelection()
        }
        return
    }
    val watchLater = ui.playlists.firstOrNull { it.id == VideoPlaylist.WATCH_LATER }
        ?: VideoPlaylist(VideoPlaylist.WATCH_LATER, "Watch later", emptyList(), 0)
    val lists = listOf(watchLater).filter { videos.none { v -> v.isAudio } } + ui.playlists.filterNot { it.id == VideoPlaylist.WATCH_LATER }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            ActionRow(Icons.Rounded.Add, "New playlist", 0, lists.size + 1) { creating = true }
            lists.forEachIndexed { i, pl ->
                ActionRow(
                    Icons.AutoMirrored.Rounded.PlaylistPlay, pl.name, i + 1, lists.size + 1, subtitle = countOf(pl.videoUris.size, "item"),
                ) {
                    vm.addToPlaylist(pl.id, videos)
                    vm.clearSelection()
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun SwipeRow(
    right: SwipeAction,
    left: SwipeAction,
    enabled: Boolean,
    onAction: (SwipeAction) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled || (right == SwipeAction.NONE && left == SwipeAction.NONE)) {
        Box(modifier) { content() }
        return
    }
    val state = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = right != SwipeAction.NONE,
        enableDismissFromEndToStart = left != SwipeAction.NONE,
        onDismiss = { value ->
            scope.launch { state.reset() }
            onAction(if (value == SwipeToDismissBoxValue.StartToEnd) right else left)
        },
        backgroundContent = {
            val toRight = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = if (toRight) Alignment.CenterStart else Alignment.CenterEnd) {
                Text((if (toRight) right else left).label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLargeEmphasized)
            }
        },
    ) { content() }
}

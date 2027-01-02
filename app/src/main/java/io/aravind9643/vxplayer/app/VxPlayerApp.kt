@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.app

import io.aravind9643.core.ui.motion.glide
import io.aravind9643.core.ui.motion.PageSwitch
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.outlined.MusicNote
import io.aravind9643.core.format.formatDuration
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.aravind9643.core.ui.motion.Motion
import io.aravind9643.core.ui.theme.LocalReduceMotion
import io.aravind9643.core.update.UpdateState
import io.aravind9643.vxplayer.data.model.LibraryTab
import io.aravind9643.vxplayer.data.model.LoopMode
import io.aravind9643.vxplayer.data.model.PlaybackUiState
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.feature.bin.BinScreen
import io.aravind9643.vxplayer.feature.history.HistoryScreen
import io.aravind9643.vxplayer.feature.library.LibraryScreen
import io.aravind9643.vxplayer.feature.music.MusicScreen
import io.aravind9643.vxplayer.feature.network.NetworkScreen
import io.aravind9643.vxplayer.feature.player.PlayerScreen
import io.aravind9643.vxplayer.feature.playlists.PlaylistsScreen
import io.aravind9643.vxplayer.feature.settings.SettingsScreen
import io.aravind9643.vxplayer.feature.statistics.StatisticsScreen
import io.aravind9643.vxplayer.feature.storage.StorageScreen
import io.aravind9643.vxplayer.feature.streams.StreamsScreen
import io.aravind9643.vxplayer.feature.vault.VaultScreen
import io.aravind9643.vxplayer.ui.components.PlayPauseIcon
import io.aravind9643.vxplayer.ui.components.VideoThumbnail

private fun LibraryTab.icon(selected: Boolean): ImageVector = when (this) {
    LibraryTab.VIDEOS -> if (selected) Icons.Rounded.PlayCircle else Icons.Outlined.PlayCircle
    LibraryTab.FOLDERS -> if (selected) Icons.Rounded.Folder else Icons.Outlined.Folder
    LibraryTab.MUSIC -> if (selected) Icons.Rounded.MusicNote else Icons.Outlined.MusicNote
    LibraryTab.PLAYLISTS -> if (selected) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary
}

@Composable
fun VxPlayerApp(
    ui: MainUiState, vm: MainViewModel, isInPip: Boolean, onEnterPip: () -> Unit, onRequestPermission: () -> Unit,
    askBiometric: ((onSuccess: () -> Unit) -> Unit)?,
) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(ui.statusMessage) {
        val message = ui.statusMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        vm.clearStatus()
    }
    UpdateNotice(ui, vm, snackbar)

    BackHandler(!ui.showPlayer && (ui.page != null || ui.selectedFolderPath != null || ui.selectedPlaylistId != null)) {
        when {
            ui.page != null -> vm.openPage(null)
            ui.selectedFolderPath != null -> vm.openFolder(null)
            else -> vm.openPlaylist(null)
        }
    }

    val still = LocalReduceMotion.current
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            if (ui.showPlayer) "player" else ui.page?.name ?: "home",
            transitionSpec = { (if (still) fadeIn() else Motion.page()) togetherWith Motion.pageGone() },
            label = "page",
        ) { target ->
            val back = { vm.openPage(null) }
            when (target) {
                "player" -> PlayerScreen(ui, vm, isInPip, onEnterPip)
                Page.SETTINGS.name -> SettingsScreen(ui, vm, back)
                Page.MEDIA_MANAGER.name -> StorageScreen(ui, vm, back)
                Page.STREAMS.name -> StreamsScreen(ui, vm, back)
                Page.BIN.name -> BinScreen(ui, vm, back)
                Page.NETWORK.name -> NetworkScreen(ui, vm, back)
                Page.STATISTICS.name -> StatisticsScreen(ui, back)
                Page.HISTORY.name -> HistoryScreen(ui, vm, back)
                Page.VAULT.name -> VaultScreen(ui, vm, askBiometric, back)
                else -> Home(ui, vm, onRequestPermission)
            }
        }
        if (!isInPip) SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 72.dp))
    }
    ui.busyMessage?.let { message ->
        AlertDialog(
            onDismissRequest = {}, confirmButton = {}, title = { Text(message) },
            text = { Box(Modifier.fillMaxWidth(), Alignment.Center) { LoadingIndicator() } },
        )
    }
}

@Composable
private fun UpdateNotice(ui: MainUiState, vm: MainViewModel, snackbar: SnackbarHostState) {
    val update by vm.updater.state.collectAsStateWithLifecycle()
    val version = (update as? UpdateState.Available)?.update?.version
    LaunchedEffect(version) {
        if (version == null || ui.page == Page.SETTINGS) return@LaunchedEffect
        val result = snackbar.showSnackbar("VX Player $version is available", "View", withDismissAction = true, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) vm.openPage(Page.SETTINGS)
    }
}

private data class Place(val tab: LibraryTab, val folder: String?)

@Composable
private fun Home(ui: MainUiState, vm: MainViewModel, onRequestPermission: () -> Unit) {
    val playing by vm.player.state.collectAsStateWithLifecycle()
    val rail = LocalConfiguration.current.screenWidthDp >= 600
    val tabs = ui.settings.visibleTabs
    val showLabel = ui.settings.showNavLabels
    val label = { tab: LibraryTab -> if (showLabel) (@Composable { Text(tab.label, maxLines = 1) }) else null }

    Scaffold(
        bottomBar = {
            if (!rail) {
                Column {
                    MiniPlayer(playing, vm)
                    if (tabs.size > 1) {
                        ShortNavigationBar {
                            tabs.forEach { tab ->
                                val selected = ui.activeTab == tab
                                ShortNavigationBarItem(selected, { vm.setActiveTab(tab) }, { Icon(tab.icon(selected), tab.label.takeUnless { showLabel }) }, label(tab))
                            }
                        }
                    }
                }
            }
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { inner ->
        Row(Modifier.padding(inner).fillMaxSize()) {
            if (rail && tabs.size > 1) {
                WideNavigationRail {
                    tabs.forEach { tab ->
                        val selected = ui.activeTab == tab
                        WideNavigationRailItem(selected, { vm.setActiveTab(tab) }, { Icon(tab.icon(selected), tab.label.takeUnless { showLabel }) }, label(tab), railExpanded = false)
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Box(Modifier.weight(1f)) {
                    PageSwitch(Place(ui.activeTab, ui.selectedFolderPath), { if (it.folder == null) 0 else 1 }) { place ->
                        // A page on its way out keeps showing what it showed.
                        val its = ui.copy(activeTab = place.tab, selectedFolderPath = place.folder)
                        when (place.tab) {
                            LibraryTab.VIDEOS, LibraryTab.FOLDERS -> LibraryScreen(its, vm, onRequestPermission)
                            LibraryTab.MUSIC -> MusicScreen(its, vm)
                            LibraryTab.PLAYLISTS -> PlaylistsScreen(its, vm)
                        }
                    }
                }
                if (rail) MiniPlayer(playing, vm, Modifier.navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun MiniPlayer(state: PlaybackUiState, vm: MainViewModel, modifier: Modifier = Modifier) {
    // The last one stays readable while the bar folds away.
    val last = remember { arrayOfNulls<VideoItem>(1) }
    state.currentVideo?.let { last[0] = it }
    val video = last[0]
    AnimatedVisibility(state.currentVideo != null && !state.isPopup, modifier) {
        Card(
            onClick = vm::reopenPlayer, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Row(Modifier.padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                VideoThumbnail(
                    video?.uriString.orEmpty(), (if (video?.isAudio == true) Modifier.size(48.dp) else Modifier.width(80.dp).aspectRatio(16f / 9f)).clip(MaterialTheme.shapes.small), video?.isAudio == true,
                )
                Column(Modifier.weight(1f)) {
                    Text(video?.title.orEmpty(), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (video?.isAudio == true) video.artist else if (state.durationMs > 0) "${formatDuration(state.positionMs)} / ${formatDuration(state.durationMs)}" else "Live",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Row {
                    IconButton(onClick = vm.player::togglePlayPause) {
                        PlayPauseIcon(state.isPlaying)
                    }
                    if (video?.isAudio == true) {
                        IconButton({ vm.player.playNext() }, enabled = state.queueIndex < state.queue.lastIndex || state.loopMode == LoopMode.ALL) { Icon(Icons.Rounded.SkipNext, "Next") }
                    }
                    IconButton(onClick = vm::closePlayer) { Icon(Icons.Rounded.Close, "Stop") }
                }
            }
            if (state.durationMs > 0) {
                val progress by glide((state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f))
                LinearProgressIndicator(
                    { progress }, Modifier.fillMaxWidth().height(2.dp), gapSize = 0.dp, drawStopIndicator = {},
                )
            }
        }
    }
}

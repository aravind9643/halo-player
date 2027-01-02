@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import io.aravind9643.core.ui.components.MenuRow
import io.aravind9643.core.ui.components.MenuTitle
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.FloatingActionButton
import io.aravind9643.core.ui.components.SearchBox
import io.aravind9643.core.ui.components.CoreTopBar
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.countOf
import io.aravind9643.core.format.formatDuration
import io.aravind9643.core.format.formatFileSize
import io.aravind9643.core.ui.components.ConfirmDialog
import io.aravind9643.core.ui.components.EmptyState
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.app.Page
import io.aravind9643.vxplayer.data.model.FolderSort
import io.aravind9643.vxplayer.data.model.LibraryLayout
import io.aravind9643.vxplayer.data.model.LibraryTab
import io.aravind9643.vxplayer.data.model.QuickFilter
import io.aravind9643.vxplayer.data.model.SortOrder
import io.aravind9643.vxplayer.data.model.Sorting
import io.aravind9643.vxplayer.data.model.VideoFolder
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.ui.components.ThumbnailProgress
import io.aravind9643.vxplayer.ui.components.VideoCollection
import io.aravind9643.vxplayer.ui.components.VideoThumbnail
import io.aravind9643.vxplayer.ui.components.marksOf

/** Lets a row inside padded content reach both screen edges. */
private fun Modifier.bleed(side: Dp) = layout { measurable, constraints ->
    val extra = side.roundToPx() * 2
    val placed = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, placed.height) { placed.place(-extra / 2, 0) }
}

/** The Home and Folders tabs. */
@Composable
fun LibraryScreen(ui: MainUiState, vm: MainViewModel, onRequestPermission: () -> Unit) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    val folder = ui.selectedFolder
    val foldersTab = ui.activeTab == LibraryTab.FOLDERS
    val settings = ui.settings
    var searching by remember { mutableStateOf(ui.searchQuery.isNotBlank()) }
    var choosingView by remember { mutableStateOf(false) }
    val idle by remember(vm) { vm.player.state.map { it.currentVideo == null }.distinctUntilChanged() }.collectAsStateWithLifecycle(true)
    // Inside a folder this picks up where that folder was left; elsewhere, wherever playback stopped.
    val resume = remember(ui.records, ui.lastPlayed, folder) {
        if (folder == null) ui.lastPlayed else folder.videos.filter { (ui.records[it.uriString]?.lastPlayedMs ?: 0L) > 1L }.maxByOrNull { ui.records[it.uriString]!!.lastPlayedMs }
    }
    fun closeSearch() {
        searching = false
        vm.search("")
    }
    fun openSearch() {
        // Folders has no filter row, so a filter left on under Videos would hide results without saying so.
        if (foldersTab) vm.setQuickFilter(QuickFilter.ALL)
        searching = true
    }
    BackHandler(searching) { closeSearch() }

    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection),
        floatingActionButton = {
            if (resume != null && idle && !searching && ui.selection.isEmpty() && ui.hasStoragePermission) {
                val rail = LocalConfiguration.current.screenWidthDp >= 600
                FloatingActionButton(
                    { vm.play(resume, (folder ?: ui.folders.firstOrNull { it.path == resume.folderPath })?.videos ?: listOf(resume)) },
                    if (rail) Modifier.navigationBarsPadding() else Modifier,
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                ) { Icon(Icons.Rounded.PlayArrow, "Resume ${resume.title}", Modifier.size(32.dp)) }
            }
        },
        topBar = {
            AnimatedContent(searching, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "bar") { finding -> when {
                finding -> Surface {
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = ::closeSearch) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Close search") }
                        SearchBox(ui.searchQuery, vm::search, if (folder != null) "Search in ${folder.name}" else "Search videos and folders", focus = true)
                    }
                }
                folder != null -> CoreTopBar(
                    folder.name, scroll, countOf(folder.count, "video"), { vm.openFolder(null) },
                ) { BarActions(vm, folder.videos, ::openSearch) { choosingView = true } }
                else -> CoreTopBar(ui.activeTab.label, scroll) {
                    if (ui.hasStoragePermission) BarActions(vm, if (foldersTab) emptyList() else ui.visibleVideos, ::openSearch) { choosingView = true }
                    else IconButton(onClick = { vm.openPage(Page.SETTINGS) }) { Icon(Icons.Outlined.Settings, "Settings") }
                }
            } }
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { inner ->
        Box(Modifier.padding(inner).fillMaxSize()) {
            if (!ui.hasStoragePermission) {
                EmptyState(
                    Icons.Rounded.VideoLibrary, "See your videos here",
                    "VX Player needs to read the videos on this device. They are never uploaded.",
                    "Allow access", onRequestPermission,
                )
                return@Box
            }
            val pull = rememberPullToRefreshState()
            // A scan often takes a split second, so the indicator would only flash. Keep it long enough to read.
            var pulled by remember { mutableStateOf(false) }
            LaunchedEffect(pulled) { if (pulled) { delay(1_200); pulled = false } }
            val refreshing = ui.isScanning || pulled
            PullToRefreshBox(
                isRefreshing = refreshing, onRefresh = { pulled = true; vm.scanLibrary() }, state = pull,
                indicator = {
                    PullToRefreshDefaults.LoadingIndicator(pull, refreshing, Modifier.align(Alignment.TopCenter))
                },
            ) {
                val padding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)
                when {
                    ui.isScanning && ui.allVideos.isEmpty() ->
                        Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator() }
                    ui.allVideos.isEmpty() -> EmptyState(
                        Icons.Rounded.VideoLibrary, "No videos yet", "Record or download a video, then pull down to look again.",
                    )
                    searching && (folder != null || !foldersTab || ui.searchQuery.isNotBlank()) -> SearchResults(ui, vm, folder, padding) {
                        closeSearch()
                        vm.openFolder(it.path)
                    }
                    // Every video here is in this folder, so its name on each row would be noise.
                    folder != null -> VideoCollection(
                        folder.videos, ui.copy(settings = settings.copy(showFolderName = false)), vm, contentPadding = padding,
                    )
                    foldersTab -> FolderList(ui, vm, padding)
                    else -> VideoCollection(ui.visibleVideos, ui, vm, contentPadding = padding, header = {
                        Column {
                            if (settings.showContinueWatching && ui.quickFilter == QuickFilter.ALL) ContinueShelf(ui, vm)
                            FilterNotice(ui, vm)
                            if (ui.visibleVideos.isEmpty()) NothingFound("No videos match this filter.")
                        }
                    })
                }
            }
        }
    }
    if (choosingView) ViewDialog(ui, vm, folders = foldersTab && folder == null) { choosingView = false }
}

/** Search, how the list looks, and the rest in a menu. [videos] are the ones on screen, if any. */
@Composable
private fun BarActions(vm: MainViewModel, videos: List<VideoItem>, onSearch: () -> Unit, onView: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    IconButton(onSearch) { Icon(Icons.Rounded.Search, "Search") }
    IconButton(onView) { Icon(Icons.Rounded.GridView, "View") }
    Box {
        IconButton({ open = true }) { Icon(Icons.Rounded.MoreVert, "Menu") }
        DropdownMenu(open, { open = false }) {
            @Composable
            fun line(text: String, run: () -> Unit) = DropdownMenuItem({ Text(text) }, {
                open = false
                run()
            })
            if (videos.isNotEmpty()) {
                line("Play all") { vm.play(videos.first(), videos) }
                line("Shuffle") { vm.shuffleAll(videos) }
                line("Select all") { vm.select(videos) }
            }
            line("Refresh", vm::scanLibrary)
            line("Home network") { vm.openPage(Page.NETWORK) }
            line("Network stream") { vm.openPage(Page.STREAMS) }
            line("History") { vm.openPage(Page.HISTORY) }
            line("Settings") { vm.openPage(Page.SETTINGS) }
        }
    }
}

@Composable
private fun NothingFound(text: String) = Text(
    text, Modifier.fillMaxWidth().padding(vertical = 48.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
)

/** Matching folders first, then matching videos. Inside a folder, only what that folder holds. */
@Composable
private fun SearchResults(ui: MainUiState, vm: MainViewModel, inside: VideoFolder?, padding: PaddingValues, onOpen: (VideoFolder) -> Unit) {
    val videos = if (inside == null) ui.visibleVideos else ui.visibleVideos.filter { it.folderPath == inside.path }
    val query = ui.searchQuery.trim()
    val folders = if (inside != null || query.isEmpty()) emptyList() else ui.folders.filter { it.name.contains(query, true) }
    VideoCollection(videos, ui, vm, contentPadding = padding, header = {
        Column {
            folders.forEach { FolderRow(it, ui, null) { onOpen(it) } }
            if (videos.isEmpty() && folders.isEmpty()) NothingFound("Nothing matches. Try another word.")
        }
    })
}

/** How a list looks, all in one dialog. Each pick shows at once behind it. */
@Composable
private fun ViewDialog(ui: MainUiState, vm: MainViewModel, folders: Boolean, onDismiss: () -> Unit) {
    val s = ui.settings
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("View") },
        confirmButton = { TextButton(onDismiss) { Text("Done") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (folders) {
                    Heading("Layout")
                    Segments(listOf("List", "Grid"), if (s.folderGrid) 1 else 0) { i -> vm.edit { it.copy(folderGrid = i == 1) } }
                    SortPicker(FolderSort.entries, s.folderSort) { o -> vm.edit { it.copy(folderSort = o) } }
                } else {
                    val layouts = listOf(LibraryLayout.CLEAN_LIST, LibraryLayout.COMPACT_LIST, LibraryLayout.GRID)
                    Heading("Layout")
                    Segments(layouts.map { it.label }, layouts.indexOf(s.libraryLayout)) { i -> vm.edit { it.copy(libraryLayout = layouts[i]) } }
                    SortPicker(SortOrder.entries, s.sortOrder) { o -> vm.edit { it.copy(sortOrder = o) } }
                    Heading("Fields")
                    FieldTicks(
                        listOfNotNull(
                            Triple("Length", s.showDuration) { on -> vm.edit { it.copy(showDuration = on) } },
                            Triple("Size", s.showSize) { on -> vm.edit { it.copy(showSize = on) } },
                            Triple("Date", s.showDate) { on -> vm.edit { it.copy(showDate = on) } },
                            Triple("Resolution", s.showResolution) { on -> vm.edit { it.copy(showResolution = on) } },
                            Triple("Progress", s.showProgress) { on -> vm.edit { it.copy(showProgress = on) } },
                            // An open folder never repeats its own name.
                            Triple("Folder", s.showFolderName) { on: Boolean -> vm.edit { it.copy(showFolderName = on) } }.takeIf { ui.selectedFolder == null },
                        ),
                    )
                    if (ui.selectedFolder == null) {
                        Heading("Show only")
                        Picks(QuickFilter.entries.map { it.label }, ui.quickFilter.ordinal) { vm.setQuickFilter(QuickFilter.entries[it]) }
                    }
                }
            }
        },
    )
}

@Composable
private fun Heading(text: String) =
    Text(text, Modifier.padding(top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

@Composable
private fun Segments(names: List<String>, selected: Int, onPick: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        names.forEachIndexed { i, name ->
            SegmentedButton(i == selected, { onPick(i) }, SegmentedButtonDefaults.itemShape(i, names.size), icon = {}) { Text(name, maxLines = 1) }
        }
    }
}

@Composable
private fun Picks(names: List<String>, selected: Int, onPick: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEachIndexed { i, name -> FilterChip(i == selected, { onPick(i) }, label = { Text(name) }) }
    }
}

/** What to sort by, then which way round. */
@Composable
private fun <T : Sorting> SortPicker(all: List<T>, current: T, onPick: (T) -> Unit) {
    val kinds = all.groupBy { it.by }
    val ways = kinds.getValue(current.by)
    Heading("Sort")
    Picks(kinds.keys.toList(), kinds.keys.indexOf(current.by)) { i -> kinds.values.elementAt(i).let { if (current !in it) onPick(it.first()) } }
    Segments(ways.map { it.label }, ways.indexOf(current)) { onPick(ways[it]) }
}

@Composable
private fun FieldTicks(fields: List<Triple<String, Boolean, (Boolean) -> Unit>>) = fields.chunked(2).forEach { pair ->
    Row(Modifier.fillMaxWidth()) {
        pair.forEach { (name, on, set) ->
            Row(Modifier.weight(1f).toggleable(on, role = Role.Checkbox, onValueChange = set).heightIn(min = 44.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Checkbox(on, null)
                Text(name, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
    }
}

/** Says why videos are missing from the list, and brings them back. */
@Composable
private fun FilterNotice(ui: MainUiState, vm: MainViewModel) {
    AnimatedVisibility(ui.quickFilter != QuickFilter.ALL) { FilterChip(
        true, { vm.setQuickFilter(QuickFilter.ALL) }, label = { Text(ui.quickFilter.label) }, modifier = Modifier.padding(bottom = 4.dp),
        trailingIcon = { Icon(Icons.Rounded.Close, "Show all videos", Modifier.size(18.dp)) },
    ) }
}

/** Everything half-watched, newest first. */
@Composable
private fun ContinueShelf(ui: MainUiState, vm: MainViewModel) {
    val started = remember(ui.records, ui.libraryVideos) {
        ui.libraryVideos.mapNotNull { v -> ui.records[v.uriString]?.takeIf { it.inProgress }?.let { v to it } }
            .sortedByDescending { it.second.lastPlayedMs }.take(12)
    }
    if (started.isEmpty()) return
    Column(Modifier.padding(bottom = 12.dp)) {
        Text("Continue watching", Modifier.padding(top = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.titleMediumEmphasized)
        LazyRow(Modifier.bleed(16.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(started, key = { it.first.uriString }) { (video, record) ->
                val left = formatDuration(record.durationMs - record.positionMs) + " left"
                val shape = RoundedCornerShape((ui.settings.thumbnailCornerDp + 4).dp)
                Box(
                    Modifier.width(272.dp).aspectRatio(16f / 9f).clip(shape)
                        .clickable(onClickLabel = "Resume") { vm.play(video, ui.libraryVideos) },
                ) {
                    VideoThumbnail(video.uriString, Modifier.fillMaxSize())
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
                    Row(
                        Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 14.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(40.dp).background(Color.White, CircleShape), Alignment.Center) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(video.title, color = Color.White, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(left, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    ThumbnailProgress(record.progress)
                }
            }
        }
    }
}

@Composable
fun PlayAllRow(onPlay: () -> Unit, onShuffle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.Button(onPlay, Modifier.weight(1f)) {
            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
            Text("Play all", Modifier.padding(start = 8.dp))
        }
        androidx.compose.material3.FilledTonalButton(onShuffle, Modifier.weight(1f)) {
            Icon(Icons.Rounded.Shuffle, null, Modifier.size(20.dp))
            Text("Shuffle", Modifier.padding(start = 8.dp))
        }
    }
}

/** A file-manager style row: big folder, name, what is inside. */
@Composable
private fun FolderRow(folder: VideoFolder, ui: MainUiState, onMore: (() -> Unit)?, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val pinned = folder.path in ui.settings.pinnedFolders
    val fresh = remember(folder, ui.records) { folder.videos.count { marksOf(it, ui).isNew } }
    val last = ui.lastPlayed?.folderPath == folder.path
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).combinedClickable(onLongClick = onMore, onLongClickLabel = onMore?.let { "Options" }, onClick = onOpen)
            .padding(vertical = 8.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Folder, null, Modifier.size(56.dp), tint = colors.primary)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (pinned) Icon(Icons.Rounded.PushPin, "Pinned", Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                Text(
                    folder.name, if (last) Modifier.semantics { stateDescription = "Played last" } else Modifier, if (last) colors.primary else Color.Unspecified,
                    style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                countOf(folder.count, "video"), style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (fresh > 0) {
            Surface(shape = CircleShape, color = colors.primary, contentColor = colors.onPrimary) {
                Text("$fresh new", Modifier.padding(horizontal = 10.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium)
            }
        }
        onMore?.let { IconButton(onClick = it) { Icon(Icons.Rounded.MoreVert, "Options for ${folder.name}", tint = colors.onSurfaceVariant) } }
    }
}

@Composable
private fun FolderList(ui: MainUiState, vm: MainViewModel, padding: PaddingValues) {
    var sheet by remember { mutableStateOf<VideoFolder?>(null) }
    var deleting by remember { mutableStateOf<VideoFolder?>(null) }
    Crossfade(ui.settings.folderGrid, label = "layout") { grid -> if (grid) {
        LazyVerticalGrid(
            GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(ui.folders, key = { it.path }) { f ->
                val shape = RoundedCornerShape(ui.settings.thumbnailCornerDp.dp)
                Column(Modifier.animateItem().fillMaxWidth().clip(shape).combinedClickable(onLongClick = { sheet = f }) { vm.openFolder(f.path) }) {
                    // Two slivers behind the cover say "several videos" without a word.
                    val sliver = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
                    Box(Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(0.8f).height(4.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, sliver))
                    Spacer(Modifier.height(2.dp))
                    Box(Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(0.9f).height(4.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, sliver))
                    Spacer(Modifier.height(2.dp))
                    VideoThumbnail(f.videos.first().uriString, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape))
                    Row {
                        Column(Modifier.weight(1f).padding(start = 2.dp, top = 10.dp, bottom = 6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (f.path in ui.settings.pinnedFolders) Icon(Icons.Rounded.PushPin, "Pinned", Modifier.size(14.dp))
                                Text(f.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                "${countOf(f.count, "video")} · ${formatFileSize(f.totalSizeBytes)}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { sheet = f }) {
                            Icon(Icons.Rounded.MoreVert, "Options for ${f.name}", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            items(ui.folders, key = { it.path }) { f ->
                Box(Modifier.animateItem()) { FolderRow(f, ui, { sheet = f }) { vm.openFolder(f.path) } }
            }
        }
    } }
    sheet?.let { f ->
        val pinned = f.path in ui.settings.pinnedFolders
        val actions = listOf(
            Triple(Icons.Rounded.FolderOpen, "Open") { vm.openFolder(f.path) },
            Triple(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play all") { vm.play(f.videos.first(), f.videos) },
            Triple(Icons.Rounded.Shuffle, "Shuffle") { vm.shuffleAll(f.videos) },
            Triple(Icons.Rounded.PushPin, if (pinned) "Unpin" else "Pin to top") { vm.togglePinned(f) },
            Triple(Icons.Rounded.CheckCircle, "Mark all watched") { vm.setWatched(f.videos, true) },
            Triple(Icons.Rounded.AddToHomeScreen, "Add to home screen") { vm.pinFolder(f) },
            Triple(Icons.Rounded.VisibilityOff, "Hide this folder") { vm.hideFolder(f) },
            Triple(Icons.Rounded.Delete, "Delete all videos") { deleting = f },
        )
        ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp)) {
                MenuTitle(f.name, "${f.path}\n${countOf(f.count, "video")} · ${formatDuration(f.totalDurationMs)} · ${formatFileSize(f.totalSizeBytes)}")
                actions.forEach { (icon, label, run) ->
                    MenuRow(icon, label, if (icon == Icons.Rounded.Delete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) {
                        sheet = null
                        run()
                    }
                }
            }
        }
    }
    deleting?.let { f ->
        ConfirmDialog(
            "Delete ${countOf(f.count, "video")}?", "Every video in “${f.name}” is removed from your device for good.", "Delete", { deleting = null },
            icon = Icons.Rounded.Delete, destructive = true,
        ) { vm.deleteVideos(f.videos) }
    }
}

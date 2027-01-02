@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.ui.tools

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import io.aravind9643.core.ui.components.CoreTopBar
import android.os.StatFs
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.aravind9643.vxplayer.data.VideoLibraryScanner
import io.aravind9643.vxplayer.model.countOf
import io.aravind9643.vxplayer.model.LibraryLayout
import io.aravind9643.vxplayer.model.SavedStream
import io.aravind9643.vxplayer.model.formatFileSize
import io.aravind9643.vxplayer.ui.HaloUiState
import io.aravind9643.vxplayer.ui.HaloViewModel
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.SectionLabel
import io.aravind9643.vxplayer.ui.components.VideoCollection

@Composable
fun PageScaffold(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    actions: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = { CoreTopBar(title, scroll, subtitle, onBack) { actions() } },
        content = content,
    )
}

private val listPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp)

private enum class Shelf(val label: String, val hint: String) {
    LARGE("Large", "Files over 500 MB, biggest first"),
    FINISHED("Watched", "Videos you finished"),
    DUPLICATES("Duplicates", "Extra copies with the same size and length. The oldest copy is not listed"),
    UNWATCHED("Never opened", "Oldest first"),
}

@Composable
fun MediaManagerPage(ui: HaloUiState, vm: HaloViewModel, onBack: () -> Unit) {
    var shelf by rememberSaveable { mutableStateOf(Shelf.LARGE) }
    val library = ui.libraryVideos
    val shown = remember(shelf, library, ui.records) {
        when (shelf) {
            Shelf.LARGE -> library.filter { it.sizeBytes > 500L * 1024 * 1024 }.sortedByDescending { it.sizeBytes }
            Shelf.FINISHED -> library.filter { HaloViewModel.isWatched(ui.records[it.uriString]) }.sortedByDescending { it.sizeBytes }
            Shelf.DUPLICATES -> VideoLibraryScanner.findDuplicates(library).flatMap { it.drop(1) }
            Shelf.UNWATCHED -> library.filter { ui.records[it.uriString]?.playCount in listOf(null, 0) }.sortedBy { it.dateAddedSec }
        }
    }
    val storage = remember { runCatching { StatFs(android.os.Environment.getExternalStorageDirectory().path) }.getOrNull() }
    PageScaffold("Storage", onBack) { inner ->
        VideoCollection(
            shown, ui.copy(settings = ui.settings.copy(libraryLayout = LibraryLayout.CLEAN_LIST, showSize = true)), vm,
            Modifier.padding(inner), listPadding,
            header = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (storage != null && storage.totalBytes > 0) {
                        val used = storage.totalBytes - storage.availableBytes
                        Card(
                            Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
                            colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer),
                        ) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("${formatFileSize(storage.availableBytes)} free", style = MaterialTheme.typography.headlineSmallEmphasized)
                                LinearProgressIndicator(progress = { used.toFloat() / storage.totalBytes }, modifier = Modifier.fillMaxWidth())
                                Text(
                                    "Videos use ${formatFileSize(library.sumOf { it.sizeBytes })} of ${formatFileSize(storage.totalBytes)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Shelf.entries.forEach { FilterChip(shelf == it, { shelf = it }, { Text(it.label) }) }
                    }
                    Text(
                        if (shown.isEmpty()) "Nothing here." else "${shelf.hint} · ${formatFileSize(shown.sumOf { it.sizeBytes })}",
                        Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
        )
    }
}

@Composable
fun StreamsPage(ui: HaloUiState, vm: HaloViewModel, onBack: () -> Unit) {
    var url by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    val streams = ui.settings.streams
    fun change(edit: (List<SavedStream>) -> List<SavedStream>) = vm.edit { it.copy(streams = edit(it.streams)) }
    PageScaffold("Network streams", onBack, "HTTP, HLS and DASH") { inner ->
        LazyColumn(
            Modifier.padding(inner).fillMaxSize(), contentPadding = listPadding,
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("Address") }, placeholder = { Text("https://") }, singleLine = true)
                    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name (optional)") }, singleLine = true)
                    Button({ vm.playStream(url, name.trim()) }, Modifier.fillMaxWidth(), enabled = url.isNotBlank()) {
                        Icon(Icons.Rounded.PlayArrow, null)
                        Text("Play", Modifier.padding(start = 8.dp))
                    }
                }
            }
            if (streams.isNotEmpty()) item { SectionLabel("Saved") }
            itemsIndexed(streams, key = { _, s -> s.url }) { i, s ->
                ActionRow(
                    Icons.Rounded.Podcasts, s.title, i, streams.size, Modifier.animateItem(), subtitle = s.url,
                    trailing = {
                        Row {
                            IconButton(onClick = {
                                change { list -> list.map { if (it.url == s.url) it.copy(favorite = !it.favorite) else it }.sortedByDescending { it.favorite } }
                            }) { Icon(if (s.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (s.favorite) "Unstar" else "Star") }
                            IconButton(onClick = { change { list -> list.filterNot { it.url == s.url } } }) { Icon(Icons.Rounded.Close, "Remove ${s.title}") }
                        }
                    },
                ) { vm.playStream(s.url, s.title) }
            }
        }
    }
}

@Composable
fun StatisticsPage(ui: HaloUiState, onBack: () -> Unit) {
    val records = ui.records.values.filterNot { it.isSong }
    val totalMinutes = records.sumOf { it.watchedMs } / 60_000
    val folders = records.groupBy { it.folder.ifBlank { "Other" } }.mapValues { (_, r) -> r.sumOf { it.watchedMs } }
        .filterValues { it >= 60_000 }.toList().sortedByDescending { it.second }.take(5)
    val top = records.filter { it.playCount > 0 }.sortedByDescending { it.playCount }.take(5)
    fun time(minutes: Long) = if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
    PageScaffold("Statistics", onBack, "Counted on this device only") { inner ->
        LazyColumn(
            Modifier.padding(inner).navigationBarsPadding(), contentPadding = listPadding,
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        time(totalMinutes) to "watched",
                        "${records.count { it.watched }}" to "finished",
                        "${records.sumOf { it.playCount }}" to "plays",
                    ).forEach { (value, label) ->
                        Card(Modifier.weight(1f), shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.padding(16.dp)) {
                                Text(value, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(label, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            if (top.isNotEmpty()) item { SectionLabel("Most played") }
            itemsIndexed(top) { i, r -> ActionRow(Icons.Rounded.PlayArrow, r.title, i, top.size, subtitle = "${countOf(r.playCount, "play")}") {} }
            if (folders.isNotEmpty()) item { SectionLabel("Time by folder") }
            if (folders.isNotEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            folders.forEach { (name, ms) ->
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row {
                                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                        Text(time(ms / 60_000), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    LinearProgressIndicator({ ms.toFloat() / folders.first().second }, Modifier.fillMaxWidth(), drawStopIndicator = {})
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

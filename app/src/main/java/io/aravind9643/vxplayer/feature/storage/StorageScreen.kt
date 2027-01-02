@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.storage

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import io.aravind9643.core.ui.components.CorePage
import android.os.StatFs
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.formatFileSize
import io.aravind9643.core.ui.components.EmptyState
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.local.VideoLibraryScanner
import io.aravind9643.vxplayer.data.model.LibraryLayout
import io.aravind9643.vxplayer.ui.components.VideoCollection

private val listPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp)

private enum class Shelf(val label: String, val hint: String) {
    LARGE("Large", "Files over 500 MB, biggest first"),
    FINISHED("Watched", "Videos you finished"),
    DUPLICATES("Duplicates", "Extra copies with the same size and length. The oldest copy is not listed"),
    UNWATCHED("Never opened", "Oldest first"),
}

@Composable
fun StorageScreen(ui: MainUiState, vm: MainViewModel, onBack: () -> Unit) {
    var shelf by rememberSaveable { mutableStateOf(Shelf.LARGE) }
    val library = ui.libraryVideos
    val shown = remember(shelf, library, ui.records) {
        when (shelf) {
            Shelf.LARGE -> library.filter { it.sizeBytes > 500L * 1024 * 1024 }.sortedByDescending { it.sizeBytes }
            Shelf.FINISHED -> library.filter { MainViewModel.isWatched(ui.records[it.uriString]) }.sortedByDescending { it.sizeBytes }
            Shelf.DUPLICATES -> VideoLibraryScanner.findDuplicates(library).flatMap { it.drop(1) }
            Shelf.UNWATCHED -> library.filter { ui.records[it.uriString]?.playCount in listOf(null, 0) }.sortedBy { it.dateAddedSec }
        }
    }
    val storage = remember { runCatching { StatFs(android.os.Environment.getExternalStorageDirectory().path) }.getOrNull() }
    CorePage("Storage", onBack) { inner ->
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
                    if (shown.isEmpty()) EmptyState(Icons.Rounded.CheckCircle, "Nothing here", shelf.hint, fill = false)
                    else Text(
                        "${shelf.hint} · ${formatFileSize(shown.sumOf { it.sizeBytes })}",
                        Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
        )
    }
}

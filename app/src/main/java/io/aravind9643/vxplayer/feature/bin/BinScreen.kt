package io.aravind9643.vxplayer.feature.bin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.countOf
import io.aravind9643.core.format.formatFileSize
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.CorePage
import io.aravind9643.core.ui.components.ConfirmDialog
import io.aravind9643.core.ui.components.EmptyState
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.local.BinnedFile
import io.aravind9643.vxplayer.data.local.RecycleBin

@Composable
fun BinScreen(ui: MainUiState, vm: MainViewModel, onBack: () -> Unit) {
    val files = ui.bin
    var deleting by remember { mutableStateOf<List<BinnedFile>>(emptyList()) }
    CorePage("Recycle bin", onBack, subtitle = if (files.isEmpty()) null else "${countOf(files.size, "file")} · ${formatFileSize(files.sumOf { it.sizeBytes })}") { inner ->
        if (files.isEmpty()) {
            Column(Modifier.padding(inner)) {
                EmptyState(Icons.Rounded.Delete, "The bin is empty", "Videos you delete stay here for 30 days, so you can bring them back.")
            }
            return@CorePage
        }
        LazyColumn(
            Modifier.padding(inner).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item {
                Row(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({ vm.restoreFromBin(files) }) { Text("Restore all") }
                    OutlinedButton({ deleting = files }) { Text("Empty the bin") }
                }
            }
            itemsIndexed(files, key = { _, f -> f.uri }) { i, f ->
                val days = RecycleBin.daysLeft(f.expiresSec)
                ActionRow(
                    if (f.isAudio) Icons.Rounded.MusicNote else Icons.Rounded.Movie, f.name, i, files.size, Modifier.animateItem(),
                    subtitle = "${formatFileSize(f.sizeBytes)} · " + if (days == 0) "goes today" else "${countOf(days, "day")} left",
                    trailing = {
                        Row {
                            IconButton({ vm.restoreFromBin(listOf(f)) }) { Icon(Icons.Rounded.RestoreFromTrash, "Restore ${f.name}") }
                            IconButton({ deleting = listOf(f) }) { Icon(Icons.Rounded.DeleteForever, "Delete ${f.name} for good", tint = MaterialTheme.colorScheme.error) }
                        }
                    },
                ) { vm.restoreFromBin(listOf(f)) }
            }
        }
    }
    if (deleting.isNotEmpty()) {
        val files = deleting
        ConfirmDialog(
            if (files.size == 1) "Delete this file for good?" else "Delete ${files.size} files for good?", "Nothing can bring them back after this.", "Delete", { deleting = emptyList() },
            icon = Icons.Rounded.DeleteForever, destructive = true,
        ) { vm.deleteFromBin(files) }
    }
}

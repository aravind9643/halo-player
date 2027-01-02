@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.history

import io.aravind9643.core.ui.components.CoreTopBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MediumFlexibleTopAppBar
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
import io.aravind9643.core.format.formatDuration
import io.aravind9643.core.ui.components.ConfirmDialog
import io.aravind9643.core.ui.components.EmptyState
import io.aravind9643.core.ui.components.SectionLabel
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.local.HistoryStore
import io.aravind9643.vxplayer.data.model.LibraryLayout
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.data.model.VideoRecord
import io.aravind9643.vxplayer.ui.components.VideoListRow
import io.aravind9643.vxplayer.ui.components.VideoMarks

private fun VideoRecord.asItem() = VideoItem(
    uri.hashCode().toLong(), title.ifBlank { "Video" }, title, uri, "::history", folder, durationMs, 0L, 0, 0, "video/*", 0L, 0L, isStream,
)

@Composable
fun HistoryScreen(ui: MainUiState, vm: MainViewModel, onBack: () -> Unit) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    var clearing by remember { mutableStateOf(false) }
    val history = remember(ui.records) { ui.history }
    val groups = remember(history) {
        val now = System.currentTimeMillis()
        history.groupBy {
            when (HistoryStore.daysAgo(it.lastPlayedMs, now)) {
                0L -> "Today"
                1L -> "Yesterday"
                in 2L..6L -> "This week"
                else -> "Earlier"
            }
        }
    }
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            CoreTopBar("History", scroll, if (ui.settings.saveHistory) null else "Paused in Settings", onBack) {
                if (history.isNotEmpty()) IconButton(onClick = { clearing = true }) { Icon(Icons.Rounded.DeleteSweep, "Clear history") }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        if (history.isEmpty()) {
            EmptyState(Icons.Rounded.History, "Nothing watched yet", "Videos you play show up here with the place you stopped.")
            return@Scaffold
        }
        LazyColumn(
            Modifier.padding(inner).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            groups.forEach { (label, records) ->
                item(key = label) { SectionLabel(label) }
                itemsIndexed(records, key = { _, r -> r.uri }) { i, r ->
                    val status = when {
                        r.isStream -> "Network stream"
                        r.watched -> "Watched"
                        else -> "${formatDuration(r.positionMs)} of ${formatDuration(r.durationMs)}"
                    }
                    VideoListRow(
                        ui.videoFor(r.uri) ?: r.asItem(), VideoMarks(record = r),
                        ui.settings.copy(libraryLayout = LibraryLayout.CLEAN_LIST), i, records.size,
                        onClick = { vm.playRecord(r) }, onLongClick = null, onMore = null, modifier = Modifier.animateItem(), supporting = status,
                        trailing = {
                            IconButton(onClick = { vm.removeFromHistory(r.uri) }) { Icon(Icons.Rounded.Close, "Remove ${r.title} from history") }
                        },
                    )
                }
            }
        }
    }
    if (clearing) {
        ConfirmDialog(
            "Clear history?", "Resume points and watched marks are removed. Your videos and bookmarks stay.", "Clear", { clearing = false },
            icon = Icons.Rounded.DeleteSweep, destructive = true, onConfirm = vm::clearHistory,
        )
    }
}

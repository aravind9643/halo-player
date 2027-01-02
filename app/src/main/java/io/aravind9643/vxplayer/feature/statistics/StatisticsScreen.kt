@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.statistics

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import io.aravind9643.core.ui.components.CorePage
import io.aravind9643.core.ui.components.InfoRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.countOf
import io.aravind9643.core.format.formatSpan
import io.aravind9643.core.ui.motion.arrive
import io.aravind9643.core.ui.components.SectionLabel
import io.aravind9643.vxplayer.app.MainUiState

private val listPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp)

@Composable
fun StatisticsScreen(ui: MainUiState, onBack: () -> Unit) {
    val records = ui.records.values.filterNot { it.isSong }
    val totalMinutes = records.sumOf { it.watchedMs } / 60_000
    val folders = records.groupBy { it.folder.ifBlank { "Other" } }.mapValues { (_, r) -> r.sumOf { it.watchedMs } }
        .filterValues { it >= 60_000 }.toList().sortedByDescending { it.second }.take(5)
    val top = records.filter { it.playCount > 0 }.sortedByDescending { it.playCount }.take(5)
    fun time(minutes: Long) = formatSpan(minutes * 60_000)
    CorePage("Statistics", onBack, subtitle = "Counted on this device only") { inner ->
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
            itemsIndexed(top) { i, r -> InfoRow(r.title, i, top.size, Modifier.arrive(i), subtitle = countOf(r.playCount, "play"), leading = { Icon(Icons.Rounded.PlayArrow, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }) }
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

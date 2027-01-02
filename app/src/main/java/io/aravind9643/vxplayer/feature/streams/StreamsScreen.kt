@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.streams

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import io.aravind9643.core.ui.components.CorePage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.SectionLabel
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.model.SavedStream

private val listPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp)

@Composable
fun StreamsScreen(ui: MainUiState, vm: MainViewModel, onBack: () -> Unit) {
    var url by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    val streams = ui.settings.streams
    fun change(edit: (List<SavedStream>) -> List<SavedStream>) = vm.edit { it.copy(streams = edit(it.streams)) }
    CorePage("Network streams", onBack, subtitle = "HTTP, HLS and DASH") { inner ->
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

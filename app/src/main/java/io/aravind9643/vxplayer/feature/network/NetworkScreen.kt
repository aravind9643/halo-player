@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package io.aravind9643.vxplayer.feature.network

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.aravind9643.core.format.formatFileSize
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.ConfirmDialog
import io.aravind9643.core.ui.components.EmptyState
import io.aravind9643.core.ui.components.SectionLabel
import io.aravind9643.core.ui.components.CorePage
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.local.VideoLibraryScanner
import io.aravind9643.vxplayer.data.remote.network.NetworkServer
import io.aravind9643.vxplayer.data.remote.network.ServerKind

private val around = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp)

private fun ServerKind.icon() = when (this) {
    ServerKind.SMB -> Icons.Rounded.Computer
    ServerKind.FTP -> Icons.Rounded.Dns
    ServerKind.WEBDAV -> Icons.Rounded.Cloud
}

/** Videos on other machines at home: the list of servers, and the folders of the one that is open. */
@Composable
fun NetworkScreen(ui: MainUiState, vm: MainViewModel, onBack: () -> Unit) {
    val place = ui.network
    if (place == null) return ServerList(ui, vm, onBack)
    BackHandler { vm.leaveNetworkFolder() }
    val subtitle = if (place.trail.size > 1) place.server.title else null
    CorePage(place.trail.last().second, vm::leaveNetworkFolder, subtitle = subtitle, actions = { IconButton(vm::reloadNetworkFolder) { Icon(Icons.Rounded.Refresh, "Refresh") } }) { inner ->
        Box(Modifier.padding(inner).fillMaxSize()) {
            when {
                place.error != null -> EmptyState(place.server.kind.icon(), "Could not open this folder", place.error, "Try again", vm::reloadNetworkFolder)
                place.loading -> LoadingIndicator(Modifier.align(Alignment.Center))
                place.entries.isEmpty() -> EmptyState(Icons.Rounded.Folder, "No videos here", "This folder has no videos, music or other folders in it.")
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = around, verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    itemsIndexed(place.entries, key = { _, e -> e.path }) { i, e ->
                        ActionRow(
                            when {
                                e.isFolder -> Icons.Rounded.Folder
                                VideoLibraryScanner.isSoundFile(e.name) -> Icons.Rounded.MusicNote
                                else -> Icons.Rounded.Movie
                            },
                            e.name, i, place.entries.size, subtitle = if (e.isFolder || e.sizeBytes <= 0) null else formatFileSize(e.sizeBytes),
                        ) { if (e.isFolder) vm.openNetworkFolder(e) else vm.playNetworkFile(e) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerList(ui: MainUiState, vm: MainViewModel, onBack: () -> Unit) {
    val servers by vm.servers.all.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<NetworkServer?>(null) }
    var removing by remember { mutableStateOf<NetworkServer?>(null) }
    CorePage("Home network", onBack, subtitle = "Videos on your computers and NAS") { inner ->
        LazyColumn(Modifier.padding(inner).fillMaxSize(), contentPadding = around, verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            itemsIndexed(servers, key = { _, s -> s.id }) { i, s ->
                ActionRow(
                    s.kind.icon(), s.title, i, servers.size, Modifier.animateItem(), subtitle = listOf(s.kind.label, s.host + if (s.path.isBlank()) "" else "/${s.path}").joinToString(" · "),
                    trailing = {
                        Row {
                            IconButton({ editing = s }) { Icon(Icons.Rounded.Edit, "Change ${s.title}") }
                            IconButton({ removing = s }) { Icon(Icons.Rounded.Delete, "Remove ${s.title}") }
                        }
                    },
                ) { vm.openServer(s) }
            }
            item { SectionLabel("Add") }
            item { ActionRow(Icons.Rounded.Add, "Add a server", 0, 2, subtitle = "Windows share, NAS, FTP or WebDAV") { editing = NetworkServer() } }
            item {
                ActionRow(
                    Icons.Rounded.WifiFind, "Look for computers", 1, 2, enabled = !ui.searchingNetwork,
                    subtitle = if (ui.searchingNetwork) "Looking on your Wi-Fi…" else "Finds the ones that share folders",
                ) { vm.findComputers() }
            }
            val found = ui.foundComputers.orEmpty().filter { f -> servers.none { it.host == f.host } }
            if (ui.foundComputers != null && !ui.searchingNetwork) item { SectionLabel(if (found.isEmpty()) "No other computers found" else "Found") }
            itemsIndexed(found, key = { _, s -> "found:" + s.host }) { i, s ->
                ActionRow(s.kind.icon(), s.title, i, found.size, Modifier.animateItem(), subtitle = s.host) { editing = s }
            }
        }
    }
    editing?.let { first -> ServerDialog(first, servers.none { it.id == first.id }, { editing = null }) { vm.saveServer(it) } }
    removing?.let { s -> ConfirmDialog("Remove ${s.title}?", "Its videos stay where they are. VX Player only forgets the address and password.", "Remove", { removing = null }, icon = Icons.Rounded.Delete, destructive = true) { vm.servers.remove(s.id) } }
}

@Composable
internal fun ServerDialog(first: NetworkServer, isNew: Boolean, onDismiss: () -> Unit, onSave: (NetworkServer) -> Unit) {
    var server by remember { mutableStateOf(first) }
    var port by remember { mutableStateOf(if (first.port > 0) "${first.port}" else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add a server" else "Change the server") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    ServerKind.entries.forEach { k -> FilterChip(server.kind == k, { server = server.copy(kind = k) }, { Text(k.label) }) }
                }
                OutlinedTextField(
                    server.host, { server = server.copy(host = it) }, Modifier.fillMaxWidth(), label = { Text("Address") }, singleLine = true,
                    placeholder = { Text("192.168.1.20") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        server.path, { server = server.copy(path = it) }, Modifier.weight(1f), label = { Text(if (server.kind == ServerKind.SMB) "Share (optional)" else "Folder (optional)") }, singleLine = true,
                    )
                    OutlinedTextField(
                        port, { port = it.filter(Char::isDigit).take(5) }, Modifier.width(96.dp), label = { Text("Port") }, singleLine = true,
                        placeholder = { Text("${server.copy(port = 0).realPort}") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                OutlinedTextField(server.user, { server = server.copy(user = it) }, Modifier.fillMaxWidth(), label = { Text("User name (empty for guest)") }, singleLine = true)
                OutlinedTextField(
                    server.password, { server = server.copy(password = it) }, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                OutlinedTextField(server.name, { server = server.copy(name = it) }, Modifier.fillMaxWidth(), label = { Text("Name (optional)") }, singleLine = true)
                if (server.kind != ServerKind.SMB) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Secure connection", Modifier.weight(1f))
                        Switch(server.secure, { server = server.copy(secure = it) })
                    }
                    if (!server.secure && server.password.isNotEmpty()) {
                        Text("Without it, others on the same network could read the password.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            Button({
                onSave(NetworkServer.parseAddress(server.host, server.copy(user = server.user.trim(), name = server.name.trim(), port = port.toIntOrNull() ?: 0)))
                onDismiss()
            }, enabled = NetworkServer.parseAddress(server.host, server).host.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

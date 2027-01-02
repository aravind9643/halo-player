@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package io.aravind9643.vxplayer.feature.player.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.formatDuration
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.motion.pop
import kotlin.math.roundToInt
import io.aravind9643.vxplayer.data.remote.cast.TvDevice
import io.aravind9643.vxplayer.data.remote.cast.TvSearch
import io.aravind9643.vxplayer.data.remote.cast.TvState
import io.aravind9643.vxplayer.ui.components.PlayPauseIcon

@Composable
internal fun ColumnScope.TvSheet(search: TvSearch, onFind: () -> Unit, onPick: (TvDevice) -> Unit) {
    LaunchedEffect(Unit) { onFind() }
    val devices = search.devices.orEmpty()
    devices.forEachIndexed { i, d -> ActionRow(Icons.Rounded.Tv, d.name, i, devices.size, Modifier.padding(bottom = 2.dp)) { onPick(d) } }
    if (search.running) {
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            LoadingIndicator(Modifier.size(32.dp))
            Text("Looking for TVs on your Wi-Fi…")
        }
    } else {
        if (devices.isEmpty()) {
            Text(
                "No TV found. It has to be on, in the same Wi-Fi as this phone, and able to play over DLNA. Most smart TVs can. Chromecast sticks use another way that VX Player does not support.",
                Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ActionRow(Icons.Rounded.Refresh, "Look again", 0, 1, Modifier.padding(top = 8.dp), onClick = onFind)
    }
}

/** The phone as a remote control, in the place of the picture. */
@Composable
internal fun TvRemote(
    state: TvState, onPlayPause: () -> Unit, onSeek: (Long) -> Unit, onVolume: (Int) -> Unit, onStop: () -> Unit, onLeave: () -> Unit,
) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    var volume by remember { mutableStateOf<Float?>(null) }
    val length = state.durationMs.coerceAtLeast(1)
    val wide = isWideScreen()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Column(
                Modifier.align(Alignment.Center).widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                Arrangement.spacedBy(if (wide) 8.dp else 20.dp), Alignment.CenterHorizontally,
            ) {
                if (!wide) Box(
                    Modifier.size(120.dp).pop(state.isPlaying).background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.extraLarge), Alignment.Center,
                ) { Icon(Icons.Rounded.Tv, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(state.title, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    Text((if (state.starting) "Starting on " else "Playing on ") + state.device.name, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
                Column(Modifier.fillMaxWidth()) {
                    Slider(
                        dragged ?: (state.positionMs.toFloat() / length).coerceIn(0f, 1f), { dragged = it }, Modifier.semantics { contentDescription = "Place in the video" },
                        enabled = state.durationMs > 0, onValueChangeFinished = {
                            dragged?.let { onSeek((it * length).toLong()) }
                            dragged = null
                        },
                    )
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        val style = MaterialTheme.typography.labelLarge
                        SteadyText(formatDuration(dragged?.let { (it * length).toLong() } ?: state.positionMs), style)
                        SteadyText(formatDuration(state.durationMs), style)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ onSeek(state.positionMs - 10_000) }) { Icon(Icons.Rounded.Replay10, "Back 10 seconds", Modifier.size(32.dp)) }
                    FilledIconButton(onPlayPause, Modifier.size(72.dp)) { PlayPauseIcon(state.isPlaying, Modifier.size(36.dp)) }
                    IconButton({ onSeek(state.positionMs + 10_000) }) { Icon(Icons.Rounded.Forward10, "Forward 10 seconds", Modifier.size(32.dp)) }
                }
                state.volume?.let { level ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, null)
                        Slider(
                            volume ?: level.toFloat(), { volume = it }, Modifier.weight(1f).semantics { contentDescription = "TV volume" }, valueRange = 0f..100f,
                            onValueChangeFinished = {
                                volume?.let { onVolume(it.roundToInt()) }
                                volume = null
                            },
                        )
                    }
                }
                OutlinedButton(onStop) { Text("Back to the phone") }
            }
            IconButton(onLeave, Modifier.align(Alignment.TopStart).padding(4.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Close player") }
        }
    }
}

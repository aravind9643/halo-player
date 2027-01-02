@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package io.aravind9643.vxplayer.feature.player.components

import androidx.compose.ui.unit.sp
import android.net.Uri
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.foundation.layout.size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.formatDuration
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.SectionLabel
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.LoopMode
import io.aravind9643.vxplayer.data.model.OrientationMode
import io.aravind9643.vxplayer.data.model.PicturePreset
import io.aravind9643.vxplayer.data.model.PlaybackUiState
import io.aravind9643.vxplayer.data.remote.OnlineSubtitle
import androidx.compose.material.icons.rounded.SubtitlesOff
import io.aravind9643.vxplayer.data.model.ChannelMode
import io.aravind9643.vxplayer.data.model.SubtitleStyleSettings

@Composable
internal fun ColumnScope.AudioSheet(state: PlaybackUiState, settings: AppSettings, vm: MainViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::loadExternalAudio) }
    if (state.audioTracks.isEmpty()) Text("This video has no sound track.", Modifier.padding(8.dp))
    TrackRows(state.audioTracks, true) { vm.player.selectTrack(it) }
    SectionLabel("Add")
    ActionRow(Icons.Rounded.FileOpen, "Open an audio file", 0, 1, subtitle = state.externalAudioName) { picker.launch(arrayOf("audio/*", "video/*")) }
    SectionLabel("Sound")
    if (settings.volumeBoostEnabled) {
        LabeledSlider("Boost", state.boostLevelPercent.toFloat(), 100f..settings.maxBoostPercent.toFloat(), "${state.boostLevelPercent}%", 5f) {
            vm.player.setBoostPercent(it.roundToInt())
        }
    }
    LabeledSlider("Delay", settings.audioDelayMs.toFloat(), -1000f..1000f, "${settings.audioDelayMs} ms", 25f) { v ->
        vm.edit { it.copy(audioDelayMs = v.roundToInt()) }
    }
    Text("Channels", Modifier.padding(8.dp))
    Choices(ChannelMode.entries, settings.equalizer.channelMode) { mode -> vm.edit { it.copy(equalizer = it.equalizer.copy(channelMode = mode)) } }
}

@Composable
internal fun ColumnScope.SubtitleSheet(state: PlaybackUiState, settings: AppSettings, vm: MainViewModel, onSearch: () -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::loadExternalSubtitle) }
    val secondPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::loadSecondSubtitle) }
    val style = settings.subtitleStyle
    fun change(edit: SubtitleStyleSettings.() -> SubtitleStyleSettings) = vm.edit { it.copy(subtitleStyle = it.subtitleStyle.edit()) }
    ActionRow(Icons.Rounded.SubtitlesOff, "Off", 0, 1, selected = state.subtitlesDisabled) { vm.player.disableSubtitles() }
    state.externalSubtitleName?.let { ActionRow(Icons.Rounded.Subtitles, it, 0, 1, selected = !state.subtitlesDisabled) {} }
    TrackRows(state.subtitleTracks, !state.subtitlesDisabled && state.externalSubtitleName == null) { vm.player.selectTrack(it) }
    val others = state.subtitleFiles.filter { Uri.parse(it).lastPathSegment != state.externalSubtitleName }
    others.forEachIndexed { i, path -> ActionRow(Icons.Rounded.Subtitles, Uri.parse(path).lastPathSegment.orEmpty(), i, others.size) { vm.loadExternalSubtitle(Uri.parse(path)) } }
    SectionLabel("Add")
    ActionRow(Icons.Rounded.FileOpen, "Open a subtitle file", 0, 2) { picker.launch(arrayOf("*/*")) }
    ActionRow(Icons.Rounded.CloudDownload, "Search OpenSubtitles", 1, 2, onClick = onSearch)
    SectionLabel("Second subtitles, at the top")
    val seconds = state.subtitleFiles.filter { Uri.parse(it).lastPathSegment != state.secondSubtitleName }
    state.secondSubtitleName?.let { name ->
        ActionRow(
            Icons.Rounded.Subtitles, name, 0, 1, selected = true, trailing = { Icon(Icons.Rounded.Close, "Remove") },
        ) { vm.player.clearSecondSubtitles() }
    }
    seconds.forEachIndexed { i, path ->
        ActionRow(Icons.Rounded.Subtitles, Uri.parse(path).lastPathSegment.orEmpty(), i, seconds.size + 1) { vm.loadSecondSubtitle(Uri.parse(path)) }
    }
    ActionRow(Icons.Rounded.FileOpen, "Open a second file", seconds.size, seconds.size + 1) { secondPicker.launch(arrayOf("*/*")) }
    SectionLabel("Timing and size")
    LabeledSlider("Delay", style.delayMs.toFloat(), -10_000f..10_000f, String.format(Locale.ROOT, "%+.1f s", style.delayMs / 1000f), 100f) {
        change { copy(delayMs = it.toLong()) }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
        listOf(-500L, -100L, 100L, 500L).forEach { d ->
            TextButton(onClick = { change { copy(delayMs = delayMs + d) } }) { Text(String.format(Locale.ROOT, "%+.1f s", d / 1000f)) }
        }
        TextButton(onClick = { change { copy(delayMs = 0, speed = 1f) } }) { Text("Reset") }
    }
    LabeledSlider("Timing speed", style.speed, 0.9f..1.1f, String.format(Locale.ROOT, "%.3f×", style.speed), 0.001f) { change { copy(speed = it) } }
    LabeledSlider("Text size", style.fontSizeSp, 12f..40f, "${style.fontSizeSp.toInt()} sp", 1f) { change { copy(fontSizeSp = it) } }
    LabeledSlider("Height", style.bottomPaddingDp, 0f..200f, "${style.bottomPaddingDp.toInt()} dp", 4f) { change { copy(bottomPaddingDp = it) } }
}

@Composable
internal fun ColumnScope.OnlineSubtitleSheet(state: PlaybackUiState, settings: AppSettings, vm: MainViewModel, onDone: () -> Unit) {
    if (vm.subtitles.apiKey.isBlank()) {
        Text(
            "Searching needs a free API key from opensubtitles.com. Add it under Settings, Subtitles.", Modifier.padding(8.dp),
        )
        return
    }
    // The name of a vault video stays out of the search until the user types something.
    var query by remember { mutableStateOf(state.currentVideo?.takeIf { !it.isPrivate }?.title.orEmpty()) }
    var language by remember { mutableStateOf(settings.preferredSubtitleLanguage.ifBlank { Locale.getDefault().language.ifBlank { "en" } }) }
    var results by remember { mutableStateOf<List<OnlineSubtitle>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun run(block: suspend () -> Unit) {
        busy = true
        message = null
        scope.launch {
            block()
            busy = false
        }
    }
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(language, { language = it.take(5) }, Modifier.width(140.dp), label = { Text("Language code") }, singleLine = true)
        Button(enabled = query.isNotBlank() && !busy, onClick = {
            run { vm.searchSubtitles(query, language).onSuccess { results = it }.onFailure { message = it.message ?: "Search failed" } }
        }) {
            Icon(Icons.Rounded.Search, null)
            Text("Search", Modifier.padding(start = 8.dp))
        }
    }
    if (busy) LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
    message?.let { Text(it, Modifier.padding(8.dp), color = MaterialTheme.colorScheme.error) }
    results?.let { list ->
        if (list.isEmpty()) Text("No subtitles found.", Modifier.padding(8.dp))
        list.forEachIndexed { i, sub ->
            ActionRow(
                Icons.Rounded.CloudDownload, sub.name, i, list.size, enabled = !busy,
                subtitle = listOfNotNull("Matches this file".takeIf { sub.exactMatch }, sub.language, "${sub.downloads} downloads").joinToString(" · "),
            ) { run { vm.downloadSubtitle(sub).onSuccess { onDone() }.onFailure { message = it.message ?: "Download failed" } } }
        }
    }
}

@Composable
internal fun SpeedSheet(state: PlaybackUiState, vm: MainViewModel) {
    val speed = state.playbackSpeed
    fun set(value: Float) = vm.player.setPlaybackSpeed(((value * 20).roundToInt() / 20f).coerceIn(0.25f, 4f))
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton({ set(speed - 0.05f) }, Modifier.size(44.dp), enabled = speed > 0.25f) { Icon(Icons.Rounded.Remove, "Slower") }
            Text(
                speedText(speed), Modifier.width(140.dp), textAlign = TextAlign.Center, maxLines = 1,
                style = MaterialTheme.typography.headlineLargeEmphasized,
            )
            FilledTonalIconButton({ set(speed + 0.05f) }, Modifier.size(44.dp), enabled = speed < 4f) { Icon(Icons.Rounded.Add, "Faster") }
        }
        PanelSlider(speed, 0.25f..4f, ::set)
        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 3f).chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                row.forEach { v ->
                    ToggleButton(kotlin.math.abs(speed - v) < 0.01f, { set(v) }, Modifier.weight(1f), colors = panelToggleColors()) { Text(if (v == 1f) "Normal" else speedText(v), maxLines = 1) }
                }
            }
        }
    }
}

@Composable
internal fun RotationSheet(state: PlaybackUiState, vm: MainViewModel) {
    Choices(OrientationMode.entries, state.orientationMode, vm.player::setOrientationMode)
    SectionLabel("Picture")
    ActionRow(Icons.Rounded.ScreenRotation, "Turn the picture 90°", 0, 2, subtitle = "${state.rotationDegrees}°") { vm.player.rotatePicture() }
    ActionRow(Icons.Rounded.Flip, "Mirror", 1, 2, selected = state.isMirrored) { vm.player.toggleMirror() }
}

@Composable
internal fun QueueSheet(state: PlaybackUiState, vm: MainViewModel) {
    val player = vm.player
    Row(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
        ToggleButton(state.isShuffled, { player.toggleShuffle() }) { Text("Shuffle") }
        ToggleButton(state.loopMode != LoopMode.OFF, { player.cycleLoopMode() }) {
            Text(if (state.loopMode == LoopMode.OFF) "Repeat" else state.loopMode.label)
        }
    }
    state.queue.forEachIndexed { i, v ->
        val current = i == state.queueIndex
        ActionRow(
            if (current) Icons.Rounded.PlayArrow else null, v.title, i, state.queue.size, selected = current,
            subtitle = if (v.durationMs > 0) formatDuration(v.durationMs) else null,
            trailing = {
                Row {
                    IconButton({ player.moveQueueItem(i, i - 1) }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "Move up") }
                    IconButton({ player.moveQueueItem(i, i + 1) }, enabled = i < state.queue.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, "Move down") }
                    IconButton({ player.removeQueueItem(i) }, enabled = !current) { Icon(Icons.Rounded.Close, "Remove") }
                }
            },
        ) { player.playQueueItem(i) }
    }
}

@Composable
internal fun PictureSheet(state: PlaybackUiState, vm: MainViewModel) {
    val f = state.filterSettings
    val set = vm.player::updateFilterSettings
    Choices(PicturePreset.entries, PicturePreset.entries.firstOrNull { it.filter == f }) { set(it.filter) }
    LabeledSlider("Brightness", f.brightness, -0.5f..0.5f, "${(f.brightness * 100).roundToInt()}") { set(f.copy(brightness = it)) }
    LabeledSlider("Contrast", f.contrast, 0.5f..1.8f, "${(f.contrast * 100).roundToInt()}%") { set(f.copy(contrast = it)) }
    LabeledSlider("Saturation", f.saturation, 0f..2f, "${(f.saturation * 100).roundToInt()}%") { set(f.copy(saturation = it)) }
    LabeledSlider("Warmth", f.warmTint, 0f..0.4f, "${(f.warmTint * 250).roundToInt()}%") { set(f.copy(warmTint = it)) }
}

@Composable
internal fun BookmarkSheet(state: PlaybackUiState, vm: MainViewModel) {
    val video = state.currentVideo ?: return
    val records by remember(video.uriString) { vm.recordsFor(video) }.collectAsState()
    val marks = records[video.uriString]?.bookmarks.orEmpty()
    ActionRow(Icons.Rounded.Add, "Add at ${formatDuration(state.positionMs)}", 0, marks.size + 1) { vm.player.addBookmark("Bookmark ${marks.size + 1}") }
    marks.forEachIndexed { i, b ->
        ActionRow(
            Icons.Rounded.Bookmark, formatDuration(b.positionMs), i + 1, marks.size + 1, subtitle = b.label,
            trailing = { IconButton(onClick = { vm.player.removeBookmark(b) }) { Icon(Icons.Rounded.Close, "Remove bookmark") } },
        ) { vm.player.seekTo(b.positionMs) }
    }
}

@Composable
internal fun SleepSheet(state: PlaybackUiState, vm: MainViewModel) {
    val left = state.sleepTimerEndMs?.let { (it - System.currentTimeMillis()).coerceAtLeast(0) }
    Text(
        when {
            left != null -> "Stops in ${formatDuration(left)}"
            state.sleepAfterCurrent -> "Stops after this video"
            else -> "Pick when playback should stop"
        },
        Modifier.padding(start = 8.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(Modifier.widthIn(max = 560.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(10, 15, 30, 45, 60, 90).forEach { m -> ToggleButton(false, { vm.player.setSleepTimerMinutes(m) }) { Text("$m min") } }
    }
    SwitchRow("Stop after this video", state.sleepAfterCurrent) { vm.player.setSleepAfterCurrent(it) }
    if (left != null || state.sleepAfterCurrent) TextButton(onClick = { vm.player.setSleepTimerMinutes(null) }) { Text("Turn off") }
}

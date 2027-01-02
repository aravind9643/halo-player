@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package io.aravind9643.vxplayer.ui.player

import androidx.compose.material3.SliderState
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.DpSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SliderDefaults
import io.aravind9643.core.ui.components.LocalCompactRows
import io.aravind9643.core.ui.theme.LocalReduceMotion
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FitScreen
import io.aravind9643.vxplayer.model.DecoderMode
import io.aravind9643.vxplayer.model.AspectRatioMode
import androidx.compose.material.icons.rounded.Memory
import android.net.Uri
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.AnimatedVisibility
import androidx.activity.compose.BackHandler
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicVideo
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SubtitlesOff
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.Toc
import androidx.compose.material.icons.rounded.Tonality
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.aravind9643.vxplayer.data.OnlineSubtitle
import io.aravind9643.vxplayer.model.AppSettings
import io.aravind9643.vxplayer.model.ChannelMode
import io.aravind9643.vxplayer.model.Labeled
import io.aravind9643.vxplayer.model.LoopMode
import io.aravind9643.vxplayer.model.OrientationMode
import io.aravind9643.vxplayer.model.PicturePreset
import io.aravind9643.vxplayer.model.PlaybackUiState
import io.aravind9643.vxplayer.model.PlayerTool
import io.aravind9643.vxplayer.model.SubtitleStyleSettings
import io.aravind9643.vxplayer.model.TrackOption
import io.aravind9643.vxplayer.model.formatDuration
import io.aravind9643.vxplayer.ui.HaloViewModel
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.SectionLabel
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

internal enum class PlayerSheet(val title: String) {
    AUDIO("Audio"), SUBTITLES("Subtitles"), ONLINE_SUBTITLES("Find subtitles"), SPEED("Speed"), ROTATION("Rotation"), QUEUE("Queue"),
    EQUALIZER("Equalizer"), PICTURE("Picture"), BOOKMARKS("Bookmarks"), CHAPTERS("Chapters"), SLEEP("Sleep timer"), MORE("More"), TV("Play on TV"),
}

internal fun speedText(speed: Float): String = String.format(Locale.ROOT, "%.2f", speed).trimEnd('0').trimEnd('.') + "×"

private fun hasSubtitles(state: PlaybackUiState) =
    !state.subtitlesDisabled && (state.externalSubtitleName != null || state.subtitleTracks.any { it.isSelected })

/** Whether the tool is changing something right now. */
internal fun PlayerTool.isOn(state: PlaybackUiState, settings: AppSettings): Boolean = when (this) {
    PlayerTool.SPEED -> state.playbackSpeed != 1f
    PlayerTool.SUBTITLES -> hasSubtitles(state)
    PlayerTool.AUDIO_ONLY -> state.isAudioOnly
    PlayerTool.LOOP -> state.loopMode != LoopMode.OFF
    PlayerTool.SHUFFLE -> state.isShuffled
    PlayerTool.MUTE -> state.isMuted
    PlayerTool.EQUALIZER -> settings.equalizer.enabled
    PlayerTool.PICTURE -> !state.filterSettings.isDefault
    PlayerTool.NIGHT -> settings.equalizer.nightMode
    PlayerTool.MIRROR -> state.isMirrored
    PlayerTool.AB_REPEAT -> state.abRepeatA != null
    PlayerTool.ASPECT -> state.aspectRatioMode != AspectRatioMode.FIT
    PlayerTool.ROTATE -> state.orientationMode != OrientationMode.AUTO || state.rotationDegrees != 0
    PlayerTool.DECODER -> settings.decoderMode != DecoderMode.AUTO
    PlayerTool.STATS -> state.showStats
    PlayerTool.SLEEP -> state.sleepTimerEndMs != null || state.sleepAfterCurrent
    else -> false
}

internal fun PlayerTool.icon(state: PlaybackUiState): ImageVector = when (this) {
    PlayerTool.AUDIO -> Icons.Rounded.Audiotrack
    PlayerTool.SUBTITLES -> if (hasSubtitles(state)) Icons.Rounded.Subtitles else Icons.Rounded.SubtitlesOff
    PlayerTool.SPEED -> Icons.Rounded.Speed
    PlayerTool.ASPECT -> when (state.aspectRatioMode) {
        AspectRatioMode.FIT -> Icons.Rounded.FitScreen
        AspectRatioMode.FILL_CROP -> Icons.Rounded.Crop
        AspectRatioMode.STRETCH -> Icons.Rounded.ZoomOutMap
        else -> Icons.Rounded.AspectRatio
    }
    PlayerTool.ROTATE -> Icons.Rounded.ScreenRotation
    PlayerTool.QUEUE -> Icons.AutoMirrored.Rounded.QueueMusic
    PlayerTool.LOCK -> Icons.Rounded.Lock
    PlayerTool.PIP -> Icons.Rounded.PictureInPicture
    PlayerTool.POPUP -> Icons.Rounded.OpenInNew
    PlayerTool.BACKGROUND -> Icons.Rounded.Headphones
    PlayerTool.AUDIO_ONLY -> Icons.Rounded.MusicVideo
    PlayerTool.LOOP -> if (state.loopMode == LoopMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
    PlayerTool.SHUFFLE -> Icons.Rounded.Shuffle
    PlayerTool.MUTE -> if (state.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp
    PlayerTool.SCREENSHOT -> Icons.Rounded.PhotoCamera
    PlayerTool.EQUALIZER -> Icons.Rounded.Equalizer
    PlayerTool.PICTURE -> Icons.Rounded.Tonality
    PlayerTool.NIGHT -> Icons.Rounded.NightsStay
    PlayerTool.MIRROR -> Icons.Rounded.Flip
    PlayerTool.BOOKMARKS -> Icons.Rounded.Bookmark
    PlayerTool.CHAPTERS -> Icons.Rounded.Toc
    PlayerTool.AB_REPEAT -> Icons.Rounded.SyncAlt
    PlayerTool.SLEEP -> Icons.Rounded.Bedtime
    PlayerTool.STATS -> Icons.Rounded.QueryStats
    PlayerTool.DECODER -> Icons.Rounded.Memory
    PlayerTool.KIDS_LOCK -> Icons.Rounded.ChildCare
    PlayerTool.FRAMES -> Icons.Rounded.BurstMode
    PlayerTool.SAVE_AUDIO -> Icons.Rounded.SaveAlt
    PlayerTool.TV -> Icons.Rounded.Tv
}

/** A name that fits under an icon: the tool itself while it is at rest, what it is set to otherwise. */
internal fun PlayerTool.shortLabel(state: PlaybackUiState, settings: AppSettings): String = when (this) {
    PlayerTool.SPEED -> if (state.playbackSpeed == 1f) label else speedText(state.playbackSpeed)
    PlayerTool.ASPECT -> if (state.aspectRatioMode == AspectRatioMode.FIT) "Aspect" else state.aspectRatioMode.short
    PlayerTool.ROTATE -> when (state.orientationMode) {
        OrientationMode.AUTO -> if (state.rotationDegrees == 0) "Rotate" else "${state.rotationDegrees}°"
        OrientationMode.SENSOR -> "Device"
        OrientationMode.LANDSCAPE -> "Landscape"
        OrientationMode.REVERSE_LANDSCAPE -> "Reverse"
        OrientationMode.PORTRAIT -> "Portrait"
    }
    PlayerTool.DECODER -> if (settings.decoderMode == DecoderMode.AUTO) label else settings.decoderMode.short
    PlayerTool.MUTE -> if (state.isMuted) "Muted" else label
    PlayerTool.LOOP -> when (state.loopMode) {
        LoopMode.OFF -> label
        LoopMode.ONE -> "Repeat 1"
        LoopMode.ALL -> "Repeat all"
    }
    PlayerTool.PIP -> "PiP"
    PlayerTool.POPUP -> "Popup"
    PlayerTool.BACKGROUND -> "Background"
    PlayerTool.NIGHT -> "Night"
    PlayerTool.FRAMES -> "Frames"
    PlayerTool.SAVE_AUDIO -> "Save sound"
    PlayerTool.AB_REPEAT -> if (state.abRepeatA != null && state.abRepeatB == null) "Set B" else "A–B"
    PlayerTool.SLEEP -> state.sleepTimerEndMs?.let { "${((it - System.currentTimeMillis()).coerceAtLeast(0) + 59_999) / 60_000} min" } ?: "Sleep"
    else -> label
}

internal val TOOL_GROUPS = listOf(
    "Playback" to listOf(
        PlayerTool.SPEED, PlayerTool.QUEUE, PlayerTool.LOOP, PlayerTool.SHUFFLE, PlayerTool.AB_REPEAT, PlayerTool.FRAMES, PlayerTool.SLEEP, PlayerTool.BOOKMARKS, PlayerTool.CHAPTERS,
    ),
    "Sound and subtitles" to listOf(
        PlayerTool.AUDIO, PlayerTool.SUBTITLES, PlayerTool.EQUALIZER, PlayerTool.NIGHT, PlayerTool.MUTE, PlayerTool.AUDIO_ONLY, PlayerTool.BACKGROUND, PlayerTool.SAVE_AUDIO,
    ),
    "Picture and screen" to listOf(
        PlayerTool.ASPECT, PlayerTool.ROTATE, PlayerTool.PICTURE, PlayerTool.MIRROR, PlayerTool.TV, PlayerTool.PIP, PlayerTool.POPUP, PlayerTool.SCREENSHOT,
        PlayerTool.LOCK, PlayerTool.KIDS_LOCK, PlayerTool.STATS, PlayerTool.DECODER,
    ),
)

@Composable
private fun ToolTile(tool: PlayerTool, state: PlaybackUiState, settings: AppSettings, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick, modifier.semantics { if (on) stateDescription = "On" }, shape = MaterialTheme.shapes.medium,
        color = if (on) colors.secondaryContainer else Color.Transparent, contentColor = if (on) colors.onSecondaryContainer else colors.onSurface,
    ) {
        Column(Modifier.padding(horizontal = 2.dp, vertical = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            Icon(tool.icon(state), null, Modifier.size(22.dp))
            Text(tool.shortLabel(state, settings), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Pop-ups lie over a video and are only glanced at, so their text is smaller and lighter than on the app's pages. */
@Composable
private fun CompactPanel(content: @Composable () -> Unit) {
    val base = MaterialTheme.typography
    val text = remember(base) {
        fun TextStyle.at(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = copy(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = 0.1.sp)
        base.copy(
            headlineLargeEmphasized = base.headlineLargeEmphasized.at(24, 30, FontWeight.Medium),
            titleLargeEmphasized = base.titleLargeEmphasized.at(16, 22, FontWeight.Medium),
            titleMediumEmphasized = base.titleMediumEmphasized.at(14, 20, FontWeight.Medium),
            titleSmall = base.titleSmall.at(13, 18, FontWeight.Medium),
            bodyLarge = base.bodyLarge.at(14, 20), bodyMedium = base.bodyMedium.at(12, 16), bodySmall = base.bodySmall.at(12, 16),
            labelLarge = base.labelLarge.at(13, 18), labelMedium = base.labelMedium.at(11, 14),
        )
    }
    MaterialTheme(typography = text) { CompositionLocalProvider(LocalCompactRows provides true, content = content) }
}

@Composable
private fun PanelSlider(value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val colors = SliderDefaults.colors()
    val length = range.endInclusive - range.start
    val fraction = if (length > 0f) ((value - range.start) / length).coerceIn(0f, 1f) else 0f
    val slider = remember { SliderState(fraction) }
    SideEffect { slider.value = fraction }
    Slider(
        state = slider, onValueChange = { onChange(range.start + it * length) }, interactionSource = touch, colors = colors,
        thumb = { SliderDefaults.Thumb(interactionSource = touch, colors = colors, thumbSize = DpSize(4.dp, 24.dp)) },
        track = { SliderDefaults.Track(sliderState = it, modifier = Modifier.height(6.dp), colors = colors, drawStopIndicator = null, thumbTrackGapSize = 4.dp) },
    )
}

/** Wide screens get a panel beside the picture, so its effect stays in view. Tall ones get a sheet from the bottom. */
@Composable
private fun PanelFrame(sheet: PlayerSheet, onDismiss: () -> Unit, header: @Composable () -> Unit, content: @Composable () -> Unit) {
    if (!isWideScreen()) {
        // The picture stays bright behind the panels that change how it looks.
        val scrim = if (sheet == PlayerSheet.PICTURE || sheet == PlayerSheet.SUBTITLES) Color.Transparent else BottomSheetDefaults.ScrimColor
        ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), scrimColor = scrim) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
                Text(sheet.title, Modifier.padding(start = 8.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLargeEmphasized)
                content()
            }
        }
        return
    }
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    // Closing slides the panel out first; what opened it hears of it once it is gone.
    val close = { shown.targetState = false }
    LaunchedEffect(shown.isIdle, shown.currentState) { if (shown.isIdle && !shown.currentState && !shown.targetState) onDismiss() }
    BackHandler(onBack = close)
    val still = LocalReduceMotion.current
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }) {
        AnimatedVisibility(
            shown, Modifier.align(Alignment.CenterEnd), enter = if (still) fadeIn() else slideInHorizontally { it } + fadeIn(),
            exit = if (still) fadeOut() else slideOutHorizontally { it } + fadeOut(),
        ) {
            Surface(
                // Taps on the panel's own background must not close it.
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp).width(if (sheet == PlayerSheet.EQUALIZER) 480.dp else 392.dp).fillMaxHeight().pointerInput(Unit) { detectTapGestures {} },
                shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(sheet.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLargeEmphasized)
                        header()
                        IconButton(close) { Icon(Icons.Rounded.Close, "Close panel") }
                    }
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 16.dp)) { content() }
                }
            }
        }
    }
}

@Composable
internal fun isWideScreen(): Boolean = LocalConfiguration.current.run { screenWidthDp >= 600 && screenWidthDp > screenHeightDp }

@Composable
internal fun PlayerSheets(
    sheet: PlayerSheet, state: PlaybackUiState, settings: AppSettings, vm: HaloViewModel,
    onOpen: (PlayerSheet) -> Unit, onTool: (PlayerTool) -> Unit, onDismiss: () -> Unit,
) {
    // Each sheet starts scrolled to its top.
    key(sheet) { CompactPanel { PanelFrame(
        sheet, onDismiss,
        header = {
            if (sheet == PlayerSheet.EQUALIZER) {
                Switch(
                    settings.equalizer.enabled, { on -> vm.edit { it.copy(equalizer = it.equalizer.copy(enabled = on)) } },
                    Modifier.padding(end = 8.dp).semantics { contentDescription = "Equalizer" },
                )
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            when (sheet) {
                PlayerSheet.AUDIO -> AudioSheet(state, settings, vm)
                PlayerSheet.SUBTITLES -> SubtitleSheet(state, settings, vm) { onOpen(PlayerSheet.ONLINE_SUBTITLES) }
                PlayerSheet.ONLINE_SUBTITLES -> OnlineSubtitleSheet(state, settings, vm, onDismiss)
                PlayerSheet.SPEED -> SpeedSheet(state, vm)
                PlayerSheet.ROTATION -> RotationSheet(state, vm)
                PlayerSheet.QUEUE -> QueueSheet(state, vm)
                PlayerSheet.EQUALIZER -> EqualizerPanel(settings.equalizer, vm, short = isWideScreen())
                PlayerSheet.PICTURE -> PictureSheet(state, vm)
                PlayerSheet.BOOKMARKS -> BookmarkSheet(state, vm)
                PlayerSheet.CHAPTERS -> state.chapters.forEachIndexed { i, c ->
                    val on = state.positionMs in c.startMs until c.endMs
                    ActionRow(null, c.title, i, state.chapters.size, subtitle = formatDuration(c.startMs), selected = on) { vm.player.seekTo(c.startMs) }
                }
                PlayerSheet.SLEEP -> SleepSheet(state, vm)
                PlayerSheet.TV -> TvSheet(vm.tv.search.collectAsState().value, vm.tv::find) {
                    onDismiss()
                    vm.playOnTv(it)
                }
                PlayerSheet.MORE -> TOOL_GROUPS.forEach { (title, tools) ->
                    SectionLabel(title)
                    val shown = tools.filter { it != PlayerTool.CHAPTERS || state.chapters.isNotEmpty() }
                    shown.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                            row.forEach { ToolTile(it, state, settings, it.isOn(state, settings), Modifier.weight(1f)) { onTool(it) } }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    } } }
}

@Composable
private fun <T : Labeled> Choices(options: List<T>, selected: T?, onSelect: (T) -> Unit) {
    FlowRow(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { ToggleButton(it == selected, { _ -> onSelect(it) }, colors = panelToggleColors()) { Text(it.label) } }
    }
}

@Composable
private fun panelToggleColors() = ToggleButtonDefaults.colors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface,
)

@Composable
internal fun LabeledSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, text: String, step: Float = 0f, onChange: (Float) -> Unit,
) {
    Column(Modifier.padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
        PanelSlider(value.coerceIn(range), range) { onChange(if (step > 0f) (it / step).roundToInt() * step else it) }
    }
}

@Composable
private fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    ActionRow(null, label, 0, 1, trailing = { Switch(on, onCheckedChange = null) }) { onChange(!on) }
}

@Composable
private fun TrackRows(tracks: List<TrackOption>, active: Boolean, onSelect: (TrackOption) -> Unit) {
    tracks.forEachIndexed { i, t ->
        val on = active && t.isSelected
        ActionRow(
            null, t.label, i, tracks.size, subtitle = t.detail.ifBlank { null }, selected = on,
            trailing = if (on) ({ Icon(Icons.Rounded.CheckCircle, "Selected") }) else null,
        ) { onSelect(t) }
    }
}

@Composable
private fun ColumnScope.AudioSheet(state: PlaybackUiState, settings: AppSettings, vm: HaloViewModel) {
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
private fun ColumnScope.SubtitleSheet(state: PlaybackUiState, settings: AppSettings, vm: HaloViewModel, onSearch: () -> Unit) {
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
private fun ColumnScope.OnlineSubtitleSheet(state: PlaybackUiState, settings: AppSettings, vm: HaloViewModel, onDone: () -> Unit) {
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
private fun SpeedSheet(state: PlaybackUiState, vm: HaloViewModel) {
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
private fun RotationSheet(state: PlaybackUiState, vm: HaloViewModel) {
    Choices(OrientationMode.entries, state.orientationMode, vm.player::setOrientationMode)
    SectionLabel("Picture")
    ActionRow(Icons.Rounded.ScreenRotation, "Turn the picture 90°", 0, 2, subtitle = "${state.rotationDegrees}°") { vm.player.rotatePicture() }
    ActionRow(Icons.Rounded.Flip, "Mirror", 1, 2, selected = state.isMirrored) { vm.player.toggleMirror() }
}

@Composable
private fun QueueSheet(state: PlaybackUiState, vm: HaloViewModel) {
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
private fun PictureSheet(state: PlaybackUiState, vm: HaloViewModel) {
    val f = state.filterSettings
    val set = vm.player::updateFilterSettings
    Choices(PicturePreset.entries, PicturePreset.entries.firstOrNull { it.filter == f }) { set(it.filter) }
    LabeledSlider("Brightness", f.brightness, -0.5f..0.5f, "${(f.brightness * 100).roundToInt()}") { set(f.copy(brightness = it)) }
    LabeledSlider("Contrast", f.contrast, 0.5f..1.8f, "${(f.contrast * 100).roundToInt()}%") { set(f.copy(contrast = it)) }
    LabeledSlider("Saturation", f.saturation, 0f..2f, "${(f.saturation * 100).roundToInt()}%") { set(f.copy(saturation = it)) }
    LabeledSlider("Warmth", f.warmTint, 0f..0.4f, "${(f.warmTint * 250).roundToInt()}%") { set(f.copy(warmTint = it)) }
}

@Composable
private fun BookmarkSheet(state: PlaybackUiState, vm: HaloViewModel) {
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
private fun SleepSheet(state: PlaybackUiState, vm: HaloViewModel) {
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

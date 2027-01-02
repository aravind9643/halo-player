@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package io.aravind9643.vxplayer.feature.player.components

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
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.BottomSheetDefaults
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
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
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicVideo
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SubtitlesOff
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.Toc
import androidx.compose.material.icons.rounded.Tonality
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.formatDuration
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.SectionLabel
import java.util.Locale
import kotlin.math.roundToInt
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.AspectRatioMode
import io.aravind9643.vxplayer.data.model.DecoderMode
import io.aravind9643.vxplayer.data.model.Labeled
import io.aravind9643.vxplayer.data.model.LoopMode
import io.aravind9643.vxplayer.data.model.OrientationMode
import io.aravind9643.vxplayer.data.model.PlaybackUiState
import io.aravind9643.vxplayer.data.model.PlayerTool
import io.aravind9643.vxplayer.data.model.TrackOption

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
internal fun PanelSlider(value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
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
    sheet: PlayerSheet, state: PlaybackUiState, settings: AppSettings, vm: MainViewModel,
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
internal fun <T : Labeled> Choices(options: List<T>, selected: T?, onSelect: (T) -> Unit) {
    FlowRow(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { ToggleButton(it == selected, { _ -> onSelect(it) }, colors = panelToggleColors()) { Text(it.label) } }
    }
}

@Composable
internal fun panelToggleColors() = ToggleButtonDefaults.colors(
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
internal fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    ActionRow(null, label, 0, 1, trailing = { Switch(on, onCheckedChange = null) }) { onChange(!on) }
}

@Composable
internal fun TrackRows(tracks: List<TrackOption>, active: Boolean, onSelect: (TrackOption) -> Unit) {
    tracks.forEachIndexed { i, t ->
        val on = active && t.isSelected
        ActionRow(
            null, t.label, i, tracks.size, subtitle = t.detail.ifBlank { null }, selected = on,
            trailing = if (on) ({ Icon(Icons.Rounded.CheckCircle, "Selected") }) else null,
        ) { onSelect(t) }
    }
}

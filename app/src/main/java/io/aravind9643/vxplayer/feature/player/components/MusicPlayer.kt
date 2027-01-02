@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.aravind9643.vxplayer.feature.player.components

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.LayoutDirection
import io.aravind9643.core.ui.motion.IconSwap
import io.aravind9643.core.ui.motion.glide
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.formatDuration
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.local.VideoThumbnailCache
import io.aravind9643.vxplayer.data.model.LoopMode
import io.aravind9643.vxplayer.data.model.PlaybackUiState
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.ui.components.PlayPauseIcon
import io.aravind9643.vxplayer.ui.components.PlaylistPicker

/** The full-screen player for songs. Leaving it keeps the music going; the small player at the bottom can stop it. */
@Composable
internal fun MusicPlayer(song: VideoItem, state: PlaybackUiState, ui: MainUiState, vm: MainViewModel) =
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) { MusicPlayerContent(song, state, ui, vm) }

@Composable
private fun MusicPlayerContent(song: VideoItem, state: PlaybackUiState, ui: MainUiState, vm: MainViewModel) {
    var sheet by remember { mutableStateOf<PlayerSheet?>(null) }
    var adding by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val art by produceState(VideoThumbnailCache.getArt(song.uriString), song.uriString) {
        value = VideoThumbnailCache.getArt(song.uriString)
        VideoThumbnailCache.loadArt(context, song.uriString)?.let { value = it }
    }
    BackHandler(onBack = vm::minimizePlayer)

    // The cover's average color tints the top, faintly enough to keep the text readable.
    val surface = MaterialTheme.colorScheme.surface
    val average = remember(art) { art?.let { Color(Bitmap.createScaledBitmap(it, 1, 1, true).getPixel(0, 0)) } }
    val tint by animateColorAsState(lerp(surface, average ?: MaterialTheme.colorScheme.primaryContainer, 0.4f), label = "tint")

    Box(Modifier.fillMaxSize().background(surface).background(Brush.verticalGradient(0f to tint, 0.6f to surface))) {
        val cover = @Composable { modifier: Modifier ->
            Cover(song, art, modifier, onNext = { vm.player.playNext() }, onPrevious = vm.player::playPrevious)
        }
        val controls = @Composable { modifier: Modifier ->
            Column(modifier, Arrangement.spacedBy(12.dp)) {
                TitleRow(song, ui, vm)
                state.errorMessage?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(it, Modifier.weight(1f), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = vm.player::retry) { Text("Try again") }
                    }
                }
                Position(song, state) { vm.player.seekTo(it) }
                Transport(state, vm)
                Tools(state, ui, onOpen = { sheet = it })
            }
        }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(vm::minimizePlayer) { Icon(Icons.Rounded.KeyboardArrowDown, "Back to the app", Modifier.size(32.dp)) }
                Text(
                    song.album.ifBlank { "Now playing" }, Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                )
                IconButton({ adding = true }) { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist") }
            }
            if (isWideScreen()) {
                Row(Modifier.weight(1f).padding(start = 32.dp, end = 32.dp, bottom = 12.dp), Arrangement.spacedBy(32.dp), Alignment.CenterVertically) {
                    cover(Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true))
                    controls(Modifier.weight(1f))
                }
            } else {
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), Alignment.Center) {
                    cover(Modifier.aspectRatio(1f))
                }
                controls(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 560.dp).padding(horizontal = 24.dp).padding(bottom = 16.dp))
            }
        }
        sheet?.let { open -> PlayerSheets(open, state, ui.settings, vm, onOpen = { sheet = it }, onTool = {}) { sheet = null } }
        if (adding) PlaylistPicker(listOf(song), ui, vm) { adding = false }
    }
}

/** Swipe sideways to change the song. */
@Composable
private fun Cover(song: VideoItem, art: Bitmap?, modifier: Modifier, onNext: () -> Unit, onPrevious: () -> Unit) {
    AnimatedContent(
        song.uriString to art,
        modifier.clip(MaterialTheme.shapes.extraLarge).pointerInput(song.uriString) {
            var moved = 0f
            detectHorizontalDragGestures(
                onDragStart = { moved = 0f },
                onDragEnd = { if (moved < -48.dp.toPx()) onNext() else if (moved > 48.dp.toPx()) onPrevious() },
            ) { change, by ->
                change.consume()
                moved += by
            }
        },
        transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "cover",
    ) { (_, picture) ->
        if (picture != null) {
            androidx.compose.foundation.Image(picture.asImageBitmap(), "Cover", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer), Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, null, Modifier.fillMaxSize(0.35f), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}

@Composable
private fun TitleRow(song: VideoItem, ui: MainUiState, vm: MainViewModel) {
    val loved = song.uriString in ui.favorites
    Row(verticalAlignment = Alignment.CenterVertically) {
        Crossfade(song, Modifier.weight(1f), label = "title") { song -> Column {
            Text(song.title, style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } }
        IconButton({ vm.toggleFavorite(listOf(song)) }) {
            IconSwap(
                if (loved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (loved) "Remove from favorites" else "Add to favorites",
                tint = if (loved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Position(song: VideoItem, state: PlaybackUiState, onSeek: (Long) -> Unit) {
    val duration = state.durationMs.coerceAtLeast(0L)
    var scrub by remember(song.uriString) { mutableStateOf<Float?>(null) }
    val fraction = scrub ?: if (duration > 0) (state.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val shown = scrub?.let { (it * duration).toLong() } ?: state.positionMs
    val drawn by glide(fraction)
    val way = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val shownSlider = remember { SliderState() }
    val slider = remember { SliderState() }
    SideEffect {
        slider.value = fraction
        shownSlider.value = drawn
    }
    var width by remember { mutableIntStateOf(0) }
    Column {
        Slider(
            state = slider,
            onValueChange = {
                slider.value = it
                scrub = it
            },
            enabled = duration > 0,
            onValueChangeFinished = {
                scrub?.let { onSeek((it * duration).toLong()) }
                scrub = null
            },
            modifier = Modifier.semantics {
                contentDescription = "Position"
                stateDescription = "${formatDuration(shown)} of ${formatDuration(duration)}"
            },
            thumb = {
                Box(Modifier.graphicsLayer { translationX = (drawn - fraction) * width * way }) {
                    SliderDefaults.Thumb(remember { MutableInteractionSource() }, enabled = duration > 0)
                }
            },
            track = { SliderDefaults.Track(shownSlider, Modifier.onSizeChanged { width = it.width }, enabled = duration > 0) },
        )
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(formatDuration(shown), style = MaterialTheme.typography.labelMedium)
            Text(formatDuration(duration), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun Transport(state: PlaybackUiState, vm: MainViewModel) {
    val player = vm.player
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Toggle(state.isShuffled, Icons.Rounded.Shuffle, "Shuffle", if (state.isShuffled) "On" else "Off", player::toggleShuffle)
        IconButton(player::playPrevious, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(38.dp)) }
        FilledIconButton(player::togglePlayPause, Modifier.size(76.dp), shape = MaterialTheme.shapes.extraLarge) {
            PlayPauseIcon(state.isPlaying, Modifier.size(42.dp))
        }
        IconButton({ player.playNext() }, Modifier.size(56.dp), enabled = state.queueIndex < state.queue.lastIndex || state.loopMode == LoopMode.ALL) {
            Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(38.dp))
        }
        Toggle(
            state.loopMode != LoopMode.OFF, if (state.loopMode == LoopMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            "Repeat", state.loopMode.label, player::cycleLoopMode,
        )
    }
}

@Composable
private fun Toggle(on: Boolean, icon: ImageVector, label: String, value: String, onClick: () -> Unit) {
    IconToggleButton(
        on, { onClick() }, Modifier.semantics { stateDescription = value },
        colors = IconButtonDefaults.iconToggleButtonColors(
            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer, checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) { IconSwap(icon, label) }
}

@Composable
private fun Tools(state: PlaybackUiState, ui: MainUiState, onOpen: (PlayerSheet) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Toggle(ui.settings.equalizer.enabled, Icons.Rounded.Equalizer, "Equalizer", if (ui.settings.equalizer.enabled) "On" else "Off") { onOpen(PlayerSheet.EQUALIZER) }
        Toggle(state.playbackSpeed != 1f, Icons.Rounded.Speed, "Speed", speedText(state.playbackSpeed)) { onOpen(PlayerSheet.SPEED) }
        val sleeping = state.sleepTimerEndMs != null || state.sleepAfterCurrent
        Toggle(sleeping, Icons.Rounded.Bedtime, "Sleep timer", if (sleeping) "On" else "Off") { onOpen(PlayerSheet.SLEEP) }
        IconButton({ onOpen(PlayerSheet.QUEUE) }) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Queue") }
    }
}

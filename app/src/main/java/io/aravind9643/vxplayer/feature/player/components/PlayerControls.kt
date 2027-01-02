@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.player.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import io.aravind9643.core.ui.motion.Appear
import io.aravind9643.core.ui.motion.IconSwap
import io.aravind9643.core.ui.theme.LocalReduceMotion
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import kotlinx.coroutines.launch
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.PlaybackUiState
import io.aravind9643.vxplayer.data.model.PlayerTool
import io.aravind9643.vxplayer.ui.components.PlayPauseIcon

/**
 * The layout people know from other Android players: tracks at the top right, shortcuts under the title,
 * and along the bottom the seek bar over one row with lock, playback and aspect ratio.
 */
@Composable
internal fun AnimatedVisibilityScope.Controls(
    state: PlaybackUiState, settings: AppSettings, vm: MainViewModel, waiting: Boolean, working: Boolean, stepping: Boolean,
    onTouched: () -> Unit, onScrubbing: (Boolean) -> Unit, onTool: (PlayerTool) -> Unit, onMore: () -> Unit,
) {
    val wide = isWideScreen()
    val shade = Color.Black
    // The bars come in from their own edges while the whole fades.
    val still = settings.reduceMotion
    val top = if (still) Modifier else Modifier.animateEnterExit(slideInVertically { -it / 3 }, slideOutVertically { -it / 3 })
    val bottom = if (still) Modifier else Modifier.animateEnterExit(slideInVertically { it / 3 }, slideOutVertically { it / 3 })
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(0f to shade.copy(alpha = 0.75f), 0.35f to Color.Transparent, 0.6f to Color.Transparent, 1f to shade.copy(alpha = 0.85f)),
        ),
    ) {
        Column(top.align(Alignment.TopCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(vertical = 4.dp)) {
            if (settings.showClock && !wide) ClockAndBattery(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), spread = true)
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                BarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Close player", onClick = vm::closePlayer)
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(state.currentVideo?.title.orEmpty(), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val chapter = state.chapters.lastOrNull { it.startMs <= state.positionMs }?.title
                    val place = if (state.queue.size > 1) "${state.queueIndex + 1} of ${state.queue.size} · " else ""
                    Text(
                        place + (chapter ?: state.currentVideo?.folderName.orEmpty()), style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (settings.showClock && wide) ClockAndBattery(Modifier.padding(horizontal = 12.dp))
                if (working) {
                    for (tool in listOf(PlayerTool.SUBTITLES, PlayerTool.AUDIO)) BarButton(tool.icon(state), tool.label) { onTool(tool) }
                }
                BarButton(Icons.Rounded.MoreVert, "More", onClick = onMore)
            }
            val shortcuts = settings.playerTools.filter { it !in AppSettings.FIXED_TOOLS && (it != PlayerTool.CHAPTERS || state.chapters.isNotEmpty()) }
            if (working && shortcuts.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp)) {
                    shortcuts.forEach { Shortcut(it, state, settings) { onTool(it) } }
                }
            }
        }

        if (working) {
            Column(
                bottom.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = if (wide) 16.dp else 8.dp, vertical = if (wide) 4.dp else 16.dp),
                Arrangement.spacedBy(if (wide) 0.dp else 8.dp),
            ) {
                Appear(Unit.takeIf { stepping }, Modifier.align(Alignment.CenterHorizontally)) {
                    Row(Modifier.padding(bottom = 4.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape), verticalAlignment = Alignment.CenterVertically) {
                        BarButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous frame", 28.dp, turn = -15f) { onTouched(); vm.player.stepFrame(false) }
                        Text("Frame", style = MaterialTheme.typography.labelLarge)
                        BarButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next frame", 28.dp, turn = 15f) { onTouched(); vm.player.stepFrame(true) }
                    }
                }
                Box(Modifier.padding(horizontal = 8.dp)) {
                    SeekBar(state, settings, onScrubbing = onScrubbing, onScrub = vm.player::scrubTo, onSeek = vm.player::endScrub) {
                        onTouched()
                        vm.edit { it.copy(showRemaining = !it.showRemaining) }
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    CaptionButton(Icons.Rounded.LockOpen, "Lock", "Lock the screen", null) { onTool(PlayerTool.LOCK) }
                    Transport(state, settings, vm, waiting, onTouched, if (wide) 20.dp else 0.dp)
                    CaptionButton(PlayerTool.ASPECT.icon(state), state.aspectRatioMode.short, PlayerTool.ASPECT.label, state.aspectRatioMode.label) { onTool(PlayerTool.ASPECT) }
                }
            }
        }
    }
}

@Composable
private fun Transport(state: PlaybackUiState, settings: AppSettings, vm: MainViewModel, waiting: Boolean, onTouched: () -> Unit, gap: Dp) {
    val controller = vm.player
    val step = settings.seekStepSeconds
    val seekable = state.durationMs > 0
    fun act(action: () -> Unit) = {
        onTouched()
        action()
    }
    Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
        BarButton(Icons.Rounded.SkipPrevious, "Previous", 34.dp, onClick = act { controller.playPrevious() })
        BarButton(rewindIcon(step), "Back $step seconds", 30.dp, seekable, turn = -40f, onClick = act { controller.seekBy(-step * 1000L) })
        // Round while paused, squarer while playing: the shape changes with the state, not just the icon.
        val corner by animateDpAsState(if (state.isPlaying) 18.dp else 28.dp, label = "play shape")
        Surface(act { controller.togglePlayPause() }, Modifier.size(56.dp), shape = RoundedCornerShape(corner), color = Color.White, contentColor = Color.Black) {
            Box(contentAlignment = Alignment.Center) {
                Crossfade(waiting, label = "waiting") {
                    Box(Modifier.size(40.dp), Alignment.Center) {
                        if (it) LoadingIndicator(Modifier.size(40.dp), color = Color.Black) else PlayPauseIcon(state.isPlaying, Modifier.size(34.dp))
                    }
                }
            }
        }
        BarButton(forwardIcon(step), "Forward $step seconds", 30.dp, seekable, turn = 40f, onClick = act { controller.seekBy(step * 1000L) })
        BarButton(Icons.Rounded.SkipNext, "Next", 34.dp, controller.hasNext, onClick = act { controller.playNext() })
    }
}

/** A round button with its name under it, so nobody has to guess what an icon means. Filled while it is on. */
@Composable
private fun Shortcut(tool: PlayerTool, state: PlaybackUiState, settings: AppSettings, onClick: () -> Unit) {
    val on = tool.isOn(state, settings)
    val label = tool.shortLabel(state, settings)
    val back by animateColorAsState(if (on) Color.White else Color.Black.copy(alpha = 0.45f), label = "shortcut")
    val front by animateColorAsState(if (on) Color.Black else Color.White, label = "shortcut icon")
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { if (on) stateDescription = "On" }.padding(vertical = 4.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(40.dp).background(back, CircleShape), Alignment.Center) {
            IconSwap(tool.icon(state), null, Modifier.size(22.dp), tint = front)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** [caption] is the short text to see; [label] and [value] are what a screen reader says. */
@Composable
private fun CaptionButton(icon: ImageVector, caption: String, label: String, value: String?, onClick: () -> Unit) {
    Column(
        Modifier.size(52.dp, 60.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { value?.let { stateDescription = it } },
        Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(38.dp).background(Color.White.copy(alpha = 0.16f), CircleShape), Alignment.Center) { IconSwap(icon, label, Modifier.size(22.dp)) }
        Crossfade(caption, Modifier.clearAndSetSemantics {}, label = "caption") { Text(it, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, iconSize: Dp = 24.dp, enabled: Boolean = true, turn: Float = 0f, onClick: () -> Unit) {
    // The skip arrows swing the way they skip.
    val angle = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val still = LocalReduceMotion.current
    IconButton(
        {
            onClick()
            if (turn != 0f && !still) scope.launch {
                angle.animateTo(turn, tween(90))
                angle.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
            }
        },
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White, disabledContentColor = Color.White.copy(alpha = 0.35f)),
    ) { IconSwap(icon, label, Modifier.size(iconSize).graphicsLayer { rotationZ = angle.value }) }
}

private fun rewindIcon(step: Int) = when (step) {
    5 -> Icons.Rounded.Replay5
    10 -> Icons.Rounded.Replay10
    30 -> Icons.Rounded.Replay30
    else -> Icons.Rounded.FastRewind
}

private fun forwardIcon(step: Int) = when (step) {
    5 -> Icons.Rounded.Forward5
    10 -> Icons.Rounded.Forward10
    30 -> Icons.Rounded.Forward30
    else -> Icons.Rounded.FastForward
}

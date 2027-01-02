@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.player.components

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.LayoutDirection
import io.aravind9643.core.ui.motion.glide
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.formatDuration
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.PlaybackUiState
import io.aravind9643.vxplayer.data.model.SliderStyle

@Composable
internal fun SeekBar(
    state: PlaybackUiState, settings: AppSettings, onScrubbing: (Boolean) -> Unit, onScrub: (Long) -> Unit, onSeek: (Long) -> Unit, onToggleRemaining: () -> Unit,
) {
    val video = state.currentVideo
    val duration = state.durationMs.coerceAtLeast(0L)
    var scrub by remember(video?.uriString) { mutableStateOf<Float?>(null) }
    val shownMs = scrub?.let { (it * duration).toLong() } ?: state.positionMs
    val fraction = scrub ?: if (duration > 0) (state.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f

    // What is drawn. A tap sends the thumb gliding over while the video is already on its way.
    val drawn by glide(fraction)
    val way = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1

    // Leaving in the middle of a drag must not keep the player waiting for its end.
    val finish by rememberUpdatedState(onSeek)
    DisposableEffect(video?.uriString) { onDispose { scrub?.let { finish((it * duration).toLong()) } } }

    Column {
        AnimatedVisibility(scrub != null, enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val chapter = state.chapters.lastOrNull { it.startMs <= shownMs }?.title
                Surface(shape = MaterialTheme.shapes.extraLarge, color = Color.White, contentColor = Color.Black) {
                    Text(
                        listOfNotNull(formatDuration(shownMs), chapter).joinToString(" · "), Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
            }
        }
        val position = @Composable { SteadyText(formatDuration(shownMs), MaterialTheme.typography.labelLarge, reserve = formatDuration(maxOf(duration, shownMs))) }
        val end = @Composable {
            SteadyText(
                when {
                    duration == 0L -> "Live"
                    settings.showRemaining -> "−" + formatDuration(duration - shownMs)
                    else -> formatDuration(duration)
                },
                MaterialTheme.typography.labelLarge,
                Modifier.clickable(onClickLabel = "Switch between length and time left", onClick = onToggleRemaining).padding(vertical = 8.dp),
                reserve = if (duration == 0L) "Live" else (if (settings.showRemaining) "−" else "") + formatDuration(duration),
            )
        }
        val slim = settings.sliderStyle == SliderStyle.SLIM
        // The bar swells under the finger, so it is easy to see what is being held.
        val thickness by animateDpAsState(if (scrub != null) 8.dp else 4.dp, label = "track")
        val thumb by animateDpAsState(if (scrub != null) 22.dp else 16.dp, label = "thumb")
        val active = MaterialTheme.colorScheme.primary
        val inactive = Color.White.copy(alpha = 0.28f)
        val colors = SliderDefaults.colors(inactiveTrackColor = inactive)
        val slider = remember { SliderState() }
        val shownSlider = remember { SliderState() }
        SideEffect {
            slider.value = fraction
            shownSlider.value = drawn
        }
        var width by remember { mutableIntStateOf(0) }
        val bar = @Composable { modifier: Modifier -> Slider(
            state = slider,
            onValueChange = {
                if (scrub == null) onScrubbing(true)
                slider.value = it
                scrub = it
                onScrub((it * duration).toLong())
            },
            onValueChangeFinished = {
                scrub?.let { onSeek((it * duration).toLong()) }
                scrub = null
                onScrubbing(false)
            },
            enabled = duration > 0,
            colors = colors,
            modifier = modifier.height(36.dp).semantics {
                contentDescription = "Position"
                stateDescription = "${formatDuration(shownMs)} of ${formatDuration(duration)}"
            },
            thumb = {
                Box(Modifier.graphicsLayer { translationX = (drawn - fraction) * width * way }) { SliderDefaults.Thumb(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    colors = colors, thumbSize = if (slim) DpSize(thumb, thumb) else DpSize(4.dp, 28.dp),
                ) }
            },
            track = {
                Box(Modifier.onSizeChanged { width = it.width }, contentAlignment = Alignment.Center) {
                    when (settings.sliderStyle) {
                        SliderStyle.WAVY -> LinearWavyProgressIndicator(
                            progress = { drawn }, modifier = Modifier.fillMaxWidth(), color = active, trackColor = inactive,
                            amplitude = { if (state.isPlaying && scrub == null && !settings.reduceMotion) 1f else 0f }, stopSize = 0.dp,
                        )
                        SliderStyle.STANDARD -> SliderDefaults.Track(shownSlider, colors = colors, modifier = Modifier.height(12.dp), drawStopIndicator = null)
                        SliderStyle.SLIM -> {
                            val buffered = if (duration > 0) (state.bufferedPositionMs.toFloat() / duration).coerceIn(drawn.coerceIn(0f, 1f), 1f) else 0f
                            Canvas(Modifier.fillMaxWidth().height(thickness)) {
                                fun part(end: Float, color: Color) =
                                    drawRoundRect(color, size = Size(size.width * end, size.height), cornerRadius = CornerRadius(size.height / 2))
                                part(1f, inactive)
                                part(buffered, Color.White.copy(alpha = 0.3f))
                                part(drawn, active)
                            }
                        }
                    }
                    Marks(state, duration)
                }
            },
        ) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            position()
            bar(Modifier.weight(1f))
            end()
        }
    }
}

/** Chapter starts and the A–B range, drawn over the track. */
@Composable
private fun Marks(state: PlaybackUiState, duration: Long) {
    if (duration <= 0 || (state.chapters.size < 2 && state.abRepeatA == null)) return
    val range = MaterialTheme.colorScheme.tertiary
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        fun x(ms: Long) = (ms.toFloat() / duration).coerceIn(0f, 1f) * size.width
        state.abRepeatA?.let { a ->
            val end = x(state.abRepeatB ?: a).coerceAtLeast(x(a) + 3.dp.toPx())
            drawRect(range.copy(alpha = 0.6f), Offset(x(a), 0f), Size(end - x(a), size.height))
        }
        state.chapters.drop(1).forEach { drawCircle(Color.White, 2.dp.toPx(), Offset(x(it.startMs), size.height / 2)) }
    }
}

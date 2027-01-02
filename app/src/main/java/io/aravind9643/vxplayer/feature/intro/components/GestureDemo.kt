package io.aravind9643.vxplayer.feature.intro.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.formatDuration
import io.aravind9643.vxplayer.model.AppSettings
import io.aravind9643.vxplayer.ui.player.Hint
import io.aravind9643.vxplayer.ui.player.HintOverlay
import io.aravind9643.vxplayer.ui.player.Side
import io.aravind9643.vxplayer.ui.player.brightnessIcon
import io.aravind9643.vxplayer.ui.player.volumeIcon
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val CLIP_MS = 10 * 60_000L

/**
 * A pretend video that answers the player's gestures with the player's own hints: swipe sideways to seek, up and
 * down on the left for brightness and on the right for volume, double-tap a side to skip. Nothing real changes.
 */
@Composable
fun GestureDemo(settings: AppSettings, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var position by remember { mutableLongStateOf(CLIP_MS / 3) }
    var brightness by remember { mutableFloatStateOf(0.6f) }
    var volume by remember { mutableFloatStateOf(0.5f) }
    var hint by remember { mutableStateOf<Hint?>(null) }
    var fade by remember { mutableStateOf<Job?>(null) }
    fun show(next: Hint, linger: Boolean) {
        fade?.cancel()
        hint = next
        if (linger) fade = scope.launch {
            delay(900)
            hint = null
        }
    }

    Box(
        modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.extraLarge)
            .background(Brush.linearGradient(listOf(Color(0xFF1B2A4A), Color(0xFF0B0F1A))))
            // The hints keep clear of the system bars on a full screen; this small one has none.
            .consumeWindowInsets(WindowInsets.safeDrawing)
            .testTag("gesture demo")
            .semantics { contentDescription = "Practice video. Swipe or double-tap to try the gestures" }
            .pointerInput(settings) {
                detectTapGestures(onDoubleTap = { at ->
                    val back = at.x < size.width / 2
                    val step = settings.seekStepSeconds * 1000L
                    position = (position + if (back) -step else step).coerceIn(0L, CLIP_MS)
                    show(
                        Hint(
                            if (back) Icons.Rounded.FastRewind else Icons.Rounded.FastForward,
                            (if (back) "-" else "+") + "${settings.seekStepSeconds} s", side = if (back) Side.LEFT else Side.RIGHT,
                        ),
                        linger = true,
                    )
                })
            }
            .pointerInput(settings) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val start = down.position
                    val from = position
                    // The hint sits on the side away from the finger, as in the player.
                    val away = if (start.x < size.width / 2) Side.RIGHT else Side.LEFT
                    val leftHalf = start.x < size.width / 2
                    val brightnessSide = leftHalf != settings.swapSwipeSides
                    var moved = Offset.Zero
                    var sideways: Boolean? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val delta = change.positionChange()
                        moved += delta
                        if (sideways == null && moved.getDistance() > viewConfiguration.touchSlop) sideways = abs(moved.x) > abs(moved.y)
                        when (sideways) {
                            true -> {
                                // The same reach as a real swipe: the full width covers seekSwipeSeconds.
                                val by = (moved.x / size.width * settings.seekSwipeSeconds * 1000 * settings.swipeSensitivity).toLong()
                                position = (from + by).coerceIn(0L, CLIP_MS)
                                val sign = if (position >= from) "+" else "-"
                                show(Hint(text = formatDuration(position), detail = sign + formatDuration(abs(position - from)), sticky = true), linger = false)
                            }
                            false -> {
                                val up = -delta.y / size.height * 1.3f * settings.swipeSensitivity
                                if (brightnessSide) {
                                    brightness = (brightness + up).coerceIn(0.01f, 1f)
                                    show(Hint(brightnessIcon(brightness), "${(brightness * 100).roundToInt()}%", level = brightness, sticky = true, side = away), linger = false)
                                } else {
                                    volume = (volume + up).coerceIn(0f, 1f)
                                    show(Hint(volumeIcon(volume), "${(volume * 100).roundToInt()}%", level = volume, sticky = true, side = away), linger = false)
                                }
                            }
                            null -> Unit
                        }
                        if (sideways != null) change.consume()
                    }
                    if (sideways != null) hint?.let { show(it.copy(sticky = false), linger = true) }
                }
            },
    ) {
        // Brightness dims the picture, so the demo answers like the screen would.
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = (1f - brightness) * 0.6f)))
        Icon(Icons.Rounded.Movie, null, Modifier.align(Alignment.Center).size(56.dp), tint = Color.White.copy(alpha = 0.35f))
        HintOverlay(hint, belowControls = false)
        Text(
            "${formatDuration(position)} / ${formatDuration(CLIP_MS)}", Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 14.dp),
            style = MaterialTheme.typography.labelSmall, color = Color.White,
        )
        LinearProgressIndicator(
            { position.toFloat() / CLIP_MS }, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
            color = MaterialTheme.colorScheme.primary, trackColor = Color.White.copy(alpha = 0.25f), gapSize = 0.dp, drawStopIndicator = {},
        )
    }
}

private fun Modifier.matchParentSize() = this.then(Modifier.fillMaxWidth().aspectRatio(16f / 9f))

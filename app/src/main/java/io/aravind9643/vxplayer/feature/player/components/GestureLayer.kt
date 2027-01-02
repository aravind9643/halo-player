@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.player.components

import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FastForward
import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import io.aravind9643.core.format.formatDuration
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.LongPressAction
import io.aravind9643.vxplayer.data.model.PlaybackUiState
import io.aravind9643.vxplayer.data.model.SubtitleStyleSettings
import io.aravind9643.vxplayer.data.model.TapAction
import io.aravind9643.vxplayer.feature.player.DOUBLE_TAP_MS
import io.aravind9643.vxplayer.feature.player.SPEED_STEP

private enum class Drag { NONE, SEEK, BRIGHTNESS, VOLUME, PINCH, HOLD, TEXT_MOVE, TEXT_SIZE, TEXT_LINE, IGNORED }

/** How far a finger that holds the speed up slides for the next step, and how big that step is. */
private val SPEED_SLIDE = 32.dp

internal fun Activity.setBrightness(value: Float) {
    window.attributes = window.attributes.apply { screenBrightness = value }
}

private fun Activity.currentBrightness(): Float = window.attributes.screenBrightness.takeIf { it >= 0f }
    ?: runCatching { Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f).coerceIn(0f, 1f)

/** Taps, holds, swipes and pinches, decided in one place so they cannot fight each other. */
@Composable
internal fun GestureLayer(
    state: PlaybackUiState, settings: AppSettings, vm: MainViewModel,
    onHint: (Hint?) -> Unit, onPan: (Offset) -> Unit, onToggleControls: () -> Unit, onScreenshot: () -> Unit, onZoomReset: () -> Unit,
    isOnText: (Offset) -> Boolean, onText: (style: SubtitleStyleSettings, done: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val controller = vm.player
    // The gesture loop runs for the life of the screen, so it reads the latest values through these.
    val now by rememberUpdatedState(state)
    val prefs by rememberUpdatedState(settings)
    val toggleControls by rememberUpdatedState(onToggleControls)
    val takeScreenshot by rememberUpdatedState(onScreenshot)
    val movePicture by rememberUpdatedState(onPan)
    val resetPicture by rememberUpdatedState(onZoomReset)
    val touchesText by rememberUpdatedState(isOnText)
    val styleText by rememberUpdatedState(onText)

    // Silent where Android's own touch vibration is off.
    fun tick(kind: Int = HapticFeedbackConstantsCompat.CLOCK_TICK) {
        if (prefs.gestureVibration) ViewCompat.performHapticFeedback(view, kind)
    }

    fun act(action: TapAction) = when (action) {
        TapAction.CONTROLS -> toggleControls()
        TapAction.PLAY_PAUSE -> controller.togglePlayPause()
        TapAction.NONE -> Unit
    }

    Box(
        Modifier.fillMaxSize()
            .semantics {
                onClick("Show or hide controls") {
                    toggleControls()
                    true
                }
            }
            .pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                var tapJob: Job? = null
                var lastTapMs = 0L
                var lastTapZone = -1
                var skipUntilMs = 0L
                var skipped = 0
                // Phones have about 15 volume steps. This is the exact level asked for, so the next swipe goes on from there.
                var lastVolume = -1f

                awaitEachGesture {
                    val down = awaitFirstDown()
                    val start = down.position
                    var mode = if (now.isLocked) Drag.IGNORED else Drag.NONE
                    var travelled = 0f
                    var origin = Offset.Zero
                    var seekFrom = 0L
                    var seekTarget = 0L
                    var level = 0f
                    var levelHint: Hint? = null
                    val onLine = !now.isLocked && prefs.subtitleGestures && touchesText(start)
                    val textBefore = prefs.subtitleStyle
                    var textNow = textBefore
                    var sideways = 0f
                    var finger = start
                    var speed = prefs.longPressSpeed
                    var speedFrom = start.x
                    var seekSide = 0
                    // Away from the finger, which would cover it.
                    val away = if (start.x < size.width / 2) Side.RIGHT else Side.LEFT
                    val maxVolume = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    // Swipes from the very edge belong to the system.
                    val atEdge = start.y < 24.dp.toPx() || start.y > size.height - 24.dp.toPx()

                    val hold = scope.launch {
                        delay(viewConfiguration.longPressTimeoutMillis)
                        if (mode != Drag.NONE) return@launch
                        mode = Drag.HOLD
                        speedFrom = finger.x
                        if (prefs.longPress != LongPressAction.NONE) tick(HapticFeedbackConstantsCompat.LONG_PRESS)
                        when (prefs.longPress) {
                            LongPressAction.SPEED -> {
                                controller.holdSpeed(speed)
                                onHint(Hint(text = speedText(speed), sticky = true, speed = true))
                            }
                            LongPressAction.PLAY_PAUSE -> controller.togglePlayPause()
                            LongPressAction.SCREENSHOT -> takeScreenshot()
                            LongPressAction.NONE -> Unit
                        }
                    }
                    var cancelled = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val fingers = event.changes.filter { it.pressed }
                            if (fingers.isEmpty()) {
                                cancelled = false
                                break
                            }
                            if (fingers.size >= 2 && onLine && (mode == Drag.NONE || mode == Drag.TEXT_SIZE)) {
                                mode = Drag.TEXT_SIZE
                                textNow = textNow.copy(fontSizeSp = (textNow.fontSizeSp * event.calculateZoom()).coerceIn(10f, 48f))
                                styleText(textNow, false)
                                onHint(Hint(text = "Text ${textNow.fontSizeSp.roundToInt()} sp"))
                            } else if (fingers.size >= 2 && prefs.pinchZoomEnabled && (mode == Drag.NONE || mode == Drag.PINCH) && !now.isAudioOnly) {
                                mode = Drag.PINCH
                                controller.setZoom(controller.state.value.zoom * event.calculateZoom())
                                movePicture(event.calculatePan())
                                onHint(Hint(text = "${(controller.state.value.zoom * 100).roundToInt()}%"))
                            } else if (fingers.size == 1) {
                                finger = fingers[0].position
                                val moved = finger - start
                                travelled = maxOf(travelled, moved.getDistance())
                                if (mode == Drag.NONE && travelled > slop) {
                                    origin = moved
                                    mode = when {
                                        atEdge -> Drag.IGNORED
                                        onLine -> if (abs(moved.x) > abs(moved.y)) Drag.TEXT_LINE else Drag.TEXT_MOVE
                                        abs(moved.x) > abs(moved.y) ->
                                            if (prefs.horizontalSeekEnabled && now.durationMs > 0) Drag.SEEK else Drag.IGNORED
                                        !prefs.swipeGesturesEnabled -> Drag.IGNORED
                                        (start.x < size.width / 2) != prefs.swapSwipeSides -> Drag.BRIGHTNESS
                                        else -> Drag.VOLUME
                                    }
                                    seekFrom = controller.exoPlayer?.currentPosition ?: now.positionMs
                                    seekTarget = seekFrom
                                    level = if (mode == Drag.BRIGHTNESS) {
                                        activity?.currentBrightness() ?: 0.5f
                                    } else {
                                        val step = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                                        if ((lastVolume * maxVolume).roundToInt() == step) lastVolume else step.toFloat() / maxVolume
                                    }
                                }
                                val delta = moved - origin
                                val up = -delta.y / size.height * 1.3f * prefs.swipeSensitivity
                                when (mode) {
                                    Drag.HOLD -> if (prefs.longPress == LongPressAction.SPEED) {
                                        // Counted from the last step, so turning back answers at once even at either end.
                                        val steps = ((finger.x - speedFrom) / SPEED_SLIDE.toPx()).toInt()
                                        speedFrom += steps * SPEED_SLIDE.toPx()
                                        val next = (speed + steps * SPEED_STEP).coerceIn(SPEED_STEP, 4f)
                                        if (next != speed) {
                                            speed = next
                                            controller.holdSpeed(speed)
                                            onHint(Hint(text = speedText(speed), sticky = true, speed = true))
                                            tick()
                                        }
                                    }
                                    Drag.TEXT_MOVE -> {
                                        val highest = size.height.toDp().value * 0.8f
                                        textNow = textNow.copy(bottomPaddingDp = (textBefore.bottomPaddingDp.coerceAtMost(highest) - delta.y.toDp().value).coerceIn(0f, highest))
                                        styleText(textNow, false)
                                    }
                                    Drag.TEXT_LINE -> sideways = moved.x
                                    Drag.SEEK -> {
                                        val by = (delta.x / size.width * prefs.seekSwipeSeconds * 1000 * prefs.swipeSensitivity).toLong()
                                        val before = seekTarget
                                        seekTarget = (seekFrom + by).coerceIn(0L, now.durationMs)
                                        if (abs(seekTarget - before) > 0) controller.scrubTo(seekTarget)
                                        val sideNow = seekTarget.compareTo(seekFrom)
                                        if (sideNow != 0) {
                                            if (seekSide == -sideNow) tick()
                                            seekSide = sideNow
                                        }
                                        val sign = if (seekTarget >= seekFrom) "+" else "−"
                                        onHint(Hint(text = formatDuration(seekTarget), detail = sign + formatDuration(abs(seekTarget - seekFrom)), sticky = true))
                                    }
                                    Drag.BRIGHTNESS -> {
                                        val value = (level + up).coerceIn(0.01f, 1f)
                                        val percent = (value * 100).roundToInt()
                                        // Each change lays the window out again, so only pass on the ones that can be seen.
                                        if (levelHint?.text != "$percent%") activity?.setBrightness(value)
                                        if (reachesEnd(levelHint?.level ?: level, value, 0.01f)) tick()
                                        levelHint = Hint(brightnessIcon(value), "$percent%", level = value, sticky = true, side = away)
                                        onHint(levelHint)
                                    }
                                    Drag.VOLUME -> {
                                        val value = (level + up).coerceIn(0f, 1f)
                                        val step = (value * maxVolume).roundToInt()
                                        // Fails while Do not disturb blocks volume changes.
                                        if (step != audio.getStreamVolume(AudioManager.STREAM_MUSIC)) runCatching {
                                            audio.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0)
                                        }
                                        lastVolume = value
                                        if (reachesEnd(levelHint?.level ?: level, value, 0f)) tick()
                                        // Turning the volume up means wanting to hear something.
                                        if (now.isMuted && up > 0f) controller.setMuted(false)
                                        // Turning it down takes off a boost set in the Audio panel first.
                                        if (value < 1f) controller.setBoostPercent(100)
                                        levelHint = Hint(
                                            volumeIcon(if (controller.state.value.isMuted) 0f else value), "${(value * 100).roundToInt()}%",
                                            level = value, sticky = true, side = away,
                                        )
                                        onHint(levelHint)
                                    }
                                    else -> Unit
                                }
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } finally {
                        hold.cancel()
                        if (mode == Drag.HOLD && prefs.longPress == LongPressAction.SPEED) {
                            controller.holdSpeed(null)
                            onHint(null)
                        }
                        // The level stays for as long as the finger does, and a moment longer.
                        levelHint?.let { onHint(it.copy(sticky = false)) }
                        if (mode == Drag.TEXT_MOVE || mode == Drag.TEXT_SIZE) styleText(textNow, true)
                        if (cancelled && mode == Drag.SEEK) {
                            controller.endScrub(seekFrom)
                            onHint(null)
                        }
                    }
                    if (cancelled) return@awaitEachGesture

                    when (mode) {
                        Drag.SEEK -> {
                            controller.endScrub(seekTarget)
                            onHint(null)
                        }
                        // Like turning a page: pulling to the left brings what comes next.
                        Drag.TEXT_LINE -> if (abs(sideways) > 40.dp.toPx()) {
                            val next = sideways < 0
                            val found = controller.jumpToLine(next)
                            onHint(Hint(text = if (next) { if (found) "Next line" else "No later line is known" } else { if (found) "Line again" else "No earlier line" }))
                        }
                        Drag.BRIGHTNESS -> if (prefs.rememberBrightness) {
                            activity?.currentBrightness()?.let { b -> vm.edit { it.copy(savedBrightness = b) } }
                        }
                        Drag.PINCH -> {
                            // Settle on the normal size when the pinch ends close to it.
                            if (abs(controller.state.value.zoom - 1f) < 0.06f) {
                                controller.setZoom(1f)
                                resetPicture()
                            }
                            controller.saveZoom()
                        }
                        Drag.IGNORED -> if (now.isLocked && travelled <= slop) toggleControls()
                        Drag.NONE -> {
                            val time = System.currentTimeMillis()
                            val zone = (start.x / size.width * 3).toInt().coerceIn(0, 2)
                            val side = zone != 1 && prefs.doubleTapSeekEnabled
                            val again = zone == lastTapZone && time - lastTapMs < DOUBLE_TAP_MS
                            when {
                                side && zone == lastTapZone && time < skipUntilMs || side && again -> {
                                    tapJob?.cancel()
                                    if (time >= skipUntilMs) skipped = 0
                                    skipped += prefs.seekStepSeconds
                                    skipUntilMs = time + 700
                                    controller.seekBy((if (zone == 0) -1000L else 1000L) * prefs.seekStepSeconds)
                                    onHint(Hint(
                                        if (zone == 0) Icons.Rounded.FastRewind else Icons.Rounded.FastForward, (if (zone == 0) "−" else "+") + "$skipped s",
                                        side = if (zone == 0) Side.LEFT else Side.RIGHT,
                                    ))
                                }
                                !side && again && prefs.centerDoubleTap != TapAction.NONE -> {
                                    tapJob?.cancel()
                                    act(prefs.centerDoubleTap)
                                }
                                else -> {
                                    tapJob?.cancel()
                                    tapJob = scope.launch {
                                        delay(DOUBLE_TAP_MS)
                                        act(prefs.singleTap)
                                    }
                                }
                            }
                            lastTapMs = time
                            lastTapZone = zone
                        }
                        else -> Unit
                    }
                }
            },
    )
}

private fun reachesEnd(before: Float, after: Float, lowest: Float) = before != after && (after == lowest || after == 1f)

internal fun brightnessIcon(level: Float) = when {
    level < 0.34f -> Icons.Rounded.BrightnessLow
    level < 0.67f -> Icons.Rounded.BrightnessMedium
    else -> Icons.Rounded.BrightnessHigh
}

internal fun volumeIcon(level: Float) = when {
    level <= 0f -> Icons.AutoMirrored.Rounded.VolumeOff
    level < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
    else -> Icons.AutoMirrored.Rounded.VolumeUp
}

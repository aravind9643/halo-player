@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.ui.player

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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.Spring
import io.aravind9643.vxplayer.ui.components.PlayPauseIcon
import io.aravind9643.vxplayer.ui.HaloUiState
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.aravind9643.vxplayer.model.DecoderMode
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
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.aravind9643.vxplayer.model.AppSettings
import io.aravind9643.vxplayer.model.LongPressAction
import io.aravind9643.vxplayer.model.OrientationMode
import io.aravind9643.vxplayer.model.PlaybackUiState
import io.aravind9643.vxplayer.model.PlayerTool
import io.aravind9643.vxplayer.model.SubtitleStyleSettings
import io.aravind9643.vxplayer.player.matchingRefreshRate
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import io.aravind9643.vxplayer.model.TapAction
import io.aravind9643.vxplayer.model.formatDuration
import io.aravind9643.vxplayer.player.HaloVideoView
import io.aravind9643.vxplayer.player.PictureTransform
import io.aravind9643.vxplayer.ui.HaloViewModel
import io.aravind9643.vxplayer.ui.theme.HaloTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class Drag { NONE, SEEK, BRIGHTNESS, VOLUME, PINCH, HOLD, TEXT_MOVE, TEXT_SIZE, TEXT_LINE, IGNORED }

private const val DOUBLE_TAP_MS = 260L

/** How far a finger that holds the speed up slides for the next step, and how big that step is. */
private val SPEED_SLIDE = 32.dp
private const val SPEED_STEP = 0.25f

@Composable
fun PlayerScreen(ui: HaloUiState, vm: HaloViewModel, isInPip: Boolean, onEnterPip: () -> Unit) {
    val state by vm.player.state.collectAsStateWithLifecycle()
    val settings = ui.settings
    val song = state.currentVideo?.takeIf { it.isAudio }
    if (song != null) return MusicPlayer(song, state, ui, vm)
    val tv by vm.tv.state.collectAsStateWithLifecycle()
    val remote = tv
    if (remote != null) {
        BackHandler(onBack = vm::closePlayer)
        HaloTheme(settings, dark = true) { TvRemote(remote, vm.tv::togglePlay, vm.tv::seekTo, vm.tv::setVolume, vm.tv::stop, vm::closePlayer) }
        return
    }
    HaloTheme(settings, dark = true) { PlayerContent(state, settings, vm, isInPip, onEnterPip) }
}

@Composable
private fun PlayerContent(state: PlaybackUiState, settings: AppSettings, vm: HaloViewModel, isInPip: Boolean, onEnterPip: () -> Unit) {
    val controller = vm.player
    val context = LocalContext.current
    val activity = LocalActivity.current
    val video = state.currentVideo
    var controlsShown by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<PlayerSheet?>(null) }
    var hint by remember { mutableStateOf<Hint?>(null) }
    var pan by remember(video?.uriString) { mutableStateOf(Offset.Zero) }
    var surface by remember { mutableStateOf<HaloVideoView?>(null) }
    // Whoever holds the speed up wants to watch: the controls step aside until the finger leaves.
    val showControls = controlsShown && !isInPip && !state.isLocked && hint?.speed != true
    // How the subtitles look while fingers are still moving or stretching them. It is saved once they let go.
    var textDraft by remember { mutableStateOf<SubtitleStyleSettings?>(null) }
    LaunchedEffect(settings.subtitleStyle) { textDraft = null }
    // Buttons for single frames, until the video plays on.
    var stepping by remember { mutableStateOf(false) }
    LaunchedEffect(state.isPlaying) { if (state.isPlaying) stepping = false }

    // A skip buffers for a blink; showing a spinner each time would only make it feel slow.
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(state.isBuffering, state.errorMessage) {
        waiting = false
        if (state.isBuffering && state.errorMessage == null) {
            delay(500)
            waiting = true
        }
    }

    PlayerWindow(state, settings)

    LaunchedEffect(showControls, touches, scrubbing, state.isPlaying, settings.controlsTimeoutMs, sheet) {
        if (showControls && state.isPlaying && !scrubbing && sheet == null && settings.controlsTimeoutMs > 0) {
            delay(settings.controlsTimeoutMs.toLong())
            controlsShown = false
        }
    }
    LaunchedEffect(hint) {
        if (hint != null && hint?.sticky != true) {
            delay(900)
            hint = null
        }
    }

    val screenshot = { surface?.capture(state.videoWidth, state.videoHeight, vm::saveScreenshot) ?: Unit }
    var lastBack by remember { mutableLongStateOf(0L) }
    BackHandler {
        val now = System.currentTimeMillis()
        when {
            state.isLocked -> controlsShown = true // Shows the way to unlock.
            settings.doubleBackToExit && now - lastBack > 2_000 -> {
                lastBack = now
                hint = Hint(text = "Press back again to leave")
            }
            else -> vm.closePlayer()
        }
    }

    val overlayPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (vm.canShowPopup()) vm.showPopup()
    }
    fun runTool(tool: PlayerTool) {
        touches++
        when (tool) {
            PlayerTool.AUDIO -> sheet = PlayerSheet.AUDIO
            PlayerTool.SUBTITLES -> sheet = PlayerSheet.SUBTITLES
            PlayerTool.SPEED -> sheet = PlayerSheet.SPEED
            PlayerTool.ASPECT -> {
                controller.cycleAspectRatio()
                pan = Offset.Zero
                hint = Hint(text = controller.state.value.aspectRatioMode.label)
            }
            PlayerTool.ROTATE -> sheet = PlayerSheet.ROTATION
            PlayerTool.QUEUE -> sheet = PlayerSheet.QUEUE
            PlayerTool.LOCK -> {
                controller.setLocked(true)
                controlsShown = true // The unlock button shows for a moment, so it is known where to find it.
            }
            PlayerTool.KIDS_LOCK -> {
                controller.setLocked(true, forKids = true)
                controlsShown = true
            }
            PlayerTool.FRAMES -> {
                controller.pause()
                stepping = true
                controlsShown = true
            }
            PlayerTool.SAVE_AUDIO -> video?.let { v -> vm.saveSound(v, state.audioTracks.indexOfFirst { it.isSelected }) }
            PlayerTool.TV -> sheet = PlayerSheet.TV
            PlayerTool.PIP -> onEnterPip()
            PlayerTool.POPUP -> if (vm.canShowPopup()) {
                vm.showPopup()
            } else {
                overlayPermission.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
            }
            PlayerTool.BACKGROUND -> vm.playInBackground()
            PlayerTool.AUDIO_ONLY -> {
                val on = !controller.state.value.isAudioOnly
                controller.setAudioOnly(on)
                hint = Hint(text = if (on) "Sound only" else "Picture on")
            }
            PlayerTool.LOOP -> {
                controller.cycleLoopMode()
                hint = Hint(text = "Repeat: ${controller.state.value.loopMode.label}")
            }
            PlayerTool.SHUFFLE -> {
                controller.toggleShuffle()
                hint = Hint(text = if (controller.state.value.isShuffled) "Shuffle on" else "Shuffle off")
            }
            PlayerTool.MUTE -> {
                controller.toggleMute()
                hint = Hint(text = if (controller.state.value.isMuted) "Muted" else "Sound on")
            }
            PlayerTool.SCREENSHOT -> screenshot()
            PlayerTool.EQUALIZER -> sheet = PlayerSheet.EQUALIZER
            PlayerTool.PICTURE -> sheet = PlayerSheet.PICTURE
            PlayerTool.NIGHT -> {
                var on = false
                vm.edit {
                    on = !it.equalizer.nightMode
                    it.copy(equalizer = it.equalizer.copy(nightMode = on))
                }
                hint = Hint(text = if (on) "Night audio on" else "Night audio off")
            }
            PlayerTool.MIRROR -> {
                controller.toggleMirror()
                hint = Hint(text = if (controller.state.value.isMirrored) "Mirrored" else "Mirror off")
            }
            PlayerTool.BOOKMARKS -> sheet = PlayerSheet.BOOKMARKS
            PlayerTool.CHAPTERS -> sheet = PlayerSheet.CHAPTERS
            PlayerTool.AB_REPEAT -> {
                controller.cycleAbRepeat()
                val now = controller.state.value
                hint = Hint(
                    text = when {
                        now.abRepeatB != null -> "Repeating ${formatDuration(now.abRepeatA ?: 0)} – ${formatDuration(now.abRepeatB)}"
                        now.abRepeatA != null -> "Start set. Tap again to set the end"
                        else -> "A–B repeat off"
                    },
                )
            }
            PlayerTool.SLEEP -> sheet = PlayerSheet.SLEEP
            PlayerTool.STATS -> controller.toggleStats()
            PlayerTool.DECODER -> {
                var next = DecoderMode.AUTO
                vm.edit {
                    next = DecoderMode.entries[(it.decoderMode.ordinal + 1) % DecoderMode.entries.size]
                    it.copy(decoderMode = next)
                }
                hint = Hint(text = "Decoder: ${next.label}")
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val cutout = if (settings.useCutout || isInPip) Modifier else Modifier.windowInsetsPadding(WindowInsets.displayCutout)
        if (state.isAudioOnly || !state.hasVideo) {
            AudioArtwork(state, isInPip)
        } else {
            VideoSurface(state, textDraft?.let { settings.copy(subtitleStyle = it) } ?: settings, vm, pan, lift = if (!showControls || sheet != null) 0f else if (isWideScreen()) 124f else 148f, modifier = cutout.fillMaxSize()) { surface = it }
        }

        if (!isInPip) {
            GestureLayer(
                state, settings, vm,
                onHint = { hint = it },
                onPan = { pan += it },
                onToggleControls = { controlsShown = !controlsShown },
                onScreenshot = screenshot,
                onZoomReset = { pan = Offset.Zero },
                isOnText = { at -> surface?.textBounds()?.contains(at.x, at.y) == true },
                onText = { style, done ->
                    textDraft = style.takeUnless { done && it == settings.subtitleStyle }
                    if (done) vm.edit { it.copy(subtitleStyle = it.subtitleStyle.copy(fontSizeSp = style.fontSizeSp, bottomPaddingDp = style.bottomPaddingDp)) }
                },
            )
        }

        AnimatedVisibility(waiting && !(showControls && sheet == null), Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut()) {
            LoadingIndicator(Modifier.size(72.dp))
        }

        AnimatedVisibility(showControls && sheet == null, enter = fadeIn(), exit = fadeOut()) {
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) {
                Controls(
                    state, settings, vm,
                    waiting = waiting,
                    // After an error only the title and the way out are of use.
                    working = state.errorMessage == null,
                    stepping = stepping && !state.isPlaying,
                    onTouched = { touches++ }, onScrubbing = { scrubbing = it }, onTool = ::runTool, onMore = { sheet = PlayerSheet.MORE },
                )
            }
        }

        var unlocking by remember { mutableStateOf(false) }
        if (state.isLocked && controlsShown && !isInPip) {
            LaunchedEffect(unlocking) {
                if (unlocking) return@LaunchedEffect
                delay(3_000)
                controlsShown = false
            }
        }
        KidsUnlock(state.isKidsLocked && controlsShown && !isInPip, { unlocking = it }) {
            controller.setLocked(false)
            controlsShown = true
        }
        UnlockButton(state.isLocked && !state.isKidsLocked && controlsShown && !isInPip) {
            controller.setLocked(false)
            controlsShown = true
        }

        LaunchedEffect(state.formatNotice) { state.formatNotice?.let { hint = Hint(text = it) } }
        HintOverlay(hint.takeIf { !isInPip }, belowControls = showControls && sheet == null)
        Appear(state.takeIf { it.showStats && !isInPip }, Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize()) { StatsOverlay(it) } }
        Appear(state.errorMessage.takeIf { !isInPip }, Modifier.align(Alignment.Center)) { Box { ErrorCard(it, controller::retry, vm::closePlayer) } }
        Appear(state.resumePromptMs.takeIf { !isInPip }, Modifier.align(Alignment.Center)) { at ->
            Box {
                PromptCard("Continue from ${formatDuration(at)}?") {
                    // On its way out the card must not answer twice.
                    val asked = state.resumePromptMs != null
                    TextButton(onClick = { controller.answerResumePrompt(false) }, enabled = asked) { Text("Start over") }
                    Button(onClick = { controller.answerResumePrompt(true) }, enabled = asked) { Text("Continue") }
                }
            }
        }

        sheet?.takeIf { !isInPip }?.let { open ->
            PlayerSheets(open, state, settings, vm, onOpen = { sheet = it }, onTool = {
                sheet = null
                runTool(it)
            }) { sheet = null }
        }
    }

    // A video that was closed from the notification leaves nothing to show here.
    LaunchedEffect(video == null) { if (video == null && activity != null) vm.closePlayer() }
}

@Composable
private fun PlayerWindow(state: PlaybackUiState, settings: AppSettings) {
    val activity = LocalActivity.current ?: return
    val view = LocalView.current
    val sideways = state.rotationDegrees % 180 != 0
    val wide = (state.videoWidth > state.videoHeight) != sideways
    val orientation = when {
        state.isAudioOnly || !state.hasVideo -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        state.orientationMode == OrientationMode.SENSOR -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        state.orientationMode == OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        state.orientationMode == OrientationMode.REVERSE_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        state.orientationMode == OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        state.videoWidth == 0 -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        wide -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    }
    LaunchedEffect(orientation) { activity.requestedOrientation = orientation }
    // The picture stays the only thing that can be used: Home and Recents need Android's own way out as well.
    DisposableEffect(state.isKidsLocked) {
        if (state.isKidsLocked) runCatching { activity.startLockTask() }
        onDispose { if (state.isKidsLocked) runCatching { activity.stopLockTask() } }
    }
    val fps = if (settings.matchRefreshRate && !state.isAudioOnly && state.hasVideo) state.stats.frameRate * state.playbackSpeed else 0f
    DisposableEffect(fps) {
        val display = view.display
        val now = display?.mode
        // The size stays as it is, or the screen would go black for a moment.
        val modes = display?.supportedModes.orEmpty().filter { it.physicalWidth == now?.physicalWidth && it.physicalHeight == now.physicalHeight }
        val best = matchingRefreshRate(modes.map { it.refreshRate }, fps)?.let { rate -> modes.firstOrNull { it.refreshRate == rate } }
        if (best != null) activity.window.attributes = activity.window.attributes.apply { preferredDisplayModeId = best.modeId }
        onDispose { if (best != null) activity.window.attributes = activity.window.attributes.apply { preferredDisplayModeId = 0 } }
    }
    DisposableEffect(state.isPlaying, state.isAudioOnly) {
        view.keepScreenOn = state.isPlaying && !state.isAudioOnly
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(Unit) {
        val bars = WindowCompat.getInsetsController(activity.window, view)
        val lightStatus = bars.isAppearanceLightStatusBars
        val lightNavigation = bars.isAppearanceLightNavigationBars
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        if (settings.rememberBrightness && settings.savedBrightness >= 0f) activity.setBrightness(settings.savedBrightness)
        onDispose {
            bars.show(WindowInsetsCompat.Type.systemBars())
            bars.isAppearanceLightStatusBars = lightStatus
            bars.isAppearanceLightNavigationBars = lightNavigation
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity.setBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        }
    }
}

private fun Activity.setBrightness(value: Float) {
    window.attributes = window.attributes.apply { screenBrightness = value }
}

private fun Activity.currentBrightness(): Float = window.attributes.screenBrightness.takeIf { it >= 0f }
    ?: runCatching { Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f).coerceIn(0f, 1f)

@Composable
private fun VideoSurface(
    state: PlaybackUiState, settings: AppSettings, vm: HaloViewModel, pan: Offset, lift: Float,
    modifier: Modifier, onView: (HaloVideoView?) -> Unit,
) {
    val player by vm.player.playerFlow.collectAsStateWithLifecycle()
    val cues by vm.player.cues.collectAsStateWithLifecycle()
    val second by vm.player.secondText.collectAsStateWithLifecycle()
    // Subtitles make room for the controls and sink back once they are gone.
    val lifted by animateFloatAsState(lift, if (settings.reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "subtitles")
    AndroidView(
        factory = { HaloVideoView(it).also(onView) },
        modifier = modifier,
        onRelease = {
            it.detach()
            onView(null)
        },
        update = {
            it.attach(player)
            it.smooth = !settings.reduceMotion
            it.setVideoAspect(state.videoWidth, state.videoHeight)
            it.setTransform(
                PictureTransform(
                    state.aspectRatioMode, state.zoom, pan.x, pan.y, state.isMirrored, state.rotationDegrees, state.filterSettings,
                ),
            )
            it.setSubtitleStyle(settings.subtitleStyle, lifted)
            it.setSubtitlesVisible(!state.subtitlesDisabled)
            it.setCues(cues, second)
        },
    )
}

@Composable
private fun AudioArtwork(state: PlaybackUiState, compact: Boolean) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
        Surface(
            Modifier.size(if (compact) 64.dp else 200.dp), shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MusicNote, null, Modifier.fillMaxSize(0.4f)) } }
        if (!compact && !state.isLocked && state.currentVideo?.isAudio == false) {
            Text(
                "Playing sound only", Modifier.padding(top = 260.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Taps, holds, swipes and pinches, decided in one place so they cannot fight each other. */
@Composable
private fun GestureLayer(
    state: PlaybackUiState, settings: AppSettings, vm: HaloViewModel,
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

/**
 * The layout people know from other Android players: tracks at the top right, shortcuts under the title,
 * and along the bottom the seek bar over one row with lock, playback and aspect ratio.
 */
@Composable
private fun AnimatedVisibilityScope.Controls(
    state: PlaybackUiState, settings: AppSettings, vm: HaloViewModel, waiting: Boolean, working: Boolean, stepping: Boolean,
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
private fun Transport(state: PlaybackUiState, settings: AppSettings, vm: HaloViewModel, waiting: Boolean, onTouched: () -> Unit, gap: Dp) {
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

private fun reachesEnd(before: Float, after: Float, lowest: Float) = before != after && (after == lowest || after == 1f)

private fun brightnessIcon(level: Float) = when {
    level < 0.34f -> Icons.Rounded.BrightnessLow
    level < 0.67f -> Icons.Rounded.BrightnessMedium
    else -> Icons.Rounded.BrightnessHigh
}

private fun volumeIcon(level: Float) = when {
    level <= 0f -> Icons.AutoMirrored.Rounded.VolumeOff
    level < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
    else -> Icons.AutoMirrored.Rounded.VolumeUp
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

@Composable
private fun BoxScope.PromptCard(title: String, message: String? = null, buttons: @Composable () -> Unit) {
    Surface(
        Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center)
            message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
        }
    }
}

@Composable
private fun BoxScope.ErrorCard(message: String, onRetry: () -> Unit, onClose: () -> Unit) =
    PromptCard("This video cannot play", message) {
        TextButton(onClick = onClose) { Text("Close") }
        Button(onClick = onRetry) { Text("Try again") }
    }

@Composable
private fun BoxScope.StatsOverlay(state: PlaybackUiState) {
    val s = state.stats
    val lines = listOfNotNull(
        "Video  ${s.videoFormat} ${state.videoWidth}×${state.videoHeight}".takeIf { s.videoFormat.isNotEmpty() },
        String.format(Locale.ROOT, "Frames %.2f fps, %d dropped", s.frameRate, s.droppedFrames).takeIf { s.frameRate > 0 || s.droppedFrames > 0 },
        "Color  ${s.color}".takeIf { s.color.isNotEmpty() },
        "Rate   ${s.videoBitrate / 1000} kbit/s".takeIf { s.videoBitrate > 0 },
        "Audio  ${s.audioFormat}".takeIf { s.audioFormat.isNotEmpty() },
        s.videoDecoder.takeIf { it.isNotEmpty() }, s.audioDecoder.takeIf { it.isNotEmpty() },
        "Buffer ${((state.bufferedPositionMs - state.positionMs) / 1000).coerceAtLeast(0)} s",
    )
    Surface(
        Modifier.align(Alignment.CenterStart).windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp),
        shape = MaterialTheme.shapes.medium, color = Color.Black.copy(alpha = 0.65f), contentColor = Color.White,
    ) {
        Text(
            lines.joinToString("\n"), Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
        )
    }
}

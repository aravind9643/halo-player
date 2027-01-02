@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.player

import io.aravind9643.core.ui.motion.Appear
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.Spring
import android.content.Intent
import android.content.pm.ActivityInfo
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.aravind9643.core.format.formatDuration
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.DecoderMode
import io.aravind9643.vxplayer.data.model.OrientationMode
import io.aravind9643.vxplayer.data.model.PlaybackUiState
import io.aravind9643.vxplayer.data.model.PlayerTool
import io.aravind9643.vxplayer.data.model.SubtitleStyleSettings
import io.aravind9643.vxplayer.feature.player.components.Controls
import io.aravind9643.vxplayer.feature.player.components.ErrorCard
import io.aravind9643.vxplayer.feature.player.components.GestureLayer
import io.aravind9643.vxplayer.feature.player.components.Hint
import io.aravind9643.vxplayer.feature.player.components.HintOverlay
import io.aravind9643.vxplayer.feature.player.components.KidsUnlock
import io.aravind9643.vxplayer.feature.player.components.MusicPlayer
import io.aravind9643.vxplayer.feature.player.components.PlayerSheet
import io.aravind9643.vxplayer.feature.player.components.PlayerSheets
import io.aravind9643.vxplayer.feature.player.components.PromptCard
import io.aravind9643.vxplayer.feature.player.components.StatsOverlay
import io.aravind9643.vxplayer.feature.player.components.TvRemote
import io.aravind9643.vxplayer.feature.player.components.UnlockButton
import io.aravind9643.vxplayer.feature.player.components.isWideScreen
import io.aravind9643.vxplayer.feature.player.components.setBrightness
import io.aravind9643.vxplayer.feature.player.engine.PictureTransform
import io.aravind9643.vxplayer.feature.player.engine.PlayerVideoView
import io.aravind9643.vxplayer.feature.player.engine.matchingRefreshRate
import io.aravind9643.vxplayer.ui.theme.VxPlayerTheme

internal const val DOUBLE_TAP_MS = 260L

internal const val SPEED_STEP = 0.25f

@Composable
fun PlayerScreen(ui: MainUiState, vm: MainViewModel, isInPip: Boolean, onEnterPip: () -> Unit) {
    val state by vm.player.state.collectAsStateWithLifecycle()
    val settings = ui.settings
    val song = state.currentVideo?.takeIf { it.isAudio }
    if (song != null) return MusicPlayer(song, state, ui, vm)
    val tv by vm.tv.state.collectAsStateWithLifecycle()
    val remote = tv
    if (remote != null) {
        BackHandler(onBack = vm::closePlayer)
        VxPlayerTheme(settings, dark = true) { TvRemote(remote, vm.tv::togglePlay, vm.tv::seekTo, vm.tv::setVolume, vm.tv::stop, vm::closePlayer) }
        return
    }
    VxPlayerTheme(settings, dark = true) { PlayerContent(state, settings, vm, isInPip, onEnterPip) }
}

@Composable
private fun PlayerContent(state: PlaybackUiState, settings: AppSettings, vm: MainViewModel, isInPip: Boolean, onEnterPip: () -> Unit) {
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
    var surface by remember { mutableStateOf<PlayerVideoView?>(null) }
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

@Composable
private fun VideoSurface(
    state: PlaybackUiState, settings: AppSettings, vm: MainViewModel, pan: Offset, lift: Float,
    modifier: Modifier, onView: (PlayerVideoView?) -> Unit,
) {
    val player by vm.player.playerFlow.collectAsStateWithLifecycle()
    val cues by vm.player.cues.collectAsStateWithLifecycle()
    val second by vm.player.secondText.collectAsStateWithLifecycle()
    // Subtitles make room for the controls and sink back once they are gone.
    val lifted by animateFloatAsState(lift, if (settings.reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "subtitles")
    AndroidView(
        factory = { PlayerVideoView(it).also(onView) },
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

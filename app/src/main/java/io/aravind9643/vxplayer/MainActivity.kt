package io.aravind9643.vxplayer

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.util.Rational
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.aravind9643.core.ui.theme.isDark
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import io.aravind9643.vxplayer.app.AppRoot
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.app.Page
import io.aravind9643.vxplayer.app.UiEvent
import io.aravind9643.vxplayer.data.model.ExitBehavior
import io.aravind9643.vxplayer.data.model.PlaybackUiState
import io.aravind9643.vxplayer.ui.theme.VxPlayerTheme

/** A FragmentActivity because the app lock's system prompt needs one as its host. */
class MainActivity : FragmentActivity() {
    private val vm: MainViewModel by viewModels()
    private val lock get() = (application as VxPlayerApplication).lock
    private var isInPip by mutableStateOf(false)

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.setHasStoragePermission(hasVideoPermission())
    }
    private val consent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        vm.onConsentResult(it.resultCode == RESULT_OK)
    }
    private val pipButtons = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(EXTRA_PIP, 0)) {
                1 -> vm.player.playPrevious()
                2 -> vm.player.togglePlayPause()
                3 -> vm.player.playNext()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ContextCompat.registerReceiver(this, pipButtons, IntentFilter(ACTION_PIP), ContextCompat.RECEIVER_NOT_EXPORTED)
        // A rebuilt activity keeps the intent that first opened it; acting on it again would restart the video.
        if (savedInstanceState == null) handle(intent)
        observe()

        setContent {
            val ui by vm.uiState.collectAsStateWithLifecycle()
            val dark = isDark(ui.settings.themeMode)
            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(style, style)
            }
            VxPlayerTheme(ui.settings, dark) {
                AppRoot(ui, vm, lock, isInPip, ::enterPip, ::askForVideos, if (Build.VERSION.SDK_INT >= 29 && canUseBiometrics()) ::askBiometric else null)
            }
        }
    }

    private fun observe() {
        lifecycleScope.launch { vm.events.collect(::onEvent) }
        lifecycleScope.launch {
            combine(vm.uiState, vm.player.state) { ui, playing -> isSecret(ui, playing) }.distinctUntilChanged().collect { secret ->
                if (secret) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(vm.uiState, vm.player.state) { ui, s -> pipKey(ui, s) }.distinctUntilChanged().collect {
                    runCatching { setPictureInPictureParams(pipParams()) }
                }
            }
        }
    }

    private fun isSecret(ui: MainUiState, playing: PlaybackUiState) =
        (ui.showPlayer && playing.currentVideo?.isPrivate == true) || (ui.page == Page.VAULT && !ui.showPlayer)

    private fun pipKey(ui: MainUiState, s: PlaybackUiState) =
        listOf(ui.showPlayer, ui.settings.exitBehavior, s.isPlaying, s.isAudioOnly, s.videoWidth, s.videoHeight, s.queueIndex, s.queue.size)

    private fun handle(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_PLAYER, false) == true) vm.reopenPlayer() else vm.handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        lock.onStart()
        vm.setHasStoragePermission(hasVideoPermission())
        vm.onAppShown()
    }

    override fun onStop() {
        lock.onStop()
        super.onStop()
        if (!isChangingConfigurations) vm.onAppHidden()
    }

    override fun onDestroy() {
        unregisterReceiver(pipButtons)
        super.onDestroy()
    }

    private fun onEvent(event: UiEvent) {
        when (event) {
            is UiEvent.AskConsent -> consent.launch(IntentSenderRequest.Builder(event.sender).build())
            UiEvent.AskWritePermission -> permissions.launch(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE))
            is UiEvent.Share -> share(event.uris, event.mimeType)
        }
    }

    private fun share(uris: List<Uri>, type: String) {
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        startActivity(Intent.createChooser(send.setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }

    // region Permissions

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun hasVideoPermission(): Boolean = when {
        Build.VERSION.SDK_INT >= 34 -> granted(Manifest.permission.READ_MEDIA_VIDEO) || granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> granted(Manifest.permission.READ_MEDIA_VIDEO)
        else -> granted(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    private fun askForVideos() = permissions.launch(
        when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED, Manifest.permission.POST_NOTIFICATIONS,
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.POST_NOTIFICATIONS)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        },
    )

    // endregion
    // region Biometrics

    private fun canUseBiometrics(): Boolean = when {
        Build.VERSION.SDK_INT >= 30 ->
            getSystemService(BiometricManager::class.java)?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
        Build.VERSION.SDK_INT == 29 -> {
            @Suppress("DEPRECATION")
            getSystemService(BiometricManager::class.java)?.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
        }
        else -> false // Android 8 and 9 use the PIN.
    }

    @RequiresApi(29)
    private fun askBiometric(onSuccess: () -> Unit) {
        val builder = BiometricPrompt.Builder(this)
            .setTitle("Open the vault")
            .setNegativeButton("Use PIN", mainExecutor) { _, _ -> }
        if (Build.VERSION.SDK_INT >= 30) builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        builder.build().authenticate(
            CancellationSignal(), mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            },
        )
    }

    // endregion
    // region Picture-in-picture

    private fun mayPip(): Boolean {
        val s = vm.player.state.value
        return packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) &&
            vm.uiState.value.showPlayer && s.currentVideo != null && s.hasVideo && !s.isAudioOnly && s.errorMessage == null
    }

    private fun shouldAutoPip() = mayPip() && vm.player.state.value.isPlaying && vm.uiState.value.settings.exitBehavior == ExitBehavior.PIP

    private fun pipParams(): PictureInPictureParams {
        val s = vm.player.state.value
        val ratio = (if (s.videoWidth > 0 && s.videoHeight > 0) s.videoWidth.toFloat() / s.videoHeight else 16f / 9f).coerceIn(0.42f, 2.38f)
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
            .setActions(
                listOf(
                    pipAction(1, R.drawable.ic_rewind, "Previous"),
                    if (s.isPlaying) pipAction(2, R.drawable.ic_pause, "Pause") else pipAction(2, R.drawable.ic_play, "Play"),
                    pipAction(3, R.drawable.ic_forward, "Next").apply { isEnabled = vm.player.hasNext },
                ),
            )
        if (Build.VERSION.SDK_INT >= 31) builder.setAutoEnterEnabled(shouldAutoPip()).setSeamlessResizeEnabled(true)
        return builder.build()
    }

    private fun pipAction(code: Int, icon: Int, label: String) = RemoteAction(
        Icon.createWithResource(this, icon), label, label,
        PendingIntent.getBroadcast(
            this, code, Intent(ACTION_PIP).setPackage(packageName).putExtra(EXTRA_PIP, code),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        ),
    )

    private fun enterPip() {
        if (!mayPip() || !runCatching { enterPictureInPictureMode(pipParams()) }.getOrDefault(false)) {
            vm.postStatus("Picture-in-picture is not available")
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && shouldAutoPip()) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPip = isInPictureInPictureMode
    }

    // endregion

    companion object {
        const val EXTRA_OPEN_PLAYER = "open_player"
        private const val ACTION_PIP = "io.aravind9643.vxplayer.PIP"
        private const val EXTRA_PIP = "button"
    }
}

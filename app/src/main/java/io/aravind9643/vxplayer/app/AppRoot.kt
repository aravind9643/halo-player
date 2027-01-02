package io.aravind9643.vxplayer.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.aravind9643.core.lock.AppLock
import io.aravind9643.core.lock.LockScreen
import io.aravind9643.vxplayer.feature.intro.IntroScreen

/**
 * What the activity shows: the lock while the app is locked, the tour the first time, and otherwise the app.
 * A video opened from another app plays at once; the tour waits until it is closed.
 */
@Composable
fun AppRoot(
    ui: MainUiState,
    vm: MainViewModel,
    lock: AppLock,
    isInPip: Boolean,
    onEnterPip: () -> Unit,
    onRequestPermission: () -> Unit,
    askBiometric: ((onSuccess: () -> Unit) -> Unit)?,
) {
    val locked by lock.isLocked.collectAsStateWithLifecycle()
    when {
        locked && !isInPip -> LockScreen(onUnlock = lock::unlock, title = "VX Player is locked")
        ui.showIntro && !ui.showPlayer -> IntroScreen(
            ui.settings, ui.hasStoragePermission, onRequestPermission,
            onCheckForUpdates = { on -> vm.edit { it.copy(checkForUpdates = on) } },
            onFinish = vm::finishIntro,
        )
        else -> VxPlayerApp(ui, vm, isInPip, onEnterPip, onRequestPermission, askBiometric)
    }
}

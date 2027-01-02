package io.aravind9643.vxplayer

import android.app.Application
import io.aravind9643.core.lock.AppLock
import io.aravind9643.core.ui.intro.IntroStore
import io.aravind9643.core.ui.notify.ensureChannel
import android.app.NotificationManager
import io.aravind9643.core.update.AppUpdater
import io.aravind9643.vxplayer.data.remote.cast.TvCaster
import io.aravind9643.vxplayer.data.repository.AppRepository
import io.aravind9643.vxplayer.feature.player.engine.PlayerController
import io.aravind9643.vxplayer.feature.player.engine.PopupPlayer
import io.aravind9643.vxplayer.util.CrashLog

class VxPlayerApplication : Application() {
    val repository by lazy { AppRepository(this) }
    val player by lazy { PlayerController(this, repository) }

    val updater by lazy { AppUpdater(this, "aravind9643/vx-player-android", "VX Player", BuildConfig.VERSION_NAME) }
    val tv by lazy { TvCaster(this, player) }
    val popup by lazy { PopupPlayer(this, player) }
    val intro by lazy { IntroStore(this) }
    /** The optional lock over the whole app. The vault keeps its own PIN on top of it. */
    val lock by lazy { AppLock(this) }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        ensureChannel(
            this, PLAYBACK_CHANNEL_ID, getString(R.string.notification_channel_name), NotificationManager.IMPORTANCE_LOW,
            getString(R.string.notification_channel_description),
        )
    }

    companion object {
        // Stored by Android under this id since the first version; renaming it would leave an orphan channel behind.
        const val PLAYBACK_CHANNEL_ID = "halo_playback_channel"
    }
}

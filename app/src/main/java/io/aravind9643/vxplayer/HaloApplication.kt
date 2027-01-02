package io.aravind9643.vxplayer

import android.app.Application
import io.aravind9643.core.lock.AppLock
import io.aravind9643.core.ui.intro.IntroStore
import io.aravind9643.core.ui.notify.ensureChannel
import android.app.NotificationManager
import io.aravind9643.vxplayer.data.CrashLog
import io.aravind9643.vxplayer.data.HaloRepository
import io.aravind9643.vxplayer.player.HaloPlayerController
import io.aravind9643.vxplayer.player.PopupPlayer
import io.aravind9643.core.update.AppUpdater

class HaloApplication : Application() {
    val repository by lazy { HaloRepository(this) }
    val player by lazy { HaloPlayerController(this, repository) }

    val updater by lazy { AppUpdater(this, "aravind9643/vx-player-android", "VX Player", BuildConfig.VERSION_NAME) }
    val tv by lazy { io.aravind9643.vxplayer.tv.TvCaster(this, player) }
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

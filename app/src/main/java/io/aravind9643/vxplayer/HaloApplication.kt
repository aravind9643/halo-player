package io.aravind9643.vxplayer

import android.app.Application
import android.app.NotificationChannel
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

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        val channel = NotificationChannel(
            PLAYBACK_CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    companion object {
        const val PLAYBACK_CHANNEL_ID = "halo_playback_channel"
    }
}

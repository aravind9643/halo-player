package io.aravind9643.vxplayer.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import io.aravind9643.vxplayer.MainActivity
import io.aravind9643.vxplayer.R
import io.aravind9643.vxplayer.VxPlayerApplication

/** Keeps the phone handing out the video while its screen is off. It lives exactly as long as the TV plays. */
class TvService : Service() {
    private var awake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val caster = (application as VxPlayerApplication).tv
        val playing = caster.state.value
        val open = PendingIntent.getActivity(
            this, 10, Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_PLAYER, true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(this, 11, Intent(this, TvService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(this, VxPlayerApplication.PLAYBACK_CHANNEL_ID).setSmallIcon(R.drawable.ic_play)
            .setContentTitle(playing?.title ?: "VX Player").setContentText(playing?.let { "Playing on ${it.device.name}" }).setContentIntent(open).setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build()).build()
        // Android insists on the notification even when the service is about to go.
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(ID, note)
        if (intent?.action == STOP) caster.stop()
        if (caster.state.value == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (awake == null) {
            awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vxplayer:tv").apply { acquire(6 * 60 * 60 * 1000L) }
            @Suppress("DEPRECATION")
            wifi = (applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "vxplayer:tv")?.apply { acquire() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        awake?.takeIf { it.isHeld }?.release()
        wifi?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private companion object {
        const val STOP = "stop"
        const val ID = 42
    }
}

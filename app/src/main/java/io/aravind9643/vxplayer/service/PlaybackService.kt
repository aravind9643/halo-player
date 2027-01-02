package io.aravind9643.vxplayer.service

import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.Futures
import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import io.aravind9643.vxplayer.MainActivity
import io.aravind9643.vxplayer.VxPlayerApplication
import io.aravind9643.vxplayer.feature.player.engine.PlayerController

/** Lets notification, headset and lock-screen buttons drive VX Player's own queue. */
@OptIn(UnstableApi::class)
class SessionPlayer(val source: Player, private val controller: PlayerController) : ForwardingSimpleBasePlayer(source) {
    // The player only ever holds one item, so on its own it would tell the notification that there is nothing to skip to.
    override fun getState(): State = super.getState().let { state ->
        val commands = state.availableCommands.buildUpon()
            .addAll(
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            ).build()
        state.buildUpon().setAvailableCommands(commands).build()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> = when (seekCommand) {
        Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> {
            controller.playNext(wrapAround = true)
            Futures.immediateVoidFuture()
        }
        Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> {
            controller.playPrevious()
            Futures.immediateVoidFuture()
        }
        else -> super.handleSeek(mediaItemIndex, positionMs, seekCommand)
    }

    override fun handleStop(): ListenableFuture<*> {
        controller.close()
        return Futures.immediateVoidFuture()
    }
}

/** Hands the current player to the service. Private vault videos are never handed over. */
object MediaSessionBridge {
    @Volatile
    var activePlayer: Player? = null
        private set

    @Volatile
    var service: PlaybackService? = null

    fun publish(player: Player?) {
        activePlayer = player
        service?.onPlayerChanged(player)
    }
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        MediaSessionBridge.service = this
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(VxPlayerApplication.PLAYBACK_CHANNEL_ID)
                .build(),
        )
        onPlayerChanged(MediaSessionBridge.activePlayer)
    }

    fun onPlayerChanged(player: Player?) {
        val session = mediaSession
        when {
            player == null -> {
                session?.let {
                    removeSession(it)
                    it.release()
                }
                mediaSession = null
                stopSelf()
            }
            session == null -> {
                val openApp = PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        .putExtra(MainActivity.EXTRA_OPEN_PLAYER, true),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                mediaSession = MediaSession.Builder(this, player).setSessionActivity(openApp).build().also(::addSession)
            }
            session.player !== player -> session.player = player
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady) stopSelf()
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        if (MediaSessionBridge.service === this) MediaSessionBridge.service = null
        super.onDestroy()
    }
}

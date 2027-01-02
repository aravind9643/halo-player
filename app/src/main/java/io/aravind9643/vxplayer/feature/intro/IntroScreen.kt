package io.aravind9643.vxplayer.feature.intro

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.InfoRow
import io.aravind9643.core.ui.components.SwitchRow
import io.aravind9643.core.ui.intro.Intro
import io.aravind9643.core.ui.intro.IntroPage
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.feature.intro.components.GestureDemo

/**
 * The tour VX Player opens with the first time, and again from Settings. The first page is a practice video with
 * the player's real gestures; the last one asks for the videos and offers update checks.
 */
@Composable
fun IntroScreen(
    settings: AppSettings,
    hasVideoAccess: Boolean,
    onAskVideoAccess: () -> Unit,
    onCheckForUpdates: (Boolean) -> Unit,
    onFinish: () -> Unit,
) {
    val pages = listOf(
        IntroPage(
            "Your fingers do the work",
            "Swipe sideways on a video to move through it. Swipe up or down on the left for brightness and on the right " +
                "for volume. Double-tap a side to skip. Try it on the picture above.",
            visual = { GestureDemo(settings, Modifier.widthIn(max = 360.dp)) },
        ),
        IntroPage(
            "Everything in one place",
            "Your videos are sorted by folder, and each one remembers where you stopped. Music, playlists, favourites " +
                "and history sit in their own tabs.",
            Icons.Rounded.VideoLibrary,
        ),
        IntroPage(
            "Beyond this phone",
            "Play straight from a computer or NAS at home over Windows sharing, FTP or WebDAV, and send a video to your " +
                "TV without copying anything.",
            Icons.Rounded.Lan,
        ),
        IntroPage(
            "Private when you need it",
            "Move videos into the vault and they leave the gallery, behind a PIN or your fingerprint. You can lock the " +
                "whole app too, in Settings.",
            Icons.Rounded.Lock,
        ),
        IntroPage(
            "Let's find your videos",
            "VX Player only reads what is on this phone. Nothing is uploaded, and there are no ads or accounts.",
            Icons.Rounded.Folder,
            content = {
                if (hasVideoAccess) {
                    InfoRow(
                        "Your videos can be found", 0, 2, subtitle = "They show up as soon as you start",
                        leading = { Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) },
                    )
                } else {
                    ActionRow(Icons.Rounded.Folder, "Allow access to videos", 0, 2, subtitle = "Needed to list and play them", onClick = onAskVideoAccess)
                }
                SwitchRow(
                    Icons.Rounded.SystemUpdate, "Look for updates at start", settings.checkForUpdates, 1, 2,
                    subtitle = "Asks GitHub for the latest version. Nothing about you is sent", onChange = onCheckForUpdates,
                )
            },
        ),
    )
    Intro(pages, onFinish, finishLabel = "Start watching")
}

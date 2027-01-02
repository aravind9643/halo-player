package io.aravind9643.vxplayer.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import io.aravind9643.vxplayer.MainActivity
import io.aravind9643.vxplayer.R
import io.aravind9643.vxplayer.data.model.AppIcon

/** Shortcuts on the launcher: one under the app's icon, and folders put on the home screen. */
object HomeShortcuts {
    const val RESUME = "io.aravind9643.vxplayer.RESUME"
    const val OPEN_FOLDER = "io.aravind9643.vxplayer.OPEN_FOLDER"
    const val EXTRA_PATH = "path"
    private const val FOLDER_ID = "folder:"

    private fun entry(context: Context, icon: AppIcon) = ComponentName(context.packageName, "io.aravind9643.vxplayer.${icon.alias}")

    /** Shortcuts belong to one launcher entry and go with it, so this has to run before an old icon is switched off. */
    fun publish(context: Context, icon: AppIcon) {
        runCatching {
            val manager = context.getSystemService(ShortcutManager::class.java) ?: return
            manager.dynamicShortcuts = listOf(
                ShortcutInfo.Builder(context, "resume").setActivity(entry(context, icon))
                    .setShortLabel("Resume").setLongLabel("Resume last video")
                    .setIcon(Icon.createWithResource(context, R.drawable.ic_shortcut_play))
                    .setIntent(Intent(RESUME, null, context, MainActivity::class.java)).build(),
            )
            val pinned = manager.pinnedShortcuts.filter { it.id.startsWith(FOLDER_ID) }
            if (pinned.isNotEmpty()) manager.updateShortcuts(pinned.map { ShortcutInfo.Builder(context, it.id).setActivity(entry(context, icon)).build() })
        }
    }

    /** Asks the launcher to put a folder on the home screen. False where the launcher has no such thing. */
    fun pinFolder(context: Context, icon: AppIcon, path: String, name: String): Boolean = runCatching {
        val manager = context.getSystemService(ShortcutManager::class.java)
        if (manager == null || !manager.isRequestPinShortcutSupported) return false
        manager.requestPinShortcut(
            ShortcutInfo.Builder(context, FOLDER_ID + path).setActivity(entry(context, icon))
                .setShortLabel(name.ifBlank { "Videos" }).setIcon(Icon.createWithResource(context, R.drawable.ic_shortcut_folder))
                .setIntent(Intent(OPEN_FOLDER, null, context, MainActivity::class.java).putExtra(EXTRA_PATH, path)).build(),
            null,
        )
    }.getOrDefault(false)
}

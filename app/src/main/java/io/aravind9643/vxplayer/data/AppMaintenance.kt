package io.aravind9643.vxplayer.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import io.aravind9643.vxplayer.BuildConfig
import io.aravind9643.vxplayer.model.AppIcon
import java.io.File
import java.util.Date

/** Keeps the last crash on the device so the user can choose to share it. Nothing is sent anywhere. */
object CrashLog {
    private fun file(context: Context) = File(context.filesDir, "last_crash.txt")

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                file(app).writeText(
                    "VX Player ${BuildConfig.VERSION_NAME}\nAndroid ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT})\n" +
                        "${Build.MANUFACTURER} ${Build.MODEL}\n${Date()}\n\n${error.stackTraceToString()}",
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun read(context: Context): String? = runCatching { file(context).takeIf { it.exists() }?.readText() }.getOrNull()

    fun clear(context: Context) {
        file(context).delete()
    }
}

object AppIconSwitcher {
    fun apply(context: Context, icon: AppIcon) {
        val pm = context.packageManager
        // Enable the new entry before disabling the old one so the launcher never sees the app without an icon.
        (listOf(icon) + (AppIcon.entries - icon)).forEachIndexed { i, candidate ->
            if (i == 1) HomeShortcuts.publish(context, icon)
            pm.setComponentEnabledSetting(
                ComponentName(context.packageName, "io.aravind9643.vxplayer.${candidate.alias}"),
                if (candidate == icon) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}

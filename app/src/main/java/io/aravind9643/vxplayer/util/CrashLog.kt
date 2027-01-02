package io.aravind9643.vxplayer.util

import android.content.Context
import android.os.Build
import java.io.File
import java.util.Date
import io.aravind9643.vxplayer.BuildConfig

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

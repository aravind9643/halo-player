package io.aravind9643.vxplayer.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import io.aravind9643.vxplayer.data.model.AppIcon
import io.aravind9643.vxplayer.service.HomeShortcuts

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

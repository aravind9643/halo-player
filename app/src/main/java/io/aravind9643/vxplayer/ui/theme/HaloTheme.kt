package io.aravind9643.vxplayer.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.aravind9643.core.ui.theme.AppFont as CoreFont
import io.aravind9643.core.ui.theme.CoreTheme
import io.aravind9643.core.ui.theme.ThemeSettings
import io.aravind9643.core.ui.theme.isDark
import io.aravind9643.vxplayer.model.AppFont
import io.aravind9643.vxplayer.model.AppSettings
import io.aravind9643.vxplayer.ui.HaloViewModel
import java.io.File

/** The look stays in [AppSettings] so backups carry it; the shared theme draws it. An imported font rides along as a file. */
fun AppSettings.themeSettings(filesDir: File) = ThemeSettings(
    mode = themeMode,
    accent = accentPalette,
    palette = paletteStyle,
    font = CoreFont.entries.firstOrNull { it.name == appFont.name } ?: CoreFont.SYSTEM,
    dynamicColor = useDynamicColor,
    reduceMotion = reduceMotion,
    customFont = if (appFont == AppFont.CUSTOM) File(filesDir, HaloViewModel.CUSTOM_FONT) else null,
)

/** Writes a choice made in the shared Appearance group back. A custom font stays until another font is picked. */
fun AppSettings.withTheme(theme: ThemeSettings): AppSettings {
    val shown = themeSettings(File(""))
    return copy(
        themeMode = theme.mode, accentPalette = theme.accent, paletteStyle = theme.palette, useDynamicColor = theme.dynamicColor,
        reduceMotion = theme.reduceMotion,
        appFont = if (theme.font == shown.font) appFont else AppFont.entries.firstOrNull { it.name == theme.font.name } ?: AppFont.SYSTEM,
    )
}

@Composable
fun HaloTheme(settings: AppSettings, dark: Boolean = isDark(settings.themeMode), content: @Composable () -> Unit) {
    val filesDir = LocalContext.current.filesDir
    val theme = remember(settings, filesDir) { settings.themeSettings(filesDir) }
    CoreTheme(theme, dark, content)
}

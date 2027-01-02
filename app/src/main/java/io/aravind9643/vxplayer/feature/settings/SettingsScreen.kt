@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.settings

import io.aravind9643.core.ui.motion.PageSwitch
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.lazy.items
import io.aravind9643.core.ui.components.SearchBox
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.aravind9643.core.update.UpdateCard
import io.aravind9643.core.update.UpdateState
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.motion.arrive
import io.aravind9643.core.ui.components.AppearanceSection
import io.aravind9643.core.ui.components.SettingsGroup
import io.aravind9643.core.ui.intro.TutorialRow
import io.aravind9643.core.lock.LockRow
import io.aravind9643.core.ui.components.SectionLabel
import androidx.compose.foundation.lazy.itemsIndexed
import io.aravind9643.core.ui.components.ConfirmDialog
import io.aravind9643.core.ui.components.TextDialog
import io.aravind9643.core.ui.components.CorePage
import java.util.Locale
import kotlin.math.roundToInt
import io.aravind9643.vxplayer.BuildConfig
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.local.RecycleBin
import io.aravind9643.vxplayer.data.local.VideoLibraryScanner
import io.aravind9643.vxplayer.data.model.AppFont
import io.aravind9643.vxplayer.data.model.AppIcon
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.AspectRatioMode
import io.aravind9643.vxplayer.data.model.DecoderMode
import io.aravind9643.vxplayer.data.model.ExitBehavior
import io.aravind9643.vxplayer.data.model.LibraryLayout
import io.aravind9643.vxplayer.data.model.LibraryTab
import io.aravind9643.vxplayer.data.model.LongPressAction
import io.aravind9643.vxplayer.data.model.OrientationMode
import io.aravind9643.vxplayer.data.model.PlayerTool
import io.aravind9643.vxplayer.data.model.RememberScope
import io.aravind9643.vxplayer.data.model.ResumeMode
import io.aravind9643.vxplayer.data.model.SliderStyle
import io.aravind9643.vxplayer.data.model.SubtitleEdge
import io.aravind9643.vxplayer.data.model.SwipeAction
import io.aravind9643.vxplayer.data.model.TapAction
import io.aravind9643.vxplayer.feature.player.components.Controls
import io.aravind9643.vxplayer.feature.player.components.icon
import io.aravind9643.vxplayer.feature.settings.components.Builder
import io.aravind9643.vxplayer.feature.settings.components.IconPreview
import io.aravind9643.vxplayer.feature.settings.components.Item
import io.aravind9643.vxplayer.feature.settings.components.ItemRow
import io.aravind9643.vxplayer.feature.settings.components.LongTextDialog
import io.aravind9643.vxplayer.feature.settings.components.PickerDialog
import io.aravind9643.vxplayer.feature.settings.components.ROOT
import io.aravind9643.vxplayer.feature.settings.components.Section
import io.aravind9643.vxplayer.feature.settings.components.SignInDialog
import io.aravind9643.vxplayer.ui.theme.themeSettings
import io.aravind9643.vxplayer.ui.theme.withTheme
import io.aravind9643.vxplayer.util.CrashLog

internal fun Set<String>.with(value: String, present: Boolean) = if (present) this + value else this - value

private fun times(v: Float) = String.format(Locale.ROOT, "%.2f×", v)

private fun languageName(code: String) = if (code.isBlank()) "Chosen by the video" else Locale.forLanguageTag(code).displayLanguage.ifBlank { code }

private sealed interface Ask {
    data class Language(val audio: Boolean) : Ask
    data object ApiKey : Ask
    data object SignIn : Ask
    data object Reset : Ask
    data object Fonts : Ask
    data class Crash(val text: String) : Ask
}

@Composable
fun SettingsScreen(ui: MainUiState, vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var section by rememberSaveable { mutableStateOf<Section?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var ask by remember { mutableStateOf<Ask?>(null) }
    var picking by remember { mutableStateOf<String?>(null) }
    BackHandler(section != null) { section = null }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(vm::exportBackup) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::importBackup) }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::importFont) }
    val s = ui.settings
    val update by vm.updater.state.collectAsState()
    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    val items = Builder(s, vm::edit).apply {
        at = Section.APPEARANCE
        // Theme, colours, font and motion are in the shared Appearance group above these rows.
        group("Font file and icon")
        if (s.appFont == AppFont.CUSTOM) action("Imported font", "In use. Tap to go back to ${AppFont.JAKARTA.label}") { vm.edit { it.copy(appFont = AppFont.JAKARTA) } }
        else action("Use a font file", "A .ttf or .otf of your own") { fontPicker.launch(arrayOf("font/*", "application/octet-stream", "application/x-font-ttf")) }
        items += Item.Choice(at, "App icon", "The launcher may take a moment to refresh", AppIcon.entries.map { i -> i.label to { vm.setAppIcon(i) } }, s.appIcon.ordinal, { IconPreview(AppIcon.entries[it]) })
        group("Navigation")
        toggle("Tab names", "Show names under the navigation icons", s.showNavLabels) { copy(showNavLabels = it) }
        toggle("Folders tab", null, LibraryTab.FOLDERS in s.visibleTabs) { copy(hiddenTabs = hiddenTabs.with(LibraryTab.FOLDERS.name, !it)) }
        toggle("Music tab", null, LibraryTab.MUSIC in s.visibleTabs) { copy(hiddenTabs = hiddenTabs.with(LibraryTab.MUSIC.name, !it)) }
        toggle("Show the vault in Library", "Turn off to keep it out of sight", s.showVault) { copy(hiddenTabs = hiddenTabs.with(AppSettings.VAULT_ENTRY, !it)) }
        choice("Start on", s.visibleTabs, s.startTab) { copy(startTab = it) }

        at = Section.LIST
        group("Videos")
        choice("Layout", LibraryLayout.entries, s.libraryLayout) { copy(libraryLayout = it) }
        many(
            "Details on videos", null,
            listOf(
                "Resolution" to s.showResolution, "Length" to s.showDuration, "Size" to s.showSize, "Folder" to s.showFolderName,
                "Date added" to s.showDate, "Watch progress" to s.showProgress,
            ),
        ) { i, on ->
            when (i) {
                0 -> copy(showResolution = on)
                1 -> copy(showDuration = on)
                2 -> copy(showSize = on)
                3 -> copy(showFolderName = on)
                4 -> copy(showDate = on)
                else -> copy(showProgress = on)
            }
        }
        range("Thumbnail corners", s.thumbnailCornerDp.toFloat(), 0f..32f, 4f, { "${it.toInt()} dp" }) { copy(thumbnailCornerDp = it.toInt()) }
        range("“New” badge", s.newBadgeDays.toFloat(), 0f..30f, 1f, { if (it < 1) "Off" else "${it.toInt()} days" }) { copy(newBadgeDays = it.toInt()) }
        toggle("Continue watching", null, s.showContinueWatching) { copy(showContinueWatching = it) }
        group("Swipes")
        choice("Swipe right on a video", SwipeAction.entries, s.swipeRight, "In list layouts") { copy(swipeRight = it) }
        choice("Swipe left on a video", SwipeAction.entries, s.swipeLeft, "In list layouts") { copy(swipeLeft = it) }
        group("What is listed")
        range("Hide short videos", s.minDurationSec.toFloat(), 0f..120f, 5f, { if (it < 1) "Off" else "Under ${it.toInt()} s" }) { copy(minDurationSec = it.toInt()) }
        val extensions = (ui.allVideos.map { it.extension } + s.hiddenExtensions).filter { it.isNotBlank() }.distinct().sorted()
        if (extensions.isNotEmpty()) {
            many("File types", "Untick a type to hide it", extensions.map { ".$it" to (it !in s.hiddenExtensions) }) { i, on -> copy(hiddenExtensions = hiddenExtensions.with(extensions[i], !on)) }
        }
        val hidden = s.hiddenFolders.sorted()
        if (hidden.isNotEmpty()) {
            many("Hidden folders", "${hidden.size} hidden. Tick one to show it again", hidden.map { it to false }) { i, on -> copy(hiddenFolders = hiddenFolders.with(hidden[i], !on)) }
        }
        items += Item.Toggle(at, "Look in hidden folders", "Finds videos in dot-folders. Needs access to all files", s.scanHiddenFolders) { on ->
            if (on && !VideoLibraryScanner.hasAllFilesAccess() && Build.VERSION.SDK_INT >= 30) {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")))
                }
            }
            vm.edit { it.copy(scanHiddenFolders = on) }
        }

        at = Section.DECODER
        group("Decoding")
        choice("Decoder", DecoderMode.entries, s.decoderMode, s.decoderMode.subtitle) { copy(decoderMode = it) }
        toggle("Decode audio with FFmpeg", "Helps when a sound track is silent", s.preferSoftwareAudio) { copy(preferSoftwareAudio = it) }

        at = Section.PLAYER
        group("Playback")
        choice("When reopening a video", ResumeMode.entries, s.resumeMode) { copy(resumeMode = it) }
        choice("When leaving the app", ExitBehavior.entries, s.exitBehavior) { copy(exitBehavior = it) }
        toggle("Play the next video", "Continue through the folder or playlist", s.autoPlayNext) { copy(autoPlayNext = it) }
        group("Speed")
        range("Usual speed", s.defaultSpeed, 0.25f..3f, 0.05f, ::times) { copy(defaultSpeed = it) }
        choice("Remember speed", RememberScope.entries, s.rememberSpeed) { copy(rememberSpeed = it) }
        group("Remember")
        toggle("Remember aspect ratio and zoom", "For each video", s.rememberDisplay) { copy(rememberDisplay = it) }
        toggle("Remember tracks", "Audio and subtitle choice for each video", s.rememberTracks) { copy(rememberTracks = it) }
        toggle("Remember repeat and shuffle", null, s.rememberLoop) { copy(rememberLoop = it) }
        toggle("Remember brightness", null, s.rememberBrightness) { copy(rememberBrightness = it) }

        group("Controls")
        val shortcuts = PlayerTool.entries - AppSettings.FIXED_TOOLS
        many("Shortcuts under the title", "Everything else stays under More", shortcuts.map { it.label to (it in s.playerTools) }) { i, on ->
            val tool = shortcuts[i]
            copy(playerTools = if (on) playerTools + tool else playerTools - tool)
        }
        choice("Seek bar", SliderStyle.entries, s.sliderStyle) { copy(sliderStyle = it) }
        toggle("Preview while seeking", "The video follows your finger. Streams change once you let go", s.seekPreview) { copy(seekPreview = it) }
        group("Screen")
        choice("Rotation", OrientationMode.entries, s.orientationMode) { copy(orientationMode = it) }
        val delays = listOf(2_000 to "2 seconds", 3_500 to "3.5 seconds", 5_000 to "5 seconds", 0 to "Never")
        items += Item.Choice(
            at, "Hide controls after", null, delays.map { (ms, label) -> label to { vm.edit { it.copy(controlsTimeoutMs = ms) } } },
            delays.indexOfFirst { it.first == s.controlsTimeoutMs },
        )
        toggle("Clock and battery", null, s.showClock) { copy(showClock = it) }
        toggle("Show time left", "Instead of the full length", s.showRemaining) { copy(showRemaining = it) }
        toggle("Use the camera cutout area", null, s.useCutout) { copy(useCutout = it) }
        toggle("Match the screen to the video", "Uses a refresh rate that shows each frame equally long, where the screen has one", s.matchRefreshRate) { copy(matchRefreshRate = it) }
        toggle("Press back twice to leave", null, s.doubleBackToExit) { copy(doubleBackToExit = it) }
        many("Aspect ratios to cycle through", null, AspectRatioMode.entries.map { it.label to (it.name in s.enabledAspects) }) { i, on ->
            copy(enabledAspects = enabledAspects.with(AspectRatioMode.entries[i].name, on))
        }

        group("Touch")
        choice("Tap", TapAction.entries, s.singleTap) { copy(singleTap = it) }
        toggle("Double-tap the sides to skip", null, s.doubleTapSeekEnabled) { copy(doubleTapSeekEnabled = it) }
        range("Skip by", s.seekStepSeconds.toFloat(), 5f..60f, 5f, { "${it.toInt()} s" }) { copy(seekStepSeconds = it.toInt()) }
        choice("Double-tap the middle", TapAction.entries, s.centerDoubleTap) { copy(centerDoubleTap = it) }
        choice("Touch and hold", LongPressAction.entries, s.longPress) { copy(longPress = it) }
        range("Speed while holding", s.longPressSpeed, 1.25f..4f, 0.25f, ::times) { copy(longPressSpeed = it) }
        toggle("Vibrate lightly", "When holding starts, at the ends of volume and brightness, and where a seek began", s.gestureVibration) { copy(gestureVibration = it) }
        group("Swipe and pinch")
        toggle("Swipe for brightness and volume", null, s.swipeGesturesEnabled) { copy(swipeGesturesEnabled = it) }
        toggle("Swap sides", "Volume on the left, brightness on the right", s.swapSwipeSides) { copy(swapSwipeSides = it) }
        range("Swipe sensitivity", s.swipeSensitivity, 0.5f..2f, 0.25f, ::times) { copy(swipeSensitivity = it) }
        toggle("Swipe sideways to seek", null, s.horizontalSeekEnabled) { copy(horizontalSeekEnabled = it) }
        range("Full swipe covers", s.seekSwipeSeconds.toFloat(), 15f..300f, 15f, { "${it.toInt()} s" }) { copy(seekSwipeSeconds = it.toInt()) }
        toggle("Pinch to zoom", null, s.pinchZoomEnabled) { copy(pinchZoomEnabled = it) }

        at = Section.AUDIO
        group("Volume")
        toggle("Volume boost", "Adds a slider for quiet videos to the Audio panel. Swiping stops at 100%", s.volumeBoostEnabled) { copy(volumeBoostEnabled = it) }
        range("Highest boost", s.maxBoostPercent.toFloat(), 150f..300f, 50f, { "${it.toInt()}%" }) { copy(maxBoostPercent = it.toInt()) }
        group("Track")
        range("Audio delay", s.audioDelayMs.toFloat(), -1000f..1000f, 25f, { "${it.toInt()} ms" }) { copy(audioDelayMs = it.toInt()) }
        action("Preferred language", languageName(s.preferredAudioLanguage)) { ask = Ask.Language(audio = true) }
        group("Interruptions")
        toggle("Pause for calls and other apps", null, s.pauseOnFocusLoss) { copy(pauseOnFocusLoss = it) }
        toggle("Pause when headphones disconnect", null, s.pauseOnDisconnect) { copy(pauseOnDisconnect = it) }

        at = Section.SUBTITLE
        val style = s.subtitleStyle
        group("Style")
        range("Text size", style.fontSizeSp, 12f..40f, 1f, { "${it.toInt()} sp" }) { copy(subtitleStyle = subtitleStyle.copy(fontSizeSp = it)) }
        choice("Text edge", SubtitleEdge.entries, style.edge) { copy(subtitleStyle = subtitleStyle.copy(edge = it)) }
        val colors = listOf("White" to 0xFFFFFFFF, "Yellow" to 0xFFFFEB3B, "Cyan" to 0xFF80DEEA, "Green" to 0xFFA5D6A7, "Grey" to 0xFFBDBDBD)
        items += Item.Choice(
            at, "Text color", null, colors.map { (n, c) -> n to { vm.edit { it.copy(subtitleStyle = it.subtitleStyle.copy(colorArgb = c)) } } },
            colors.indexOfFirst { it.second == style.colorArgb },
        )
        toggle("Bold text", null, style.bold) { copy(subtitleStyle = subtitleStyle.copy(bold = it)) }
        range("Box opacity", style.backgroundOpacity, 0f..1f, 0.05f, { "${(it * 100).roundToInt()}%" }) { copy(subtitleStyle = subtitleStyle.copy(backgroundOpacity = it)) }
        range("Distance from the bottom", style.bottomPaddingDp, 0f..200f, 4f, { "${it.toInt()} dp" }) { copy(subtitleStyle = subtitleStyle.copy(bottomPaddingDp = it)) }
        toggle("Keep the file's own styling", "Fonts, colors, positions and movement, also of ASS subtitles", style.keepEmbeddedStyle) { copy(subtitleStyle = subtitleStyle.copy(keepEmbeddedStyle = it)) }
        toggle("Move subtitles by touch", "Drag to move, pinch to resize, swipe sideways for the next or last line", s.subtitleGestures) { copy(subtitleGestures = it) }
        group("Finding subtitles")
        toggle(
            "Load matching files automatically",
            if (VideoLibraryScanner.hasAllFilesAccess()) "For example Movie.srt next to Movie.mp4" else "Android only allows this with access to all files", s.autoLoadSubtitles,
        ) { copy(autoLoadSubtitles = it) }
        action("Preferred language", languageName(s.preferredSubtitleLanguage)) { ask = Ask.Language(audio = false) }
        action("OpenSubtitles API key", if (vm.subtitles.apiKey.isBlank()) "Needed to search online. Get a free one at opensubtitles.com" else "Saved") { ask = Ask.ApiKey }
        action(if (vm.subtitles.isSignedIn) "Sign out of OpenSubtitles" else "Sign in to OpenSubtitles", "Optional. Raises your daily download limit") {
            if (vm.subtitles.isSignedIn) {
                vm.subtitles.signOut()
                vm.postStatus("Signed out")
            } else {
                ask = Ask.SignIn
            }
        }

        at = Section.GENERAL
        group("History")
        toggle("Save history", "Turn off to stop saving resume points and plays", s.saveHistory) { copy(saveHistory = it) }
        group("Backup and data")
        if (RecycleBin.isAvailable) toggle("Recycle bin", "Keeps deleted videos for 30 days", s.useBin) { copy(useBin = it) }
        action("Export backup", "Settings, favorites, playlists and history. Vault videos are not included") { exporter.launch("vx-player-backup.json") }
        action("Import backup", "Replaces what is here now") { importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
        action("Clear thumbnails", null, vm::clearThumbnails)
        action("Reset settings", "Your videos, playlists and history stay") { ask = Ask.Reset }

        at = Section.ABOUT
        action("VX Player ${BuildConfig.VERSION_NAME}", "Open source under GPL-3.0") { open(vm.updater.projectPage) }
        action("Check for updates", updateHint(update)) { vm.checkForUpdates() }
        toggle("Check when VX Player starts", "Asks GitHub for the latest version. Nothing about you is sent", s.checkForUpdates) { copy(checkForUpdates = it) }
        action("Font licenses", "Inter, Plus Jakarta Sans, Sora, Space Grotesk") { ask = Ask.Fonts }
        CrashLog.read(context)?.let { log -> action("Last crash report", "Stays on this device unless you share it") { ask = Ask.Crash(log) } }
    }.build()

    PageSwitch(section ?: ROOT, { if (it == ROOT) 0 else 1 }) { page ->
        val open = page as? Section
        val searching = query.isNotBlank()
        val shown = when {
            searching -> items.filter { it.title.contains(query, true) || it.hint?.contains(query, true) == true || it.section.title.contains(query, true) }
            else -> items.filter { it.section == open }
        }
        CorePage(open?.title ?: "Settings", { if (open != null) section = null else onBack() }) { inner ->
            LazyColumn(
                Modifier.padding(inner).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (open == null) {
                    item {
                        SearchBox(query, { query = it }, "Search settings", Modifier.padding(top = 4.dp, bottom = 8.dp))
                    }
                    if (!searching) {
                        itemsIndexed(Section.entries) { i, it -> ActionRow(it.icon, it.title, i, Section.entries.size, Modifier.arrive(i), subtitle = it.hint) { section = it } }
                        return@LazyColumn
                    }
                }
                if (open == Section.APPEARANCE) item(key = "appearance") {
                    AppearanceSection(s.themeSettings(context.filesDir), { theme -> vm.edit { it.withTheme(theme) } })
                }
                if (open == Section.GENERAL) item(key = "privacy") {
                    SettingsGroup("Privacy and help") {
                        LockRow(vm.lock, 0, 2)
                        TutorialRow(1, 2, vm::replayIntro)
                    }
                }
                if (open == Section.ABOUT) item { UpdateCard(vm.updater, update, Modifier.padding(bottom = 12.dp)) }
                // While searching, the heading says which page a setting lives on.
                shown.groupBy { if (searching) it.section.title else it.group }.forEach { (heading, rows) ->
                    if (heading.isNotEmpty()) item(key = "heading:$heading") { SectionLabel(heading) }
                    itemsIndexed(rows, key = { _, it -> it.section.name + it.title }) { i, it -> ItemRow(it, i, rows.size) { picking = it.section.name + it.title } }
                }
            }
        }
    }

    // Look the row up again on each change so ticks in an open list follow the stored value.
    when (val item = items.firstOrNull { it.section.name + it.title == picking }) {
        is Item.Choice -> PickerDialog(item.title, item.options.map { it.first }, { it == item.selected }, { picking = null }) {
            picking = null
            item.options[it].second()
        }
        is Item.Many -> PickerDialog(item.title, item.options.map { it.first }, { item.options[it].second }, { picking = null }, many = true) {
            item.set(it, !item.options[it].second)
        }
        else -> Unit
    }
    AskDialog(ask, s, vm) { ask = null }
}

private fun updateHint(state: UpdateState) = when (state) {
    UpdateState.Checking -> "Looking…"
    UpdateState.UpToDate -> "You have the latest version"
    is UpdateState.Available -> "Version ${state.update.version} is available"
    else -> null
}

@Composable
private fun AskDialog(ask: Ask?, s: AppSettings, vm: MainViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    when (ask) {
        null -> Unit
        is Ask.Language -> {
            val current = if (ask.audio) s.preferredAudioLanguage else s.preferredSubtitleLanguage
            val codes = listOf("") + listOf(
                "en", "hi", "te", "ta", "kn", "ml", "bn", "mr", "es", "fr", "de", "it", "pt", "ru", "ja", "ko", "zh", "ar", "tr", "id",
            ).sortedBy(::languageName)
            PickerDialog("Preferred language", codes.map(::languageName), { codes[it] == current }, onDismiss) { i ->
                vm.edit { if (ask.audio) it.copy(preferredAudioLanguage = codes[i]) else it.copy(preferredSubtitleLanguage = codes[i]) }
                onDismiss()
            }
        }
        Ask.ApiKey -> TextDialog("OpenSubtitles API key", "API key", "Save", vm.subtitles.apiKey, onDismiss = onDismiss) {
            vm.subtitles.apiKey = it
            vm.postStatus("API key saved")
        }
        Ask.SignIn -> SignInDialog(vm, onDismiss)
        Ask.Reset -> ConfirmDialog("Reset all settings?", "Everything on these pages goes back to how it was at first.", "Reset", onDismiss, icon = Icons.Rounded.RestartAlt, destructive = true, onConfirm = vm::resetSettings)
        Ask.Fonts -> LongTextDialog("Font licenses", remember { context.assets.open("licenses/fonts.txt").bufferedReader().readText() }, onDismiss)
        is Ask.Crash -> LongTextDialog("Last crash", ask.text, onDismiss, "Share") {
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, ask.text), null))
        }
    }
}

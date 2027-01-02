package io.aravind9643.vxplayer

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.aravind9643.core.update.AppUpdater
import io.aravind9643.core.ui.theme.ThemeMode
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.local.AudioSaver
import io.aravind9643.vxplayer.data.local.HistoryStore
import io.aravind9643.vxplayer.data.local.MediaFileOps
import io.aravind9643.vxplayer.data.local.MusicLibrary
import io.aravind9643.vxplayer.data.local.RecycleBin
import io.aravind9643.vxplayer.data.local.UnlockResult
import io.aravind9643.vxplayer.data.local.VaultSecurity
import io.aravind9643.vxplayer.data.local.VideoLibraryScanner
import io.aravind9643.vxplayer.data.model.AppFont
import io.aravind9643.vxplayer.data.model.AppIcon
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.AspectRatioMode
import io.aravind9643.vxplayer.data.model.Bookmark
import io.aravind9643.vxplayer.data.model.ChannelMode
import io.aravind9643.vxplayer.data.model.EqualizerState
import io.aravind9643.vxplayer.data.model.LibraryTab
import io.aravind9643.vxplayer.data.model.MusicSort
import io.aravind9643.vxplayer.data.model.PlayerTool
import io.aravind9643.vxplayer.data.model.SavedStream
import io.aravind9643.vxplayer.data.model.SubtitleStyleSettings
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.data.model.VideoRecord
import io.aravind9643.vxplayer.data.prefs.AppPreferences
import io.aravind9643.vxplayer.feature.player.engine.DspProcessor
import io.aravind9643.vxplayer.feature.player.engine.FrameClock
import io.aravind9643.vxplayer.feature.player.engine.SubtitleParser
import io.aravind9643.vxplayer.feature.player.engine.matchingRefreshRate
import io.aravind9643.vxplayer.ui.theme.themeSettings
import io.aravind9643.vxplayer.ui.theme.withTheme
import io.aravind9643.vxplayer.util.AppIconSwitcher

@RunWith(RobolectricTestRunner::class)
class DataTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun settings_surviveSavingAndLoading() {
        val changed = AppSettings(
            themeMode = ThemeMode.AMOLED, useDynamicColor = false, appFont = AppFont.SORA, startTab = LibraryTab.FOLDERS,
            hiddenTabs = setOf("VAULT"), hiddenFolders = setOf("/a", "/b"), thumbnailCornerDp = 8, defaultSpeed = 1.5f,
            playerTools = listOf(PlayerTool.LOCK, PlayerTool.PIP), audioDelayMs = -250, savedBrightness = 0.4f,
            equalizer = EqualizerState(enabled = true, bandGainsDb = List(10) { it - 4f }, bassBoost = 0.5f, channelMode = ChannelMode.MONO),
            subtitleStyle = SubtitleStyleSettings(fontSizeSp = 28f, delayMs = 1_500, speed = 1.02f, keepEmbeddedStyle = false),
            streams = listOf(SavedStream("https://example.com/a.m3u8", "A", true)), checkForUpdates = true,
            subtitleGestures = false, matchRefreshRate = false, useBin = false,
        )
        assertEquals(changed, AppPreferences.parseSettingsJson(AppPreferences.serializeSettingsJson(changed)))
        assertEquals(AppSettings(), AppPreferences.parseSettingsJson("{}"))
    }

    @Test
    fun frames_stepByOne() {
        val clock = FrameClock()
        assertEquals("25 a second until it knows better", 1_001L, clock.stepTargetMs(true, 1_000, 0f))
        // 24000/1001, rounded to milliseconds as Matroska does it.
        repeat(60) { clock.saw(Math.round(it * 1001 / 24.0) * 1000) }
        assertEquals(23.976f, clock.fps)
        val shown = clock.shownUs / 1000
        val frames = (0..80).map { Math.round(it * 1001 / 24.0) }
        fun lands(target: Long) = frames.first { it >= target }
        assertEquals(frames[60], lands(clock.stepTargetMs(true, shown, 0f)))
        assertEquals(frames[58], lands(clock.stepTargetMs(false, shown, 0f)))
        clock.reset()
        assertEquals(0f, clock.fps)
        assertEquals(0L, clock.stepTargetMs(false, 10, 30f))
        for (rate in listOf(24f, 25f, 29.97f, 30f, 50f, 59.94f, 60f)) assertEquals(rate, FrameClock.standardRate(rate * 1.0003f))
    }

    @Test
    fun screenRate_fitsTheVideo() {
        val phone = listOf(60f, 90f, 120f)
        assertEquals(120f, matchingRefreshRate(phone, 24f))
        assertEquals(60f, matchingRefreshRate(phone, 30f))
        assertEquals(60f, matchingRefreshRate(phone, 29.97f))
        assertEquals(50f, matchingRefreshRate(listOf(50f, 60f), 25f))
        assertNull(matchingRefreshRate(phone, 25f))
        assertNull(matchingRefreshRate(phone, 0f))
    }

    @Test
    fun lines_canBeJumpedBetween() {
        val starts = listOf(1_000L, 5_000L, 9_000L)
        assertEquals(5_000L, SubtitleParser.lineStart(starts, 1_000, next = true))
        assertNull(SubtitleParser.lineStart(starts, 9_500, next = true))
        assertEquals("back to where this one began", 5_000L, SubtitleParser.lineStart(starts, 7_000, next = false))
        assertEquals("then the one before", 1_000L, SubtitleParser.lineStart(starts, 5_200, next = false))
    }

    @Test
    fun bin_namesAndDays() {
        assertEquals("Trip.mp4", RecycleBin.realName(".trashed-1790000000-Trip.mp4"))
        assertEquals("Trip.mp4", RecycleBin.realName("Trip.mp4"))
        assertEquals(30, RecycleBin.daysLeft(30 * 86_400L, 0))
        assertEquals(1, RecycleBin.daysLeft(10, 0))
        assertEquals(0, RecycleBin.daysLeft(10, 20))
        assertFalse(RecycleBin.accepts("file:///a.mp4"))
    }

    @Test
    fun sound_goesIntoAFileThatFits() {
        assertEquals("m4a", AudioSaver.targetFor("audio/mp4a-latm")!!.extension)
        assertEquals("ogg", AudioSaver.targetFor("audio/opus")!!.extension)
        assertNull(AudioSaver.targetFor("audio/vnd.dts"))
    }

    @Test
    fun history_survivesEncoding() {
        val record = VideoRecord(
            uri = "content://media/1", title = "Trip", folder = "Camera", positionMs = 5_000, durationMs = 60_000, lastPlayedMs = 99,
            playCount = 3, watchedMs = 12_000, speed = 1.25f, aspect = AspectRatioMode.RATIO_4_3, zoom = 1.4f, audioTrack = "en",
            bookmarks = listOf(Bookmark(1_000, "Start")),
        )
        assertEquals(mapOf(record.uri to record), HistoryStore.decode(HistoryStore.encode(listOf(record))))
        assertTrue(HistoryStore.isFinished(59_500, 60_000))
        assertFalse(HistoryStore.isFinished(30_000, 60_000))
    }

    @Test
    fun vault_locksAfterRepeatedWrongPins_andRecoveryCodeWorks() {
        val vault = VaultSecurity(context)
        vault.setPin("2468")
        val code = vault.createRecoveryCode()
        var now = 1_000_000L
        repeat(VaultSecurity.FREE_ATTEMPTS - 1) { assertTrue(vault.tryPin("0000", now) is UnlockResult.Wrong) }
        assertTrue(vault.tryPin("0000", now) is UnlockResult.LockedOut)
        assertTrue("the right PIN must wait too", vault.tryPin("2468", now) is UnlockResult.LockedOut)
        assertTrue("a restart must not lift the wait", VaultSecurity(context).tryPin("2468", now) is UnlockResult.LockedOut)
        now += VaultSecurity.lockDurationMs(VaultSecurity.FREE_ATTEMPTS) + 1
        assertEquals(UnlockResult.Success, vault.tryPin("2468", now))
        assertEquals(UnlockResult.Success, vault.tryRecoveryCode(code.lowercase(), now))
    }

    @Test
    fun music_isGroupedAndSorted() {
        fun song(id: Long, title: String, artist: String, album: String, albumId: Long, track: Int, folder: String) = VideoItem(
            id, title, "$title.mp3", "content://media/external/audio/media/$id", "::music", artist, 60_000 * id, 1, 0, 0, "audio/mpeg", id, id,
            album = album, albumId = albumId, trackNumber = track, musicFolder = folder,
        )
        val songs = listOf(
            song(1, "b", "Zed", "Best of", 10, 2, "Music/Rock"), song(2, "a", "Zed", "Best of", 10, 1, "Music/Rock"),
            song(3, "c", "Amy", "Best of", 11, 1, "Download"), song(4, "d", "Amy", "", 0, 0, ""), song(5, "e", "Bo", "Best of", 10, 3, "Music"),
        )
        val albums = MusicLibrary.albums(songs)
        assertEquals("two albums may share a name, and a song without one is left out", listOf(3, 1), albums.map { it.songs.size })
        assertEquals("track order", listOf("a", "b", "e"), albums[0].songs.map { it.title })
        assertEquals("Various artists", albums[0].detail)
        assertEquals(listOf("Amy", "Bo", "Zed"), MusicLibrary.artists(songs).map { it.title })
        assertEquals(setOf("Rock", "Download", "Internal storage", "Music"), MusicLibrary.folders(songs).map { it.title }.toSet())
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), MusicLibrary.sort(songs, MusicSort.NEWEST).map { it.id })
        assertEquals(listOf("a", "b"), MusicLibrary.search(songs, "zed").map { it.title }.sorted())
        assertTrue(VideoRecord(songs[0].uriString).isSong)
    }

    @Test
    fun updater_picksTheRightApk_andOnlyNewerVersions() {
        assertTrue(AppUpdater.isNewer("v1.10.0", "1.9.9"))
        assertFalse(AppUpdater.isNewer("1.0.0", "1.0.0"))
        assertFalse(AppUpdater.isNewer("0.9", "1.0.0"))
        fun asset(name: String) = """{"name":"$name","browser_download_url":"https://github.com/x/$name","size":9,"digest":"sha256:ab"}"""
        val release = JSONObject(
            """{"tag_name":"v1.1.0","body":"Notes","assets":[${asset("VX-Player-1.1.0-universal.apk")},${asset("VX-Player-1.1.0-arm64-v8a.apk")}]}""",
        )
        assertTrue(AppUpdater.parseRelease(release, listOf("arm64-v8a"), "1.0.0")!!.apkUrl.endsWith("arm64-v8a.apk"))
        val other = AppUpdater.parseRelease(release, listOf("x86_64"), "1.0.0")!!
        assertTrue(other.apkUrl.endsWith("universal.apk"))
        assertEquals("ab", other.sha256)
        assertNull(AppUpdater.parseRelease(release, listOf("arm64-v8a"), "1.1.0"))
    }

    @Test
    fun theme_keepsTheChoicesStoredInSettings() {
        val dir = java.io.File("files")
        val chosen = AppSettings(themeMode = ThemeMode.AMOLED, accentPalette = io.aravind9643.core.ui.theme.Accent.CORAL, appFont = AppFont.SORA)
        val theme = chosen.themeSettings(dir)
        assertEquals(ThemeMode.AMOLED, theme.mode)
        assertEquals(io.aravind9643.core.ui.theme.AppFont.SORA, theme.font)
        assertNull(theme.customFont)
        val custom = chosen.copy(appFont = AppFont.CUSTOM)
        assertEquals(java.io.File(dir, MainViewModel.CUSTOM_FONT), custom.themeSettings(dir).customFont)
        // Changing something else keeps the imported font; picking a font replaces it.
        assertEquals(AppFont.CUSTOM, custom.withTheme(custom.themeSettings(dir).copy(mode = ThemeMode.LIGHT)).appFont)
        assertEquals(AppFont.INTER, custom.withTheme(theme.copy(font = io.aravind9643.core.ui.theme.AppFont.INTER)).appFont)
    }

    @Test
    fun audio_routesChannels() {
        val out = FloatArray(2)
        DspProcessor.route(floatArrayOf(0.8f, 0.2f), 2, out, 2, ChannelMode.MONO)
        assertArrayEquals(floatArrayOf(0.5f, 0.5f), out, 0.001f)
        DspProcessor.route(floatArrayOf(0.8f, 0.2f), 2, out, 2, ChannelMode.LEFT)
        assertArrayEquals(floatArrayOf(0.8f, 0.8f), out, 0.001f)
    }

    @Test
    fun files_namesAndSubtitlesAreMatched() {
        assertTrue(VideoLibraryScanner.isSidecarOf("Movie.en.srt", "Movie.mp4"))
        assertFalse(VideoLibraryScanner.isSidecarOf("Movie 2.srt", "Movie.mp4"))
        assertEquals("New name.mp4", MediaFileOps.cleanFileName("New name", "old.mp4"))
        assertFalse(MediaFileOps.cleanFileName("../x", "old.mp4").orEmpty().contains('/'))
        assertEquals("Grüße", SubtitleParser.decodeText("Grüße".toByteArray(Charsets.UTF_8)))
        assertEquals("Grüße", SubtitleParser.decodeText("Grüße".toByteArray(Charsets.ISO_8859_1)))
    }

    @Test
    fun launcher_hasExactlyOneIcon_afterEverySwitch() {
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
        fun shown() = context.packageManager.queryIntentActivities(query, 0).map { it.activityInfo.name.substringAfterLast('.') }
        assertEquals(listOf("IconDaybreak"), shown())
        for (icon in AppIcon.entries.reversed()) {
            AppIconSwitcher.apply(context, icon)
            assertEquals(listOf(icon.alias), shown())
        }
    }

    @Test
    fun settings_from_before_the_redesign_get_its_look_once() {
        val old = AppPreferences.parseSettingsJson(
            """{"useDynamicColor":true,"accentPalette":"CORAL","paletteStyle":"EXPRESSIVE","appFont":"SORA","startTab":"HISTORY","seekStepSeconds":30}""",
        )
        val fresh = AppSettings()
        assertEquals(fresh.accentPalette, old.accentPalette)
        assertEquals(false, old.useDynamicColor)
        assertEquals(AppFont.SORA, old.appFont)
        assertEquals(30, old.seekStepSeconds)
        assertEquals(LibraryTab.FOLDERS, old.startTab)
        assertEquals("folders open as a list", false, AppPreferences.parseSettingsJson("""{"look":2,"folderGrid":true}""").folderGrid)
        val before = AppPreferences.parseSettingsJson(
            """{"look":3,"startTab":"VIDEOS","libraryLayout":"GRID","seekStepSeconds":30,"playerTools":["LOCK","SUBTITLES","AUDIO","SPEED","ASPECT","ROTATE"]}""",
        )
        assertEquals("folders come first now", LibraryTab.FOLDERS, before.startTab)
        assertEquals(AppSettings.DEFAULT_TOOLS, before.playerTools)
        assertEquals("playback choices stay", 30, before.seekStepSeconds)
        assertEquals("picked shortcuts stay", listOf(PlayerTool.MUTE), AppPreferences.parseSettingsJson("""{"look":3,"playerTools":["MUTE"]}""").playerTools)
        assertEquals("only once", LibraryTab.VIDEOS, AppPreferences.parseSettingsJson("""{"look":4,"startTab":"VIDEOS"}""").startTab)
        val shelf = """"showContinueWatching":true,"showFolderName":true}"""
        assertEquals("lists lose the shelf", false, AppPreferences.parseSettingsJson("""{"look":4,$shelf""").showContinueWatching)
        assertEquals("unless it is turned on again", true, AppPreferences.parseSettingsJson("""{"look":5,$shelf""").showContinueWatching)
        val chosen = old.copy(useDynamicColor = true, folderGrid = true)
        assertEquals(chosen, AppPreferences.parseSettingsJson(AppPreferences.serializeSettingsJson(chosen)))
    }
}

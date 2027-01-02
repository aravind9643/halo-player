package io.aravind9643.vxplayer.data.prefs

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import io.aravind9643.vxplayer.data.local.HistoryStore
import io.aravind9643.vxplayer.data.model.AppFont
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.EqualizerState
import io.aravind9643.vxplayer.data.model.ExitBehavior
import io.aravind9643.vxplayer.data.model.PlayerTool
import io.aravind9643.vxplayer.data.model.ResumeMode
import io.aravind9643.vxplayer.data.model.SavedStream
import io.aravind9643.vxplayer.data.model.SliderStyle
import io.aravind9643.vxplayer.data.model.SubtitleStyleSettings
import io.aravind9643.vxplayer.data.model.VideoPlaylist
import io.aravind9643.vxplayer.data.model.VideoRecord

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS_JSON, null) ?: return AppSettings()
        return runCatching { parseSettingsJson(raw) }.getOrDefault(AppSettings())
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit().putString(KEY_SETTINGS_JSON, serializeSettingsJson(settings)).apply()
    }

    fun loadFavorites(): Set<String> = prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet().orEmpty()

    fun saveFavorites(favorites: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITES, favorites).apply()
    }

    fun loadPlaylists(): List<VideoPlaylist> {
        val raw = prefs.getString(KEY_PLAYLISTS_JSON, null) ?: return emptyList()
        return runCatching { parsePlaylists(JSONArray(raw)) }.getOrDefault(emptyList())
    }

    fun savePlaylists(playlists: List<VideoPlaylist>) {
        prefs.edit().putString(KEY_PLAYLISTS_JSON, playlistsToJson(playlists).toString()).apply()
    }

    fun loadLastPlayedUri(): String? = prefs.getString(KEY_LAST_PLAYED_URI, null)

    fun saveLastPlayedUri(uri: String?) {
        prefs.edit().putString(KEY_LAST_PLAYED_URI, uri).apply()
    }

    fun folderSpeed(folder: String): Float? =
        prefs.getFloat(KEY_FOLDER_SPEED + folder, 0f).takeIf { it > 0f }

    fun saveFolderSpeed(folder: String, speed: Float) {
        prefs.edit().putFloat(KEY_FOLDER_SPEED + folder, speed).apply()
    }

    fun exportAllJson(history: HistoryStore): String = JSONObject().apply {
        put("app", "VX Player")
        put("version", 2)
        put("settings", JSONObject(serializeSettingsJson(loadSettings())))
        put("favorites", JSONArray(loadFavorites().toList()))
        put("playlists", playlistsToJson(loadPlaylists()))
        put("history", history.toJson())
    }.toString(2)

    /** Reads the whole backup before changing anything, so a damaged file leaves the current data alone. */
    fun importAllJson(json: String, history: HistoryStore): Boolean = runCatching {
        val root = JSONObject(json)
        val settings = parseSettingsJson(root.getJSONObject("settings").toString())
        val favorites = root.optJSONArray("favorites")?.strings()?.toSet()
        val playlists = root.optJSONArray("playlists")?.let(::parsePlaylists)
        val records: Map<String, VideoRecord>? = root.optJSONArray("history")?.let(HistoryStore::decode)

        saveSettings(settings)
        favorites?.let(::saveFavorites)
        playlists?.let(::savePlaylists)
        records?.let(history::replaceAll)
        true
    }.getOrDefault(false)

    companion object {
        // A stored name from the first version; renaming it would reset everyone's settings.
        private const val PREFS_NAME = "halo_prefs"
        private const val KEY_SETTINGS_JSON = "settings_json"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_PLAYLISTS_JSON = "playlists_json"
        private const val KEY_LAST_PLAYED_URI = "last_played_uri"
        private const val KEY_FOLDER_SPEED = "folder_speed:"

        private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }

        private fun playlistsToJson(playlists: List<VideoPlaylist>) = JSONArray(
            playlists.map { pl ->
                JSONObject().apply {
                    put("id", pl.id)
                    put("name", pl.name)
                    put("createdAtMs", pl.createdAtMs)
                    put("uris", JSONArray(pl.videoUris))
                }
            },
        )

        private fun parsePlaylists(arr: JSONArray): List<VideoPlaylist> = (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            VideoPlaylist(
                id = obj.getString("id"),
                name = obj.getString("name"),
                videoUris = obj.optJSONArray("uris")?.strings().orEmpty(),
                createdAtMs = obj.optLong("createdAtMs", 0L),
            )
        }

        fun serializeSettingsJson(settings: AppSettings): String {
            val obj = JSONObject()
            SETTINGS.forEach { it.write(settings, obj) }
            obj.put(KEY_LOOK, LOOK)
            return obj.toString()
        }

        fun parseSettingsJson(raw: String): AppSettings {
            val obj = JSONObject(raw)
            var settings = SETTINGS.fold(AppSettings()) { acc, field -> field.read(acc, obj) }
            // Backups from the first versions stored switches where there are now choices.
            if (!obj.has("resumeMode") && !obj.optBoolean("resumePlayback", true)) {
                settings = settings.copy(resumeMode = ResumeMode.START)
            }
            if (!obj.has("exitBehavior") && !obj.optBoolean("backgroundAudioEnabled", true)) {
                settings = settings.copy(exitBehavior = ExitBehavior.PAUSE)
            }
            if (!obj.has("streams")) {
                val old = obj.optJSONArray("recentStreams")?.strings().orEmpty()
                settings = settings.copy(streams = old.map { SavedStream(it, it) })
            }
            val look = obj.optInt(KEY_LOOK)
            if (look < 2) settings = settings.withNewLook()
            // Folders became a list; the grid is one tap away.
            if (look < 3) settings = settings.copy(folderGrid = false)
            if (look < 4) settings = settings.withFoldersFirst()
            if (look < 5) settings = settings.withPlainLists()
            return settings
        }

        /** Lists of nothing but files, once: no shelf above them and no folder name on each row. */
        private fun AppSettings.withPlainLists(): AppSettings {
            val fresh = AppSettings()
            return copy(
                showContinueWatching = fresh.showContinueWatching, showFolderName = fresh.showFolderName, thumbnailCornerDp = fresh.thumbnailCornerDp,
            )
        }

        /** Opens on folders with detailed lists, once. Shortcuts someone picked for the player stay. */
        private fun AppSettings.withFoldersFirst(): AppSettings {
            val fresh = AppSettings()
            return copy(
                startTab = fresh.startTab, libraryLayout = fresh.libraryLayout, showDate = fresh.showDate,
                playerTools = if (playerTools == DOCK_TOOLS) fresh.playerTools else playerTools,
            )
        }

        /** Moves settings saved before the redesign to its look, once. What people chose for playback stays. */
        private fun AppSettings.withNewLook(): AppSettings {
            val fresh = AppSettings()
            return copy(
                useDynamicColor = fresh.useDynamicColor, accentPalette = fresh.accentPalette, paletteStyle = fresh.paletteStyle,
                appFont = if (appFont == AppFont.SYSTEM) fresh.appFont else appFont,
                thumbnailCornerDp = fresh.thumbnailCornerDp,
                sliderStyle = if (sliderStyle == SliderStyle.WAVY) fresh.sliderStyle else sliderStyle,
                playerTools = if (playerTools == OLD_TOOLS) fresh.playerTools else playerTools,
            )
        }

        private const val KEY_LOOK = "look"
        private const val LOOK = 5
        private val DOCK_TOOLS = listOf(
            PlayerTool.LOCK, PlayerTool.SUBTITLES, PlayerTool.AUDIO, PlayerTool.SPEED, PlayerTool.ASPECT, PlayerTool.ROTATE,
        )
        private val OLD_TOOLS = listOf(
            PlayerTool.AUDIO, PlayerTool.SUBTITLES, PlayerTool.SPEED, PlayerTool.ASPECT, PlayerTool.ROTATE, PlayerTool.QUEUE,
        )

        // --- One line per stored setting. ---

        private class Field<S>(val write: (S, JSONObject) -> Unit, val read: (S, JSONObject) -> S)

        private fun <S> bool(key: String, get: (S) -> Boolean, set: (S, Boolean) -> S) = Field<S>(
            { s, o -> o.put(key, get(s)) },
            { s, o -> set(s, o.optBoolean(key, get(s))) },
        )

        private fun <S> int(key: String, range: IntRange, get: (S) -> Int, set: (S, Int) -> S) = Field<S>(
            { s, o -> o.put(key, get(s)) },
            { s, o -> set(s, o.optInt(key, get(s)).coerceIn(range)) },
        )

        private fun <S> long(key: String, get: (S) -> Long, set: (S, Long) -> S) = Field<S>(
            { s, o -> o.put(key, get(s)) },
            { s, o -> set(s, o.optLong(key, get(s))) },
        )

        private fun <S> float(
            key: String,
            range: ClosedFloatingPointRange<Float>,
            get: (S) -> Float,
            set: (S, Float) -> S,
        ) = Field<S>(
            { s, o -> o.put(key, get(s).toDouble()) },
            { s, o -> set(s, o.optDouble(key, get(s).toDouble()).toFloat().coerceIn(range)) },
        )

        private fun <S> text(key: String, get: (S) -> String, set: (S, String) -> S) = Field<S>(
            { s, o -> o.put(key, get(s)) },
            { s, o -> set(s, o.optString(key, get(s))) },
        )

        private fun <S> texts(key: String, get: (S) -> Set<String>, set: (S, Set<String>) -> S) = Field<S>(
            { s, o -> o.put(key, JSONArray(get(s).toList())) },
            { s, o -> set(s, o.optJSONArray(key)?.strings()?.toSet() ?: get(s)) },
        )

        private inline fun <S, reified T : Enum<T>> choice(
            key: String,
            crossinline get: (S) -> T,
            crossinline set: (S, T) -> S,
        ) = Field<S>(
            { s, o -> o.put(key, get(s).name) },
            { s, o -> set(s, enumValues<T>().firstOrNull { it.name == o.optString(key) } ?: get(s)) },
        )

        private fun <S, T> nested(key: String, fields: List<Field<T>>, get: (S) -> T, set: (S, T) -> S) = Field<S>(
            { s, o -> o.put(key, JSONObject().also { child -> fields.forEach { it.write(get(s), child) } }) },
            { s, o ->
                val child = o.optJSONObject(key)
                if (child == null) s else set(s, fields.fold(get(s)) { acc, f -> f.read(acc, child) })
            },
        )

        private val SUBTITLE_STYLE = listOf<Field<SubtitleStyleSettings>>(
            float("fontSizeSp", 10f..48f, { it.fontSizeSp }) { s, v -> s.copy(fontSizeSp = v) },
            float("backgroundOpacity", 0f..1f, { it.backgroundOpacity }) { s, v -> s.copy(backgroundOpacity = v) },
            float("bottomPaddingDp", 0f..1_200f, { it.bottomPaddingDp }) { s, v -> s.copy(bottomPaddingDp = v) },
            bool("bold", { it.bold }) { s, v -> s.copy(bold = v) },
            long("colorArgb", { it.colorArgb }) { s, v -> s.copy(colorArgb = v) },
            long("delayMs", { it.delayMs }) { s, v -> s.copy(delayMs = v) },
            float("speed", 0.5f..2f, { it.speed }) { s, v -> s.copy(speed = v) },
            choice("edge", { it.edge }) { s, v -> s.copy(edge = v) },
            bool("keepEmbeddedStyle", { it.keepEmbeddedStyle }) { s, v -> s.copy(keepEmbeddedStyle = v) },
        )

        private val EQUALIZER = listOf<Field<EqualizerState>>(
            bool("enabled", { it.enabled }) { s, v -> s.copy(enabled = v) },
            choice("preset", { it.preset }) { s, v -> s.copy(preset = v) },
            Field(
                { s, o -> o.put("bandGainsDb", JSONArray(s.bandGainsDb.map { it.toDouble() })) },
                { s, o ->
                    val arr = o.optJSONArray("bandGainsDb")
                    if (arr == null) s else s.copy(bandGainsDb = List(10) { arr.optDouble(it, 0.0).toFloat() })
                },
            ),
            float("preampGainDb", -6f..12f, { it.preampGainDb }) { s, v -> s.copy(preampGainDb = v) },
            float("bassBoost", 0f..1f, { it.bassBoost }) { s, v -> s.copy(bassBoost = v) },
            bool("nightMode", { it.nightMode }) { s, v -> s.copy(nightMode = v) },
            choice("channelMode", { it.channelMode }) { s, v -> s.copy(channelMode = v) },
        )

        private val SETTINGS = listOf<Field<AppSettings>>(
            choice("themeMode", { it.themeMode }) { s, v -> s.copy(themeMode = v) },
            bool("useDynamicColor", { it.useDynamicColor }) { s, v -> s.copy(useDynamicColor = v) },
            choice("accentPalette", { it.accentPalette }) { s, v -> s.copy(accentPalette = v) },
            choice("paletteStyle", { it.paletteStyle }) { s, v -> s.copy(paletteStyle = v) },
            choice("appFont", { it.appFont }) { s, v -> s.copy(appFont = v) },
            choice("appIcon", { it.appIcon }) { s, v -> s.copy(appIcon = v) },
            bool("reduceMotion", { it.reduceMotion }) { s, v -> s.copy(reduceMotion = v) },
            bool("showNavLabels", { it.showNavLabels }) { s, v -> s.copy(showNavLabels = v) },
            texts("hiddenTabs", { it.hiddenTabs }) { s, v -> s.copy(hiddenTabs = v) },
            choice("startTab", { it.startTab }) { s, v -> s.copy(startTab = v) },
            choice("libraryLayout", { it.libraryLayout }) { s, v -> s.copy(libraryLayout = v) },
            choice("sortOrder", { it.sortOrder }) { s, v -> s.copy(sortOrder = v) },
            choice("folderSort", { it.folderSort }) { s, v -> s.copy(folderSort = v) },
            choice("musicSort", { it.musicSort }) { s, v -> s.copy(musicSort = v) },
            bool("folderGrid", { it.folderGrid }) { s, v -> s.copy(folderGrid = v) },
            int("thumbnailCornerDp", 0..32, { it.thumbnailCornerDp }) { s, v -> s.copy(thumbnailCornerDp = v) },
            bool("showResolution", { it.showResolution }) { s, v -> s.copy(showResolution = v) },
            bool("showSize", { it.showSize }) { s, v -> s.copy(showSize = v) },
            bool("showDuration", { it.showDuration }) { s, v -> s.copy(showDuration = v) },
            bool("showFolderName", { it.showFolderName }) { s, v -> s.copy(showFolderName = v) },
            bool("showDate", { it.showDate }) { s, v -> s.copy(showDate = v) },
            bool("showProgress", { it.showProgress }) { s, v -> s.copy(showProgress = v) },
            int("newBadgeDays", 0..30, { it.newBadgeDays }) { s, v -> s.copy(newBadgeDays = v) },
            bool("showContinueWatching", { it.showContinueWatching }) { s, v -> s.copy(showContinueWatching = v) },
            choice("swipeRight", { it.swipeRight }) { s, v -> s.copy(swipeRight = v) },
            choice("swipeLeft", { it.swipeLeft }) { s, v -> s.copy(swipeLeft = v) },
            int("minDurationSec", 0..600, { it.minDurationSec }) { s, v -> s.copy(minDurationSec = v) },
            bool("scanHiddenFolders", { it.scanHiddenFolders }) { s, v -> s.copy(scanHiddenFolders = v) },
            bool("useBin", { it.useBin }) { s, v -> s.copy(useBin = v) },
            texts("hiddenFolders", { it.hiddenFolders }) { s, v -> s.copy(hiddenFolders = v) },
            texts("hiddenExtensions", { it.hiddenExtensions }) { s, v -> s.copy(hiddenExtensions = v) },
            texts("pinnedVideos", { it.pinnedVideos }) { s, v -> s.copy(pinnedVideos = v) },
            texts("pinnedFolders", { it.pinnedFolders }) { s, v -> s.copy(pinnedFolders = v) },
            choice("decoderMode", { it.decoderMode }) { s, v -> s.copy(decoderMode = v) },
            bool("preferSoftwareAudio", { it.preferSoftwareAudio }) { s, v -> s.copy(preferSoftwareAudio = v) },
            float("defaultSpeed", 0.25f..4f, { it.defaultSpeed }) { s, v -> s.copy(defaultSpeed = v) },
            bool("autoPlayNext", { it.autoPlayNext }) { s, v -> s.copy(autoPlayNext = v) },
            choice("resumeMode", { it.resumeMode }) { s, v -> s.copy(resumeMode = v) },
            choice("exitBehavior", { it.exitBehavior }) { s, v -> s.copy(exitBehavior = v) },
            bool("saveHistory", { it.saveHistory }) { s, v -> s.copy(saveHistory = v) },
            choice("rememberSpeed", { it.rememberSpeed }) { s, v -> s.copy(rememberSpeed = v) },
            bool("rememberDisplay", { it.rememberDisplay }) { s, v -> s.copy(rememberDisplay = v) },
            bool("rememberTracks", { it.rememberTracks }) { s, v -> s.copy(rememberTracks = v) },
            bool("rememberLoop", { it.rememberLoop }) { s, v -> s.copy(rememberLoop = v) },
            bool("rememberBrightness", { it.rememberBrightness }) { s, v -> s.copy(rememberBrightness = v) },
            choice("savedLoopMode", { it.savedLoopMode }) { s, v -> s.copy(savedLoopMode = v) },
            bool("savedShuffle", { it.savedShuffle }) { s, v -> s.copy(savedShuffle = v) },
            float("savedBrightness", -1f..1f, { it.savedBrightness }) { s, v -> s.copy(savedBrightness = v) },
            float("savedSpeed", 0.25f..4f, { it.savedSpeed }) { s, v -> s.copy(savedSpeed = v) },
            choice("orientationMode", { it.orientationMode }) { s, v -> s.copy(orientationMode = v) },
            bool("useCutout", { it.useCutout }) { s, v -> s.copy(useCutout = v) },
            bool("matchRefreshRate", { it.matchRefreshRate }) { s, v -> s.copy(matchRefreshRate = v) },
            int("controlsTimeoutMs", 0..15_000, { it.controlsTimeoutMs }) { s, v -> s.copy(controlsTimeoutMs = v) },
            bool("doubleBackToExit", { it.doubleBackToExit }) { s, v -> s.copy(doubleBackToExit = v) },
            choice("sliderStyle", { it.sliderStyle }) { s, v -> s.copy(sliderStyle = v) },
            bool("seekPreview", { it.seekPreview }) { s, v -> s.copy(seekPreview = v) },
            bool("showClock", { it.showClock }) { s, v -> s.copy(showClock = v) },
            bool("showRemaining", { it.showRemaining }) { s, v -> s.copy(showRemaining = v) },
            Field(
                { s, o -> o.put("playerTools", JSONArray(s.playerTools.map { it.name })) },
                { s, o ->
                    val names = o.optJSONArray("playerTools")?.strings()
                    if (names == null) s
                    else s.copy(playerTools = names.mapNotNull { n -> PlayerTool.entries.firstOrNull { it.name == n } })
                },
            ),
            texts("enabledAspects", { it.enabledAspects }) { s, v -> s.copy(enabledAspects = v) },
            int("seekStepSeconds", 5..60, { it.seekStepSeconds }) { s, v -> s.copy(seekStepSeconds = v) },
            bool("doubleTapSeekEnabled", { it.doubleTapSeekEnabled }) { s, v -> s.copy(doubleTapSeekEnabled = v) },
            bool("swipeGesturesEnabled", { it.swipeGesturesEnabled }) { s, v -> s.copy(swipeGesturesEnabled = v) },
            bool("horizontalSeekEnabled", { it.horizontalSeekEnabled }) { s, v -> s.copy(horizontalSeekEnabled = v) },
            bool("pinchZoomEnabled", { it.pinchZoomEnabled }) { s, v -> s.copy(pinchZoomEnabled = v) },
            bool("subtitleGestures", { it.subtitleGestures }) { s, v -> s.copy(subtitleGestures = v) },
            choice("singleTap", { it.singleTap }) { s, v -> s.copy(singleTap = v) },
            choice("centerDoubleTap", { it.centerDoubleTap }) { s, v -> s.copy(centerDoubleTap = v) },
            choice("longPress", { it.longPress }) { s, v -> s.copy(longPress = v) },
            float("longPressSpeed", 1.25f..4f, { it.longPressSpeed }) { s, v -> s.copy(longPressSpeed = v) },
            bool("gestureVibration", { it.gestureVibration }) { s, v -> s.copy(gestureVibration = v) },
            bool("swapSwipeSides", { it.swapSwipeSides }) { s, v -> s.copy(swapSwipeSides = v) },
            int("seekSwipeSeconds", 15..600, { it.seekSwipeSeconds }) { s, v -> s.copy(seekSwipeSeconds = v) },
            float("swipeSensitivity", 0.5f..2f, { it.swipeSensitivity }) { s, v -> s.copy(swipeSensitivity = v) },
            bool("volumeBoostEnabled", { it.volumeBoostEnabled }) { s, v -> s.copy(volumeBoostEnabled = v) },
            int("maxBoostPercent", 100..300, { it.maxBoostPercent }) { s, v -> s.copy(maxBoostPercent = v) },
            bool("pauseOnFocusLoss", { it.pauseOnFocusLoss }) { s, v -> s.copy(pauseOnFocusLoss = v) },
            bool("pauseOnDisconnect", { it.pauseOnDisconnect }) { s, v -> s.copy(pauseOnDisconnect = v) },
            int("audioDelayMs", -2_000..2_000, { it.audioDelayMs }) { s, v -> s.copy(audioDelayMs = v) },
            text("preferredAudioLanguage", { it.preferredAudioLanguage }) { s, v -> s.copy(preferredAudioLanguage = v) },
            nested("equalizer", EQUALIZER, { it.equalizer }) { s, v -> s.copy(equalizer = v) },
            nested("subtitleStyle", SUBTITLE_STYLE, { it.subtitleStyle }) { s, v -> s.copy(subtitleStyle = v) },
            bool("autoLoadSubtitles", { it.autoLoadSubtitles }) { s, v -> s.copy(autoLoadSubtitles = v) },
            text("preferredSubtitleLanguage", { it.preferredSubtitleLanguage }) { s, v ->
                s.copy(preferredSubtitleLanguage = v)
            },
            Field(
                { s, o ->
                    o.put(
                        "streams",
                        JSONArray(
                            s.streams.map {
                                JSONObject().put("url", it.url).put("title", it.title).put("favorite", it.favorite)
                            },
                        ),
                    )
                },
                { s, o ->
                    val arr = o.optJSONArray("streams")
                    if (arr == null) s
                    else s.copy(
                        streams = (0 until arr.length()).map {
                            val item = arr.getJSONObject(it)
                            SavedStream(item.getString("url"), item.optString("title"), item.optBoolean("favorite"))
                        },
                    )
                },
            ),
            bool("checkForUpdates", { it.checkForUpdates }) { s, v -> s.copy(checkForUpdates = v) },
        )
    }
}

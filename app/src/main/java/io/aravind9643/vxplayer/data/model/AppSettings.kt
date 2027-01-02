package io.aravind9643.vxplayer.data.model

import androidx.compose.runtime.Immutable
import io.aravind9643.core.ui.theme.Accent
import io.aravind9643.core.ui.theme.PaletteStyle
import io.aravind9643.core.ui.theme.ThemeMode

/** Anything a settings row can offer as a choice. */
interface Labeled {
    val label: String
}

/** The shared fonts by the same names, plus a font file the person imported. */
enum class AppFont(override val label: String) : Labeled {
    SYSTEM("System"),
    INTER("Inter"),
    JAKARTA("Plus Jakarta Sans"),
    SORA("Sora"),
    SPACE_GROTESK("Space Grotesk"),
    CUSTOM("Imported font"),
}

/** Launcher icons; [alias] is the activity-alias suffix declared in the manifest. */
enum class AppIcon(override val label: String, val alias: String) : Labeled {
    DAYBREAK("Blue", "IconDaybreak"),
    MIDNIGHT("Dark blue", "IconMidnight"),
    AURORA("Light blue", "IconAurora"),
    PAPER("White", "IconPaper"),
}

enum class LibraryLayout(override val label: String) : Labeled {
    GRID("Grid"),
    CLEAN_LIST("List"),
    COMPACT_LIST("Compact"),
}

/** [by] is what to sort on and [label] the direction; the two are picked separately. */
interface Sorting : Labeled {
    val by: String
}

enum class SortOrder(override val by: String, override val label: String) : Sorting {
    NAME_ASC("Title", "A to Z"),
    NAME_DESC("Title", "Z to A"),
    DATE_DESC("Date", "Newest"),
    DATE_ASC("Date", "Oldest"),
    DURATION_DESC("Length", "Longest"),
    DURATION_ASC("Length", "Shortest"),
    SIZE_DESC("Size", "Largest"),
    SIZE_ASC("Size", "Smallest"),
    RESOLUTION_DESC("Resolution", "Highest"),
    RESOLUTION_ASC("Resolution", "Lowest"),
    MODIFIED_DESC("Modified", "Newest"),
    MODIFIED_ASC("Modified", "Oldest"),
}

enum class FolderSort(override val by: String, override val label: String) : Sorting {
    NAME_ASC("Title", "A to Z"),
    NAME_DESC("Title", "Z to A"),
    RECENT("Date", "Newest"),
    OLDEST("Date", "Oldest"),
    COUNT_DESC("Videos", "Most"),
    COUNT_ASC("Videos", "Fewest"),
    SIZE_DESC("Size", "Largest"),
    SIZE_ASC("Size", "Smallest"),
}

enum class MusicSort(override val label: String) : Labeled {
    TITLE("Title"),
    ARTIST("Artist"),
    NEWEST("Newest first"),
    LONGEST("Longest first"),
}

enum class LibraryTab(override val label: String) : Labeled {
    FOLDERS("Folders"),
    VIDEOS("Videos"),
    MUSIC("Music"),
    /** Playlists, history, the vault and everything else that is not a plain list of files. */
    PLAYLISTS("Library"),
}

/** Quick filters shown under the search field. */
enum class QuickFilter(override val label: String) : Labeled {
    ALL("All"),
    UNWATCHED("Unwatched"),
    IN_PROGRESS("In progress"),
    WATCHED("Watched"),
    FAVORITES("Favorites"),
    UHD("4K"),
    SHORT("Under 5 min"),
    LONG("Over 1 hour"),
}

enum class SwipeAction(override val label: String) : Labeled {
    NONE("Nothing"),
    FAVORITE("Favorite"),
    WATCH_LATER("Watch later"),
    WATCHED("Mark watched"),
    PLAY_AUDIO("Play as audio"),
    SHARE("Share"),
    DELETE("Delete"),
}

enum class DecoderMode(override val label: String, val subtitle: String, val short: String) : Labeled {
    AUTO("Auto", "Hardware video with automatic FFmpeg fallback", "Auto"),
    HW_ONLY("Hardware only", "Lowest battery usage through the device decoders", "HW"),
    SW_PREFER("Prefer FFmpeg", "Software decoding for rare codecs", "SW"),
}

enum class AspectRatioMode(override val label: String, val short: String, val ratio: Float? = null) : Labeled {
    FIT("Fit", "Fit"),
    FILL_CROP("Crop to fill", "Crop"),
    STRETCH("Stretch", "Stretch"),
    RATIO_16_9("16:9", "16:9", 16f / 9f),
    RATIO_4_3("4:3", "4:3", 4f / 3f),
    RATIO_21_9("21:9", "21:9", 21f / 9f),
    RATIO_18_9("18:9", "18:9", 2f),
    RATIO_1_1("1:1", "1:1", 1f),
}

enum class LoopMode(override val label: String) : Labeled {
    OFF("Off"),
    ONE("Repeat one"),
    ALL("Repeat queue"),
}

enum class OrientationMode(override val label: String) : Labeled {
    AUTO("Match video"),
    SENSOR("Follow device"),
    LANDSCAPE("Landscape"),
    REVERSE_LANDSCAPE("Reverse landscape"),
    PORTRAIT("Portrait"),
}

enum class ResumeMode(override val label: String) : Labeled {
    AUTO("Resume automatically"),
    ASK("Ask every time"),
    START("Start from the beginning"),
}

enum class ExitBehavior(override val label: String) : Labeled {
    PIP("Picture-in-picture"),
    BACKGROUND("Keep playing audio"),
    PAUSE("Pause"),
}

enum class RememberScope(override val label: String) : Labeled {
    OFF("Off"),
    GLOBAL("Everywhere"),
    FOLDER("Per folder"),
    VIDEO("Per video"),
}

enum class SliderStyle(override val label: String) : Labeled {
    WAVY("Wavy"),
    STANDARD("Standard"),
    SLIM("Slim"),
}

enum class TapAction(override val label: String) : Labeled {
    CONTROLS("Show controls"),
    PLAY_PAUSE("Play or pause"),
    NONE("Nothing"),
}

enum class LongPressAction(override val label: String) : Labeled {
    SPEED("Speed up"),
    PLAY_PAUSE("Play or pause"),
    SCREENSHOT("Screenshot"),
    NONE("Nothing"),
}

enum class ChannelMode(override val label: String) : Labeled {
    AUTO("Original"),
    STEREO("Stereo downmix"),
    MONO("Mono"),
    LEFT("Left only"),
    RIGHT("Right only"),
}

enum class SubtitleEdge(override val label: String) : Labeled {
    OUTLINE("Outline"),
    SHADOW("Shadow"),
    BOX("Box"),
    NONE("None"),
}

/** Buttons the player can show; which ones sit on the bar is up to the user. */
enum class PlayerTool(override val label: String) : Labeled {
    AUDIO("Audio"),
    SUBTITLES("Subtitles"),
    SPEED("Speed"),
    ASPECT("Aspect ratio"),
    ROTATE("Rotation"),
    QUEUE("Queue"),
    LOCK("Lock"),
    PIP("Picture-in-picture"),
    POPUP("Popup player"),
    BACKGROUND("Background audio"),
    AUDIO_ONLY("Audio only"),
    LOOP("Repeat"),
    SHUFFLE("Shuffle"),
    MUTE("Mute"),
    SCREENSHOT("Screenshot"),
    EQUALIZER("Equalizer"),
    PICTURE("Picture"),
    NIGHT("Night audio"),
    MIRROR("Mirror"),
    BOOKMARKS("Bookmarks"),
    CHAPTERS("Chapters"),
    AB_REPEAT("A–B repeat"),
    SLEEP("Sleep timer"),
    STATS("Stats"),
    DECODER("Decoder"),
    KIDS_LOCK("Kids lock"),
    FRAMES("Frame by frame"),
    SAVE_AUDIO("Save the sound"),
    TV("Play on TV"),
}

enum class EqualizerPreset(override val label: String, val bandsDb: FloatArray) : Labeled {
    FLAT("Flat", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    CINEMA("Cinema", floatArrayOf(3f, 2f, 0.5f, -0.5f, 0f, 1f, 2.5f, 3f, 2f, 1f)),
    BASS_BOOST("Bass boost", floatArrayOf(6f, 5f, 3.5f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f)),
    VOCAL("Vocal", floatArrayOf(-2f, -1.5f, 0f, 2.5f, 4f, 4f, 2.5f, 1f, 0f, -1f)),
    NIGHT("Night", floatArrayOf(-3f, -2f, 0f, 2f, 3f, 2.5f, 1f, 0f, -1.5f, -3f)),
    TREBLE("Treble", floatArrayOf(0f, 0f, 0f, 0f, 0.5f, 1.5f, 3f, 4.5f, 5f, 5.5f)),
    CUSTOM("Custom", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
}

@Immutable
data class VideoFilterSettings(
    val brightness: Float = 0f, // -0.5..0.5
    val contrast: Float = 1f, // 0.5..1.8
    val saturation: Float = 1f, // 0..2.0
    val warmTint: Float = 0f, // 0..0.4
) {
    val isDefault: Boolean
        get() = brightness == 0f && contrast == 1f && saturation == 1f && warmTint == 0f

    /** 4x5 colour matrix: saturation, then contrast around mid-grey, then brightness and warmth. */
    fun toColorMatrix(): FloatArray {
        val inv = 1f - saturation
        val r = 0.213f * inv
        val g = 0.715f * inv
        val b = 0.072f * inv
        val offset = (0.5f * (1f - contrast) + brightness) * 255f
        val red = contrast * (1f + warmTint * 0.25f)
        val blue = contrast * (1f - warmTint)
        return floatArrayOf(
            (r + saturation) * red, g * red, b * red, 0f, offset,
            r * contrast, (g + saturation) * contrast, b * contrast, 0f, offset,
            r * blue, g * blue, (b + saturation) * blue, 0f, offset,
            0f, 0f, 0f, 1f, 0f,
        )
    }
}

enum class PicturePreset(override val label: String, val filter: VideoFilterSettings) : Labeled {
    ORIGINAL("Original", VideoFilterSettings()),
    CINEMA("Cinema", VideoFilterSettings(-0.02f, 1.08f, 0.94f, 0.08f)),
    VIVID("Vivid", VideoFilterSettings(0.01f, 1.12f, 1.35f, 0f)),
    SHADOWS("Lift shadows", VideoFilterSettings(0.10f, 0.92f, 1.08f, 0f)),
    NIGHT("Night", VideoFilterSettings(-0.10f, 0.95f, 0.88f, 0.28f)),
    OUTDOOR("Outdoor", VideoFilterSettings(0.12f, 1.18f, 1.15f, 0f)),
}

@Immutable
data class SubtitleStyleSettings(
    val fontSizeSp: Float = 20f,
    val backgroundOpacity: Float = 0.55f,
    val bottomPaddingDp: Float = 32f,
    val bold: Boolean = false,
    val colorArgb: Long = 0xFFFFFFFF,
    val delayMs: Long = 0L,
    val speed: Float = 1f,
    val edge: SubtitleEdge = SubtitleEdge.OUTLINE,
    val keepEmbeddedStyle: Boolean = true,
)

@Immutable
data class EqualizerState(
    val enabled: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.FLAT,
    val bandGainsDb: List<Float> = List(10) { 0f },
    val preampGainDb: Float = 0f, // -6..12 dB
    val bassBoost: Float = 0f, // 0..1
    val nightMode: Boolean = false,
    val channelMode: ChannelMode = ChannelMode.AUTO,
)

@Immutable
data class AppSettings(
    // Appearance
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false,
    val accentPalette: Accent = Accent.BLUE,
    val paletteStyle: PaletteStyle = PaletteStyle.CLEAN,
    val appFont: AppFont = AppFont.JAKARTA,
    val appIcon: AppIcon = AppIcon.DAYBREAK,
    val reduceMotion: Boolean = false,
    val showNavLabels: Boolean = true,
    val hiddenTabs: Set<String> = emptySet(),
    val startTab: LibraryTab = LibraryTab.FOLDERS,
    // Library
    val libraryLayout: LibraryLayout = LibraryLayout.CLEAN_LIST,
    val sortOrder: SortOrder = SortOrder.DATE_DESC,
    val folderSort: FolderSort = FolderSort.NAME_ASC,
    val musicSort: MusicSort = MusicSort.TITLE,
    val folderGrid: Boolean = false,
    val thumbnailCornerDp: Int = 4,
    val showResolution: Boolean = true,
    val showSize: Boolean = true,
    val showDuration: Boolean = true,
    val showFolderName: Boolean = false,
    val showDate: Boolean = true,
    val showProgress: Boolean = true,
    val newBadgeDays: Int = 3,
    val showContinueWatching: Boolean = false,
    val swipeRight: SwipeAction = SwipeAction.WATCH_LATER,
    val swipeLeft: SwipeAction = SwipeAction.WATCHED,
    val minDurationSec: Int = 0,
    val scanHiddenFolders: Boolean = false,
    val useBin: Boolean = true,
    val hiddenFolders: Set<String> = emptySet(),
    val hiddenExtensions: Set<String> = emptySet(),
    val pinnedVideos: Set<String> = emptySet(),
    val pinnedFolders: Set<String> = emptySet(),
    // Playback
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val preferSoftwareAudio: Boolean = false,
    val defaultSpeed: Float = 1.0f,
    val autoPlayNext: Boolean = true,
    val resumeMode: ResumeMode = ResumeMode.AUTO,
    val exitBehavior: ExitBehavior = ExitBehavior.PIP,
    val saveHistory: Boolean = true,
    val rememberSpeed: RememberScope = RememberScope.OFF,
    val rememberDisplay: Boolean = true,
    val rememberTracks: Boolean = true,
    val rememberLoop: Boolean = false,
    val rememberBrightness: Boolean = false,
    val savedLoopMode: LoopMode = LoopMode.OFF,
    val savedShuffle: Boolean = false,
    val savedBrightness: Float = -1f,
    val savedSpeed: Float = 1f,
    // Player interface
    val orientationMode: OrientationMode = OrientationMode.AUTO,
    val useCutout: Boolean = true,
    val matchRefreshRate: Boolean = true,
    val controlsTimeoutMs: Int = 3_500, // 0 keeps them on screen
    val doubleBackToExit: Boolean = false,
    val sliderStyle: SliderStyle = SliderStyle.SLIM,
    val seekPreview: Boolean = true,
    val showClock: Boolean = true,
    val showRemaining: Boolean = false,
    val playerTools: List<PlayerTool> = DEFAULT_TOOLS,
    val enabledAspects: Set<String> = AspectRatioMode.entries.map { it.name }.toSet(),
    // Gestures
    val seekStepSeconds: Int = 10,
    val doubleTapSeekEnabled: Boolean = true,
    val swipeGesturesEnabled: Boolean = true,
    val horizontalSeekEnabled: Boolean = true,
    val pinchZoomEnabled: Boolean = true,
    val subtitleGestures: Boolean = true,
    val singleTap: TapAction = TapAction.CONTROLS,
    val centerDoubleTap: TapAction = TapAction.PLAY_PAUSE,
    val longPress: LongPressAction = LongPressAction.SPEED,
    val longPressSpeed: Float = 2f,
    val gestureVibration: Boolean = true,
    val swapSwipeSides: Boolean = false,
    val seekSwipeSeconds: Int = 90,
    val swipeSensitivity: Float = 1f,
    // Audio
    val volumeBoostEnabled: Boolean = true,
    val maxBoostPercent: Int = 200,
    val pauseOnFocusLoss: Boolean = true,
    val pauseOnDisconnect: Boolean = true,
    val audioDelayMs: Int = 0,
    val preferredAudioLanguage: String = "",
    val equalizer: EqualizerState = EqualizerState(),
    // Subtitles
    val subtitleStyle: SubtitleStyleSettings = SubtitleStyleSettings(),
    val autoLoadSubtitles: Boolean = true,
    val preferredSubtitleLanguage: String = "",
    // Misc
    val streams: List<SavedStream> = emptyList(),
    val checkForUpdates: Boolean = false,
) {
    val visibleTabs: List<LibraryTab> get() = LibraryTab.entries.filter { it !in HIDEABLE_TABS || it.name !in hiddenTabs }

    /** The vault can be left out of the Library so nobody sees that it exists. */
    val showVault: Boolean get() = VAULT_ENTRY !in hiddenTabs

    companion object {
        const val VAULT_ENTRY = "VAULT"
        val DEFAULT_TOOLS = listOf(
            PlayerTool.ROTATE, PlayerTool.SPEED, PlayerTool.DECODER, PlayerTool.EQUALIZER, PlayerTool.BACKGROUND, PlayerTool.PIP,
        )

        val HIDEABLE_TABS = setOf(LibraryTab.FOLDERS, LibraryTab.MUSIC)

        /** These always have a place of their own in the player, so they are not offered as shortcuts. */
        val FIXED_TOOLS = setOf(PlayerTool.LOCK, PlayerTool.SUBTITLES, PlayerTool.AUDIO, PlayerTool.ASPECT)
    }
}

package io.aravind9643.vxplayer

import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import android.view.HapticFeedbackConstants
import android.content.Intent
import android.os.BatteryManager
import androidx.compose.ui.test.click
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import android.graphics.drawable.BitmapDrawable
import androidx.core.view.children
import android.view.Gravity
import android.view.ViewGroup
import android.view.View
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Looper
import android.util.LruCache
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import io.aravind9643.core.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import androidx.compose.ui.test.onNodeWithTag
import io.aravind9643.vxplayer.app.AppRoot
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowEnvironment
import java.io.File
import io.aravind9643.vxplayer.app.MainUiState
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.app.NetworkPlace
import io.aravind9643.vxplayer.app.Page
import io.aravind9643.vxplayer.app.VxPlayerApp
import io.aravind9643.vxplayer.data.local.BinnedFile
import io.aravind9643.vxplayer.data.local.VideoLibraryScanner
import io.aravind9643.vxplayer.data.local.VideoThumbnailCache
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.AspectRatioMode
import io.aravind9643.vxplayer.data.model.DecoderMode
import io.aravind9643.vxplayer.data.model.EqualizerPreset
import io.aravind9643.vxplayer.data.model.ExitBehavior
import io.aravind9643.vxplayer.data.model.FolderSort
import io.aravind9643.vxplayer.data.model.LibraryLayout
import io.aravind9643.vxplayer.data.model.LibraryTab
import io.aravind9643.vxplayer.data.model.LoopMode
import io.aravind9643.vxplayer.data.model.OrientationMode
import io.aravind9643.vxplayer.data.model.PlaybackUiState
import io.aravind9643.vxplayer.data.model.PlayerTool
import io.aravind9643.vxplayer.data.model.QuickFilter
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.data.model.VideoPlaylist
import io.aravind9643.vxplayer.data.model.VideoRecord
import io.aravind9643.vxplayer.data.remote.cast.TvDevice
import io.aravind9643.vxplayer.data.remote.cast.TvSearch
import io.aravind9643.vxplayer.data.remote.cast.TvState
import io.aravind9643.vxplayer.data.remote.network.NetworkEntry
import io.aravind9643.vxplayer.data.remote.network.NetworkServer
import io.aravind9643.vxplayer.data.remote.network.ServerKind
import io.aravind9643.vxplayer.feature.player.components.TOOL_GROUPS
import io.aravind9643.vxplayer.feature.player.components.TvRemote
import io.aravind9643.vxplayer.feature.player.components.TvSheet
import io.aravind9643.vxplayer.feature.player.components.isOn
import io.aravind9643.vxplayer.feature.player.components.shortLabel
import io.aravind9643.vxplayer.feature.player.engine.PictureTransform
import io.aravind9643.vxplayer.feature.player.engine.PlayerVideoView
import io.aravind9643.vxplayer.ui.theme.VxPlayerTheme

/** Draws every screen once. The pictures land in app/build/screens for a look by eye. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class ScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val vm by lazy { MainViewModel(ApplicationProvider.getApplicationContext()) }
    private val nowSec = System.currentTimeMillis() / 1000
    private val videos = listOf("Harbor at dawn", "Birthday 2026", "Mountain trail", "City timelapse", "Concert encore", "Lecture 04").mapIndexed { i, t ->
        VideoItem(
            i.toLong(), t, "$t.mp4", "content://media/external/video/media/$i", if (i % 2 == 0) "/DCIM/Camera" else "/Movies",
            if (i % 2 == 0) "Camera" else "Movies", 95_000L * (i + 1) * 7, 180_000_000L * (i + 1), if (i == 0) 3840 else 1920, if (i == 0) 2160 else 1080,
            "video/mp4", nowSec - i * 200_000L, nowSec,
        )
    }
    private val records = listOf(
        VideoRecord(videos[1].uriString, videos[1].title, "Movies", 500_000, videos[1].durationMs, System.currentTimeMillis(), 2, 500_000),
        VideoRecord(videos[4].uriString, videos[4].title, "Camera", 2_400_000, videos[4].durationMs, System.currentTimeMillis() - 9_000_000, 1, 2_400_000),
        VideoRecord(videos[2].uriString, videos[2].title, "Camera", 0, videos[2].durationMs, System.currentTimeMillis() - 90_000_000, 4, 900_000, watched = true),
    ).associateBy { it.uri }
    private val settings = AppSettings(themeMode = ThemeMode.DARK)
    private val base = MainUiState(
        settings = settings, hasStoragePermission = true, allVideos = videos, libraryVideos = videos, visibleVideos = videos,
        folders = VideoLibraryScanner.groupIntoFolders(videos), records = records, lastPlayed = videos[1], favorites = setOf(videos[0].uriString),
        hasVaultPin = true, hasRecoveryCode = true,
    )

    @Before
    fun prepareStorage() {
        ShadowEnvironment.addExternalDir("shared")
        val field = VideoThumbnailCache::class.java.getDeclaredField("memoryCache").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") val cache = field.get(VideoThumbnailCache) as LruCache<String, Bitmap>
        videos.forEachIndexed { i, v -> cache.put(v.uriString, scenery(i, 960)) }
    }

    /** Stand-in pictures, so the screens can be judged with something in them. */
    private fun scenery(i: Int, width: Int = 480): Bitmap {
        val sky = listOf(0xFFF2A65A to 0xFF772F1A, 0xFFE85D75 to 0xFF3D1A4F, 0xFF8EC5E8 to 0xFF2F5D50, 0xFF1B2A4A to 0xFFF0B429, 0xFF7B2FF7 to 0xFF14061F, 0xFFD9D4C7 to 0xFF5C6B73)[i]
        return Bitmap.createBitmap(width, width * 9 / 16, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            c.scale(width / 480f, width / 480f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = LinearGradient(0f, 0f, 0f, 270f, sky.first.toInt(), sky.second.toInt(), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 480f, 270f, p)
            p.shader = null
            p.color = 0x55FFFFFF
            c.drawCircle(120f + i * 50, 90f, 34f, p)
            p.color = 0x88101820.toInt()
            c.drawPath(Path().apply { moveTo(0f, 270f); lineTo(0f, 200f); lineTo(130f, 130f); lineTo(250f, 210f); lineTo(360f, 150f); lineTo(480f, 220f); lineTo(480f, 270f); close() }, p)
        }
    }

    private fun settle() {
        if (compose.mainClock.autoAdvance) compose.waitForIdle() else repeat(4) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(300)
        }
    }

    private fun shoot(name: String) {
        settle()
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        // A sheet is a window of its own, which the Compose capture misses here.
        val sheet = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView
        val picture = if (sheet != null) {
            Bitmap.createBitmap(sheet.width, sheet.height, Bitmap.Config.ARGB_8888).also { sheet.draw(Canvas(it)) }
        } else {
            compose.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap()
        }
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun library_screens() {
        val state = mutableStateOf(base)
        compose.setContent { VxPlayerTheme(state.value.settings) { VxPlayerApp(state.value, vm, false, {}, {}, null) } }
        shoot("1-videos")
        state.value = base.copy(settings = settings.copy(themeMode = ThemeMode.LIGHT))
        shoot("1-videos-light")
        state.value = base.copy(settings = settings.copy(libraryLayout = LibraryLayout.CLEAN_LIST, themeMode = ThemeMode.LIGHT), selection = setOf(videos[0].uriString))
        shoot("2-list-selected-light")
        state.value = base.copy(activeTab = LibraryTab.FOLDERS)
        shoot("3-folders")
        compose.onNodeWithContentDescription("Resume Birthday 2026").assertExists()
        compose.onNodeWithContentDescription("View").performClick()
        shoot("3-folders-view")
        compose.onNodeWithText("Size").performClick()
        assertEquals(FolderSort.SIZE_DESC, vm.uiState.value.settings.folderSort)
        state.value = base.copy(activeTab = LibraryTab.PLAYLISTS)
        compose.waitForIdle()
        state.value = base.copy(activeTab = LibraryTab.FOLDERS, selectedFolderPath = "/Movies")
        shoot("3-folder-open")
        compose.onNodeWithContentDescription("View").performClick()
        shoot("3-videos-view")
        state.value = base.copy(activeTab = LibraryTab.PLAYLISTS)
        compose.waitForIdle()
        state.value = base.copy(activeTab = LibraryTab.FOLDERS, settings = settings.copy(folderGrid = true))
        shoot("3-folders-grid")
        state.value = base.copy(activeTab = LibraryTab.PLAYLISTS)
        shoot("5-playlists")
        compose.onNodeWithText("Vault").assertExists()
        state.value = base.copy(activeTab = LibraryTab.PLAYLISTS, settings = settings.copy(hiddenTabs = setOf(AppSettings.VAULT_ENTRY)))
        compose.waitForIdle()
        compose.onNodeWithText("Vault").assertDoesNotExist()
        state.value = base
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Options for Mountain trail").performClick()
        shoot("6-options")
        compose.onNodeWithText("Rename").performClick()
        state.value = base.copy(activeTab = LibraryTab.FOLDERS)
        compose.waitForIdle()
        state.value = base.copy(hasStoragePermission = false)
        shoot("7-permission")
    }

    /** Runs on the live view model, so typing really filters. */
    @Test
    fun search_from_folders() {
        val field = vm.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (field.get(vm) as MutableStateFlow<MainUiState>).update { it.copy(allVideos = videos, hasStoragePermission = true) }
        compose.setContent {
            val live by vm.uiState.collectAsState()
            VxPlayerTheme(settings) { VxPlayerApp(live, vm, false, {}, {}, null) }
        }
        assertEquals("the app opens on folders", LibraryTab.FOLDERS, vm.uiState.value.activeTab)
        vm.setQuickFilter(QuickFilter.WATCHED)
        compose.onNodeWithContentDescription("Search").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("cam")
        shoot("3-search")
        compose.onNodeWithText("Mountain trail").assertExists()
        compose.onNodeWithText("Birthday 2026").assertDoesNotExist()
        compose.onNodeWithText("Camera").performClick()
        compose.waitForIdle()
        assertEquals("/DCIM/Camera", vm.uiState.value.selectedFolderPath)
        assertEquals("opening a result ends the search", "", vm.uiState.value.searchQuery)
        compose.onNodeWithContentDescription("Search").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("a")
        compose.waitForIdle()
        compose.onNodeWithText("City timelapse").assertDoesNotExist()
        compose.onNodeWithText("Harbor at dawn").assertExists()
    }

    @Test
    fun tool_screens() {
        val state = mutableStateOf(base.copy(page = Page.SETTINGS))
        compose.setContent { VxPlayerTheme(state.value.settings) { VxPlayerApp(state.value, vm, false, {}, {}, null) } }
        shoot("8-settings")
        for (title in listOf("Appearance", "List", "Player", "Decoder", "Audio", "Subtitle", "General", "About and updates")) {
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(title))
            compose.onNodeWithText(title).performClick()
            shoot("9-$title")
            compose.onNodeWithContentDescription("Back").performClick()
            compose.waitForIdle()
        }
        for (page in Page.entries - Page.SETTINGS) {
            state.value = base.copy(page = page)
            shoot("a-${page.name.lowercase()}")
        }
    }

    @Test
    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    fun tablet_width() {
        compose.setContent { VxPlayerTheme(settings) { VxPlayerApp(base, vm, false, {}, {}, null) } }
        shoot("b-wide")
    }

    @Test
    fun launcher_icons() {
        val size = 432
        val sheet = Bitmap.createBitmap(size * 5, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        val icons = listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_midnight, R.mipmap.ic_launcher_aurora, R.mipmap.ic_launcher_paper)
        icons.map { compose.activity.getDrawable(it)!! }.forEachIndexed { i, icon ->
            icon.setBounds(i * size + 20, 20, (i + 1) * size - 20, size - 20)
            icon.draw(canvas)
        }
        val mono = compose.activity.getDrawable(R.drawable.ic_launcher_monochrome)!!.mutate()
        mono.setTint(0xFF4A3A8A.toInt())
        mono.setBounds(4 * size, 0, 5 * size, size)
        mono.draw(canvas)
        File("build/screens/icons.png").apply { parentFile!!.mkdirs() }.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Robolectric cannot bind the media session service, and "pause when leaving" does not need one. */
    private fun openWithoutSession() {
        vm.edit { it.copy(exitBehavior = ExitBehavior.PAUSE) }
        vm.player.open(videos[1], videos)
        awaitMissingFile()
        compose.mainClock.autoAdvance = false
        // There is no real file here, so show the screen as it looks while one plays.
        val field = vm.player.javaClass.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") val state = field.get(vm.player) as MutableStateFlow<PlaybackUiState>
        showPlaying = {
            state.update {
                it.copy(
                    errorMessage = null, isBuffering = false, isPlaying = true, positionMs = 500_000, durationMs = videos[1].durationMs,
                    videoWidth = 1920, videoHeight = 1080, playbackSpeed = 1.25f,
                )
            }
            compose.mainClock.advanceTimeBy(1_000)
        }
    }

    private var showPlaying = {}

    /** The player finds out on its own thread that the file is missing. Later than the pretend state, that would replace it. */
    private fun awaitMissingFile() {
        val until = System.nanoTime() + 20_000_000_000
        while (vm.player.state.value.errorMessage == null) {
            assertTrue("the player never reported the missing file", System.nanoTime() < until)
            // The player waits between tries, and time only passes here when it is moved on.
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
            Thread.sleep(10)
        }
    }

    /** Settings come from the view model, so what a test changes in a panel shows up in it. */
    private fun showPlayer() = compose.setContent {
        val live by vm.uiState.collectAsState()
        VxPlayerTheme(settings) { VxPlayerApp(base.copy(showPlayer = true, settings = live.settings), vm, false, {}, {}, null) }
    }

    @Test
    fun player_screen() {
        openWithoutSession()
        showPlayer()
        shoot("c-player-error")
        showPlaying()
        shoot("c-player")
        for (name in listOf("Forward 10 seconds", "Next", "Lock the screen", "Aspect ratio", "Subtitles", "Audio")) {
            compose.onNodeWithContentDescription(name).assertIsDisplayed()
        }
        compose.onNodeWithContentDescription("More").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        shoot("e-player-more")
        compose.onNodeWithText("Equalizer").assertExists()
        assertEquals("every tool has a place under More", PlayerTool.entries.toSet(), TOOL_GROUPS.flatMap { it.second }.toSet())
        compose.onNodeWithText("Equalizer").performClick()
        shoot("e-player-equalizer-off")
        compose.onNodeWithContentDescription("1 kHz").performTouchInput { swipe(center, center.copy(y = center.y - height / 4f), 200) }
        shoot("e-player-equalizer")
        val eq = vm.uiState.value.settings.equalizer
        assertEquals(EqualizerPreset.CUSTOM, eq.preset)
        assertTrue("the band under the finger goes up, was ${eq.bandGainsDb}", eq.bandGainsDb[5] in 4f..7f)
        assertEquals("the others stay", 9, eq.bandGainsDb.count { it == 0f })
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun player_controls_fit_a_small_phone() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        shoot("c-player-small")
        for (name in listOf("Lock the screen", "Previous", "Back 10 seconds", "Pause", "Forward 10 seconds", "Next", "Aspect ratio")) {
            val box = compose.onNodeWithContentDescription(name).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$name is ${box.left}..${box.right}", box.left.value >= 0f && box.right.value <= 360f)
        }
        compose.onNodeWithText("Decoder").performClick()
        settle()
        assertEquals(DecoderMode.HW_ONLY, vm.uiState.value.settings.decoderMode)
        awaitMissingFile() // Changing the decoder opens the file again.
        showPlaying()
        compose.onNodeWithText("HW").assertExists()
    }

    private fun videoView(): PlayerVideoView {
        fun find(v: View): PlayerVideoView? = v as? PlayerVideoView ?: (v as? ViewGroup)?.children?.firstNotNullOfOrNull(::find)
        return find(compose.activity.window.decorView)!!
    }

    /** A finger covers its own side, so the level it changes has to show on the other one. */
    @Test
    fun swipe_levels_show_away_from_the_finger() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        for ((name, x) in listOf("brightness" to 0.2f, "volume" to 0.8f)) {
            val root = compose.onNode(isRoot())
            root.performTouchInput {
                down(percentOffset(x, 0.62f))
                repeat(5) { moveBy(percentOffset(0f, -0.02f)) }
            }
            repeat(3) {
                shadowOf(Looper.getMainLooper()).idle()
                compose.mainClock.advanceTimeBy(50)
            }
            // The clock shows the battery as a percentage too, next to the time.
            val level = SemanticsMatcher("is a level") { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.matches(Regex("\\d+%")) } == true
            }
            val box = compose.onNode(level).assertIsDisplayed().getUnclippedBoundsInRoot()
            val middle = (box.left.value + box.right.value) / 2
            assertTrue("$name was swiped at $x of the width and shows at $middle of 400", if (x < 0.5f) middle > 300 else middle < 100)
            compose.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap().let { picture ->
                File("build/screens/c-player-swipe-$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            root.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(3_000)
        }
    }

    private fun lastVibration() = shadowOf(
        ((compose.activity.findViewById<ViewGroup>(android.R.id.content)).getChildAt(0) as ViewGroup).getChildAt(0),
    ).lastHapticFeedbackPerformed()

    /** What a swipe or a double tap says stays small, and at the top once the controls are gone. */
    @Test
    fun seek_messages_stay_small_and_out_of_the_way() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        // Away from the very beginning, so that there is something to go back to.
        vm.player.exoPlayer!!.seekTo(500_000)
        showPlaying()
        val root = compose.onNode(isRoot())
        fun pass() = repeat(4) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
        val change = SemanticsMatcher("is a change") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.matches(Regex("[+−]\\d+:\\d+")) } == true
        }
        for (controls in listOf(true, false)) {
            if (!controls) {
                compose.mainClock.advanceTimeBy(6_000)
                compose.onNodeWithContentDescription("More").assertDoesNotExist()
            }
            root.performTouchInput {
                down(percentOffset(0.3f, 0.5f))
                repeat(5) { moveBy(percentOffset(0.05f, 0f)) }
            }
            pass()
            val box = compose.onNode(change).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$box", if (controls) box.top.value > 150 else box.bottom.value < 60)
            savePicture(if (controls) "c-player-seek-controls" else "c-player-seek")
            if (controls) {
                // Going back over where it began can be felt.
                assertTrue(lastVibration() != HapticFeedbackConstants.CLOCK_TICK)
                root.performTouchInput { repeat(10) { moveBy(percentOffset(-0.04f, 0f)) } }
                pass()
                assertEquals(HapticFeedbackConstants.CLOCK_TICK, lastVibration())
            }
            root.performTouchInput { up() }
            pass()
        }
    }

    private fun savePicture(name: String) = compose.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap().let { picture ->
        File("build/screens/$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Volume stops at 100%, and the number can change without moving the bar it stands over. */
    @Test
    fun volume_ends_at_100_and_its_bar_stays_put() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        val root = compose.onNode(isRoot())
        val level = SemanticsMatcher("is a level") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.matches(Regex("\\d+%")) } == true
        }
        root.performTouchInput { down(percentOffset(0.8f, 0.9f)) }
        val seen = (1..40).map {
            root.performTouchInput { moveBy(percentOffset(0f, -0.02f)) }
            repeat(2) {
                shadowOf(Looper.getMainLooper()).idle()
                compose.mainClock.advanceTimeBy(32)
            }
            val node = compose.onNode(level)
            val box = node.getUnclippedBoundsInRoot()
            node.fetchSemanticsNode().config[SemanticsProperties.Text].single().text to (box.left.value + box.right.value) / 2
        }
        savePicture("c-player-volume-full")
        assertEquals("100%", seen.last().first)
        assertTrue("one, two and three digits: $seen", seen.map { it.first.length }.toSet().size >= 2)
        assertTrue("the middle stays: $seen", seen.maxOf { it.second } - seen.minOf { it.second } <= 1f)
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNode(level).assertIsDisplayed()
        root.performTouchInput { up() }
        repeat(2) { settle() }
        compose.onNode(level).assertDoesNotExist()
    }

    @Suppress("DEPRECATION")
    private fun setBattery(percent: Int, plugged: Boolean) = compose.activity.sendStickyBroadcast(
        Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, percent).putExtra(BatteryManager.EXTRA_SCALE, 100)
            .putExtra(BatteryManager.EXTRA_PLUGGED, if (plugged) 1 else 0),
    )

    @Test
    fun lock_hides_everything_until_it_is_undone() {
        setBattery(82, true)
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        compose.onNodeWithContentDescription("Battery 82%, charging").assertIsDisplayed()
        shoot("c-player-clock")
        compose.onNodeWithContentDescription("Lock the screen").performClick()
        compose.mainClock.advanceTimeBy(600)
        savePicture("c-player-locked")
        compose.onNodeWithText("Tap here to unlock").assertIsDisplayed()
        compose.onNodeWithContentDescription("Aspect ratio").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithText("Tap here to unlock").assertDoesNotExist()
        compose.onNode(isRoot()).performTouchInput { click(center) }
        settle()
        compose.onNodeWithText("Tap here to unlock").performClick()
        compose.mainClock.advanceTimeBy(600)
        assertEquals(false, vm.player.state.value.isLocked)
        compose.onNodeWithContentDescription("Aspect ratio").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun levels_fit_a_small_phone_on_its_side() {
        setBattery(14, false)
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        compose.onNode(isRoot()).performTouchInput {
            down(percentOffset(0.2f, 0.6f))
            repeat(5) { moveBy(percentOffset(0f, -0.03f)) }
        }
        compose.mainClock.advanceTimeBy(200)
        savePicture("d-player-small-brightness")
    }

    private fun handle(image: Bitmap, y: Int) = (0 until image.width).filter { x ->
        // The handle is the only thing this far above the middle of the thin bar.
        val c = image.getPixel(x, y)
        android.graphics.Color.blue(c) - android.graphics.Color.red(c) > 60
    }.let { if (it.isEmpty()) -1 else (it.first() + it.last()) / 2 }

    /** A tap moves the handle over in steps one can follow, and the time changes at once. */
    @Test
    fun a_tap_on_the_seek_bar_glides() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        val bar = compose.onNodeWithContentDescription("Position")
        val box = bar.fetchSemanticsNode().boundsInRoot
        fun place() = compose.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap().let { handle(it, (box.center.y - 10).toInt()) }
        val from = place()
        bar.performTouchInput { click(percentOffset(0.9f, 0.5f)) }
        val seen = (1..30).map {
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(16)
            place()
        }
        assertTrue("starts at $from: $seen", seen.first() < from + box.width * 0.4f)
        assertTrue("passes the middle: $seen at ${vm.player.state.value.positionMs} of ${vm.player.state.value.durationMs}, $box", seen.toSet().size >= 4)
        assertTrue("and arrives: $seen in $box", seen.last() > box.left + box.width * 0.85f)
    }

    @Test
    fun network_pages() {
        val nas = NetworkServer(id = "1", name = "Living room NAS", host = "192.168.1.20", path = "films")
        vm.servers.save(nas)
        vm.servers.save(NetworkServer(id = "2", kind = ServerKind.WEBDAV, name = "Cloud", host = "cloud.example", secure = true))
        val state = mutableStateOf(base.copy(page = Page.NETWORK, foundComputers = listOf(NetworkServer(id = "3", name = "DESKTOP", host = "192.168.1.31"))))
        compose.setContent { VxPlayerTheme(state.value.settings) { VxPlayerApp(state.value, vm, false, {}, {}, null) } }
        shoot("n-servers")
        compose.onNodeWithText("Add a server").performClick()
        // The cursor blinks for ever, so the clock has to be moved by hand.
        compose.mainClock.autoAdvance = false
        shoot("n-add")
        compose.onNodeWithText("Cancel").performClick()
        settle()
        compose.mainClock.autoAdvance = true
        val place = NetworkPlace(
            nas, listOf("films" to nas.title, "films/Holidays" to "Holidays"), loading = false,
            entries = listOf(NetworkEntry("2026", "a", true), NetworkEntry("Beach.mkv", "b", false, 4_200_000_000), NetworkEntry("Waves.flac", "c", false, 42_000_000)),
        )
        state.value = base.copy(page = Page.NETWORK, network = place)
        shoot("n-folder")
        state.value = base.copy(page = Page.NETWORK, network = place.copy(entries = emptyList(), error = "The computer does not answer. Is it on, and on the same network?"))
        shoot("n-error")
    }

    @Test
    fun bin_page_with_files() {
        val soon = nowSec + 3 * 86_400
        val state = base.copy(page = Page.BIN, bin = listOf(BinnedFile("content://media/1", "Beach.mp4", 42_000_000, soon, false), BinnedFile("content://media/2", "Song.mp3", 4_000_000, soon + 2_000_000, true)))
        compose.setContent { VxPlayerTheme(state.settings) { VxPlayerApp(state, vm, false, {}, {}, null) } }
        shoot("a-bin-files")
    }

    @Test
    fun tv_remote_and_list() {
        val tv = TvDevice("1", "Living room TV", "http://x/", "http://x/")
        val state = mutableStateOf(TvState(tv, "Harbor at dawn", true, false, 1_250_000, 5_400_000, 18))
        var sought = 0L
        val search = mutableStateOf<TvSearch?>(null)
        compose.setContent {
            VxPlayerTheme(settings, dark = true) {
                val s = search.value
                if (s == null) TvRemote(state.value, { state.value = state.value.copy(isPlaying = false) }, { sought = it }, {}, {}, {})
                else androidx.compose.material3.Surface { androidx.compose.foundation.layout.Column { TvSheet(s, {}, {}) } }
            }
        }
        shoot("t-remote")
        compose.onNodeWithContentDescription("Forward 10 seconds").performClick()
        assertEquals(1_260_000L, sought)
        search.value = TvSearch(false, listOf(tv, tv.copy(id = "2", name = "Bedroom")))
        shoot("t-list")
        search.value = TvSearch(false, emptyList())
        shoot("t-none")
    }

    @Test
    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    fun tv_remote_wide() {
        compose.setContent { VxPlayerTheme(settings, dark = true) { TvRemote(TvState(TvDevice("1", "Living room TV", "", ""), "Harbor at dawn", true, false, 1_250_000, 5_400_000, 18), {}, {}, {}, {}, {}) } }
        shoot("t-remote-wide")
    }

    /** A child who taps everywhere stays in the video. */
    @Test
    fun kids_lock_asks_a_sum() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        vm.player.setLocked(true, forKids = true)
        showPlaying()
        settle()
        savePicture("k-locked")
        compose.onNode(hasText("hold to unlock", substring = true)).performTouchInput { down(center) }
        repeat(20) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idle()
        }
        compose.onAllNodes(isRoot())[0].performTouchInput { up() }
        settle()
        savePicture("k-sum")
        assertTrue(vm.player.state.value.isKidsLocked)
        val sum = compose.onNode(hasText("×", substring = true)).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
        val (a, b) = Regex("""(\d+)\s*×\s*(\d+)""").find(sum)!!.destructured
        compose.onNodeWithText("${a.toInt() * b.toInt()}").performClick()
        settle()
        assertTrue(!vm.player.state.value.isLocked)
    }

    @Test
    fun holding_shows_the_speed_until_the_finger_leaves() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        val root = compose.onNode(isRoot())
        root.performTouchInput { down(center) }
        repeat(8) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idle()
        }
        compose.onNodeWithContentDescription("2× speed").assertIsDisplayed()
        compose.onNodeWithContentDescription("More").assertDoesNotExist()
        savePicture("c-player-hold")
        assertEquals(HapticFeedbackConstants.LONG_PRESS, lastVibration())
        // Sliding right while holding goes faster and left slower, never past 4×.
        fun slide(by: Int) {
            root.performTouchInput { moveBy(Offset(by.dp.toPx(), 0f)) }
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
        slide(70)
        compose.onNodeWithContentDescription("2.5× speed").assertIsDisplayed()
        assertEquals(2.5f, vm.player.exoPlayer!!.playbackParameters.speed)
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, lastVibration())
        slide(-70)
        slide(-40)
        compose.onNodeWithContentDescription("1.75× speed").assertIsDisplayed()
        slide(40)
        compose.onNodeWithContentDescription("2× speed").assertIsDisplayed()
        root.performTouchInput { up() }
        repeat(8) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idle()
        }
        compose.onNodeWithContentDescription("2× speed").assertDoesNotExist()
        assertEquals("the chosen speed is back", 1.25f, vm.player.state.value.playbackSpeed)
        compose.onNodeWithContentDescription("More").assertIsDisplayed()
    }

    /** The picture starts from the shape it had and ends in the new one. */
    @Test
    fun aspect_ratio_glides() {
        val view = PlayerVideoView(compose.activity)
        fun layOut() {
            view.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, 900, 400)
        }
        // Frames come when the clock is moved on, as they do on a phone.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(15))
        view.smooth = true
        view.setVideoAspect(1600, 800)
        layOut()
        val frame = view.getChildAt(0)
        fun shown() = (frame.width * frame.scaleX).roundToInt() to (frame.height * frame.scaleY).roundToInt()
        assertEquals(800 to 400, shown())
        view.setTransform(PictureTransform(AspectRatioMode.STRETCH))
        layOut()
        assertEquals("starts where it was", 800 to 400, shown())
        repeat(8) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(15)) }
        assertTrue("on its way: ${shown()}", shown().first in 801..899)
        repeat(40) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(15)) }
        assertEquals(900 to 400, shown())
        view.setTransform(PictureTransform(AspectRatioMode.STRETCH, rotationDegrees = 270))
        layOut()
        assertEquals(360f, frame.rotation)
        repeat(40) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(15)) }
        assertEquals(270f, frame.rotation)
    }

    /** Presses the real button and measures the real picture: a 16:9 video on a 400 × 860 dp screen at 2 px per dp. */
    @Test
    fun aspect_ratio_button() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        val seen = (0..6).map {
            settle()
            val frame = (videoView() as ViewGroup).getChildAt(0)
            val said = compose.onNodeWithContentDescription("Aspect ratio").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
            if (it == 1) shoot("c-player-crop")
            compose.onNodeWithContentDescription("Aspect ratio").performClick()
            Triple(said, frame.width, frame.height)
        }
        assertEquals(listOf("Fit", "Crop to fill", "Stretch", "4:3", "21:9", "18:9", "1:1"), seen.map { it.first })
        val (fit, crop, stretch, tv) = seen
        assertEquals(800 to 450, fit.second to fit.third)
        assertTrue("$crop", crop.third == 1720 && crop.second in 3050..3060)
        assertEquals(800 to 1720, stretch.second to stretch.third)
        assertEquals(800 to 600, tv.second to tv.third)
        settle()
        assertEquals("the last press comes back round", AspectRatioMode.FIT, vm.player.state.value.aspectRatioMode)
    }

    /** Each toggle has to look different once it is on. */
    @Test
    fun buttons_show_their_state() {
        val all = AppSettings()
        val rest = PlaybackUiState()
        val on = mapOf(
            PlayerTool.ASPECT to rest.copy(aspectRatioMode = AspectRatioMode.STRETCH), PlayerTool.ROTATE to rest.copy(orientationMode = OrientationMode.PORTRAIT),
            PlayerTool.SPEED to rest.copy(playbackSpeed = 2f), PlayerTool.LOOP to rest.copy(loopMode = LoopMode.ONE), PlayerTool.SHUFFLE to rest.copy(isShuffled = true),
            PlayerTool.MUTE to rest.copy(isMuted = true), PlayerTool.MIRROR to rest.copy(isMirrored = true), PlayerTool.STATS to rest.copy(showStats = true),
            PlayerTool.AUDIO_ONLY to rest.copy(isAudioOnly = true), PlayerTool.AB_REPEAT to rest.copy(abRepeatA = 5L), PlayerTool.SLEEP to rest.copy(sleepAfterCurrent = true),
            PlayerTool.SUBTITLES to rest.copy(externalSubtitleName = "a.srt"),
        )
        on.forEach { (tool, state) ->
            assertEquals("$tool at rest", false, tool.isOn(rest, all))
            assertEquals("$tool in use", true, tool.isOn(state, all))
        }
        assertEquals(true, PlayerTool.DECODER.isOn(rest, all.copy(decoderMode = DecoderMode.SW_PREFER)))
        assertEquals("SW", PlayerTool.DECODER.shortLabel(rest, all.copy(decoderMode = DecoderMode.SW_PREFER)))
    }

    /** A picture turned on its side still fits, fills and stretches. */
    @Test
    fun aspect_ratio_of_a_turned_picture() {
        val view = PlayerVideoView(compose.activity)
        fun shown(mode: AspectRatioMode): Pair<Int, Int> {
            view.setVideoAspect(1920, 1080)
            view.setTransform(PictureTransform(mode, rotationDegrees = 90))
            view.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, 900, 400)
            val frame = view.getChildAt(0)
            return (frame.height * frame.scaleY).roundToInt() to (frame.width * frame.scaleX).roundToInt()
        }
        assertEquals(225 to 400, shown(AspectRatioMode.FIT))
        assertEquals(900 to 1600, shown(AspectRatioMode.FILL_CROP).let { (w, h) -> w to (h / 10f).roundToInt() * 10 })
        assertEquals(900 to 400, shown(AspectRatioMode.STRETCH))
    }

    private val songs = listOf(
        Triple("Morning Light", "Asha Rao", "First Rain"), Triple("Paper Boats", "Asha Rao", "First Rain"), Triple("Slow Train", "The Harbors", "Night Lines"),
        Triple("Glasshouse", "The Harbors", "Night Lines"), Triple("Undertow", "Mira Sol", "Tides"), Triple("Home Recording", "Unknown artist", ""),
    ).mapIndexed { i, (title, artist, album) ->
        VideoItem(
            100L + i, title, "$title.mp3", "content://media/external/audio/media/$i", "::music", artist, 185_000L + i * 21_000, 7_000_000, 0, 0, "audio/mpeg",
            nowSec - i * 90_000L, nowSec, album = album, albumId = listOf(7L, 7L, 8L, 8L, 9L, 0L)[i], trackNumber = 2 - i % 2, musicFolder = if (i < 4) "Music" else "Download",
        )
    }

    private fun fillCovers() {
        val field = VideoThumbnailCache::class.java.getDeclaredField("memoryCache").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") val cache = field.get(VideoThumbnailCache) as LruCache<String, Bitmap>
        songs.dropLast(1).forEachIndexed { i, s -> scenery(i / 2, 960).let { cache.put(s.uriString, Bitmap.createBitmap(it, 210, 0, 540, 540)) } }
    }

    @Test
    fun music_library() {
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).grantPermissions(android.Manifest.permission.READ_MEDIA_AUDIO)
        fillCovers()
        val lists = listOf(VideoPlaylist("p1", "Road trip", songs.take(3).map { it.uriString }, 1), VideoPlaylist("p2", "Films", listOf(videos[0].uriString), 1))
        val state = mutableStateOf(base.copy(activeTab = LibraryTab.MUSIC, music = songs, musicLoaded = true, playlists = lists, favorites = setOf(songs[2].uriString)))
        compose.setContent { VxPlayerTheme(state.value.settings) { VxPlayerApp(state.value, vm, false, {}, {}, null) } }
        shoot("m-songs")
        assertEquals(2, compose.onAllNodes(hasText("Asha Rao · First Rain", substring = true)).fetchSemanticsNodes().size)
        compose.onNodeWithContentDescription("Options for Undertow").performClick()
        shoot("m-song-options")
        compose.onNodeWithText("Add to playlist").assertExists()
        compose.onNodeWithText("Mark watched").assertDoesNotExist()
        compose.onNodeWithText("Properties").performClick()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Albums").performClick()
        shoot("m-albums")
        compose.onNodeWithText("Night Lines").performClick()
        shoot("m-album")
        compose.onNodeWithText("Slow Train").assertExists()
        compose.onNodeWithText("Undertow").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Artists").performClick()
        shoot("m-artists")
        compose.onNodeWithText("Playlists").performClick()
        shoot("m-playlists")
        compose.onNodeWithText("Road trip").assertExists()
        compose.onNodeWithText("Films").assertDoesNotExist()
        compose.onNodeWithText("Songs").performClick()
        compose.onNodeWithContentDescription("Search music").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("tides")
        compose.waitForIdle()
        compose.onNodeWithText("Undertow").assertExists()
        compose.onNodeWithText("Glasshouse").assertDoesNotExist()
        state.value = state.value.copy(settings = settings.copy(hiddenTabs = setOf(LibraryTab.MUSIC.name)), activeTab = LibraryTab.VIDEOS)
        compose.waitForIdle()
        compose.onNodeWithText("Music").assertDoesNotExist()
    }

    private fun showSong(theme: ThemeMode) {
        fillCovers()
        val field = vm.player.javaClass.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (field.get(vm.player) as MutableStateFlow<PlaybackUiState>).update {
            it.copy(currentVideo = songs[0], queue = songs, queueIndex = 0, isPlaying = true, isAudioOnly = true, hasVideo = false, positionMs = 71_000, durationMs = songs[0].durationMs)
        }
        compose.setContent {
            val live by vm.uiState.collectAsState()
            VxPlayerTheme(settings.copy(themeMode = theme)) { VxPlayerApp(base.copy(showPlayer = true, settings = live.settings, favorites = live.favorites), vm, false, {}, {}, null) }
        }
    }

    @Test
    fun music_player() {
        showSong(ThemeMode.DARK)
        shoot("m-player")
        fun state(name: String) = compose.onNodeWithContentDescription(name).fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertEquals("Off", state("Shuffle"))
        compose.onNodeWithContentDescription("Shuffle").performClick()
        compose.onNodeWithContentDescription("Repeat").performClick()
        compose.onNodeWithContentDescription("Add to favorites").performClick()
        compose.waitForIdle()
        assertEquals("On", state("Shuffle"))
        assertEquals("Repeat one", state("Repeat"))
        compose.onNodeWithContentDescription("Remove from favorites").assertExists()
        for (name in listOf("Previous", "Pause", "Next", "Equalizer", "Speed", "Sleep timer", "Queue", "Position")) compose.onNodeWithContentDescription(name).assertIsDisplayed()
        shoot("m-player-on")
        compose.onNodeWithContentDescription("Queue").performClick()
        shoot("m-player-queue")
        compose.onNodeWithText("Paper Boats").assertExists()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun music_player_small_light() {
        showSong(ThemeMode.LIGHT)
        shoot("m-player-small")
        for (name in listOf("Pause", "Next", "Queue")) compose.onNodeWithContentDescription(name).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    fun music_player_landscape() {
        showSong(ThemeMode.DARK)
        shoot("m-player-wide")
        for (name in listOf("Pause", "Next", "Queue")) compose.onNodeWithContentDescription(name).assertIsDisplayed()
    }

    /** There is no decoder here, so the sample picture stands where the video would be. */
    private fun showPicture() {
        val view = videoView()
        val width = minOf(view.width, view.height * 16 / 9)
        view.foreground = BitmapDrawable(compose.activity.resources, scenery(1, width)).apply { gravity = Gravity.CENTER }
    }

    /** The pictures in the README and on store pages; tools/store_assets.py picks them up. */
    @Test
    @Config(qualifiers = "w400dp-h800dp-xxhdpi")
    fun store_portrait() {
        val more = listOf("Series", "Downloads", "Lectures", "Travel", "Screen recordings").flatMapIndexed { f, name ->
            List(listOf(24, 9, 16, 41, 5)[f]) { i -> videos[3].copy(id = 100L * f + i, uriString = "content://more/$f/$i", folderPath = "/$name", folderName = name, sizeBytes = 90_000_000L * (f + 2)) }
        }
        val all = videos + more
        openWithoutSession()
        val state = mutableStateOf(base.copy(allVideos = all, libraryVideos = all, folders = VideoLibraryScanner.groupIntoFolders(all).sortedBy { it.name }, activeTab = LibraryTab.FOLDERS))
        // Something is open in the player for the last pictures; the first ones are of an app at rest.
        val field = vm.player.javaClass.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") val playback = field.get(vm.player) as MutableStateFlow<PlaybackUiState>
        val open = playback.value
        playback.value = PlaybackUiState()
        compose.setContent {
            val live by vm.uiState.collectAsState()
            VxPlayerTheme(state.value.settings) { VxPlayerApp(if (state.value.showPlayer) state.value.copy(settings = live.settings) else state.value, vm, false, {}, {}, null) }
        }
        shoot("store-1-folders")
        state.value = base.copy(settings = settings.copy(themeMode = ThemeMode.LIGHT), activeTab = LibraryTab.VIDEOS)
        shoot("store-2-videos")
        playback.value = open
        state.value = base.copy(showPlayer = true)
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        showPicture()
        shoot("store-3-player")
        compose.onNodeWithText("Equalizer").performClick()
        settle()
        compose.onNodeWithText("Cinema").performClick()
        shoot("store-4-equalizer")
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp-land-xxhdpi")
    fun store_landscape() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        showPicture()
        shoot("store-5-landscape")
    }

    @Test
    fun subtitle_panel() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        compose.onNodeWithContentDescription("Subtitles").performClick()
        shoot("e-player-subtitles")
    }

    @Test
    fun audio_panel() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        compose.onNodeWithContentDescription("Audio").performClick()
        shoot("e-player-audio")
    }

    @Test
    fun speed_panel() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        compose.onNodeWithText("1.25×").performClick()
        shoot("e-player-speed")
        // The slider counts from 0 to 1 inside, the speed from 0.25 to 4.
        val sliders = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        sliders[sliders.fetchSemanticsNodes().lastIndex].performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        settle()
        assertEquals(4f, vm.player.state.value.playbackSpeed)
    }

    @Test
    @Config(qualifiers = "w740dp-h360dp-land-xhdpi")
    fun messages_clear_the_shortcuts_in_landscape() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        compose.onNodeWithContentDescription("Aspect ratio").performClick()
        compose.mainClock.advanceTimeBy(400)
        val shortcuts = compose.onNodeWithText("Decoder").getUnclippedBoundsInRoot()
        val message = compose.onNodeWithText(vm.player.state.value.aspectRatioMode.label).assertIsDisplayed().getUnclippedBoundsInRoot()
        savePicture("d-player-wide-message")
        assertTrue("$message under $shortcuts", message.top > shortcuts.bottom)
    }

    @Test
    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    fun player_screen_landscape() {
        openWithoutSession()
        showPlayer()
        compose.mainClock.advanceTimeBy(1_000)
        showPlaying()
        shoot("d-player-wide")
        compose.onNodeWithContentDescription("More").performClick()
        shoot("d-player-wide-more")
        compose.onNodeWithText("Equalizer").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        compose.onNodeWithText("Cinema").performClick()
        shoot("d-player-wide-equalizer")
        assertEquals(EqualizerPreset.CINEMA, vm.uiState.value.settings.equalizer.preset)
        compose.onNodeWithText("16k").assertIsDisplayed()
        compose.onNodeWithContentDescription("Close panel").performClick()
        shoot("d-player-wide-closed")
        compose.onNodeWithContentDescription("Close panel").assertDoesNotExist()
    }

    /** The tour opens the first time, teaches with the practice video, and stays away once finished. */
    @Test
    fun intro_shows_on_first_launch_and_not_after_finishing_it() {
        val app = ApplicationProvider.getApplicationContext<VxPlayerApplication>()
        app.intro.reset()
        val fresh = MainViewModel(app)
        compose.setContent {
            val ui = fresh.uiState.collectAsState().value
            VxPlayerTheme(ui.settings) { AppRoot(ui, fresh, app.lock, false, {}, {}, null) }
        }
        compose.onNodeWithText("Your fingers do the work").assertIsDisplayed()
        // A swipe up on the right of the practice video shows the player's own volume bar.
        compose.onNodeWithTag("gesture demo").performTouchInput { swipe(percentOffset(0.8f, 0.8f), percentOffset(0.8f, 0.2f), 400) }
        compose.onNode(hasText("%", substring = true)).assertExists()
        shoot("intro")
        compose.onNodeWithText("Skip").performClick()
        compose.onNodeWithText("Your fingers do the work").assertDoesNotExist()
        assertFalse(app.intro.shouldShow)
        assertFalse(MainViewModel(app).uiState.value.showIntro)
    }
}
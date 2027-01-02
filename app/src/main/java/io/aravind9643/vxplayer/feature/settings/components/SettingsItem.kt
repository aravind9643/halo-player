@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.settings.components

import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.size
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.Labeled

internal enum class Section(val title: String, val hint: String, val icon: ImageVector) {
    APPEARANCE("Appearance", "Theme, colors, font, app icon", Icons.Rounded.Palette),
    LIST("List", "Layout, fields, swipes, hidden items", Icons.AutoMirrored.Rounded.ViewList),
    PLAYER("Player", "Playback, controls, screen, touch", Icons.Rounded.PlayCircle),
    DECODER("Decoder", "Hardware or software", Icons.Rounded.Memory),
    AUDIO("Audio", "Boost, language, sync", Icons.AutoMirrored.Rounded.VolumeUp),
    SUBTITLE("Subtitle", "Text, language, online search", Icons.Rounded.Subtitles),
    GENERAL("General", "App lock, tour, history, backup, reset", Icons.Rounded.Settings),
    ABOUT("About and updates", "Version, updates, licenses", Icons.Rounded.Info),
}

/** The page that lists the sections. */
internal const val ROOT = "all"

/** One row. Rows are plain data so the search field can look through all of them. */
internal sealed class Item {
    abstract val section: Section
    abstract val title: String
    abstract val hint: String?
    /** Heading the row sits under. */
    var group: String = ""

    class Toggle(override val section: Section, override val title: String, override val hint: String?, val on: Boolean, val set: (Boolean) -> Unit) : Item()
    class Choice(override val section: Section, override val title: String, override val hint: String?, val options: List<Pair<String, () -> Unit>>, val selected: Int, val preview: (@Composable (Int) -> Unit)? = null) : Item()
    class Many(override val section: Section, override val title: String, override val hint: String?, val options: List<Pair<String, Boolean>>, val set: (Int, Boolean) -> Unit) : Item()
    class Range(
        override val section: Section, override val title: String, val value: Float, val range: ClosedFloatingPointRange<Float>, val step: Float,
        val format: (Float) -> String, val set: (Float) -> Unit,
    ) : Item() { override val hint: String? = null }
    class Action(override val section: Section, override val title: String, override val hint: String?, val run: () -> Unit) : Item()
}

internal class Builder(val s: AppSettings, val edit: ((AppSettings) -> AppSettings) -> Unit) {
    val items = mutableListOf<Item>()
    lateinit var at: Section
    private val headings = mutableListOf<Pair<Int, String>>()

    /** Starts a heading; it holds until the next one or the next section. */
    fun group(title: String) {
        headings += items.size to title
    }

    fun build(): List<Item> = items.onEachIndexed { i, item ->
        item.group = headings.lastOrNull { it.first <= i && items[it.first].section == item.section }?.second.orEmpty()
    }

    fun toggle(title: String, hint: String?, on: Boolean, set: AppSettings.(Boolean) -> AppSettings) {
        items += Item.Toggle(at, title, hint, on) { v -> edit { it.set(v) } }
    }

    fun <T : Labeled> choice(title: String, options: List<T>, current: T, hint: String? = null, preview: (@Composable (Int) -> Unit)? = null, set: AppSettings.(T) -> AppSettings) {
        items += Item.Choice(at, title, hint, options.map { o -> o.label to { edit { it.set(o) } } }, options.indexOf(current), preview)
    }

    fun range(
        title: String, value: Float, range: ClosedFloatingPointRange<Float>, step: Float, format: (Float) -> String,
        set: AppSettings.(Float) -> AppSettings,
    ) {
        items += Item.Range(at, title, value, range, step, format) { v -> edit { it.set(v) } }
    }

    fun many(title: String, hint: String?, options: List<Pair<String, Boolean>>, set: AppSettings.(Int, Boolean) -> AppSettings) {
        items += Item.Many(at, title, hint, options) { i, on -> edit { it.set(i, on) } }
    }

    fun action(title: String, hint: String?, run: () -> Unit) {
        items += Item.Action(at, title, hint, run)
    }
}

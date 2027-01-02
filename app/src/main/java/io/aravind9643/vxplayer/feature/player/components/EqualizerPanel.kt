@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.aravind9643.vxplayer.feature.player.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.mutableStateOf
import io.aravind9643.core.ui.theme.LocalReduceMotion
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt
import io.aravind9643.vxplayer.app.MainViewModel
import io.aravind9643.vxplayer.data.model.EqualizerPreset
import io.aravind9643.vxplayer.data.model.EqualizerState

private const val MAX_DB = 12f
private val BANDS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

private fun spoken(band: Int) = BANDS[band].let { if (it.endsWith("k")) it.dropLast(1) + " kHz" else "$it Hz" }
private fun db(gain: Float) = if (gain == 0f) "0 dB" else String.format(Locale.ROOT, "%+.1f dB", gain)
private fun halfStep(gain: Float) = ((gain * 2).roundToInt() / 2f).coerceIn(-MAX_DB, MAX_DB)

/** [short] is for a phone on its side: the switch moves to the panel's header so the whole graph fits. */
@Composable
internal fun EqualizerPanel(eq: EqualizerState, vm: MainViewModel, short: Boolean) {
    fun change(edit: EqualizerState.() -> EqualizerState) = vm.edit { it.copy(equalizer = it.equalizer.edit()) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!short) SwitchCard(
            Icons.Rounded.Equalizer, if (eq.enabled) eq.preset.label else "Off",
            if (eq.enabled) "Shapes everything you play" else "Sound plays as recorded", eq.enabled, "Equalizer",
        ) { change { copy(enabled = it) } }

        // Keep the chosen preset in view, also when dragging a band turns it into Custom.
        val presets = rememberLazyListState((eq.preset.ordinal - 1).coerceAtLeast(0))
        LaunchedEffect(eq.preset) { presets.animateScrollToItem((eq.preset.ordinal - 1).coerceAtLeast(0)) }
        LazyRow(Modifier.fillMaxWidth(), presets, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(EqualizerPreset.entries) { preset ->
                val curve = if (preset == EqualizerPreset.CUSTOM && eq.preset == EqualizerPreset.CUSTOM) eq.bandGainsDb else preset.bandsDb.toList()
                PresetCard(preset.label, curve, eq.enabled && preset == eq.preset, short) { vm.applyPreset(preset) }
            }
        }

        BandCard(eq, if (short) 148.dp else 200.dp, onReset = { vm.applyPreset(EqualizerPreset.FLAT) }) { band, gain ->
            change { copy(enabled = true, preset = EqualizerPreset.CUSTOM, bandGainsDb = bandGainsDb.toMutableList().also { it[band] = gain }) }
        }

        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp), Arrangement.spacedBy(8.dp)) {
                LabeledSlider("Bass boost", eq.bassBoost, 0f..1f, "${(eq.bassBoost * 100).roundToInt()}%") { change { copy(bassBoost = it) } }
                LabeledSlider("Overall level", eq.preampGainDb, -6f..12f, db(eq.preampGainDb), 0.5f) { change { copy(preampGainDb = it) } }
            }
        }
        SwitchCard(Icons.Rounded.NightsStay, "Night audio", "Softer peaks, clearer speech", eq.nightMode) { change { copy(nightMode = it) } }
    }
}

@Composable
internal fun SwitchCard(icon: ImageVector, title: String, hint: String, on: Boolean, spokenName: String = title, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val back by animateColorAsState(if (on) colors.secondaryContainer else colors.surfaceContainerHigh, label = "switch card")
    Surface(shape = MaterialTheme.shapes.large, color = back) {
        Row(
            Modifier.fillMaxWidth().semantics { contentDescription = spokenName }
                .toggleable(on, role = Role.Switch, onValueChange = onChange).padding(horizontal = 16.dp, vertical = 12.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Icon(icon, null)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
                Text(hint, style = MaterialTheme.typography.bodySmall)
            }
            Switch(on, onCheckedChange = null)
        }
    }
}

/** The preset's own curve says more about it than its name does. */
@Composable
private fun PresetCard(label: String, gains: List<Float>, on: Boolean, short: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val line = if (on) colors.primary else colors.onSurfaceVariant
    Surface(
        onClick, Modifier.width(92.dp).semantics { selected = on }, shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHigh,
        border = if (on) BorderStroke(2.dp, colors.primary) else null,
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = if (short) 6.dp else 12.dp), Arrangement.spacedBy(if (short) 2.dp else 8.dp), Alignment.CenterHorizontally) {
            Canvas(Modifier.fillMaxWidth().height(if (short) 18.dp else 24.dp)) {
                val step = size.width / (gains.size - 1)
                val points = gains.mapIndexed { i, g -> Offset(i * step, size.height * (0.5f - g / 16f)) }
                drawPath(smooth(points), line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = if (on) colors.onSurface else colors.onSurfaceVariant, maxLines = 1)
        }
    }
}

private fun smooth(points: List<Offset>) = Path().apply {
    moveTo(points[0].x, points[0].y)
    // Each point's slope follows its neighbours; peaks stay level so the line never overshoots a band.
    fun slope(i: Int): Float {
        if (i == 0 || i == points.lastIndex) return 0f
        val before = points[i].y - points[i - 1].y
        val after = points[i + 1].y - points[i].y
        return if (before * after <= 0f) 0f else 2 * before * after / (before + after)
    }
    for (i in 0 until points.lastIndex) {
        val a = points[i]
        val b = points[i + 1]
        val third = (b.x - a.x) / 3
        cubicTo(a.x + third, a.y + slope(i) / 3, b.x - third, b.y - slope(i + 1) / 3, b.x, b.y)
    }
}

/** All ten bands side by side on one curve. Drag up or down anywhere in a band's column. */
@Composable
private fun BandCard(eq: EqualizerState, graphHeight: Dp, onReset: () -> Unit, onBand: (Int, Float) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var active by remember { mutableIntStateOf(-1) }
    var dragging by remember { mutableStateOf(false) }
    // A preset bends the curve over to its own shape; a finger moves its band directly.
    val still = dragging || LocalReduceMotion.current
    val drawn = BANDS.indices.map { i ->
        animateFloatAsState(eq.bandGainsDb.getOrElse(i) { 0f }, if (still) snap() else spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow), label = "band")
    }
    val gains by rememberUpdatedState(eq.bandGainsDb)
    val setBand by rememberUpdatedState(onBand)
    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (active in gains.indices) "${spoken(active)}  ${db(gains[active])}" else "Drag a band up or down",
                    Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                )
                TextButton(onReset, enabled = gains.any { it != 0f }) { Text("Reset") }
            }
            Row(Modifier.fillMaxWidth().height(graphHeight).padding(start = 10.dp, end = 8.dp)) {
                Column(Modifier.width(26.dp).fillMaxHeight(), Arrangement.SpaceBetween, Alignment.End) {
                    listOf("+12", "0", "−12").forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant) }
                }
                Box(
                    Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val band = (down.position.x / size.width * BANDS.size).toInt().coerceIn(BANDS.indices)
                            // Only a real drag changes a band, and from where it stands, so a stray touch does nothing.
                            var gain = gains[band]
                            fun moveBy(pixels: Float) {
                                gain = (gain - pixels / size.height * 2 * MAX_DB).coerceIn(-MAX_DB, MAX_DB)
                                if (halfStep(gain) != gains[band]) setBand(band, halfStep(gain))
                            }
                            val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                                change.consume()
                                active = band
                                dragging = true
                                moveBy(over)
                            }
                            if (start == null) {
                                dragging = false
                                return@awaitEachGesture
                            }
                            try {
                                verticalDrag(start.id) {
                                    moveBy(it.position.y - it.previousPosition.y)
                                    it.consume()
                                }
                            } finally {
                                dragging = false
                            }
                        }
                    },
                ) {
                    val ink by animateColorAsState(if (eq.enabled) colors.primary else colors.outline, label = "ink")
                    Canvas(Modifier.fillMaxSize()) {
                        val inset = 10.dp.toPx()
                        val tall = size.height - 2 * inset
                        val column = size.width / BANDS.size
                        fun y(gain: Float) = inset + (MAX_DB - gain) / (2 * MAX_DB) * tall
                        val points = drawn.mapIndexed { i, g -> Offset((i + 0.5f) * column, y(g.value)) }
                        points.forEach {
                            drawRoundRect(colors.surfaceContainerHighest, Offset(it.x - 2.dp.toPx(), inset), Size(4.dp.toPx(), tall), CornerRadius(4.dp.toPx()))
                        }
                        drawLine(colors.outlineVariant, Offset(0f, y(0f)), Offset(size.width, y(0f)), 1.dp.toPx())
                        val curve = smooth(points)
                        val area = Path().apply {
                            addPath(curve)
                            lineTo(points.last().x, size.height - inset)
                            lineTo(points.first().x, size.height - inset)
                            close()
                        }
                        drawPath(area, Brush.verticalGradient(listOf(ink.copy(alpha = 0.35f), Color.Transparent)))
                        drawPath(curve, ink, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                        points.forEachIndexed { i, p ->
                            if (i == active) drawCircle(ink.copy(alpha = 0.25f), 16.dp.toPx(), p)
                            drawCircle(ink, 9.dp.toPx(), p)
                            drawCircle(colors.surfaceContainerHigh, 4.dp.toPx(), p)
                        }
                    }
                    // One adjustable element per band for screen readers.
                    Row(Modifier.fillMaxSize()) {
                        BANDS.indices.forEach { i ->
                            val gain = eq.bandGainsDb.getOrElse(i) { 0f }
                            Box(
                                Modifier.weight(1f).fillMaxHeight().semantics {
                                    contentDescription = spoken(i)
                                    stateDescription = db(gain)
                                    progressBarRangeInfo = ProgressBarRangeInfo(gain, -MAX_DB..MAX_DB, 47)
                                    setProgress {
                                        onBand(i, halfStep(it))
                                        true
                                    }
                                },
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 36.dp, end = 8.dp, top = 4.dp)) {
                BANDS.forEachIndexed { i, name ->
                    Text(
                        name, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                        color = if (i == active) colors.primary else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

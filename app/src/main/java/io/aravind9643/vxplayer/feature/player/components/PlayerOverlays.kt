package io.aravind9643.vxplayer.feature.player.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.aravind9643.core.ui.motion.Appear
import io.aravind9643.core.ui.motion.IconSwap
import io.aravind9643.core.ui.motion.pop
import io.aravind9643.core.ui.theme.LocalReduceMotion
import java.util.Date
import kotlinx.coroutines.launch

/** A short message over the picture. With a [level] it is a bar; with only a [side] it is a skip. With [speed] it says that the video is being rushed. [sticky] ones stay until replaced. */
internal data class Hint(
    val icon: ImageVector? = null, val text: String, val detail: String? = null, val level: Float? = null,
    val sticky: Boolean = false, val side: Side? = null, val speed: Boolean = false,
)

internal enum class Side { LEFT, RIGHT }

private val SHADE = Color.Black.copy(alpha = 0.66f)

/** For what lies over the picture while it is being watched. */
private val LIGHT_SHADE = Color.Black.copy(alpha = 0.5f)

/** Digits differ in width, so a changing number pushes its neighbours about. This keeps room for the widest ones in [reserve]. */
@Composable
internal fun SteadyText(text: String, style: TextStyle, modifier: Modifier = Modifier, reserve: String = text, align: TextAlign = TextAlign.Center) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val even = style.copy(fontFeatureSettings = "tnum")
    val pattern = reserve.replace(DIGIT, "0")
    val width = remember(pattern, even, density) {
        with(density) { ('0'..'9').maxOf { measurer.measure(pattern.replace('0', it), even).size.width }.toDp() }
    }
    Text(text, modifier.widthIn(min = width), style = even, textAlign = align, maxLines = 1)
}

private val DIGIT = Regex("\\d")

@Composable
internal fun HintOverlay(hint: Hint?, belowControls: Boolean) {
    // The last one is kept so that it can fade out.
    val last = remember { arrayOfNulls<Hint>(1) }
    if (hint != null) last[0] = hint
    AnimatedVisibility(hint != null, enter = fadeIn(tween(120)), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            last[0]?.let {
                when {
                    it.level != null -> key(it.side) { LevelBar(it, it.level) }
                    it.side != null -> SkipBadge(it)
                    it.speed -> SpeedBadge(it.text)
                    else -> Message(it, belowControls)
                }
            }
        }
    }
}

private fun Side?.alignment() = if (this == Side.LEFT) Alignment.CenterStart else Alignment.CenterEnd

/** Number, bar and icon share one capsule of a fixed size, so nothing in it moves but the bar. */
@Composable
private fun BoxScope.LevelBar(hint: Hint, level: Float) {
    val shown by animateFloatAsState(level.coerceIn(0f, 1f), if (LocalReduceMotion.current) snap() else spring(stiffness = Spring.StiffnessMedium), label = "level")
    Column(
        Modifier.align(hint.side.alignment()).padding(horizontal = 24.dp).size(40.dp, 148.dp).background(LIGHT_SHADE, RoundedCornerShape(20.dp))
            .padding(vertical = 10.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
    ) {
        SteadyText(hint.text, MaterialTheme.typography.labelSmall.copy(color = Color.White))
        Canvas(Modifier.width(4.dp).weight(1f)) {
            val round = CornerRadius(size.width / 2)
            drawRoundRect(Color.White.copy(alpha = 0.25f), cornerRadius = round)
            if (shown > 0f) {
                val tall = (size.height * shown).coerceAtLeast(size.width)
                drawRoundRect(Color.White, Offset(0f, size.height - tall), Size(size.width, tall), round)
            }
        }
        hint.icon?.let { IconSwap(it, null, Modifier.size(18.dp), tint = Color.White) }
    }
}

@Composable
private fun BoxScope.SkipBadge(hint: Hint) {
    Column(
        Modifier.align(hint.side.alignment()).padding(horizontal = 32.dp).size(60.dp).pop(hint.text).background(LIGHT_SHADE, CircleShape),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        hint.icon?.let { Icon(it, null, Modifier.size(22.dp), tint = Color.White) }
        SteadyText(hint.text, MaterialTheme.typography.labelMedium.copy(color = Color.White))
    }
}

/** Small and at the very top, so that the picture can be watched while it is rushed. The arrows run twice, then all of it rests and dims. */
@Composable
private fun BoxScope.SpeedBadge(text: String) {
    val still = LocalReduceMotion.current
    val run = remember { Animatable(if (still) RUNS else 0f) }
    LaunchedEffect(text) {
        if (still) return@LaunchedEffect
        run.snapTo(0f)
        run.animateTo(RUNS, tween(1_400, easing = LinearEasing))
    }
    val strength by animateFloatAsState(if (run.value < RUNS) 1f else 0.65f, tween(400), label = "badge")
    Row(
        Modifier.align(Alignment.TopCenter).padding(top = 8.dp).graphicsLayer { alpha = strength }
            .background(LIGHT_SHADE, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = "$text speed" },
        Arrangement.spacedBy(5.dp), Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = Color.White)
        Canvas(Modifier.size(13.dp, 8.dp)) {
            val wide = size.width / 2
            for (i in 0..1) {
                // The second arrow lights up half a round after the first.
                val light = if (run.value >= RUNS) 1f else 1f - 0.7f * ((run.value - i / 2f + 1f) % 1f)
                val arrow = Path().apply {
                    moveTo(i * wide, 0f)
                    lineTo(i * wide + wide * 0.9f, size.height / 2)
                    lineTo(i * wide, size.height)
                    close()
                }
                drawPath(arrow, Color.White.copy(alpha = light))
            }
        }
    }
}

private const val RUNS = 2f

/** One small line at the top of the picture, or under the shortcuts while those are there. */
@Composable
private fun BoxScope.Message(hint: Hint, belowControls: Boolean) {
    val still = LocalReduceMotion.current
    val height by animateFloatAsState(if (!belowControls) -1f else if (isWideScreen()) -0.1f else -0.4f, if (still) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "message")
    Row(
        Modifier.align(BiasAlignment(0f, height)).padding(horizontal = 24.dp, vertical = 8.dp).background(LIGHT_SHADE, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        hint.icon?.let { Icon(it, null, Modifier.size(16.dp), tint = Color.White) }
        if (hint.detail == null) {
            Text(hint.text, style = MaterialTheme.typography.labelLarge, color = Color.White)
        } else {
            SteadyText(hint.text, MaterialTheme.typography.titleSmall.copy(color = Color.White))
            SteadyText(hint.detail, MaterialTheme.typography.labelMedium.copy(color = Color.White.copy(alpha = 0.8f)))
        }
    }
}

/** While locked, a tap shows this and nothing else. */
@Composable
internal fun BoxScope.UnlockButton(visible: Boolean, onUnlock: () -> Unit) {
    val still = LocalReduceMotion.current
    AnimatedVisibility(
        visible, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(32.dp),
        enter = if (still) fadeIn() else fadeIn() + scaleIn(initialScale = 0.9f), exit = if (still) fadeOut() else fadeOut() + scaleOut(targetScale = 0.9f),
    ) {
        Surface(onUnlock, shape = CircleShape, color = SHADE, contentColor = Color.White) {
            Row(Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 24.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(Color.White, CircleShape), Alignment.Center) {
                    Icon(Icons.Rounded.Lock, null, tint = Color.Black)
                }
                Column {
                    Text("Screen locked", style = MaterialTheme.typography.titleSmall)
                    Text("Tap here to unlock", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
                }
            }
        }
    }
}

private class Sum(val a: Int, val b: Int, val answers: List<Int>)

private fun newSum(): Sum {
    val a = (3..9).random()
    val b = (3..9).random()
    return Sum(a, b, (listOf(a * b) + listOf(a * b - a, a * b + b, a * b + 1, a * b - 2, a * b + 10).filter { it != a * b }.distinct().shuffled().take(3)).shuffled())
}

/** Small hands find a button quickly. This one has to be held, and then asks something a small child cannot answer. */
@Composable
internal fun BoxScope.KidsUnlock(visible: Boolean, onBusy: (Boolean) -> Unit, onUnlock: () -> Unit) {
    val scope = rememberCoroutineScope()
    val held = remember { Animatable(0f) }
    var sum by remember { mutableStateOf<Sum?>(null) }
    LaunchedEffect(visible) { if (!visible) { sum = null; onBusy(false) } }
    fun ask() {
        sum = newSum()
        onBusy(true)
    }
    Appear(Unit.takeIf { visible && sum == null }, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(32.dp)) {
        Surface(
            Modifier.semantics(mergeDescendants = true) { onClick("Unlock") { ask(); true } }.pointerInput(Unit) {
                detectTapGestures(onPress = {
                    onBusy(true)
                    val filling = scope.launch {
                        held.animateTo(1f, tween(HOLD_MS, easing = LinearEasing))
                        ask()
                    }
                    tryAwaitRelease()
                    filling.cancel()
                    scope.launch { held.animateTo(0f, tween(150)) }
                    if (sum == null) onBusy(false)
                })
            },
            shape = CircleShape, color = SHADE, contentColor = Color.White,
        ) {
            Row(Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 24.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Box(Modifier.size(48.dp), Alignment.Center) {
                    Box(Modifier.size(40.dp).background(Color.White, CircleShape), Alignment.Center) { Icon(Icons.Rounded.ChildCare, null, tint = Color.Black) }
                    Canvas(Modifier.size(48.dp)) {
                        val line = 3.dp.toPx()
                        drawArc(Color.White, -90f, 360f * held.value, false, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), style = Stroke(line))
                    }
                }
                Column {
                    Text("Kids lock", style = MaterialTheme.typography.titleSmall)
                    Text("Grown-ups: hold to unlock", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
                }
            }
        }
    }
    Appear(sum, Modifier.align(Alignment.Center)) { asked ->
        Surface(shape = RoundedCornerShape(28.dp), color = Color.Black.copy(alpha = 0.85f), contentColor = Color.White) {
            Column(Modifier.padding(24.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                Text("${asked.a} × ${asked.b} = ?", style = MaterialTheme.typography.headlineMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    asked.answers.forEach { answer ->
                        FilledTonalButton({
                            val right = sum != null && answer == asked.a * asked.b
                            sum = null
                            onBusy(false)
                            if (right) onUnlock()
                        }) { Text("$answer") }
                    }
                }
            }
        }
    }
}

private const val HOLD_MS = 1_500

private data class PhoneStatus(val time: String, val battery: Int?, val charging: Boolean)

/** The status bar is hidden during a video, so the player shows what people look there for. */
@Composable
internal fun ClockAndBattery(modifier: Modifier = Modifier, spread: Boolean = false) {
    val context = LocalContext.current
    fun time() = DateFormat.getTimeFormat(context).format(Date())
    val status by produceState(PhoneStatus(time(), null, false)) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                value = if (intent.action == Intent.ACTION_BATTERY_CHANGED) value.with(intent) else value.copy(time = time())
            }
        }
        val events = IntentFilter().apply {
            for (action in listOf(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_BATTERY_CHANGED)) addAction(action)
        }
        ContextCompat.registerReceiver(context, receiver, events, ContextCompat.RECEIVER_NOT_EXPORTED)?.let { value = value.with(it) }
        awaitDispose { context.unregisterReceiver(receiver) }
    }
    val style = MaterialTheme.typography.labelMedium.copy(color = Color.White)
    Row(modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        SteadyText(status.time, style)
        if (spread) Spacer(Modifier.weight(1f))
        status.battery?.let { Battery(it, status.charging, style) }
    }
}

private fun PhoneStatus.with(intent: Intent): PhoneStatus {
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    if (level < 0 || scale <= 0) return this
    return copy(battery = level * 100 / scale, charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
}

@Composable
private fun Battery(percent: Int, charging: Boolean, style: TextStyle) {
    val fill = when {
        charging -> Color(0xFF6DD58C)
        percent <= 15 -> Color(0xFFFF8A80)
        else -> Color.White
    }
    Row(
        Modifier.clearAndSetSemantics { contentDescription = "Battery $percent%" + if (charging) ", charging" else "" },
        Arrangement.spacedBy(5.dp), Alignment.CenterVertically,
    ) {
        if (charging) Icon(Icons.Rounded.Bolt, null, Modifier.size(14.dp), tint = fill)
        Canvas(Modifier.size(25.dp, 12.dp)) {
            val line = 1.2.dp.toPx()
            val nub = 2.5.dp.toPx()
            val body = Size(size.width - nub, size.height)
            drawRoundRect(
                Color.White.copy(alpha = 0.7f), Offset(line / 2, line / 2), Size(body.width - line, body.height - line),
                CornerRadius(3.5.dp.toPx()), Stroke(line),
            )
            drawRoundRect(Color.White.copy(alpha = 0.7f), Offset(body.width + 0.8.dp.toPx(), size.height * 0.32f), Size(1.7.dp.toPx(), size.height * 0.36f), CornerRadius(1.dp.toPx()))
            val gap = line + 1.2.dp.toPx()
            drawRoundRect(
                fill, Offset(gap, gap), Size((body.width - gap * 2) * (percent / 100f).coerceIn(0.06f, 1f), body.height - gap * 2), CornerRadius(1.8.dp.toPx()),
            )
        }
        SteadyText("$percent%", style)
    }
}

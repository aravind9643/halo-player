@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.settings.components

import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.aravind9643.core.ui.components.ActionRow
import io.aravind9643.core.ui.components.SwitchRow
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlin.math.roundToInt
import io.aravind9643.vxplayer.R
import io.aravind9643.vxplayer.data.model.AppIcon

/** Rows that are not list items still sit in the group like one: same container, rounded only at the group's ends. */
@Composable
private fun Modifier.inGroup(index: Int, count: Int): Modifier {
    val outer = 20.dp
    val inner = 4.dp
    val shape = RoundedCornerShape(
        topStart = if (index == 0) outer else inner, topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == count - 1) outer else inner, bottomEnd = if (index == count - 1) outer else inner,
    )
    return fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
}

/** Choices that are easier to see than to read: each one is a picture with its name under it. */
@Composable
private fun PreviewRow(item: Item.Choice, index: Int, count: Int) {
    Column(Modifier.inGroup(index, count).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.dp).selectableGroup(), Arrangement.spacedBy(4.dp)) {
                item.options.forEachIndexed { i, (label, pick) ->
                    val on = i == item.selected
                    val colors = MaterialTheme.colorScheme
                    Column(
                        Modifier.width(76.dp).clip(MaterialTheme.shapes.medium).selectable(on, role = Role.RadioButton, onClick = pick).padding(vertical = 6.dp),
                        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.border(2.dp, if (on) colors.primary else Color.Transparent, MaterialTheme.shapes.large).padding(5.dp),
                            contentAlignment = Alignment.Center,
                        ) { item.preview?.invoke(i) }
                        Text(
                            label, style = MaterialTheme.typography.labelMedium, color = if (on) colors.onSurface else colors.onSurfaceVariant,
                            textAlign = TextAlign.Center, maxLines = 2,
                        )
                    }
                }
            }
    }
}

@Composable
internal fun IconPreview(icon: AppIcon) {
    val context = LocalContext.current
    val picture = remember(icon) {
        val id = when (icon.ordinal) {
            0 -> R.mipmap.ic_launcher
            1 -> R.mipmap.ic_launcher_midnight
            2 -> R.mipmap.ic_launcher_aurora
            else -> R.mipmap.ic_launcher_paper
        }
        ContextCompat.getDrawable(context, id)?.toBitmap(160, 160)?.asImageBitmap()
    }
    picture?.let { Image(it, null, Modifier.size(56.dp).clip(MaterialTheme.shapes.large)) }
}

@Composable
internal fun ItemRow(item: Item, index: Int, count: Int, onPick: () -> Unit) {
    when (item) {
        is Item.Toggle -> SwitchRow(null, item.title, item.on, index, count, subtitle = item.hint, onChange = item.set)
        is Item.Choice -> if (item.preview != null) PreviewRow(item, index, count)
            else ActionRow(null, item.title, index, count, subtitle = item.options.getOrNull(item.selected)?.first ?: item.hint, onClick = onPick)
        is Item.Many -> ActionRow(null, item.title, index, count, subtitle = item.hint ?: "${item.options.count { it.second }} of ${item.options.size} on", onClick = onPick)
        is Item.Action -> ActionRow(null, item.title, index, count, subtitle = item.hint, onClick = item.run)
        is Item.Range -> {
            var value by remember(item.value) { mutableFloatStateOf(item.value) }
            Column(Modifier.inGroup(index, count).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text(item.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text(item.format(value), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                val steps = ((item.range.endInclusive - item.range.start) / item.step).roundToInt() - 1
                Slider(
                    value, { value = it }, Modifier.semantics { contentDescription = item.title }, valueRange = item.range,
                    onValueChangeFinished = {
                        item.set((item.range.start + ((value - item.range.start) / item.step).roundToInt() * item.step).coerceIn(item.range))
                    },
                    // Tick marks only help while they can be told apart.
                    steps = if (steps <= 12) steps.coerceAtLeast(0) else 0,
                )
            }
        }
    }
}

/** Pick one and it closes; with [many], tick as needed and close it yourself. */
@Composable
internal fun PickerDialog(
    title: String, options: List<String>, isSelected: (Int) -> Boolean, onDismiss: () -> Unit, many: Boolean = false, onPick: (Int) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn {
                items(options.size) { i ->
                    val on = isSelected(i)
                    Row(
                        Modifier.fillMaxWidth()
                            .then(if (many) Modifier.toggleable(on, role = Role.Checkbox) { onPick(i) } else Modifier.selectable(on, role = Role.RadioButton) { onPick(i) })
                            .heightIn(min = 48.dp),
                        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
                    ) {
                        if (many) Checkbox(on, null) else RadioButton(on, null)
                        Text(options[i], style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(if (many) "Done" else "Cancel") } },
    )
}

@Composable
internal fun LongTextDialog(title: String, text: String, onDismiss: () -> Unit, action: String? = null, onAction: () -> Unit = {}) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text, Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = action?.let { { TextButton(onClick = onAction) { Text(it) } } },
    )
}

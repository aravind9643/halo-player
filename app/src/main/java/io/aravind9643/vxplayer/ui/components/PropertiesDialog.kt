@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.ui.components

import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.formatDuration
import io.aravind9643.core.format.formatFileSize
import java.text.DateFormat
import java.util.Date
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.data.model.VideoRecord

@Composable
fun PropertiesDialog(video: VideoItem, record: VideoRecord?, onDismiss: () -> Unit) {
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    val rows = listOfNotNull(
        "File" to video.displayName,
        ("Folder" to video.folderPath).takeUnless { video.folderPath.startsWith("::") },
        ("Length" to formatDuration(video.durationMs)).takeIf { video.durationMs > 0 },
        "Size" to formatFileSize(video.sizeBytes),
        ("Resolution" to "${video.width} × ${video.height}").takeIf { video.width > 0 },
        "Type" to video.mimeType,
        ("Added" to date.format(Date(video.dateAddedSec * 1000))).takeIf { video.dateAddedSec > 0 },
        record?.takeIf { it.playCount > 0 }?.let { "Played" to "${it.playCount}×, last ${date.format(Date(it.lastPlayedMs))}" },
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Properties") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { (name, value) ->
                    Column {
                        Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

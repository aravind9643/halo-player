@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.feature.player.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Locale
import io.aravind9643.vxplayer.data.model.PlaybackUiState

@Composable
internal fun BoxScope.PromptCard(title: String, message: String? = null, buttons: @Composable () -> Unit) {
    Surface(
        Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center)
            message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
        }
    }
}

@Composable
internal fun BoxScope.ErrorCard(message: String, onRetry: () -> Unit, onClose: () -> Unit) =
    PromptCard("This video cannot play", message) {
        TextButton(onClick = onClose) { Text("Close") }
        Button(onClick = onRetry) { Text("Try again") }
    }

@Composable
internal fun BoxScope.StatsOverlay(state: PlaybackUiState) {
    val s = state.stats
    val lines = listOfNotNull(
        "Video  ${s.videoFormat} ${state.videoWidth}×${state.videoHeight}".takeIf { s.videoFormat.isNotEmpty() },
        String.format(Locale.ROOT, "Frames %.2f fps, %d dropped", s.frameRate, s.droppedFrames).takeIf { s.frameRate > 0 || s.droppedFrames > 0 },
        "Color  ${s.color}".takeIf { s.color.isNotEmpty() },
        "Rate   ${s.videoBitrate / 1000} kbit/s".takeIf { s.videoBitrate > 0 },
        "Audio  ${s.audioFormat}".takeIf { s.audioFormat.isNotEmpty() },
        s.videoDecoder.takeIf { it.isNotEmpty() }, s.audioDecoder.takeIf { it.isNotEmpty() },
        "Buffer ${((state.bufferedPositionMs - state.positionMs) / 1000).coerceAtLeast(0)} s",
    )
    Surface(
        Modifier.align(Alignment.CenterStart).windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp),
        shape = MaterialTheme.shapes.medium, color = Color.Black.copy(alpha = 0.65f), contentColor = Color.White,
    ) {
        Text(
            lines.joinToString("\n"), Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
        )
    }
}

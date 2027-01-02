@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.aravind9643.core.ui.motion.pop
import io.aravind9643.core.format.formatDuration
import io.aravind9643.vxplayer.data.local.VideoThumbnailCache
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.data.model.VideoRecord

@Composable
fun VideoThumbnail(uri: String, modifier: Modifier = Modifier, isAudio: Boolean = false) {
    val context = LocalContext.current
    val bitmap by produceState(VideoThumbnailCache.getCached(uri), uri) {
        if (value == null) value = if (isAudio) VideoThumbnailCache.loadArt(context, uri, large = false) else VideoThumbnailCache.loadThumbnail(context, uri)
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        val shown = bitmap
        // One that had to be loaded fades in; one that was at hand is simply there.
        val there by animateFloatAsState(if (shown != null) 1f else 0f, label = "thumbnail")
        if (shown != null) Image(shown.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { alpha = there }, contentScale = ContentScale.Crop)
        if (shown == null) {
            Icon(
                if (isAudio) Icons.Rounded.MusicNote else Icons.Rounded.Movie, null,
                Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** What the library knows about a video besides the file itself. */
data class VideoMarks(
    val record: VideoRecord? = null,
    val isFavorite: Boolean = false,
    val isPinned: Boolean = false,
    val isNew: Boolean = false,
    val isLast: Boolean = false,
    val isSong: Boolean = false,
    val selected: Boolean = false,
)

@Composable
private fun Badge(text: String, container: Color = Color.Black.copy(alpha = 0.7f), content: Color = Color.White) {
    Surface(shape = CircleShape, color = container, contentColor = content) {
        Text(text, Modifier.padding(horizontal = 7.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmallEmphasized)
    }
}

@Composable
internal fun BoxScope.ThumbnailMarks(video: VideoItem, marks: VideoMarks, settings: AppSettings, inset: Dp) {
    // One badge per corner: what is special about the video, and how long it is.
    val sharp = maxOf(video.width, video.height) >= 2560
    Box(Modifier.align(Alignment.TopStart).padding(inset)) {
        when {
            marks.isNew -> Badge("New", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
            settings.showResolution && sharp -> Badge(video.resolutionBadge)
        }
    }
    val progress = marks.record?.progress ?: 0f
    val showProgress = settings.showProgress && progress > 0.01f
    if (settings.showDuration && video.durationMs > 0) {
        Box(Modifier.align(Alignment.BottomEnd).padding(inset).padding(bottom = if (showProgress) 4.dp else 0.dp)) { Badge(formatDuration(video.durationMs)) }
    }
    if (showProgress) ThumbnailProgress(progress)
    AnimatedVisibility(marks.selected, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(24.dp).background(Color.White, CircleShape))
            Icon(Icons.Rounded.CheckCircle, "Selected", Modifier.size(36.dp).pop(Unit), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun BoxScope.ThumbnailProgress(progress: Float) {
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp),
        trackColor = Color.White.copy(alpha = 0.35f),
        strokeCap = StrokeCap.Butt,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

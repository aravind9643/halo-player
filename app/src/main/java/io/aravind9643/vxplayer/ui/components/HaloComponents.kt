@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import io.aravind9643.core.ui.theme.LocalReduceMotion
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.PaddingValues
import android.text.format.DateUtils
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextField
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.aravind9643.core.ui.motion.IconSwap
import io.aravind9643.core.ui.motion.pop
import io.aravind9643.vxplayer.data.VideoThumbnailCache
import io.aravind9643.vxplayer.model.AppSettings
import io.aravind9643.vxplayer.model.LibraryLayout
import io.aravind9643.vxplayer.model.VideoItem
import io.aravind9643.vxplayer.model.VideoRecord
import io.aravind9643.vxplayer.model.formatDuration
import io.aravind9643.vxplayer.model.formatFileSize
import java.text.DateFormat
import java.util.Date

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
private fun BoxScope.ThumbnailMarks(video: VideoItem, marks: VideoMarks, settings: AppSettings, inset: Dp) {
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

@Composable
private fun StateIcons(marks: VideoMarks) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    val size = Modifier.size(14.dp)
    if (marks.isPinned) Icon(Icons.Rounded.PushPin, "Pinned", size, tint = tint)
    if (marks.isFavorite) Icon(Icons.Rounded.Favorite, "Favorite", size, tint = MaterialTheme.colorScheme.tertiary)
    if (marks.record?.watched == true && !marks.isSong) Icon(Icons.Rounded.CheckCircle, "Watched", size, tint = MaterialTheme.colorScheme.primary)
}

/** The video watched last stands out in its list, to the eye and to a screen reader. */
@Composable
private fun titleColor(marks: VideoMarks) = if (marks.isLast) MaterialTheme.colorScheme.primary else Color.Unspecified

private fun lastPlayed(marks: VideoMarks) = if (marks.isLast) Modifier.semantics { stateDescription = if (marks.isSong) "Playing" else "Played last" } else Modifier

@Composable
private fun describe(video: VideoItem, settings: AppSettings): String = if (video.isAudio) {
    listOf(video.artist, video.album).filter { it.isNotBlank() }.joinToString(" · ")
} else listOfNotNull(
    video.folderName.takeIf { settings.showFolderName },
    formatFileSize(video.sizeBytes).takeIf { settings.showSize && video.sizeBytes > 0 },
    // Leaves the year out while it is this year, so the line stays short.
    DateUtils.formatDateTime(LocalContext.current, video.dateAddedSec * 1000, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
        .takeIf { settings.showDate && video.dateAddedSec > 0 },
).joinToString(" · ")

@Composable
fun VideoGridCard(
    video: VideoItem,
    marks: VideoMarks,
    settings: AppSettings,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(settings.thumbnailCornerDp.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Select"),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape)) {
            VideoThumbnail(video.uriString, Modifier.fillMaxSize(), video.isAudio)
            ThumbnailMarks(video, marks, settings, 6.dp)
        }
        Row {
            Column(Modifier.weight(1f).padding(start = 2.dp, top = 10.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(video.title, lastPlayed(marks), titleColor(marks), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    StateIcons(marks)
                    Text(
                        describe(video, settings), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onMore) {
                Icon(Icons.Rounded.MoreVert, "Options for ${video.title}", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun VideoListRow(
    video: VideoItem,
    marks: VideoMarks,
    settings: AppSettings,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onMore: (() -> Unit)?,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val compact = settings.libraryLayout == LibraryLayout.COMPACT_LIST
    SegmentedListItem(
        selected = marks.selected,
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier,
        // Lines the picture up with the headings while a selected row still has an edge around it.
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
        onLongClick = onLongClick,
        onLongClickLabel = if (onLongClick != null) "Select" else null,
        leadingContent = {
            Box(
                (if (video.isAudio) Modifier.size(52.dp) else Modifier.width(if (compact) 88.dp else 128.dp).aspectRatio(16f / 9f))
                    .clip(RoundedCornerShape((settings.thumbnailCornerDp * 0.8f).dp)),
            ) {
                VideoThumbnail(video.uriString, Modifier.fillMaxSize(), video.isAudio)
                ThumbnailMarks(video, marks, if (compact) settings.copy(showResolution = false, showDuration = false, showProgress = settings.showProgress && !video.isAudio) else settings, 4.dp)
            }
        },
        supportingContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                StateIcons(marks)
                val length = if (compact && settings.showDuration) formatDuration(video.durationMs) + " · " else ""
                Text(supporting ?: (length + describe(video, settings)), maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
        },
        trailingContent = trailing ?: onMore?.let {
            { IconButton(onClick = it) { Icon(Icons.Rounded.MoreVert, "Options for ${video.title}") } }
        },
    ) {
        Text(video.title, lastPlayed(marks), titleColor(marks), maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
    }
}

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

/** Play turns into pause and back rather than blinking over. */
@Composable
fun PlayPauseIcon(playing: Boolean, modifier: Modifier = Modifier) =
    IconSwap(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", modifier)

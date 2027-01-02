@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package io.aravind9643.vxplayer.ui.components

import androidx.compose.foundation.layout.PaddingValues
import android.text.format.DateUtils
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.aravind9643.core.format.formatDuration
import io.aravind9643.core.format.formatFileSize
import io.aravind9643.vxplayer.data.model.AppSettings
import io.aravind9643.vxplayer.data.model.LibraryLayout
import io.aravind9643.vxplayer.data.model.VideoItem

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

package io.aravind9643.vxplayer.data.local

import androidx.compose.runtime.Immutable
import io.aravind9643.core.format.countOf
import io.aravind9643.vxplayer.data.model.MusicSort
import io.aravind9643.vxplayer.data.model.VideoItem

/** An album, an artist or a folder with its songs. */
@Immutable
data class MusicGroup(val key: String, val title: String, val detail: String, val songs: List<VideoItem>)

object MusicLibrary {
    fun sort(songs: List<VideoItem>, order: MusicSort): List<VideoItem> = when (order) {
        MusicSort.TITLE -> songs.sortedBy { it.title.lowercase() }
        MusicSort.ARTIST -> songs.sortedWith(compareBy({ it.artist.lowercase() }, { it.album.lowercase() }, { it.trackNumber }, { it.title.lowercase() }))
        MusicSort.NEWEST -> songs.sortedByDescending { it.dateAddedSec }
        MusicSort.LONGEST -> songs.sortedByDescending { it.durationMs }
    }

    fun search(songs: List<VideoItem>, query: String): List<VideoItem> {
        val q = query.trim()
        return if (q.isEmpty()) songs else songs.filter { it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true) }
    }

    /** Songs without an album stay out: they would only pile up under one meaningless name. */
    fun albums(songs: List<VideoItem>): List<MusicGroup> = songs.filter { it.album.isNotBlank() }
        .groupBy { if (it.albumId != 0L) "album:${it.albumId}" else "album:${it.album}" }
        .map { (key, list) ->
            MusicGroup(
                key, list.first().album, list.map { it.artist }.distinct().singleOrNull() ?: "Various artists",
                list.sortedWith(compareBy({ it.trackNumber }, { it.title.lowercase() })),
            )
        }.sortedBy { it.title.lowercase() }

    fun artists(songs: List<VideoItem>): List<MusicGroup> = songs.groupBy { it.artist }
        .map { (name, list) -> MusicGroup("artist:$name", name, countOf(list.size, "song"), sort(list, MusicSort.ARTIST)) }
        .sortedBy { it.title.lowercase() }

    fun folders(songs: List<VideoItem>): List<MusicGroup> = songs.groupBy { it.musicFolder }
        .map { (path, list) ->
            MusicGroup("folder:$path", path.trimEnd('/').substringAfterLast('/').ifBlank { "Internal storage" }, countOf(list.size, "song"), sort(list, MusicSort.TITLE))
        }.sortedBy { it.title.lowercase() }
}

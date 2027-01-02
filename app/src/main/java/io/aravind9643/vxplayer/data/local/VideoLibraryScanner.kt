package io.aravind9643.vxplayer.data.local

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import io.aravind9643.vxplayer.data.model.FolderSort
import io.aravind9643.vxplayer.data.model.SortOrder
import io.aravind9643.vxplayer.data.model.VideoFolder
import io.aravind9643.vxplayer.data.model.VideoItem

object VideoLibraryScanner {
    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "m2ts", "mts", "flv", "wmv", "3gp", "mpg", "mpeg", "vob", "ogv",
        "asf", "divx", "f4v", "m2v", "mpe", "m2t", "3g2", "rm", "rmvb", "mxf", "nut", "nuv", "nsv", "wtv", "dv",
    )
    private val SOUND_EXTENSIONS = setOf("mp3", "m4a", "flac", "ogg", "opus", "wav", "aac", "wma", "mka", "ac3", "dts", "ape", "aiff", "amr")

    fun isSoundFile(name: String) = name.substringAfterLast('.', "").lowercase() in SOUND_EXTENSIONS
    fun isVideoFile(name: String) = name.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS

    val SUBTITLE_EXTENSIONS = setOf("srt", "vtt", "ass", "ssa")

    suspend fun scanDeviceVideos(context: Context): List<VideoItem> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Video.Media.DATA)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"
        val videos = mutableListOf<VideoItem>()

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val modCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else {
                    -1
                }
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: "Video $id"
                    // The file name, not TITLE: TITLE keeps the old name (or embedded metadata) after a file
                    // manager renames the file, so the library would show a name the person no longer sees.
                    val title = displayName.substringBeforeLast('.').ifBlank { displayName }
                    val duration = cursor.getLong(durCol).coerceAtLeast(0L)
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val width = cursor.getInt(widthCol).coerceAtLeast(0)
                    val height = cursor.getInt(heightCol).coerceAtLeast(0)
                    val mime = cursor.getString(mimeCol)?.takeIf { it.isNotBlank() } ?: "video/*"
                    val added = cursor.getLong(addedCol).coerceAtLeast(0L)
                    val modified = cursor.getLong(modCol).coerceAtLeast(0L)
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) else null

                    val folderPath = when {
                        relPathCol >= 0 -> cursor.getString(relPathCol)?.trimEnd('/').orEmpty()
                        dataCol >= 0 -> cursor.getString(dataCol)?.let { File(it).parent }.orEmpty()
                        else -> ""
                    }.ifBlank { bucket ?: "Internal Storage" }

                    val folderName = bucket?.takeIf { it.isNotBlank() }
                        ?: folderPath.substringAfterLast('/').ifBlank { "Videos" }

                    val contentUri = ContentUris.withAppendedId(collection, id)

                    videos.add(
                        VideoItem(
                            id = id,
                            title = title,
                            displayName = displayName,
                            uriString = contentUri.toString(),
                            folderPath = folderPath,
                            folderName = folderName,
                            durationMs = duration,
                            sizeBytes = size,
                            width = width,
                            height = height,
                            mimeType = mime,
                            dateAddedSec = added,
                            dateModifiedSec = modified,
                        ),
                    )
                }
            }
        }
        videos
    }

    /** Whether VX Player may read files that MediaStore does not list. Always true where that needs no extra access. */
    fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    /** Finds videos in dot-folders and folders marked .nomedia, which MediaStore leaves out. */
    suspend fun scanHiddenVideos(): List<VideoItem> = withContext(Dispatchers.IO) {
        if (!hasAllFilesAccess()) return@withContext emptyList()
        val root = Environment.getExternalStorageDirectory() ?: return@withContext emptyList()
        val found = mutableListOf<VideoItem>()
        fun walk(dir: File, hidden: Boolean, depth: Int) {
            val children = dir.listFiles() ?: return
            val isHidden = hidden || dir.name.startsWith(".") || children.any { it.name == ".nomedia" }
            children.forEach { child ->
                when {
                    child.isDirectory -> if (depth < 12 && child.path != "${root.path}/Android") walk(child, isHidden, depth + 1)
                    isHidden && child.extension.lowercase() in VIDEO_EXTENSIONS && child.length() > 0 ->
                        found += describeFile(child)
                }
            }
        }
        runCatching { walk(root, hidden = false, depth = 0) }
        found
    }

    private fun describeFile(file: File): VideoItem {
        val retriever = MediaMetadataRetriever()
        fun read(key: Int): Long = runCatching { retriever.extractMetadata(key)?.toLongOrNull() }.getOrNull() ?: 0L
        runCatching { retriever.setDataSource(file.path) }
        val item = VideoItem(
            id = file.path.hashCode().toLong(),
            title = file.nameWithoutExtension,
            displayName = file.name,
            uriString = Uri.fromFile(file).toString(),
            folderPath = file.parent.orEmpty(),
            folderName = file.parentFile?.name.orEmpty(),
            durationMs = read(MediaMetadataRetriever.METADATA_KEY_DURATION),
            sizeBytes = file.length(),
            width = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt(),
            height = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt(),
            mimeType = "video/*",
            dateAddedSec = file.lastModified() / 1000L,
            dateModifiedSec = file.lastModified() / 1000L,
        )
        runCatching { retriever.release() }
        return item
    }

    suspend fun scanDeviceAudio(context: Context): List<VideoItem> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        @Suppress("DEPRECATION")
        val folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Audio.Media.RELATIVE_PATH else MediaStore.Audio.Media.DATA
        val columns = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.TRACK, folder,
        )
        val items = mutableListOf<VideoItem>()
        runCatching {
            context.contentResolver.query(
                collection, columns, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE",
            )?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(2).orEmpty()
                    items += VideoItem(
                        id = c.getLong(0),
                        title = c.getString(1)?.ifBlank { null } ?: name.substringBeforeLast('.'),
                        displayName = name,
                        uriString = ContentUris.withAppendedId(collection, c.getLong(0)).toString(),
                        folderPath = "::music",
                        folderName = c.getString(3)?.takeUnless { it == MediaStore.UNKNOWN_STRING } ?: "Unknown artist",
                        durationMs = c.getLong(4),
                        sizeBytes = c.getLong(5),
                        width = 0,
                        height = 0,
                        mimeType = c.getString(6)?.takeIf { it.startsWith("audio/") } ?: "audio/*",
                        dateAddedSec = c.getLong(7),
                        dateModifiedSec = c.getLong(8),
                        album = c.getString(9)?.takeUnless { it == MediaStore.UNKNOWN_STRING }.orEmpty(),
                        albumId = c.getLong(10),
                        trackNumber = c.getInt(11),
                        musicFolder = c.getString(12).orEmpty().let { if (it.startsWith("/")) it.substringBeforeLast('/') else it.trimEnd('/') },
                    )
                }
            }
        }
        items
    }

    /** Subtitle files next to a video that share its name, such as Movie.srt or Movie.en.srt. */
    suspend fun findSidecarSubtitles(context: Context, video: VideoItem): List<File> = withContext(Dispatchers.IO) {
        if (video.isStream || video.isPrivate) return@withContext emptyList()
        val uri = Uri.parse(video.uriString)
        val path = if (uri.scheme == "file") uri.path else runCatching {
            @Suppress("DEPRECATION")
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        val file = path?.let(::File) ?: return@withContext emptyList()
        val siblings = runCatching { file.parentFile?.listFiles() }.getOrNull().orEmpty()
        siblings.filter { isSidecarOf(it.name, file.name) }.sortedBy { it.name.length }
    }

    fun isSidecarOf(subtitleName: String, videoName: String): Boolean {
        if (subtitleName.substringAfterLast('.', "").lowercase() !in SUBTITLE_EXTENSIONS) return false
        val base = videoName.substringBeforeLast('.').lowercase()
        val sub = subtitleName.substringBeforeLast('.').lowercase()
        return sub == base || (sub.startsWith("$base.") && sub.length - base.length <= 12)
    }

    fun sortFolders(folders: List<VideoFolder>, order: FolderSort): List<VideoFolder> = when (order) {
        FolderSort.NAME_ASC -> folders.sortedBy { it.name.lowercase() }
        FolderSort.NAME_DESC -> folders.sortedByDescending { it.name.lowercase() }
        FolderSort.COUNT_DESC -> folders.sortedByDescending { it.count }
        FolderSort.SIZE_DESC -> folders.sortedByDescending { it.totalSizeBytes }
        FolderSort.RECENT -> folders.sortedByDescending { it.newestSec }
        FolderSort.OLDEST -> folders.sortedBy { it.newestSec }
        FolderSort.COUNT_ASC -> folders.sortedBy { it.count }
        FolderSort.SIZE_ASC -> folders.sortedBy { it.totalSizeBytes }
    }

    /** Groups of videos that look like copies: same size and same length. */
    fun findDuplicates(videos: List<VideoItem>): List<List<VideoItem>> = videos
        .filter { it.sizeBytes > 0L }
        .groupBy { it.sizeBytes to it.durationMs }
        .values.filter { it.size > 1 }
        .map { group -> group.sortedBy { it.dateAddedSec } }
        .sortedByDescending { it.first().sizeBytes }

    fun groupIntoFolders(videos: List<VideoItem>): List<VideoFolder> {
        return videos.groupBy { it.folderPath }
            .map { (path, items) ->
                VideoFolder(
                    path = path,
                    name = items.firstOrNull()?.folderName ?: path.substringAfterLast('/').ifBlank { "Videos" },
                    videos = items,
                    totalDurationMs = items.sumOf { it.durationMs },
                    totalSizeBytes = items.sumOf { it.sizeBytes },
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    fun sortVideos(videos: List<VideoItem>, order: SortOrder): List<VideoItem> = when (order) {
        SortOrder.DATE_DESC -> videos.sortedByDescending { it.dateAddedSec }
        SortOrder.DATE_ASC -> videos.sortedBy { it.dateAddedSec }
        SortOrder.NAME_ASC -> videos.sortedBy { it.title.lowercase() }
        SortOrder.NAME_DESC -> videos.sortedByDescending { it.title.lowercase() }
        SortOrder.DURATION_DESC -> videos.sortedByDescending { it.durationMs }
        SortOrder.DURATION_ASC -> videos.sortedBy { it.durationMs }
        SortOrder.SIZE_DESC -> videos.sortedByDescending { it.sizeBytes }
        SortOrder.SIZE_ASC -> videos.sortedBy { it.sizeBytes }
        SortOrder.RESOLUTION_DESC -> videos.sortedByDescending { it.width.toLong() * it.height }
        SortOrder.RESOLUTION_ASC -> videos.sortedBy { it.width.toLong() * it.height }
        SortOrder.MODIFIED_DESC -> videos.sortedByDescending { it.dateModifiedSec }
        SortOrder.MODIFIED_ASC -> videos.sortedBy { it.dateModifiedSec }
    }
}

package io.aravind9643.vxplayer.data.local

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import io.aravind9643.vxplayer.data.local.VaultSecurity.Companion.toVideoItem
import io.aravind9643.vxplayer.data.model.VideoItem

/**
 * Moves videos in and out of app-private storage, where other apps and galleries cannot see them.
 *
 * A move is always copy, check, record, and only then delete the original, so an interruption can leave a
 * duplicate but never lose a video.
 */
class VaultStorage(private val context: Context, private val security: VaultSecurity) {
    private val folder = File(context.filesDir, FOLDER_NAME)

    fun videos(): List<VideoItem> = security.entries()
        .filter { File(folder, it.fileName).exists() }
        .map { it.toVideoItem(uriOf(it)) }

    private fun uriOf(entry: VaultEntry) = Uri.fromFile(File(folder, entry.fileName)).toString()

    private fun entryOf(uri: String) = security.entries().firstOrNull { uriOf(it) == uri }

    /** Copies [video] into the vault and returns the private copy's uri. The original is untouched. */
    suspend fun copyIn(video: VideoItem): String = withContext(Dispatchers.IO) {
        if (!folder.exists() && !folder.mkdirs()) throw IOException("Could not create the vault folder")
        if (folder.usableSpace < video.sizeBytes + SPACE_MARGIN) throw IOException("Not enough free space")
        val suffix = video.extension.takeIf { it.isNotBlank() && it.length <= 5 }?.let { ".$it" }.orEmpty()
        val target = File(folder, UUID.randomUUID().toString() + suffix)
        try {
            val copied = context.contentResolver.openInputStream(Uri.parse(video.uriString))?.use { input ->
                target.outputStream().use { out -> input.copyTo(out, BUFFER).also { out.fd.sync() } }
            } ?: throw IOException("Could not open ${video.displayName}")
            if (copied == 0L || target.length() != copied || (video.sizeBytes > 0 && copied != video.sizeBytes)) {
                throw IOException("The copy of ${video.displayName} is incomplete")
            }
            val entry = VaultEntry(
                fileName = target.name,
                title = video.title,
                displayName = video.displayName,
                originalFolder = video.folderPath,
                mimeType = video.mimeType,
                durationMs = video.durationMs,
                sizeBytes = copied,
                width = video.width,
                height = video.height,
                addedSec = System.currentTimeMillis() / 1000L,
            )
            if (!security.saveEntries(security.entries() + entry)) throw IOException("Could not update the vault")
            uriOf(entry)
        } catch (e: Throwable) {
            target.delete()
            throw e
        }
    }

    /** Copies a vault video back to shared storage, then drops the private copy. Returns the new uri. */
    suspend fun restore(uri: String): String = withContext(Dispatchers.IO) {
        val entry = entryOf(uri) ?: throw IOException("This video is no longer in the vault")
        val source = File(folder, entry.fileName)
        val restored = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            restoreThroughMediaStore(entry, source)
        } else {
            restoreToMovies(entry, source)
        }
        delete(listOf(uri))
        restored
    }

    private fun restoreThroughMediaStore(entry: VaultEntry, source: File): String {
        val resolver = context.contentResolver
        val top = entry.originalFolder.substringBefore('/')
        val path = if (top in ALLOWED_TOP_FOLDERS) entry.originalFolder else "${Environment.DIRECTORY_MOVIES}/VX Player"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, entry.displayName)
            put(MediaStore.Video.Media.MIME_TYPE, entry.mimeType.takeUnless { it.endsWith("/*") } ?: "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, path)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val target = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: throw IOException("Could not create the restored file")
        try {
            val copied = resolver.openOutputStream(target)?.use { out ->
                source.inputStream().use { it.copyTo(out, BUFFER) }
            } ?: 0L
            if (copied != source.length()) throw IOException("The restored copy is incomplete")
            resolver.update(target, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            return target.toString()
        } catch (e: Throwable) {
            runCatching { resolver.delete(target, null, null) }
            throw e
        }
    }

    private fun restoreToMovies(entry: VaultEntry, source: File): String {
        @Suppress("DEPRECATION")
        val movies = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "VX Player")
        movies.mkdirs()
        val base = entry.displayName.substringBeforeLast('.')
        val ext = entry.displayName.substringAfterLast('.', "mp4")
        val target = generateSequence(0) { it + 1 }
            .map { File(movies, if (it == 0) "$base.$ext" else "$base ($it).$ext") }
            .first { !it.exists() }
        source.copyTo(target)
        if (target.length() != source.length()) {
            target.delete()
            throw IOException("The restored copy is incomplete")
        }
        MediaScannerConnection.scanFile(context, arrayOf(target.path), null, null)
        return Uri.fromFile(target).toString()
    }

    /** Permanently deletes private copies. */
    fun delete(uris: Collection<String>) {
        val (gone, kept) = security.entries().partition { uriOf(it) in uris }
        gone.forEach { File(folder, it.fileName).delete() }
        security.saveEntries(kept)
    }

    companion object {
        const val FOLDER_NAME = "vault"
        private const val BUFFER = 1 shl 20
        private const val SPACE_MARGIN = 64L * 1024 * 1024
        private val ALLOWED_TOP_FOLDERS = setOf("Movies", "DCIM", "Pictures")
    }
}

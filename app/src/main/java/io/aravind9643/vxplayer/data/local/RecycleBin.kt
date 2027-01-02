package io.aravind9643.vxplayer.data.local

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A file Android will delete for good at [expiresSec]. */
data class BinnedFile(val uri: String, val name: String, val sizeBytes: Long, val expiresSec: Long, val isAudio: Boolean)

/** Android's own bin, which is there from version 11 on. Files stay in it for 30 days and every gallery app shows the same ones. */
object RecycleBin {
    val isAvailable get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /** Only files the media library knows can go to the bin. */
    fun accepts(uri: String) = isAvailable && uri.startsWith("content://media/")

    suspend fun list(context: Context): List<BinnedFile> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) emptyList()
        else (read(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, false) + read(context, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true)).sortedByDescending { it.expiresSec }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun read(context: Context, from: Uri, audio: Boolean): List<BinnedFile> = runCatching {
        val columns = arrayOf(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_EXPIRES,
        )
        val only = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(MediaStore.MediaColumns.DATE_EXPIRES))
        }
        context.contentResolver.query(from, columns, only, null)?.use { c ->
            buildList {
                while (c.moveToNext()) add(
                    BinnedFile(ContentUris.withAppendedId(from, c.getLong(0)).toString(), realName(c.getString(1).orEmpty()), c.getLong(2), c.getLong(3), audio),
                )
            }
        }.orEmpty()
    }.getOrDefault(emptyList())

    /** In the bin a file is called .trashed-<time>-<name>. */
    internal fun realName(name: String) = name.replace(Regex("""^\.trashed-\d+-"""), "")

    /** Moves files into the bin, or back out of it. Android asks the user first. */
    suspend fun move(context: Context, uris: List<String>, into: Boolean): FileOpResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@withContext FileOpResult.Failed("This needs Android 11 or later")
        runCatching<FileOpResult> {
            FileOpResult.NeedsConsent(MediaStore.createTrashRequest(context.contentResolver, uris.map(Uri::parse), into).intentSender, thenRetry = false)
        }.getOrElse { FileOpResult.Failed(if (into) "These files cannot go to the bin" else "These files cannot be restored") }
    }

    fun daysLeft(expiresSec: Long, nowSec: Long = System.currentTimeMillis() / 1000): Int = ((expiresSec - nowSec + 86_399) / 86_400).toInt().coerceAtLeast(0)
}

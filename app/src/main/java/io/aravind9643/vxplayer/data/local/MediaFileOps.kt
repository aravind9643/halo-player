package io.aravind9643.vxplayer.data.local

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed interface FileOpResult {
    data object Done : FileOpResult

    /** Android wants to ask the user. When [thenRetry] is false, their yes already completes the job. */
    data class NeedsConsent(val sender: IntentSender, val thenRetry: Boolean) : FileOpResult

    data object NeedsWritePermission : FileOpResult
    data class Failed(val message: String) : FileOpResult
}

/** Deletes and renames shared videos through whatever consent flow the Android version requires. */
object MediaFileOps {

    suspend fun delete(context: Context, uris: List<String>): FileOpResult = withContext(Dispatchers.IO) {
        val (files, media) = uris.map(Uri::parse).partition { it.scheme == "file" }
        val stuck = files.mapNotNull { it.path }.map(::File).filter { it.exists() && !it.delete() }
        if (stuck.isNotEmpty()) return@withContext FileOpResult.Failed("Could not delete ${stuck.first().name}")
        if (media.isEmpty()) return@withContext FileOpResult.Done
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return@withContext runCatching<FileOpResult> {
                FileOpResult.NeedsConsent(
                    MediaStore.createDeleteRequest(context.contentResolver, media).intentSender,
                    thenRetry = false,
                )
            }.getOrElse { FileOpResult.Failed("These videos cannot be deleted from here") }
        }
        guarded {
            media.forEach { context.contentResolver.delete(it, null, null) }
            FileOpResult.Done
        }
    }

    suspend fun rename(context: Context, uriString: String, newName: String, consentGiven: Boolean): FileOpResult =
        withContext(Dispatchers.IO) {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                val file = File(uri.path.orEmpty())
                val target = File(file.parentFile, newName)
                return@withContext when {
                    target.exists() -> FileOpResult.Failed("A file with that name already exists")
                    file.renameTo(target) -> FileOpResult.Done
                    else -> FileOpResult.Failed("Could not rename the file")
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !consentGiven) {
                return@withContext runCatching<FileOpResult> {
                    FileOpResult.NeedsConsent(
                        MediaStore.createWriteRequest(context.contentResolver, listOf(uri)).intentSender,
                        thenRetry = true,
                    )
                }.getOrElse { FileOpResult.Failed("This video cannot be renamed from here") }
            }
            guarded {
                val values = ContentValues().apply { put(MediaStore.Video.Media.DISPLAY_NAME, newName) }
                val changed = context.contentResolver.update(uri, values, null, null)
                if (changed > 0) FileOpResult.Done else FileOpResult.Failed("Could not rename the file")
            }
        }

    private inline fun guarded(block: () -> FileOpResult): FileOpResult = try {
        block()
    } catch (e: SecurityException) {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException ->
                FileOpResult.NeedsConsent(e.userAction.actionIntent.intentSender, thenRetry = true)
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> FileOpResult.NeedsWritePermission
            else -> FileOpResult.Failed("Android did not allow this change")
        }
    } catch (e: Exception) {
        FileOpResult.Failed(e.localizedMessage ?: "The change failed")
    }

    /** Keeps the extension and drops characters that file systems reject. Null when nothing usable is left. */
    fun cleanFileName(input: String, currentName: String): String? {
        val ext = currentName.substringAfterLast('.', "")
        val base = input.trim().removeSuffix(".$ext").replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "").trim().trim('.')
        if (base.isEmpty()) return null
        return if (ext.isEmpty()) base else "$base.$ext"
    }
}

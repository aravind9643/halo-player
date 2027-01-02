package io.aravind9643.vxplayer.data.local

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext

/** Copies the sound track of a video into a file of its own, as it is: nothing is converted, so nothing is lost. */
object AudioSaver {
    /** How a kind of sound is stored. [muxer] is null for those that are complete files when their pieces follow each other. */
    internal class Target(val extension: String, val mimeType: String, val muxer: Int?)

    internal fun targetFor(mime: String): Target? = when (mime.lowercase()) {
        "audio/mp4a-latm" -> Target("m4a", "audio/mp4", MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        "audio/vorbis" -> Target("webm", "audio/webm", MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM)
        "audio/opus" -> if (Build.VERSION.SDK_INT >= 29) Target("ogg", "audio/ogg", MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
        else Target("webm", "audio/webm", MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM)
        "audio/3gpp", "audio/amr-wb" -> Target("3gp", "audio/3gpp", MediaMuxer.OutputFormat.MUXER_OUTPUT_3GPP)
        "audio/mpeg" -> Target("mp3", "audio/mpeg", null)
        "audio/ac3" -> Target("ac3", "audio/ac3", null)
        "audio/eac3", "audio/eac3-joc" -> Target("eac3", "audio/eac3", null)
        "audio/flac" -> Target("flac", "audio/flac", null)
        else -> null
    }

    /** Saves sound track number [track] and returns the name of the new file. */
    suspend fun save(context: Context, video: Uri, name: String, track: Int): String = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        val temp = File.createTempFile("sound", null, context.cacheDir)
        try {
            try {
                extractor.setDataSource(context, video, null)
            } catch (e: IOException) {
                throw IOException("Android cannot read the sound of this kind of file", e)
            }
            val tracks = (0 until extractor.trackCount).filter { extractor.getTrackFormat(it).mime.startsWith("audio/") }
            val index = tracks.getOrNull(track.coerceAtLeast(0)) ?: throw IOException("This video has no sound track")
            val format = extractor.getTrackFormat(index)
            val target = targetFor(format.mime) ?: throw IOException("Sound in the ${format.mime.substringAfter('/').uppercase()} format cannot be saved on its own")
            extractor.selectTrack(index)
            if (target.muxer == null) temp.outputStream().buffered().use { copyPlain(extractor, format, it) } else mux(extractor, format, target.muxer, temp)
            val fileName = "$name.${target.extension}"
            publish(context, temp, fileName, target.mimeType)
            fileName
        } finally {
            extractor.release()
            temp.delete()
        }
    }

    private val MediaFormat.mime get() = getString(MediaFormat.KEY_MIME).orEmpty()

    private fun room(format: MediaFormat) =
        ByteBuffer.allocate(maxOf(1 shl 18, if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0))

    private suspend fun copyPlain(from: MediaExtractor, format: MediaFormat, to: OutputStream) {
        // A FLAC file opens with its description; the others describe themselves in every piece.
        if (format.mime == "audio/flac") format.getByteBuffer("csd-0")?.duplicate()?.let { head -> to.write(ByteArray(head.remaining()).also(head::get)) }
        val buffer = room(format)
        while (true) {
            coroutineContext.ensureActive()
            val size = from.readSampleData(buffer, 0)
            if (size < 0) return
            to.write(buffer.array(), buffer.arrayOffset(), size)
            from.advance()
        }
    }

    @SuppressLint("WrongConstant") // The extractor and the muxer share the flag for key frames.
    private suspend fun mux(from: MediaExtractor, format: MediaFormat, kind: Int, file: File) {
        val muxer = MediaMuxer(file.path, kind)
        try {
            val out = muxer.addTrack(format)
            muxer.start()
            val buffer = room(format)
            val info = MediaCodec.BufferInfo()
            var startUs = -1L
            while (true) {
                coroutineContext.ensureActive()
                val size = from.readSampleData(buffer, 0)
                if (size < 0) break
                if (startUs < 0) startUs = from.sampleTime
                info.set(0, size, (from.sampleTime - startUs).coerceAtLeast(0), from.sampleFlags and MediaCodec.BUFFER_FLAG_KEY_FRAME)
                muxer.writeSampleData(out, buffer, info)
                from.advance()
            }
            muxer.stop()
        } catch (e: IllegalStateException) {
            throw IOException("This sound track could not be saved", e)
        } catch (e: IllegalArgumentException) {
            throw IOException("This sound track could not be saved", e)
        } finally {
            muxer.release()
        }
    }

    private fun publish(context: Context, file: File, name: String, mimeType: String) {
        val resolver = context.contentResolver
        val fresh = Build.VERSION.SDK_INT >= 29
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, name)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
            if (fresh) {
                put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/VX Player")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: throw IOException("Could not create the file")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("Could not create the file")).use { out -> file.inputStream().use { it.copyTo(out) } }
            if (fresh) resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
        } catch (e: IOException) {
            resolver.delete(uri, null, null)
            throw e
        }
    }
}

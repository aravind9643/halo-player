package io.aravind9643.vxplayer.data.local

import android.graphics.BitmapFactory
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object VideoThumbnailCache {
    private const val MAX_CACHE_KB = 40 * 1024 // 40 MB in-memory thumbnail cache

    private val memoryCache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int = bitmap.byteCount / 1024
    }

    /** Songs that turned out to have no cover, so a scrolling list does not look for one again and again. */
    private val withoutArt: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private const val LARGE = "#large"

    /** The large cover if it is loaded, otherwise the small one to begin with. */
    fun getArt(uriString: String): Bitmap? = memoryCache.get(uriString + LARGE) ?: memoryCache.get(uriString)

    /** A song's cover: what Android has for it, or else the picture stored in the file. */
    suspend fun loadArt(context: Context, uriString: String, large: Boolean = true): Bitmap? {
        val key = if (large) uriString + LARGE else uriString
        memoryCache.get(key)?.let { return it }
        if (uriString in withoutArt) return null
        return withContext(Dispatchers.IO) {
            val uri = Uri.parse(uriString)
            if (uri.scheme != "content" && uri.scheme != "file") return@withContext null
            val px = if (large) 900 else 240
            val listed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
                runCatching { context.contentResolver.loadThumbnail(uri, Size(px, px), null) }.getOrNull()
            } else {
                null
            }
            val art = listed ?: runCatching { storedArt(context, uri, px) }.getOrNull()
            if (art != null) memoryCache.put(key, art) else withoutArt += uriString
            art
        }
    }

    private fun storedArt(context: Context, uri: Uri, px: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        try {
            if (uri.scheme == "file") retriever.setDataSource(uri.path) else retriever.setDataSource(context, uri)
            val data = retriever.embeddedPicture ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            var sample = 1
            while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
            return BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun isLocal(uriString: String) = uriString.startsWith("content:") || uriString.startsWith("file:")

    fun getCached(uriString: String): Bitmap? = memoryCache.get(uriString)

    suspend fun loadThumbnail(context: Context, uriString: String): Bitmap? {
        memoryCache.get(uriString)?.let { return it }
        return withContext(Dispatchers.IO) {
            memoryCache.get(uriString)?.let { return@withContext it }
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
            if (uri.scheme != "content" && uri.scheme != "file") return@withContext null
            val bitmap = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
                    context.contentResolver.loadThumbnail(uri, Size(480, 270), null)
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        if (uri.scheme == "file") retriever.setDataSource(uri.path) else retriever.setDataSource(context, uri)
                        val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(
                                2_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 480,
                            )
                        } else {
                            retriever.getFrameAtTime(2_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }
                        frame ?: retriever.frameAtTime
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            }.getOrNull()
            if (bitmap != null) {
                memoryCache.put(uriString, bitmap)
            }
            bitmap
        }
    }

    fun clear() {
        memoryCache.evictAll()
        withoutArt.clear()
    }
}

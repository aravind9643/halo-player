package io.aravind9643.vxplayer.data.remote

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import io.aravind9643.vxplayer.BuildConfig
import io.aravind9643.vxplayer.data.model.VideoItem

data class OnlineSubtitle(
    val fileId: Long,
    val name: String,
    val language: String,
    val downloads: Int,
    val exactMatch: Boolean,
)

/**
 * Small client for the OpenSubtitles REST API, used only when the user starts a search.
 *
 * It needs the user's own API key. The key and session token live in their own preferences file, which is left
 * out of backups; the password is sent once to sign in and never stored.
 */
class OpenSubtitlesClient(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString("api_key", "").orEmpty()
        set(value) = prefs.edit().putString("api_key", value.trim()).apply()

    private var token: String
        get() = prefs.getString("token", "").orEmpty()
        set(value) = prefs.edit().putString("token", value).apply()

    val isSignedIn: Boolean get() = token.isNotBlank()

    fun signOut() {
        token = ""
    }

    suspend fun signIn(username: String, password: String) = withContext(Dispatchers.IO) {
        val body = JSONObject().put("username", username).put("password", password)
        token = request("POST", "/login", body, useToken = false).getString("token")
    }

    suspend fun search(query: String, language: String, video: VideoItem?): List<OnlineSubtitle> =
        withContext(Dispatchers.IO) {
            val params = buildList {
                video?.takeIf { !it.isStream && !it.isPrivate }?.let(::movieHash)?.let { add("moviehash=$it") }
                add("languages=" + encode(language.lowercase().ifBlank { "en" }))
                add("query=" + encode(query.trim().lowercase()))
            }.sorted()
            val data = request("GET", "/subtitles?" + params.joinToString("&"), null).getJSONArray("data")
            (0 until data.length()).mapNotNull { i ->
                val attributes = data.getJSONObject(i).getJSONObject("attributes")
                val file = attributes.optJSONArray("files")?.optJSONObject(0) ?: return@mapNotNull null
                OnlineSubtitle(
                    fileId = file.getLong("file_id"),
                    name = attributes.optString("release").ifBlank { file.optString("file_name", "Subtitle") },
                    language = attributes.optString("language"),
                    downloads = attributes.optInt("download_count"),
                    exactMatch = attributes.optBoolean("moviehash_match"),
                )
            }.sortedWith(compareByDescending<OnlineSubtitle> { it.exactMatch }.thenByDescending { it.downloads })
        }

    /** Downloads into the app's own cache and returns the file. */
    suspend fun download(subtitle: OnlineSubtitle): File = withContext(Dispatchers.IO) {
        val link = request("POST", "/download", JSONObject().put("file_id", subtitle.fileId)).getString("link")
        val url = URL(link)
        if (url.protocol != "https") throw IOException("OpenSubtitles returned an unsafe link")
        val connection = open(url)
        try {
            val bytes = connection.inputStream.use { it.readAtMost(MAX_SUBTITLE_BYTES) }
            File(context.cacheDir, "subtitle-${subtitle.fileId}.srt").apply { writeBytes(bytes) }
        } finally {
            connection.disconnect()
        }
    }

    private fun request(method: String, path: String, body: JSONObject?, useToken: Boolean = true): JSONObject {
        if (apiKey.isBlank()) throw IOException("Add your OpenSubtitles API key in Settings first")
        val connection = open(URL(BASE + path)).apply {
            requestMethod = method
            setRequestProperty("Api-Key", apiKey)
            setRequestProperty("Accept", "application/json")
            if (useToken && token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                if (code == 401 && useToken) token = ""
                throw IOException(
                    when (code) {
                        401 -> "OpenSubtitles did not accept the sign-in"
                        403 -> "OpenSubtitles did not accept the API key"
                        406 -> "Your OpenSubtitles download limit is used up for today"
                        429 -> "Too many requests. Try again in a moment"
                        else -> "OpenSubtitles answered with error $code"
                    },
                )
            }
            return JSONObject(connection.inputStream.use { it.readAtMost(MAX_JSON_BYTES) }.toString(Charsets.UTF_8))
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: URL) = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", USER_AGENT)
    }

    /** OpenSubtitles hash: file size plus the 64-bit sums of its first and last 64 KiB. */
    private fun movieHash(video: VideoItem): String? = runCatching {
        context.contentResolver.openFileDescriptor(Uri.parse(video.uriString), "r")?.use { fd ->
            FileInputStream(fd.fileDescriptor).channel.use(::hashOf)
        }
    }.getOrNull()

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")

    companion object {
        // Stored names keep the working title of the first version, so saved keys and sign-ins carry over.
        const val PREFS_NAME = "halo_opensubtitles"
        private const val BASE = "https://api.opensubtitles.com/api/v1"
        private val USER_AGENT = "VXPlayer v${BuildConfig.VERSION_NAME}"
        private const val CHUNK = 65_536
        private const val MAX_SUBTITLE_BYTES = 8 * 1024 * 1024
        private const val MAX_JSON_BYTES = 4 * 1024 * 1024

        fun hashOf(channel: FileChannel): String? {
            val size = channel.size()
            if (size < CHUNK * 2) return null
            var hash = size
            for (start in longArrayOf(0L, size - CHUNK)) {
                val buffer = ByteBuffer.allocate(CHUNK).order(ByteOrder.LITTLE_ENDIAN)
                while (buffer.hasRemaining()) {
                    if (channel.read(buffer, start + buffer.position()) < 0) return null
                }
                buffer.flip()
                repeat(CHUNK / 8) { hash += buffer.long }
            }
            return "%016x".format(java.util.Locale.ROOT, hash)
        }
    }
}

internal fun java.io.InputStream.readAtMost(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val n = read(buffer)
        if (n < 0) return out.toByteArray()
        if (out.size() + n > limit) throw IOException("The file is too large")
        out.write(buffer, 0, n)
    }
}

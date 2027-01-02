package io.aravind9643.vxplayer.data.local

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import io.aravind9643.vxplayer.data.model.AspectRatioMode
import io.aravind9643.vxplayer.data.model.Bookmark
import io.aravind9643.vxplayer.data.model.VideoRecord

/**
 * Per-video memory (position, watched state, bookmarks, remembered playback choices).
 *
 * Records live in memory and are written to [file] shortly after a change, so saving a position does not
 * re-read and re-parse the whole history.
 */
class HistoryStore(
    private val file: File,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val writeLock = Any()
    private var pendingWrite: Job? = null

    private val _records = MutableStateFlow(readFile())
    val records: StateFlow<Map<String, VideoRecord>> = _records.asStateFlow()

    operator fun get(uri: String): VideoRecord? = _records.value[uri]

    fun update(uri: String, transform: (VideoRecord) -> VideoRecord) {
        _records.update { it + (uri to transform(it[uri] ?: VideoRecord(uri))) }
        scheduleWrite()
    }

    fun updateAll(uris: Collection<String>, transform: (VideoRecord) -> VideoRecord) {
        _records.update { current ->
            current + uris.associateWith { transform(current[it] ?: VideoRecord(it)) }
        }
        scheduleWrite()
    }

    /** Clears a video from the visible history but keeps its bookmarks. */
    fun removeFromHistory(uri: String) {
        _records.update { current ->
            val record = current[uri] ?: return@update current
            if (record.bookmarks.isEmpty()) {
                current - uri
            } else {
                current + (uri to VideoRecord(uri, record.title, record.folder, bookmarks = record.bookmarks))
            }
        }
        scheduleWrite()
    }

    fun clearHistory() {
        _records.update { current ->
            current.values.filter { it.bookmarks.isNotEmpty() }
                .associate { it.uri to VideoRecord(it.uri, it.title, it.folder, bookmarks = it.bookmarks) }
        }
        scheduleWrite()
    }

    fun forget(uris: Collection<String>) {
        _records.update { it - uris.toSet() }
        scheduleWrite()
    }

    fun rename(oldUri: String, newUri: String) {
        _records.update { current ->
            val record = current[oldUri] ?: return@update current
            (current - oldUri) + (newUri to record.copy(uri = newUri))
        }
        scheduleWrite()
    }

    fun replaceAll(records: Map<String, VideoRecord>) {
        _records.value = records
        scheduleWrite()
    }

    fun toJson(): JSONArray = encode(_records.value.values)

    /** Writes any waiting change now. */
    fun flush() {
        pendingWrite?.cancel()
        writeFile()
    }

    private fun scheduleWrite() {
        pendingWrite?.cancel()
        pendingWrite = scope.launch {
            delay(WRITE_DELAY_MS)
            writeFile()
        }
    }

    private fun writeFile() = synchronized(writeLock) {
        runCatching {
            file.parentFile?.mkdirs()
            val temp = File(file.path + ".tmp")
            temp.writeText(encode(_records.value.values).toString())
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
        }
        Unit
    }

    private fun readFile(): Map<String, VideoRecord> = runCatching {
        if (file.exists()) decode(JSONArray(file.readText())) else emptyMap()
    }.getOrDefault(emptyMap())

    companion object {
        private const val WRITE_DELAY_MS = 400L
        private const val MAX_RECORDS = 2_000

        /** A video counts as finished in its last 4 percent. */
        const val WATCHED_FRACTION = 0.96

        fun isFinished(positionMs: Long, durationMs: Long): Boolean =
            durationMs > 0L && positionMs >= (durationMs * WATCHED_FRACTION).toLong()

        fun encode(records: Collection<VideoRecord>): JSONArray {
            val out = JSONArray()
            records.sortedByDescending { it.lastPlayedMs }.take(MAX_RECORDS).forEach { r ->
                out.put(
                    JSONObject().apply {
                        put("uri", r.uri)
                        put("title", r.title)
                        put("folder", r.folder)
                        put("pos", r.positionMs)
                        put("dur", r.durationMs)
                        put("last", r.lastPlayedMs)
                        put("count", r.playCount)
                        put("time", r.watchedMs)
                        put("watched", r.watched)
                        put("stream", r.isStream)
                        r.speed?.let { put("speed", it.toDouble()) }
                        r.aspect?.let { put("aspect", it.name) }
                        r.zoom?.let { put("zoom", it.toDouble()) }
                        r.audioTrack?.let { put("audio", it) }
                        r.subtitleTrack?.let { put("sub", it) }
                        if (r.bookmarks.isNotEmpty()) {
                            put(
                                "marks",
                                JSONArray(r.bookmarks.map { JSONObject().put("at", it.positionMs).put("label", it.label) }),
                            )
                        }
                    },
                )
            }
            return out
        }

        fun decode(array: JSONArray): Map<String, VideoRecord> = buildMap {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val uri = o.optString("uri").ifBlank { null } ?: continue
                val marks = o.optJSONArray("marks")
                put(
                    uri,
                    VideoRecord(
                        uri = uri,
                        title = o.optString("title"),
                        folder = o.optString("folder"),
                        positionMs = o.optLong("pos"),
                        durationMs = o.optLong("dur"),
                        lastPlayedMs = o.optLong("last"),
                        playCount = o.optInt("count"),
                        watchedMs = o.optLong("time"),
                        watched = o.optBoolean("watched"),
                        isStream = o.optBoolean("stream"),
                        speed = if (o.has("speed")) o.getDouble("speed").toFloat() else null,
                        aspect = AspectRatioMode.entries.firstOrNull { it.name == o.optString("aspect") },
                        zoom = if (o.has("zoom")) o.getDouble("zoom").toFloat() else null,
                        audioTrack = if (o.has("audio")) o.getString("audio") else null,
                        subtitleTrack = if (o.has("sub")) o.getString("sub") else null,
                        bookmarks = (0 until (marks?.length() ?: 0)).map {
                            val m = marks!!.getJSONObject(it)
                            Bookmark(m.getLong("at"), m.optString("label"))
                        },
                    ),
                )
            }
        }

        fun daysAgo(timeMs: Long, nowMs: Long = System.currentTimeMillis()): Long {
            val zone = java.util.TimeZone.getDefault()
            fun day(t: Long) = TimeUnit.MILLISECONDS.toDays(t + zone.getOffset(t))
            return day(nowMs) - day(timeMs)
        }
    }
}

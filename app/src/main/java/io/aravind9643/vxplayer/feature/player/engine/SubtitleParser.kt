package io.aravind9643.vxplayer.feature.player.engine

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import io.aravind9643.vxplayer.VxPlayerApplication
import io.aravind9643.vxplayer.data.model.SubtitleCue
import io.aravind9643.vxplayer.data.remote.network.NetworkServers

object SubtitleParser {
    private val SRT_TIMECODE = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})""",
    )
    private val VTT_SHORT_TIMECODE = Regex(
        """(\d{2}):(\d{2})\.(\d{3})\s*-->\s*(\d{2}):(\d{2})\.(\d{3})""",
    )
    private val ASS_TAGS = Regex("""\{[^}]*\}""")
    private val HTML_TAGS = Regex("""<[^>]+>""")

    suspend fun parseFromUri(context: Context, uri: Uri): List<SubtitleCue> = withContext(Dispatchers.IO) {
        val raw = runCatching {
            val stream = if (uri.scheme == NetworkServers.SCHEME) {
                (context.applicationContext as VxPlayerApplication).repository.servers.files(uri)?.open(NetworkServers.pathOf(uri), 0)?.let { remote ->
                    remote.use { it.input.readBytes() }.inputStream()
                }
            } else {
                context.contentResolver.openInputStream(uri)
            }
            stream?.use { input ->
                val bytes = input.readBytes()
                decodeText(bytes)
            }.orEmpty()
        }.getOrDefault("")
        if (raw.isBlank()) emptyList() else parseRawContent(raw)
    }

    fun parseRawContent(rawText: String): List<SubtitleCue> {
        val normalized = rawText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
        if (normalized.isEmpty()) return emptyList()
        return if (normalized.contains("[Script Info]", ignoreCase = true) ||
            normalized.contains("[Events]", ignoreCase = true)
        ) {
            parseAssOrSsa(normalized)
        } else {
            parseSrtOrVtt(normalized)
        }.sortedBy { it.startMs }
    }

    fun findActiveCue(cues: List<SubtitleCue>, positionMs: Long, delayMs: Long): String {
        if (cues.isEmpty()) return ""
        val target = positionMs - delayMs
        var low = 0
        var high = cues.lastIndex
        var candidate = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (cues[mid].startMs <= target) {
                candidate = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (candidate < 0) return ""
        val matches = mutableListOf<String>()
        var idx = candidate
        while (idx >= 0 && candidate - idx < 8) {
            val cue = cues[idx]
            if (target in cue.startMs..cue.endMs) {
                matches.add(0, cue.text)
            }
            idx--
        }
        return matches.joinToString("\n")
    }

    /** The start to jump to from [positionMs]. Going back first returns to the start of a line that has been running for a second. */
    fun lineStart(starts: List<Long>, positionMs: Long, next: Boolean): Long? =
        if (next) starts.firstOrNull { it > positionMs + 50 } else starts.lastOrNull { it < positionMs - 1_000 }?.coerceAtLeast(0L)

    private fun parseSrtOrVtt(text: String): List<SubtitleCue> {
        val blocks = text.split(Regex("""\n{2,}"""))
        val cues = mutableListOf<SubtitleCue>()
        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            if (lines.first().startsWith("WEBVTT") || lines.first().startsWith("NOTE")) continue

            val timeIdx = lines.indexOfFirst {
                SRT_TIMECODE.containsMatchIn(it) || VTT_SHORT_TIMECODE.containsMatchIn(it)
            }
            if (timeIdx < 0) continue

            val timeLine = lines[timeIdx]
            val fullMatch = SRT_TIMECODE.find(timeLine)
            val (startMs, endMs) = if (fullMatch != null) {
                val g = fullMatch.groupValues
                toMillis(g[1], g[2], g[3], g[4]) to toMillis(g[5], g[6], g[7], g[8])
            } else {
                val shortMatch = VTT_SHORT_TIMECODE.find(timeLine) ?: continue
                val g = shortMatch.groupValues
                toMillis("0", g[1], g[2], g[3]) to toMillis("0", g[4], g[5], g[6])
            }

            if (endMs <= startMs) continue
            val content = cleanText(lines.drop(timeIdx + 1).joinToString("\n"))
            if (content.isNotBlank()) {
                cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = content))
            }
        }
        return cues
    }

    private fun parseAssOrSsa(text: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        var inEvents = false
        var startCol = 1
        var endCol = 2
        var textCol = 9
        var formatCount = 10

        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.equals("[Events]", ignoreCase = true)) {
                inEvents = true
                continue
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                inEvents = false
                continue
            }
            if (!inEvents) continue

            if (line.startsWith("Format:", ignoreCase = true)) {
                val cols = line.substringAfter(':').split(',').map { it.trim().lowercase() }
                formatCount = cols.size
                startCol = cols.indexOf("start").takeIf { it >= 0 } ?: 1
                endCol = cols.indexOf("end").takeIf { it >= 0 } ?: 2
                textCol = cols.indexOf("text").takeIf { it >= 0 } ?: (cols.size - 1)
            } else if (line.startsWith("Dialogue:", ignoreCase = true)) {
                val parts = line.substringAfter(':').split(',', limit = formatCount)
                if (parts.size <= maxOf(startCol, endCol, textCol)) continue
                val startMs = parseAssTimestamp(parts[startCol].trim())
                val endMs = parseAssTimestamp(parts[endCol].trim())
                if (endMs <= startMs) continue
                val cleaned = cleanText(
                    parts[textCol]
                        .replace(ASS_TAGS, "")
                        .replace("\\N", "\n")
                        .replace("\\n", "\n")
                        .replace("\\h", " "),
                )
                if (cleaned.isNotBlank()) {
                    cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = cleaned))
                }
            }
        }
        return cues
    }

    private fun parseAssTimestamp(ts: String): Long {
        val parts = ts.split(':')
        if (parts.size != 3) return 0L
        val h = parts[0].toLongOrNull() ?: 0L
        val m = parts[1].toLongOrNull() ?: 0L
        val secParts = parts[2].split('.')
        val s = secParts[0].toLongOrNull() ?: 0L
        val cs = secParts.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLongOrNull() ?: 0L
        return ((h * 3600L + m * 60L + s) * 1000L) + (cs * 10L)
    }

    private fun toMillis(h: String, m: String, s: String, ms: String): Long {
        val hours = h.toLongOrNull() ?: 0L
        val mins = m.toLongOrNull() ?: 0L
        val secs = s.toLongOrNull() ?: 0L
        val millis = ms.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return ((hours * 3600L + mins * 60L + secs) * 1000L) + millis
    }

    private fun cleanText(raw: String): String {
        return raw.replace(HTML_TAGS, "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .lines()
            .joinToString("\n") { it.trim() }
            .trim()
    }

    /** Byte-order mark first, then strict UTF-8, then the Windows code page most old subtitle files use. */
    fun decodeText(bytes: ByteArray): String {
        fun startsWith(vararg mark: Int) = bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
        return when {
            startsWith(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            startsWith(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            startsWith(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> try {
                Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
            } catch (_: CharacterCodingException) {
                String(bytes, Charset.forName("windows-1252"))
            }
        }
    }
}

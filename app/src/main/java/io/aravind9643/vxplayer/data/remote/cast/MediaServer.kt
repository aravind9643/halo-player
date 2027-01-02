package io.aravind9643.vxplayer.data.remote.cast

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import java.io.BufferedOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Hands single files to a TV in the same network. Only what [share] was given can be asked for, and only under an
 * address nobody can guess. It runs for as long as something plays on the TV.
 */
@OptIn(UnstableApi::class)
internal class MediaServer(private val sources: DataSource.Factory) : AutoCloseable {
    private class Shared(val type: String, val uri: Uri?, val text: ByteArray?)

    private val socket = ServerSocket(0)
    private val shared = ConcurrentHashMap<String, Shared>()
    private val open = ConcurrentHashMap.newKeySet<Socket>()
    private val workers = Executors.newCachedThreadPool { Thread(it, "tv-server").apply { isDaemon = true } }
    val port: Int get() = socket.localPort

    init {
        workers.execute {
            while (!socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: IOException) {
                    break
                }
                runCatching { workers.execute { serve(client) } }.onFailure { client.close() }
            }
        }
    }

    /** Returns the path to the file. The [extension] is only there because some TVs look at nothing else. */
    fun share(uri: Uri, type: String, extension: String) = add(Shared(type, uri, null), extension)
    fun share(text: ByteArray, type: String, extension: String) = add(Shared(type, null, text), extension)

    private fun add(item: Shared, extension: String): String {
        val name = ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        val path = "/$name" + if (extension.isEmpty()) "" else ".$extension"
        shared[path] = item
        return path
    }

    override fun close() {
        socket.close()
        open.forEach { runCatching { it.close() } }
        workers.shutdownNow()
    }

    private fun serve(client: Socket) {
        open += client
        try {
            client.use {
                it.soTimeout = 15_000
                val input = it.getInputStream().buffered()
                val output = BufferedOutputStream(it.getOutputStream(), 1 shl 16)
                // TVs ask for many small parts, so the line stays open between them.
                while (answer(input, output)) output.flush()
                output.flush()
            }
        } catch (_: IOException) {
            // The TV hung up, which is how it says that it has enough.
        } finally {
            open -= client
        }
    }

    /** Returns whether the TV may ask again on the same line. */
    private fun answer(input: InputStream, output: BufferedOutputStream): Boolean {
        val request = try {
            line(input) ?: return false
        } catch (_: SocketTimeoutException) {
            return false
        }
        val headers = HashMap<String, String>()
        while (true) {
            val next = line(input) ?: return false
            if (next.isEmpty()) break
            headers[next.substringBefore(':').trim().lowercase()] = next.substringAfter(':').trim()
        }
        val (method, path) = request.split(' ').let { it[0] to it.getOrElse(1) { "" }.substringBefore('?') }
        val item = shared[path]
        fun head(status: String, vararg more: String) {
            output.write(("HTTP/1.1 $status\r\n" + more.joinToString("") { "$it\r\n" } + "\r\n").toByteArray())
        }
        if (method != "GET" && method != "HEAD") {
            head("405 Method Not Allowed", "Content-Length: 0", "Connection: close")
            return false
        }
        if (item == null) {
            head("404 Not Found", "Content-Length: 0")
            return true
        }
        val about = arrayOf(
            "Content-Type: ${item.type}", "Accept-Ranges: bytes", "transferMode.dlna.org: Streaming", "contentFeatures.dlna.org: $FEATURES",
        )
        if (item.text != null) {
            head("200 OK", *about, "Content-Length: ${item.text.size}")
            if (method == "GET") output.write(item.text)
            return true
        }
        val asked = parseRange(headers["range"])
        val source = sources.createDataSource()
        try {
            val left = try {
                source.open(DataSpec.Builder().setUri(item.uri!!).setPosition(asked?.first ?: 0L).build())
            } catch (e: IOException) {
                head(if (DataSourceException.isCausedByPositionOutOfRange(e)) "416 Range Not Satisfiable" else "404 Not Found", "Content-Length: 0")
                return true
            }
            val from = asked?.first ?: 0L
            if (left == C.LENGTH_UNSET.toLong()) {
                head("200 OK", *about, "Connection: close")
                if (method == "GET") copy(source, output, Long.MAX_VALUE)
                return false
            }
            val total = from + left
            if (asked != null && left == 0L) {
                head("416 Range Not Satisfiable", "Content-Range: bytes */$total", "Content-Length: 0")
                return true
            }
            val last = minOf(asked?.second ?: Long.MAX_VALUE, total - 1)
            val size = last - from + 1
            if (asked == null) head("200 OK", *about, "Content-Length: $size")
            else head("206 Partial Content", *about, "Content-Range: bytes $from-$last/$total", "Content-Length: $size")
            if (method == "GET") copy(source, output, size)
            return true
        } finally {
            source.close()
        }
    }

    private fun copy(source: DataSource, output: BufferedOutputStream, size: Long) {
        val buffer = ByteArray(1 shl 16)
        var left = size
        while (left > 0) {
            val got = source.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
            if (got == C.RESULT_END_OF_INPUT) break
            output.write(buffer, 0, got)
            left -= got
        }
        // Less than was promised: the only honest answer is to hang up.
        if (left > 0 && size != Long.MAX_VALUE) throw IOException("The file ended early")
    }

    companion object {
        /** DLNA's way of saying that the video can be searched by bytes. */
        const val FEATURES = "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"

        /** First and last byte; the last is null when everything to the end is wanted. */
        internal fun parseRange(header: String?): Pair<Long, Long?>? {
            val match = Regex("""bytes=(\d+)-(\d*)""").matchEntire(header?.replace(" ", "") ?: return null) ?: return null
            val first = match.groupValues[1].toLongOrNull() ?: return null
            val last = match.groupValues[2].toLongOrNull()
            return if (last != null && last < first) null else first to last
        }

        private fun line(input: InputStream): String? {
            val text = StringBuilder()
            while (true) {
                val c = input.read()
                if (c < 0) return null
                if (c == '\n'.code) return text.toString().trimEnd('\r')
                if (text.length > 8_192) throw IOException("Too long")
                text.append(c.toChar())
            }
        }
    }
}

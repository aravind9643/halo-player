package io.aravind9643.vxplayer.data.remote.network

import android.util.Xml
import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbAuthException
import jcifs.smb.SmbException
import jcifs.smb.SmbFile
import jcifs.smb.SmbRandomAccessFile
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import org.apache.commons.net.util.TrustManagerUtils
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Properties
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/** Files on another machine. Every call waits for the network, so none belongs on the main thread. */
interface RemoteFiles {
    fun list(path: String): List<NetworkEntry>

    /** Reads on from [position]. */
    fun open(path: String, position: Long): RemoteStream
}

/** [length] is that of the whole file, or -1 when the server does not say. */
class RemoteStream(val input: InputStream, val length: Long, private val onClose: () -> Unit) : AutoCloseable {
    override fun close() = onClose()
}

internal fun remoteFiles(server: NetworkServer): RemoteFiles = when (server.kind) {
    ServerKind.SMB -> SmbFiles(server)
    ServerKind.FTP -> FtpFiles(server)
    ServerKind.WEBDAV -> WebDavFiles(server)
}

/** What went wrong, in words that say what to do about it. */
fun explainNetworkError(e: Throwable): String {
    val chain = generateSequence(e) { it.cause }.take(8).toList()
    return when {
        chain.any { it is SmbAuthException || it is LoginFailedException } -> "The user name or password is not right"
        chain.any { it is UnknownHostException } -> "There is no computer with this address"
        chain.any { it is SSLException } -> "The secure connection failed. The server's certificate may not be trusted"
        chain.any { it is ConnectException || it is SocketTimeoutException || it is java.net.NoRouteToHostException } -> "The computer does not answer. Is it on, and on the same network?"
        else -> e.message?.takeIf { e is IOException && it.length < 160 } ?: "The folder could not be opened"
    }
}

class LoginFailedException : IOException("The user name or password is not right")

// region SMB

private class SmbFiles(private val server: NetworkServer) : RemoteFiles {
    private val context: CIFSContext by lazy {
        val base = BaseContext(
            PropertyConfiguration(
                Properties().apply {
                    // The first version of SMB has holes that were never closed.
                    setProperty("jcifs.smb.client.minVersion", "SMB202")
                    setProperty("jcifs.smb.client.maxVersion", "SMB311")
                    setProperty("jcifs.smb.client.connTimeout", "8000")
                    setProperty("jcifs.smb.client.responseTimeout", "15000")
                    setProperty("jcifs.smb.client.soTimeout", "20000")
                    setProperty("jcifs.smb.client.dfs.disabled", "true")
                    setProperty("jcifs.resolveOrder", "DNS")
                    if (server.user.isBlank()) setProperty("jcifs.smb.client.ipcSigningEnforced", "false")
                },
            ),
        )
        if (server.user.isBlank()) {
            base.withGuestCrendentials()
        } else {
            val name = server.user.replace('/', '\\')
            base.withCredentials(NtlmPasswordAuthenticator(name.substringBefore('\\', ""), name.substringAfter('\\'), server.password))
        }
    }

    private fun file(path: String, folder: Boolean) =
        SmbFile("smb://${server.host}:${server.realPort}/" + path.trim('/') + if (folder && path.isNotBlank()) "/" else "", context)

    override fun list(path: String): List<NetworkEntry> = plain {
        file(path, folder = true).use { folder ->
            folder.listFiles().mapNotNull { f ->
                f.use {
                    val name = it.name.trimEnd('/')
                    if (name.endsWith("$") || name.startsWith(".")) return@use null
                    if (path.isBlank() && it.type != SmbFile.TYPE_SHARE) return@use null
                    val isFolder = path.isBlank() || it.isDirectory
                    NetworkEntry(name, join(path, name), isFolder, if (isFolder) 0 else it.length(), if (isFolder) 0 else it.lastModified() / 1000)
                }
            }
        }
    }

    override fun open(path: String, position: Long): RemoteStream = plain {
        val file = file(path, folder = false)
        val access = SmbRandomAccessFile(file, "r")
        val length = access.length()
        if (position <= length) access.seek(position)
        RemoteStream(
            object : InputStream() {
                override fun read(): Int = access.read()
                override fun read(b: ByteArray, off: Int, len: Int): Int = if (position > length) -1 else access.read(b, off, len)
            }, length,
        ) {
            runCatching { access.close() }
            file.close()
        }
    }

    /** jcifs hides a lost connection inside its own errors. */
    private inline fun <T> plain(block: () -> T): T = try {
        block()
    } catch (e: SmbAuthException) {
        throw e
    } catch (e: SmbException) {
        throw IOException(if (e.cause == null) "The server said: ${e.message}" else "The connection to the server failed", e.cause ?: e)
    }
}

// endregion
// region FTP

private class FtpFiles(private val server: NetworkServer) : RemoteFiles {
    private fun connect(): FTPClient {
        val client = if (server.secure) {
            FTPSClient().apply {
                // Without this any certificate at all would do.
                trustManager = TrustManagerUtils.getDefaultTrustManager(null)
                isEndpointCheckingEnabled = true
            }
        } else {
            FTPClient()
        }
        client.controlEncoding = "UTF-8"
        client.connectTimeout = 8_000
        client.defaultTimeout = 15_000
        client.setDataTimeout(Duration.ofSeconds(20))
        try {
            client.connect(server.host, server.realPort)
            if (!FTPReply.isPositiveCompletion(client.replyCode)) throw IOException("The server refused the connection")
            if (!client.login(server.user.ifBlank { "anonymous" }, server.password.ifEmpty { "guest" })) throw LoginFailedException()
            if (client is FTPSClient) {
                client.execPBSZ(0)
                client.execPROT("P")
            }
            client.enterLocalPassiveMode()
            client.setFileType(FTP.BINARY_FILE_TYPE)
            return client
        } catch (e: IOException) {
            runCatching { client.disconnect() }
            throw e
        }
    }

    override fun list(path: String): List<NetworkEntry> {
        val client = connect()
        try {
            val files = client.listFiles("/" + path.trim('/'))
            if (!FTPReply.isPositiveCompletion(client.replyCode)) throw IOException("The server did not list this folder")
            return files.filterNotNull().filter { !it.name.isNullOrEmpty() && !it.name.startsWith(".") }.map {
                NetworkEntry(it.name, join(path, it.name), it.isDirectory, it.size.coerceAtLeast(0), (it.timestampInstant?.epochSecond ?: 0L))
            }
        } finally {
            runCatching { client.disconnect() }
        }
    }

    override fun open(path: String, position: Long): RemoteStream {
        val client = connect()
        try {
            val full = "/" + path.trim('/')
            val length = client.getSize(full)?.trim()?.toLongOrNull() ?: client.listFiles(full).firstOrNull()?.size ?: -1L
            client.restartOffset = position
            val input = client.retrieveFileStream(full) ?: throw IOException("The server did not open the file: ${client.replyString?.trim()}")
            // Saying goodbye would wait for the rest of the file.
            return RemoteStream(input, length) {
                runCatching { client.disconnect() }
                runCatching { input.close() }
            }
        } catch (e: IOException) {
            runCatching { client.disconnect() }
            throw e
        }
    }
}

// endregion
// region WebDAV

/** Paths are plain text here, and only encoded for a request. */
internal class WebDavFiles(private val server: NetworkServer) : RemoteFiles {
    private val base: HttpUrl = "${if (server.secure) "https" else "http"}://${server.host}:${server.realPort}/".toHttpUrl()

    /** Sent with every request, and only ever to this server. */
    val headers: Map<String, String> =
        if (server.user.isBlank()) emptyMap() else mapOf("Authorization" to Credentials.basic(server.user, server.password, Charsets.UTF_8))

    fun urlOf(path: String): HttpUrl = base.newBuilder().addPathSegments(path.trim('/')).build()

    override fun list(path: String): List<NetworkEntry> {
        val url = urlOf(path).let { if (it.encodedPath.endsWith("/")) it else it.newBuilder().addPathSegment("").build() }
        val request = request(url).header("Depth", "1").method("PROPFIND", ASK.toRequestBody("application/xml; charset=utf-8".toMediaType())).build()
        http.newCall(request).execute().use { answer ->
            if (answer.code == 401 || answer.code == 403) throw LoginFailedException()
            if (answer.code != 207) throw IOException(if (answer.code == 404) "This folder is not there" else "The server does not offer WebDAV here (${answer.code})")
            return parseListing(answer.body!!.byteStream(), url)
        }
    }

    override fun open(path: String, position: Long): RemoteStream {
        val answer = http.newCall(request(urlOf(path)).apply { if (position > 0) header("Range", "bytes=$position-") }.build()).execute()
        if (!answer.isSuccessful || (position > 0 && answer.code != 206)) {
            answer.close()
            throw if (answer.code == 401) LoginFailedException() else IOException("The server did not open the file (${answer.code})")
        }
        val rest = answer.body!!.contentLength()
        return RemoteStream(answer.body!!.byteStream(), if (rest < 0) -1 else position + rest) { answer.close() }
    }

    private fun request(url: HttpUrl) = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }

    companion object {
        private const val ASK = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"""
        private val http by lazy {
            OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).followSslRedirects(false).build()
        }

        fun parseListing(xml: InputStream, folder: HttpUrl): List<NetworkEntry> {
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                setInput(xml, null)
            }
            val found = mutableListOf<NetworkEntry>()
            var href = ""
            var isFolder = false
            var size = 0L
            var modified = 0L
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                val name = parser.name
                if (parser.eventType == XmlPullParser.START_TAG) when (name) {
                    "response" -> {
                        href = ""
                        isFolder = false
                        size = 0
                        modified = 0
                    }
                    "href" -> if (href.isEmpty()) href = parser.nextText().trim()
                    "collection" -> isFolder = true
                    "getcontentlength" -> size = parser.nextText().trim().toLongOrNull() ?: size
                    "getlastmodified" -> modified = runCatching { ZonedDateTime.parse(parser.nextText().trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toEpochSecond() }.getOrDefault(0L)
                } else if (parser.eventType == XmlPullParser.END_TAG && name == "response") {
                    val path = folder.resolve(href)?.pathSegments?.joinToString("/")?.trim('/') ?: continue
                    // The folder itself is part of its own listing.
                    if (path == folder.pathSegments.joinToString("/").trim('/')) continue
                    val shown = path.substringAfterLast('/')
                    if (!shown.startsWith(".")) found += NetworkEntry(shown, path, isFolder, size, modified)
                }
            }
            return found
        }
    }
}

// endregion

private fun join(path: String, name: String) = if (path.isBlank()) name else "${path.trim('/')}/$name"

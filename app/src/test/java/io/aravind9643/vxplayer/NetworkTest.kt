package io.aravind9643.vxplayer

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.BufferedReader
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import io.aravind9643.vxplayer.data.model.SubtitleCue
import io.aravind9643.vxplayer.data.model.VideoItem
import io.aravind9643.vxplayer.data.remote.cast.Dlna
import io.aravind9643.vxplayer.data.remote.cast.MediaServer
import io.aravind9643.vxplayer.data.remote.cast.TvCaster
import io.aravind9643.vxplayer.data.remote.network.LoginFailedException
import io.aravind9643.vxplayer.data.remote.network.NetworkEntry
import io.aravind9643.vxplayer.data.remote.network.NetworkServer
import io.aravind9643.vxplayer.data.remote.network.NetworkServers
import io.aravind9643.vxplayer.data.remote.network.ServerKind
import io.aravind9643.vxplayer.data.remote.network.explainNetworkError
import io.aravind9643.vxplayer.data.remote.network.remoteFiles
import io.aravind9643.vxplayer.feature.player.engine.SubtitleParser

/** Talks to small servers in this process. Only SMB needs a real one, which the build on GitHub sets up. */
@RunWith(RobolectricTestRunner::class)
class NetworkTest {
    private val app = ApplicationProvider.getApplicationContext<VxPlayerApplication>()
    private val film = ByteArray(300_000) { (it * 31 + it / 256).toByte() }
    private val sockets = CopyOnWriteArrayList<AutoCloseable>()

    @After
    fun closeAll() = sockets.forEach { it.close() }

    private fun listen(serve: (Socket) -> Unit): Int {
        val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also { sockets += it }
        thread(isDaemon = true) { while (true) { val s = try { server.accept() } catch (_: Exception) { break }; thread(isDaemon = true) { runCatching { s.use(serve) } } } }
        return server.localPort
    }

    private class Asked(val method: String, val path: String, val headers: Map<String, String>, val body: String)
    private class Answer(val code: Int, val body: ByteArray = ByteArray(0), val headers: Map<String, String> = emptyMap())

    private fun web(answer: (Asked) -> Answer) = listen { s ->
        val reader: BufferedReader = s.getInputStream().bufferedReader(Charsets.UTF_8)
        val (method, path) = reader.readLine().split(' ')
        val headers = generateSequence { reader.readLine().takeIf { !it.isNullOrEmpty() } }.associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
        val body = CharArray(headers["content-length"]?.toInt() ?: 0).also { var at = 0; while (at < it.size) at += reader.read(it, at, it.size - at) }.concatToString()
        val a = answer(Asked(method, path, headers, body))
        s.getOutputStream().apply {
            write(("HTTP/1.1 ${a.code} X\r\nContent-Length: ${a.body.size}\r\nConnection: close\r\n" + a.headers.map { "${it.key}: ${it.value}\r\n" }.joinToString("") + "\r\n").toByteArray())
            write(a.body)
            flush()
        }
    }

    /** Opens the film in the way the player does, from [from] on, and checks every byte. */
    private fun readThroughPlayer(uri: Uri, from: Long, length: Long = C.LENGTH_UNSET.toLong()) {
        val source = app.player.dataSources.createDataSource()
        val told = source.open(DataSpec.Builder().setUri(uri).setPosition(from).setLength(length).build())
        val want = if (length < 0) film.size - from else length
        assertEquals(want, told)
        val got = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(7_000)
        while (true) {
            val n = source.read(buffer, 0, buffer.size)
            if (n == C.RESULT_END_OF_INPUT) break
            got.write(buffer, 0, n)
        }
        assertEquals(uri, source.uri)
        source.close()
        assertArrayEquals(film.copyOfRange(from.toInt(), (from + want).toInt()), got.toByteArray())
    }

    private fun checkServer(server: NetworkServer) {
        app.repository.servers.save(server)
        val files = app.repository.servers.files(server)
        val top = files.list(server.path)
        val folder = top.single { it.isFolder }
        assertEquals("Summer & sun", folder.name)
        val inside = files.list(folder.path)
        val movie = inside.single { it.name == "Ünser film #1.mkv" }
        assertEquals(film.size.toLong(), movie.sizeBytes)
        val uri = NetworkServers.uriFor(server, movie)
        assertEquals(movie.path, NetworkServers.pathOf(Uri.parse(uri.toString())))
        readThroughPlayer(uri, 0)
        readThroughPlayer(uri, 123_456)
        readThroughPlayer(uri, 1_000, 5_000)
        // The subtitle beside it is found and read.
        val item = VideoItem(1, "x", movie.name, uri.toString(), "::network", "x", 0, 0, 0, 0, "video/*", 0, 0)
        runBlocking {
            val beside = app.repository.sidecarsOf(app, item)
            assertEquals(listOf("Ünser film #1.srt"), beside.map { it.lastPathSegment })
            assertEquals("Hallo", SubtitleParser.parseFromUri(app, beside[0]).single().text)
        }
    }

    private val srt = "1\n00:00:01,000 --> 00:00:02,000\nHallo\n".toByteArray()

    @Test
    fun webDav_listsAndPlays() {
        val login = "Basic " + Base64.getEncoder().encodeToString("me:pässword".toByteArray())
        fun entry(path: String, folder: Boolean, size: Int = 0) =
            "<D:response><D:href>$path</D:href><D:propstat><D:prop><D:resourcetype>${if (folder) "<D:collection/>" else ""}</D:resourcetype>" +
                (if (folder) "" else "<D:getcontentlength>$size</D:getcontentlength>") + "<D:getlastmodified>Fri, 01 Jan 2027 10:00:00 GMT</D:getlastmodified></D:prop></D:propstat></D:response>"
        fun listing(vararg e: String) = Answer(207, ("<?xml version=\"1.0\"?><D:multistatus xmlns:D=\"DAV:\">" + e.joinToString("") + "</D:multistatus>").toByteArray())
        val name = "%C3%9Cnser%20film%20%231"
        val port = web { q ->
            when {
                q.headers["authorization"] != login -> Answer(401)
                q.method == "PROPFIND" && q.path == "/dav/" -> listing(entry("/dav/", true), entry("/dav/Summer%20&amp;%20sun/", true), entry("/dav/.hidden", false))
                q.method == "PROPFIND" && q.path.replace("%26", "&") == "/dav/Summer%20&%20sun/" ->
                    listing(entry("/dav/Summer%20%26%20sun/", true), entry("/dav/Summer%20%26%20sun/$name.mkv", false, film.size), entry("/dav/Summer%20%26%20sun/$name.srt", false, srt.size))
                q.method == "GET" -> {
                    val data = if (q.path.endsWith("srt")) srt else film
                    val range = q.headers["range"]?.let { MediaServer.parseRange(it) }
                    if (range == null) Answer(200, data) else {
                        val last = minOf(range.second ?: Long.MAX_VALUE, data.size - 1L)
                        Answer(206, data.copyOfRange(range.first.toInt(), last.toInt() + 1), mapOf("Content-Range" to "bytes ${range.first}-$last/${data.size}"))
                    }
                }
                else -> Answer(404)
            }
        }
        val server = NetworkServer(kind = ServerKind.WEBDAV, host = "127.0.0.1", port = port, path = "dav", user = "me", password = "pässword")
        checkServer(server)
        val wrong = runCatching { remoteFiles(server.copy(password = "no")).list("dav") }.exceptionOrNull()!!
        assertTrue(wrong is LoginFailedException)
        assertEquals("The user name or password is not right", explainNetworkError(wrong))
    }

    @Test
    fun ftp_listsAndPlays() {
        val port = listen { s ->
            val input = s.getInputStream().bufferedReader()
            val output = s.getOutputStream()
            fun say(text: String) = output.write("$text\r\n".toByteArray()).also { output.flush() }
            var passive: ServerSocket? = null
            var start = 0
            say("220 hi")
            while (true) {
                val line = input.readLine() ?: break
                val rest = line.substringAfter(' ', "")
                when (line.substringBefore(' ').uppercase()) {
                    "USER" -> say("331 password")
                    "PASS" -> say(if (rest == "secret") "230 in" else "530 no")
                    "SYST" -> say("215 UNIX Type: L8")
                    "TYPE" -> say("200 ok")
                    "PASV" -> {
                        passive = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).also { sockets += it }
                        say("227 ok (127,0,0,1,${passive.localPort / 256},${passive.localPort % 256})")
                    }
                    "REST" -> say("350 ok").also { start = rest.toInt() }
                    "SIZE" -> say("213 ${film.size}")
                    "LIST", "RETR" -> {
                        say("150 here")
                        val isFilm = line.startsWith("RETR")
                        val data = when {
                            isFilm -> (if (rest.endsWith("srt")) srt else film).let { it.copyOfRange(start, it.size) }
                            rest.endsWith("sun") -> "-rw-r--r-- 1 a b ${film.size} Jan 01 10:00 Ünser film #1.mkv\r\n-rw-r--r-- 1 a b ${srt.size} Jan 01 10:00 Ünser film #1.srt\r\n".toByteArray()
                            else -> "drwxr-xr-x 2 a b 4096 Jan 01 10:00 Summer & sun\r\n".toByteArray()
                        }
                        start = 0
                        runCatching { passive!!.accept().use { it.getOutputStream().write(data) } }
                        say("226 done")
                    }
                    else -> say("502 no")
                }
            }
        }
        val server = NetworkServer(kind = ServerKind.FTP, host = "127.0.0.1", port = port, user = "me", password = "secret")
        checkServer(server)
        assertTrue(runCatching { remoteFiles(server.copy(password = "no")).list("") }.exceptionOrNull() is LoginFailedException)
        assertEquals("The computer does not answer. Is it on, and on the same network?", explainNetworkError(java.io.IOException(java.net.ConnectException())))
    }

    /** VX_SMB_TEST is host:port of a Samba with user vx, password secret and the share films. */
    @Test
    fun smb_listsAndPlays() {
        val address = System.getenv("VX_SMB_TEST")
        assumeTrue("needs a Samba server", address != null)
        val folder = File(System.getenv("VX_SMB_FOLDER")!!, "Summer & sun").apply { mkdirs() }
        File(folder, "Ünser film #1.mkv").writeBytes(film)
        File(folder, "Ünser film #1.srt").writeBytes(srt)
        val server = NetworkServer(kind = ServerKind.SMB, host = address!!.substringBefore(':'), port = address.substringAfter(':').toInt(), path = "films", user = "vx", password = "secret")
        assertTrue("the share is listed", remoteFiles(server).list("").any { it.name == "films" && it.isFolder })
        checkServer(server)
        val wrong = runCatching { remoteFiles(server.copy(password = "no")).list("films") }.exceptionOrNull()!!
        assertEquals("The user name or password is not right", explainNetworkError(wrong))
    }

    @Test
    fun address_isTakenApart() {
        val plain = NetworkServer()
        fun check(text: String, kind: ServerKind, host: String, path: String, port: Int = 0, secure: Boolean = false) {
            val s = NetworkServer.parseAddress(text, plain)
            assertEquals(text, listOf(kind, host, path, port, secure), listOf(s.kind, s.host, s.path, s.port, s.secure))
        }
        check("192.168.1.20", ServerKind.SMB, "192.168.1.20", "")
        check("\\\\nas\\films\\new", ServerKind.SMB, "nas", "films/new")
        check("smb://nas/films/", ServerKind.SMB, "nas", "films")
        check("https://cloud.example:8443/remote.php/dav", ServerKind.WEBDAV, "cloud.example", "remote.php/dav", 8443, true)
        check("http://nas/My%20films", ServerKind.WEBDAV, "nas", "My films")
        check("ftp://10.0.0.5:2121", ServerKind.FTP, "10.0.0.5", "", 2121)
        check("[fe80::1]", ServerKind.SMB, "[fe80::1]", "")
    }

    /** Robolectric has no key store, which is also what a phone with a broken one looks like. */
    @Test
    fun password_isNeverStoredInTheOpen() {
        val server = NetworkServer(host = "nas", user = "me", password = "hunter-two", name = "NAS")
        app.repository.servers.save(server)
        val stored = app.getSharedPreferences("halo_network", 0).getString("servers", "")!!
        assertTrue("nas" in stored)
        assertFalse("hunter-two" in stored)
        assertFalse("hunter-two" in server.toString())
        assertEquals("NAS", NetworkServers(app).all.value.single { it.id == server.id }.title)
        assertFalse("nas" in NetworkServers.uriFor(server, io.aravind9643.vxplayer.data.remote.network.NetworkEntry("a.mkv", "x/a.mkv", false)).toString())
    }

    @Test
    fun removedServer_givesAClearError() {
        val error = runCatching { app.player.dataSources.createDataSource().open(DataSpec(Uri.parse("halonet://gone/a.mkv"))) }.exceptionOrNull()
        assertTrue("$error", error is DataSourceException && error.message == "This server was removed")
    }

    // region TV

    @Test
    fun tvServer_handsOutParts_andNothingElse() {
        val file = File(app.cacheDir, "film.mkv").apply { writeBytes(film) }
        val server = MediaServer(app.player.dataSources).also { sockets += it }
        val path = server.share(Uri.fromFile(file), "video/x-matroska", "mkv")
        fun ask(where: String, range: String? = null, how: String = "GET") = (URL("http://127.0.0.1:${server.port}$where").openConnection() as HttpURLConnection).apply {
            requestMethod = how
            range?.let { setRequestProperty("Range", it) }
        }
        val whole = ask(path)
        assertEquals(200, whole.responseCode)
        assertEquals("video/x-matroska", whole.contentType)
        assertArrayEquals(film, whole.inputStream.readBytes())
        val middle = ask(path, "bytes=1000-1999")
        assertEquals(206, middle.responseCode)
        assertEquals("bytes 1000-1999/${film.size}", middle.getHeaderField("Content-Range"))
        assertArrayEquals(film.copyOfRange(1000, 2000), middle.inputStream.readBytes())
        assertArrayEquals(film.copyOfRange(299_000, 300_000), ask(path, "bytes=299000-").inputStream.readBytes())
        assertEquals(416, ask(path, "bytes=300000-").responseCode)
        assertEquals(416, ask(path, "bytes=999999-").responseCode)
        val head = ask(path, how = "HEAD")
        assertEquals("${film.size}", head.getHeaderField("Content-Length"))
        assertEquals(404, ask("/").responseCode)
        assertEquals(404, ask("/../film.mkv").responseCode)
        assertEquals(405, ask(path, how = "DELETE").responseCode)
        server.close()
        assertTrue(runCatching { ask(path).responseCode }.isFailure)
    }

    private fun description(transport: String) = """<?xml version="1.0"?><root xmlns="urn:schemas-upnp-org:device-1-0"><device><friendlyName>Living &amp; room</friendlyName><UDN>uuid:1</UDN><serviceList>
        <service><serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType><controlURL>volume</controlURL></service>
        <service><serviceType>urn:schemas-upnp-org:service:$transport:1</serviceType><controlURL>/control/av</controlURL></service></serviceList></device></root>"""

    @Test
    fun tv_isReadAndCommanded() {
        val asked = CopyOnWriteArrayList<Asked>()
        val port = web { q ->
            asked += q
            val values = when {
                "GetTransportInfo" in q.body -> "<CurrentTransportState>PLAYING</CurrentTransportState>"
                "GetPositionInfo" in q.body -> "<TrackDuration>1:30:00</TrackDuration><RelTime>0:01:02.500</RelTime>"
                "GetVolume" in q.body -> "<CurrentVolume>17</CurrentVolume>"
                else -> ""
            }
            if ("Pause" in q.body) Answer(500) else Answer(200, "<s:Envelope xmlns:s=\"x\"><s:Body>$values</s:Body></s:Envelope>".toByteArray())
        }
        val tv = Dlna.describe(description("AVTransport").byteInputStream(), "http://127.0.0.1:$port/dev/desc.xml")!!
        assertEquals("Living & room", tv.name)
        assertEquals("http://127.0.0.1:$port/control/av", tv.transportUrl)
        assertEquals("http://127.0.0.1:$port/dev/volume", tv.volumeUrl)
        assertNull("a speaker without playback", Dlna.describe(description("Other").byteInputStream(), "http://127.0.0.1/"))
        Dlna.load(tv, "http://phone/a.mkv", "Tom & \"Jerry\" <1>", "video/x-matroska", "http://phone/b.srt")
        // The description of the video is XML inside XML: undone once it has to be XML again.
        val sent = Dlna.values(asked.last().body.byteInputStream())
        assertEquals("http://phone/a.mkv", sent["CurrentURI"])
        val inner = Dlna.values(sent["CurrentURIMetaData"]!!.byteInputStream())
        assertEquals("Tom & \"Jerry\" <1>", inner["title"])
        assertEquals("http://phone/b.srt", inner["CaptionInfo"])
        assertEquals("\"urn:schemas-upnp-org:service:AVTransport:1#SetAVTransportURI\"", asked.last().headers["soapaction"])
        assertEquals("PLAYING", Dlna.status(tv))
        assertEquals(62_500L, Dlna.position(tv).positionMs)
        assertEquals(5_400_000L, Dlna.position(tv).durationMs)
        assertEquals(17, Dlna.volume(tv))
        Dlna.seek(tv, 3_725_000)
        assertTrue("1:02:05" in asked.last().body)
        assertTrue(runCatching { Dlna.pause(tv) }.isFailure)
    }

    @Test
    fun tv_smallParts() {
        assertEquals("http://1.2.3.4/d.xml", Dlna.locationOf("HTTP/1.1 200 OK\r\nLOCATION: http://1.2.3.4/d.xml\r\n\r\n"))
        assertNull(Dlna.locationOf("HTTP/1.1 200 OK\r\nLOCATION: file:///x\r\n\r\n"))
        assertEquals(0L, Dlna.millis("NOT_IMPLEMENTED"))
        assertEquals(0L to 9L, MediaServer.parseRange("bytes=0-9"))
        assertNull(MediaServer.parseRange("bytes=9-1"))
        assertNull(MediaServer.parseRange("bytes=-5"))
        val cues = listOf(SubtitleCue(3_661_001, 3_662_000, "One\ntwo"))
        assertEquals(cues.single().text, SubtitleParser.parseRawContent(TvCaster.toSrt(cues)).single().text)
        assertNotNull(TvCaster.toSrt(cues).takeIf { "01:01:01,001 --> 01:01:02,000" in it })
        val item = VideoItem(1, "x", "x.mkv", "file:///x.mkv", "", "", 0, 0, 0, 0, "video/*", 0, 0)
        assertEquals("video/x-matroska", TvCaster.typeOf(item))
        assertEquals("video/mp4", TvCaster.typeOf(item.copy(mimeType = "video/mp4")))
    }

    // endregion
}

package io.aravind9643.vxplayer.data.remote.cast

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URL

/** A TV or speaker that takes videos over the home network. */
data class TvDevice(val id: String, val name: String, val transportUrl: String, val volumeUrl: String?)

internal data class TvPosition(val positionMs: Long, val durationMs: Long)

/** The little of UPnP that is needed to find a TV and play one file on it. */
internal object Dlna {
    private const val TRANSPORT = "urn:schemas-upnp-org:service:AVTransport:1"
    private const val VOLUME = "urn:schemas-upnp-org:service:RenderingControl:1"

    suspend fun discover(from: InetAddress?): List<TvDevice> = withContext(Dispatchers.IO) {
        val found = linkedSetOf<String>()
        runCatching {
            DatagramSocket(InetSocketAddress(from, 0)).use { socket ->
                val group = InetAddress.getByName("239.255.255.250")
                // Datagrams get lost, so it asks three times.
                repeat(3) {
                    for (target in listOf("urn:schemas-upnp-org:device:MediaRenderer:1", TRANSPORT)) {
                        val ask = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 1\r\nST: $target\r\n\r\n".toByteArray()
                        socket.send(DatagramPacket(ask, ask.size, group, 1900))
                    }
                    val until = System.nanoTime() + 1_200_000_000L
                    while (true) {
                        val left = (until - System.nanoTime()) / 1_000_000
                        if (left <= 0) break
                        socket.soTimeout = left.toInt().coerceAtLeast(1)
                        val packet = DatagramPacket(ByteArray(2_048), 2_048)
                        try {
                            socket.receive(packet)
                        } catch (_: SocketTimeoutException) {
                            break
                        }
                        // Only the one that answers may speak for itself.
                        locationOf(String(packet.data, 0, packet.length))?.takeIf { runCatching { URL(it).host }.getOrNull() == packet.address.hostAddress }?.let { found += it }
                    }
                }
            }
        }
        coroutineScope {
            found.map { url -> async { runCatching { get(url) { describe(it, url) } }.getOrNull() } }.awaitAll()
        }.filterNotNull().distinctBy { it.id }.sortedBy { it.name.lowercase() }
    }

    internal fun locationOf(answer: String): String? =
        answer.lineSequence().firstOrNull { it.startsWith("location:", ignoreCase = true) }?.substringAfter(':')?.trim()?.takeIf { it.startsWith("http://") }

    private fun <T> get(url: String, read: (InputStream) -> T): T {
        val line = URL(url).openConnection() as HttpURLConnection
        line.connectTimeout = 4_000
        line.readTimeout = 4_000
        line.instanceFollowRedirects = false
        try {
            return line.inputStream.use(read)
        } finally {
            line.disconnect()
        }
    }

    /** Reads what a device says about itself. Null when it cannot play anything. */
    internal fun describe(xml: InputStream, location: String): TvDevice? {
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(xml, null)
        }
        var name = ""
        var id = ""
        var base = location
        var type = ""
        var control = ""
        var transport: String? = null
        var volume: String? = null
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG) when (parser.name) {
                "URLBase" -> base = parser.nextText().trim().ifEmpty { location }
                "friendlyName" -> if (name.isEmpty()) name = parser.nextText().trim()
                "UDN" -> if (id.isEmpty()) id = parser.nextText().trim()
                "service" -> {
                    type = ""
                    control = ""
                }
                "serviceType" -> type = parser.nextText().trim()
                "controlURL" -> control = parser.nextText().trim()
            } else if (parser.eventType == XmlPullParser.END_TAG && parser.name == "service") {
                if (":AVTransport:" in type) transport = control
                if (":RenderingControl:" in type) volume = control
            }
        }
        val root = URL(base)
        return TvDevice(id.ifEmpty { location }, name.ifEmpty { "TV" }, URL(root, transport ?: return null).toString(), volume?.let { URL(root, it).toString() })
    }

    // region Commands

    fun load(tv: TvDevice, url: String, title: String, type: String, subtitleUrl: String?) {
        val kind = if (type.startsWith("audio/")) "object.item.audioItem.musicTrack" else "object.item.videoItem.movie"
        val text = subtitleUrl?.let {
            """<res protocolInfo="http-get:*:text/srt:*">${escape(it)}</res><sec:CaptionInfo sec:type="srt">${escape(it)}</sec:CaptionInfo><sec:CaptionInfoEx sec:type="srt">${escape(it)}</sec:CaptionInfoEx>"""
        }.orEmpty()
        val about = """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/" xmlns:sec="http://www.sec.co.kr/"><item id="0" parentID="-1" restricted="1"><dc:title>${escape(title)}</dc:title><upnp:class>$kind</upnp:class><res protocolInfo="http-get:*:$type:${MediaServer.FEATURES}">${escape(url)}</res>$text</item></DIDL-Lite>"""
        transport(tv, "SetAVTransportURI", "<CurrentURI>${escape(url)}</CurrentURI><CurrentURIMetaData>${escape(about)}</CurrentURIMetaData>")
    }

    fun play(tv: TvDevice) = transport(tv, "Play", "<Speed>1</Speed>")
    fun pause(tv: TvDevice) = transport(tv, "Pause")
    fun stop(tv: TvDevice) = transport(tv, "Stop")
    fun seek(tv: TvDevice, positionMs: Long) = transport(tv, "Seek", "<Unit>REL_TIME</Unit><Target>${clock(positionMs)}</Target>")

    /** PLAYING, PAUSED_PLAYBACK, TRANSITIONING, STOPPED, NO_MEDIA_PRESENT. */
    fun status(tv: TvDevice): String = transport(tv, "GetTransportInfo")["CurrentTransportState"].orEmpty().uppercase()

    fun position(tv: TvDevice): TvPosition = transport(tv, "GetPositionInfo").let { TvPosition(millis(it["RelTime"]), millis(it["TrackDuration"])) }

    fun volume(tv: TvDevice): Int? = tv.volumeUrl?.let { call(it, VOLUME, "GetVolume", "<Channel>Master</Channel>")["CurrentVolume"]?.trim()?.toIntOrNull() }

    fun setVolume(tv: TvDevice, percent: Int) {
        tv.volumeUrl?.let { call(it, VOLUME, "SetVolume", "<Channel>Master</Channel><DesiredVolume>${percent.coerceIn(0, 100)}</DesiredVolume>") }
    }

    private fun transport(tv: TvDevice, action: String, more: String = "") = call(tv.transportUrl, TRANSPORT, action, more)

    /** Sends one command and returns the values in the answer. */
    private fun call(url: String, service: String, action: String, more: String): Map<String, String> {
        val body = (
            """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:$action xmlns:u="$service"><InstanceID>0</InstanceID>$more</u:$action></s:Body></s:Envelope>"""
            ).toByteArray()
        val line = URL(url).openConnection() as HttpURLConnection
        try {
            line.requestMethod = "POST"
            line.doOutput = true
            line.connectTimeout = 5_000
            line.readTimeout = 10_000
            line.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            line.setRequestProperty("SOAPAction", "\"$service#$action\"")
            line.setFixedLengthStreamingMode(body.size)
            line.outputStream.use { it.write(body) }
            if (line.responseCode != 200) throw IOException("The TV refused: ${line.responseCode}")
            return line.inputStream.use(::values)
        } finally {
            line.disconnect()
        }
    }

    internal fun values(xml: InputStream): Map<String, String> {
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(xml, null)
        }
        val found = HashMap<String, String>()
        var inside = ""
        while (parser.next() != XmlPullParser.END_DOCUMENT) when (parser.eventType) {
            XmlPullParser.START_TAG -> inside = parser.name
            XmlPullParser.TEXT -> if (inside.isNotEmpty() && !parser.isWhitespace) found[inside] = parser.text
            XmlPullParser.END_TAG -> inside = ""
        }
        return found
    }

    // endregion

    internal fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    internal fun clock(ms: Long): String {
        val s = ms.coerceAtLeast(0) / 1000
        return "%d:%02d:%02d".format(java.util.Locale.ROOT, s / 3600, s / 60 % 60, s % 60)
    }

    /** "1:02:03.500" in milliseconds, or 0 for NOT_IMPLEMENTED and the like. */
    internal fun millis(clock: String?): Long {
        val parts = clock?.trim()?.split(':')?.takeIf { it.size == 3 } ?: return 0
        val hours = parts[0].toLongOrNull() ?: return 0
        val minutes = parts[1].toLongOrNull() ?: return 0
        val seconds = parts[2].substringBefore('/').toDoubleOrNull() ?: return 0
        return (hours * 3600 + minutes * 60) * 1000 + (seconds * 1000).toLong()
    }
}

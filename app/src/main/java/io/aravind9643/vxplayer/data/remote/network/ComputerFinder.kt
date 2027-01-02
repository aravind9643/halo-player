package io.aravind9643.vxplayer.data.remote.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

/** Knocks on the file sharing port of every address in the home network. Windows does not announce its shares, so there is no other way to hear of them. */
object ComputerFinder {
    private const val SMB_PORT = 445

    /** The phone's own address at home, or null without Wi-Fi. */
    fun homeAddress(): Inet4Address? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
            .sortedByDescending { it.name.startsWith("wlan") || it.name.startsWith("eth") }
            .flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>().firstOrNull { it.isSiteLocalAddress }
    }.getOrNull()

    suspend fun find(): List<NetworkServer> = withContext(Dispatchers.IO) {
        val own = homeAddress() ?: return@withContext emptyList()
        val gate = Semaphore(48)
        coroutineScope {
            (1..254).map { last ->
                async {
                    val address = InetAddress.getByAddress(own.address.also { it[3] = last.toByte() })
                    if (address == own) return@async null
                    gate.withPermit {
                        val open = runCatching { Socket().use { it.connect(InetSocketAddress(address, SMB_PORT), 500) } }.isSuccess
                        if (!open) return@withPermit null
                        val name = address.canonicalHostName.takeIf { it != address.hostAddress }?.substringBefore('.').orEmpty()
                        NetworkServer(kind = ServerKind.SMB, name = name, host = address.hostAddress.orEmpty())
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }
}

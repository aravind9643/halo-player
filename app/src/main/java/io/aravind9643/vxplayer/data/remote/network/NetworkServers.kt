package io.aravind9643.vxplayer.data.remote.network

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class ServerKind(val label: String, val hint: String, val port: Int, val securePort: Int) {
    SMB("Windows or NAS", "Shared folders (SMB)", 445, 445),
    FTP("FTP", "FTP server", 21, 21),
    WEBDAV("WebDAV", "WebDAV server", 80, 443),
}

data class NetworkServer(
    val id: String = UUID.randomUUID().toString(),
    val kind: ServerKind = ServerKind.SMB,
    val name: String = "",
    val host: String = "",
    val port: Int = 0,
    /** Where to begin, such as a share and a folder in it. */
    val path: String = "",
    val user: String = "",
    val password: String = "",
    val secure: Boolean = false,
) {
    val title: String get() = name.ifBlank { host }
    val realPort: Int get() = if (port > 0) port else if (secure) kind.securePort else kind.port

    override fun toString() = "NetworkServer($kind)" // Never a password in a log.

    companion object {
        /** Takes apart what people paste, such as \\nas\films or https://cloud.example/dav/films. */
        fun parseAddress(input: String, into: NetworkServer): NetworkServer {
            val text = input.trim().replace('\\', '/')
            val scheme = text.substringBefore("://", "").lowercase()
            val rest = text.substringAfter("://").trimStart('/').substringAfterLast('@')
            val kind = when (scheme) {
                "smb" -> ServerKind.SMB
                "ftp", "ftps" -> ServerKind.FTP
                "http", "https", "dav", "davs", "webdav", "webdavs" -> ServerKind.WEBDAV
                else -> into.kind
            }
            val place = rest.substringBefore('/')
            val path = rest.substringAfter('/', "").trim('/').let { if (scheme.startsWith("http")) Uri.decode(it) else it }
            // An IPv6 address is full of colons itself.
            val port = if (place.count { it == ':' } == 1 || "]:" in place) place.substringAfterLast(':').toIntOrNull() else null
            return into.copy(
                kind = kind, host = if (port != null) place.substringBeforeLast(':') else place, port = port ?: into.port,
                path = path.ifEmpty { into.path.trim('/') }, secure = into.secure || scheme in setOf("ftps", "https", "davs", "webdavs"),
            )
        }
    }
}

data class NetworkEntry(val name: String, val path: String, val isFolder: Boolean, val sizeBytes: Long = 0L, val modifiedSec: Long = 0L)

/** The servers someone added. They stay on this phone: passwords are locked with a key that never leaves it, and backups skip them. */
class NetworkServers(private val context: Context) {
    private val prefs = context.getSharedPreferences("halo_network", Context.MODE_PRIVATE)
    private val _all = MutableStateFlow(load())
    val all: StateFlow<List<NetworkServer>> = _all.asStateFlow()
    private val clients = ConcurrentHashMap<String, RemoteFiles>()

    fun save(server: NetworkServer) {
        clients.remove(server.id)
        store(_all.value.filterNot { it.id == server.id } + server)
    }

    fun remove(id: String) {
        clients.remove(id)
        store(_all.value.filterNot { it.id == id })
    }

    fun files(server: NetworkServer): RemoteFiles = clients.getOrPut(server.id) { remoteFiles(server) }

    fun files(uri: Uri): RemoteFiles? = _all.value.firstOrNull { it.id == uri.authority }?.let(::files)

    private fun store(servers: List<NetworkServer>) {
        _all.value = servers
        val json = JSONArray(
            servers.map {
                JSONObject().put("id", it.id).put("kind", it.kind.name).put("name", it.name).put("host", it.host).put("port", it.port)
                    .put("path", it.path).put("user", it.user).put("secure", it.secure).put("secret", if (it.password.isEmpty()) "" else lock(it.password).orEmpty())
            },
        )
        prefs.edit().putString("servers", json.toString()).apply()
    }

    private fun load(): List<NetworkServer> = runCatching {
        val json = JSONArray(prefs.getString("servers", "[]"))
        (0 until json.length()).map(json::getJSONObject).map {
            NetworkServer(
                it.getString("id"), ServerKind.valueOf(it.getString("kind")), it.optString("name"), it.getString("host"), it.optInt("port"), it.optString("path"),
                it.optString("user"), unlock(it.optString("secret")).orEmpty(), it.optBoolean("secure"),
            )
        }
    }.getOrDefault(emptyList())

    private fun key(): SecretKey {
        val store = java.security.KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(KEY, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build(),
            )
        }.generateKey()
    }

    /** Null when the phone's key store fails. The password then lasts until the app is closed, rather than being stored in the open. */
    private fun lock(text: String): String? = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }.getOrNull()

    private fun unlock(text: String): String? = if (text.isEmpty()) null else runCatching {
        val data = Base64.decode(text, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12)) }
        String(cipher.doFinal(data, 12, data.size - 12))
    }.getOrNull()

    companion object {
        private const val KEYSTORE = "AndroidKeyStore"
        // Stored names from the first version: the saved servers live here, and history and playlists hold halonet:// links.
        private const val KEY = "halo_network"
        const val SCHEME = "halonet"

        /** Names the server by its number, so neither an address nor a password ends up in the history. */
        fun uriFor(server: NetworkServer, entry: NetworkEntry): Uri =
            Uri.Builder().scheme(SCHEME).authority(server.id).path("/" + entry.path).build()

        fun pathOf(uri: Uri): String = uri.path.orEmpty().removePrefix("/")
    }
}

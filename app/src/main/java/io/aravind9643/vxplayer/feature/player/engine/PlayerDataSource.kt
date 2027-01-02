package io.aravind9643.vxplayer.feature.player.engine

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import java.io.IOException
import io.aravind9643.vxplayer.data.remote.network.LoginFailedException
import io.aravind9643.vxplayer.data.remote.network.NetworkServers
import io.aravind9643.vxplayer.data.remote.network.RemoteFiles
import io.aravind9643.vxplayer.data.remote.network.RemoteStream
import io.aravind9643.vxplayer.data.remote.network.WebDavFiles

private const val AGENT = "VXPlayer/1.0 (AndroidX Media3)"

/** Opens everything VX Player plays: files, links, and the servers someone added. */
@OptIn(UnstableApi::class)
class PlayerDataSourceFactory(context: Context, private val servers: NetworkServers) : DataSource.Factory {
    private val usual = DefaultDataSource.Factory(context, DefaultHttpDataSource.Factory().setUserAgent(AGENT).setAllowCrossProtocolRedirects(true))

    override fun createDataSource(): DataSource = PlayerDataSource(usual, servers)
}

@OptIn(UnstableApi::class)
private class PlayerDataSource(private val usual: DataSource.Factory, private val servers: NetworkServers) : DataSource {
    private val listeners = mutableListOf<TransferListener>()
    private var active: DataSource? = null
    private var asked: Uri? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
    }

    override fun open(dataSpec: DataSpec): Long {
        asked = null
        if (dataSpec.uri.scheme != NetworkServers.SCHEME) return begin(usual.createDataSource(), dataSpec)
        val files = servers.files(dataSpec.uri) ?: throw DataSourceException("This server was removed", null, PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
        val path = NetworkServers.pathOf(dataSpec.uri)
        asked = dataSpec.uri
        if (files !is WebDavFiles) return begin(RemoteDataSource(files, path), dataSpec)
        // The password must not follow a redirect to another kind of address.
        val http = DefaultHttpDataSource.Factory().setUserAgent(AGENT).setDefaultRequestProperties(files.headers).createDataSource()
        return begin(http, dataSpec.buildUpon().setUri(files.urlOf(path).toString()).build())
    }

    private fun begin(source: DataSource, spec: DataSpec): Long {
        active = source
        listeners.forEach(source::addTransferListener)
        return source.open(spec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = checkNotNull(active).read(buffer, offset, length)
    override fun getUri(): Uri? = asked ?: active?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders.orEmpty()

    override fun close() {
        val source = active
        active = null
        source?.close()
    }
}

/** Reads a file from a Windows share or an FTP server. */
@OptIn(UnstableApi::class)
internal class RemoteDataSource(private val files: RemoteFiles, private val path: String) : BaseDataSource(true) {
    private var stream: RemoteStream? = null
    private var left = 0L
    private var opened: Uri? = null

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val from = try {
            files.open(path, dataSpec.position)
        } catch (e: IOException) {
            val code = if (e is LoginFailedException || e is jcifs.smb.SmbAuthException) PlaybackException.ERROR_CODE_IO_NO_PERMISSION else PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
            throw DataSourceException(e, code)
        }
        stream = from
        if (from.length >= 0 && dataSpec.position > from.length) {
            close()
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }
        left = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            from.length >= 0 -> from.length - dataSpec.position
            else -> C.LENGTH_UNSET.toLong()
        }
        opened = dataSpec.uri
        transferStarted(dataSpec)
        return left
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (left == 0L) return C.RESULT_END_OF_INPUT
        val want = if (left < 0) length else minOf(left, length.toLong()).toInt()
        val got = try {
            checkNotNull(stream).input.read(buffer, offset, want)
        } catch (e: IOException) {
            throw DataSourceException(e, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        }
        if (got < 0) return C.RESULT_END_OF_INPUT
        if (left > 0) left -= got
        bytesTransferred(got)
        return got
    }

    override fun getUri(): Uri? = opened

    override fun close() {
        val was = stream
        stream = null
        was?.close()
        if (opened != null) {
            opened = null
            transferEnded()
        }
    }
}

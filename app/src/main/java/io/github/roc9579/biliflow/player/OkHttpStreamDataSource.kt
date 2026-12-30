package io.github.roc9579.biliflow.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import io.github.roc9579.biliflow.data.remote.BiliEndpoints
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InputStream

/**
 * 基于共享 OkHttp 连接池与 HTTP/2 的 Media3 DataSource：
 * - 复用同一套 TCP/TLS 连接池（ConnectionPool），消除 DefaultHttpDataSource 每次预载都重复
 *   做 DNS + TCP/TLS 握手与慢启动的问题；
 * - 支持通过 [requestTag] 毫秒级取消指定预载连接，避免主播放器接管缓存 key 时发生写锁等待。
 */
@UnstableApi
internal class OkHttpStreamDataSource(
    private val client: OkHttpClient,
    private val cookieProvider: () -> String,
    private val requestTag: String? = null
) : BaseDataSource(/* isNetwork = */ true) {

    private var currentUri: Uri? = null
    private var currentCall: Call? = null
    private var response: Response? = null
    private var inputStream: InputStream? = null
    private var opened = false
    private var bytesToRead = 0L
    private var bytesRead = 0L

    override fun open(dataSpec: DataSpec): Long {
        currentUri = dataSpec.uri
        bytesRead = 0L
        transferInitializing(dataSpec)

        val requestBuilder = Request.Builder()
            .url(dataSpec.uri.toString())
            .header("User-Agent", BiliEndpoints.UA)
            .header("Referer", BiliEndpoints.REFERER)
            .header("Origin", BiliEndpoints.ORIGIN)

        val cookie = cookieProvider()
        if (cookie.isNotEmpty()) {
            requestBuilder.header("Cookie", cookie)
        }
        dataSpec.httpRequestHeaders.forEach { (key, value) ->
            requestBuilder.header(key, value)
        }
        buildRangeHeader(dataSpec.position, dataSpec.length)?.let { range ->
            requestBuilder.header("Range", range)
        }
        if (!requestTag.isNullOrEmpty()) {
            requestBuilder.tag(requestTag)
        }

        val call = client.newCall(requestBuilder.build())
        currentCall = call
        val resp = try {
            call.execute()
        } catch (e: IOException) {
            closeConnectionQuietly()
            throw e
        }
        response = resp

        val code = resp.code
        if (code == 416) {
            closeConnectionQuietly()
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }
        if (!resp.isSuccessful) {
            closeConnectionQuietly()
            throw IOException("HTTP $code for ${dataSpec.uri}")
        }

        val body = resp.body ?: run {
            closeConnectionQuietly()
            throw IOException("Empty response body for ${dataSpec.uri}")
        }
        val stream = body.byteStream()
        inputStream = stream

        // 少数节点忽略 Range 返回 200 时，手动跳过起始偏移
        if (code == 200 && dataSpec.position > 0L) {
            skipFully(stream, dataSpec.position)
        }

        val contentLength = body.contentLength()
        bytesToRead = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() && contentLength >= 0L ->
                minOf(dataSpec.length, contentLength)
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            contentLength >= 0L -> contentLength
            else -> C.LENGTH_UNSET.toLong()
        }

        opened = true
        transferStarted(dataSpec)
        return bytesToRead
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val stream = inputStream ?: return C.RESULT_END_OF_INPUT
        val readLength = if (bytesToRead != C.LENGTH_UNSET.toLong()) {
            val remaining = bytesToRead - bytesRead
            if (remaining <= 0L) return C.RESULT_END_OF_INPUT
            minOf(length.toLong(), remaining).toInt()
        } else {
            length
        }
        val count = stream.read(buffer, offset, readLength)
        if (count == -1) return C.RESULT_END_OF_INPUT
        bytesRead += count
        bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = response?.request?.url?.toString()?.let(Uri::parse) ?: currentUri

    override fun getResponseHeaders(): Map<String, List<String>> =
        response?.headers?.toMultimap() ?: emptyMap()

    override fun close() {
        val wasOpened = opened
        opened = false
        closeConnectionQuietly()
        if (wasOpened) transferEnded()
    }

    private fun closeConnectionQuietly() {
        val unfinished = bytesToRead == C.LENGTH_UNSET.toLong() || bytesRead < bytesToRead
        if (unfinished) {
            runCatching { currentCall?.cancel() }
        }
        runCatching { inputStream?.close() }
        inputStream = null
        runCatching { response?.close() }
        response = null
        currentCall = null
    }

    private fun skipFully(stream: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val scratch = ByteArray(8 * 1024)
        while (remaining > 0L) {
            val read = stream.read(scratch, 0, minOf(scratch.size.toLong(), remaining).toInt())
            if (read == -1) {
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
            remaining -= read
        }
    }

    class Factory(
        private val client: OkHttpClient,
        private val cookieProvider: () -> String,
        private val requestTag: String? = null
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            OkHttpStreamDataSource(client, cookieProvider, requestTag)
    }

    companion object {
        internal fun buildRangeHeader(position: Long, length: Long): String? {
            if (position == 0L && length == C.LENGTH_UNSET.toLong()) return null
            return if (length == C.LENGTH_UNSET.toLong()) {
                "bytes=$position-"
            } else {
                "bytes=$position-${position + length - 1L}"
            }
        }
    }
}

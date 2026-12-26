@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.tsuki.playback.cast

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import com.example.tsuki.playback.YouTubeHttpDataSource
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.server.application.ApplicationCall
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.head
import io.ktor.server.routing.routing
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import java.net.DatagramSocket
import java.net.InetAddress
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private const val TAG = "LanStreamProxy"
private const val BUFFER_SIZE = 64 * 1024
private const val MAX_ENTRIES = 4
private const val PROBE_PORT = 9
internal const val DLNA_CONTENT_FEATURES =
    "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"

internal data class ByteRange(val start: Long, val endInclusive: Long?)

internal fun parseRangeHeader(header: String?): ByteRange? {
    val value = header?.trim()?.takeIf { it.startsWith("bytes=", ignoreCase = true) }?.substring(6) ?: return null
    if (',' in value || '-' !in value) return null
    val startText = value.substringBefore('-').trim()
    val endText = value.substringAfter('-').trim()
    if (startText.isEmpty()) {
        val suffix = endText.toLongOrNull()?.takeIf { it > 0L } ?: return null
        return ByteRange(-suffix, null)
    }
    val start = startText.toLongOrNull()?.takeIf { it >= 0L } ?: return null
    if (endText.isEmpty()) return ByteRange(start, null)
    val end = endText.toLongOrNull()?.takeIf { it >= start } ?: return null
    return ByteRange(start, end)
}

internal fun buildProxyUrl(host: String, port: Int, token: String, key: String, mimeType: String): String {
    val safeHost = host.substringBefore('%').let { if (':' in it) "[$it]" else it }
    fun encode(value: String) = java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    return "http://$safeHost:$port/${encode(token)}/${encode(key)}.${extensionForMime(mimeType)}"
}

internal fun extensionForMime(mimeType: String): String = when (mimeType.substringBefore(';').trim().lowercase()) {
    "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/aac" -> "m4a"
    "audio/mpeg" -> "mp3"
    "audio/webm" -> "webm"
    "audio/ogg", "audio/opus" -> "ogg"
    "audio/flac", "audio/x-flac" -> "flac"
    "audio/wav", "audio/x-wav" -> "wav"
    "video/mp4" -> "mp4"
    "video/webm" -> "webm"
    else -> "bin"
}

class LanStreamProxyServer(context: Context) {
    private class Entry(val uri: Uri, val mimeType: String)

    private val dataSourceFactory = DefaultDataSource.Factory(context, YouTubeHttpDataSource.Factory())
    private val entries = ConcurrentHashMap<String, Entry>()
    private val nextKey = AtomicInteger()
    private var server: EmbeddedServer<*, *>? = null
    private var host = ""
    private var port = 0
    @Volatile private var token = ""

    suspend fun start(receiverHost: String) = withContext(Dispatchers.IO) {
        check(server == null)
        host = localAddressFor(receiverHost)
        token = ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        val engine = embeddedServer(CIO, port = 0, host = "0.0.0.0") {
            routing {
                get("/{token}/{file}") { call.serve(includeBody = true) }
                head("/{token}/{file}") { call.serve(includeBody = false) }
            }
        }
        server = engine
        engine.start(wait = false)
        port = engine.engine.resolvedConnectors().first().port
    }

    suspend fun stop() = withContext(NonCancellable + Dispatchers.IO) {
        val running = server ?: return@withContext
        server = null
        token = ""
        entries.clear()
        running.stop(0L, 500L)
    }

    fun register(uri: Uri, mimeType: String): String {
        val number = nextKey.incrementAndGet()
        entries[number.toString()] = Entry(uri, mimeType)
        entries.remove((number - MAX_ENTRIES).toString())
        return buildProxyUrl(host, port, token, number.toString(), mimeType)
    }

    private fun localAddressFor(receiverHost: String): String = DatagramSocket().use { socket ->
        socket.connect(InetAddress.getByName(receiverHost), PROBE_PORT)
        requireNotNull(socket.localAddress.hostAddress)
    }

    private suspend fun ApplicationCall.serve(includeBody: Boolean) {
        val entry = entries[parameters["file"].orEmpty().substringBefore('.')]
        if (token.isEmpty() || parameters["token"] != token || entry == null) {
            respond(HttpStatusCode.NotFound)
            return
        }
        val rangeHeader = request.headers[HttpHeaders.Range]
        val range = parseRangeHeader(rangeHeader)
        withContext(Dispatchers.IO) {
            var source: DataSource? = null
            try {
                var start = range?.start ?: 0L
                var opened = dataSourceFactory.createDataSource().also { source = it }
                var remaining = opened.open(DataSpec(entry.uri, start.coerceAtLeast(0L), C.LENGTH_UNSET.toLong()))
                if (start < 0L) {
                    if (remaining == C.LENGTH_UNSET.toLong()) {
                        start = 0L
                    } else {
                        start = (remaining + start).coerceAtLeast(0L)
                        opened.close()
                        opened = dataSourceFactory.createDataSource().also { source = it }
                        remaining = opened.open(DataSpec(entry.uri, start, C.LENGTH_UNSET.toLong()))
                    }
                }
                val total = if (remaining == C.LENGTH_UNSET.toLong()) null else start + remaining
                val end = listOfNotNull(range?.endInclusive, total?.minus(1L)).minOrNull()
                val length = end?.let { it - start + 1L }
                val partial = range != null && end != null
                val responseHeaders = Headers.build {
                    append(HttpHeaders.AcceptRanges, "bytes")
                    append(HttpHeaders.AccessControlAllowOrigin, "*")
                    append("transferMode.dlna.org", "Streaming")
                    append("contentFeatures.dlna.org", DLNA_CONTENT_FEATURES)
                    if (partial) append(HttpHeaders.ContentRange, "bytes $start-$end/${total ?: "*"}")
                }
                val responseStatus = if (partial) HttpStatusCode.PartialContent else HttpStatusCode.OK
                val responseType = ContentType.parse(entry.mimeType)
                if (includeBody) {
                    respond(StreamContent(opened, length, responseType, responseStatus, responseHeaders))
                } else {
                    respond(HeadContent(length, responseType, responseStatus, responseHeaders))
                }
            } catch (e: DataSourceException) {
                Log.w(TAG, "source failed: ${e.reason}")
                val outOfRange = e.reason == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                    (e as? HttpDataSource.InvalidResponseCodeException)?.responseCode == 416
                if (!response.isCommitted) {
                    respond(if (outOfRange) HttpStatusCode.RequestedRangeNotSatisfiable else HttpStatusCode.BadGateway)
                }
            } finally {
                runCatching { source?.close() }
            }
        }
    }

    private class HeadContent(
        override val contentLength: Long?,
        override val contentType: ContentType,
        override val status: HttpStatusCode,
        override val headers: Headers
    ) : OutgoingContent.NoContent()

    private class StreamContent(
        private val source: DataSource,
        override val contentLength: Long?,
        override val contentType: ContentType,
        override val status: HttpStatusCode,
        override val headers: Headers
    ) : OutgoingContent.WriteChannelContent() {
        override suspend fun writeTo(channel: ByteWriteChannel) = withContext(Dispatchers.IO) {
            val buffer = ByteArray(BUFFER_SIZE)
            var pending = contentLength ?: Long.MAX_VALUE
            while (pending > 0L) {
                val read = source.read(buffer, 0, minOf(pending, buffer.size.toLong()).toInt())
                if (read == C.RESULT_END_OF_INPUT) break
                channel.writeFully(buffer, 0, read)
                pending -= read
            }
        }
    }
}

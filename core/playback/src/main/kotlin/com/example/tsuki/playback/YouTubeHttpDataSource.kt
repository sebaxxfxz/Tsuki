package com.example.tsuki.playback

import android.net.Uri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import java.util.concurrent.TimeUnit

@UnstableApi
class YouTubeHttpDataSource private constructor(
    private val userAgent: String,
    private val defaultRequestProperties: Map<String, String>,
    private val client: OkHttpClient,
) : BaseDataSource(true), HttpDataSource {

    constructor(
        client: OkHttpClient,
        defaultHeaders: Map<String, String> = emptyMap()
    ) : this(
        userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0",
        defaultRequestProperties = defaultHeaders,
        client = client
    )

    private var dataSource: DataSource? = null
    private var currentUri: Uri? = null
    private var isTransferStarted = false
    private var chunkingEnabled = false
    private var dataSaverAudioChunking = false
    private var originalDataSpec: DataSpec? = null
    private var activeFactory: OkHttpDataSource.Factory? = null
    private var nextReadPosition: Long = 0L
    private var endPositionExclusive: Long = -1L
    private var currentChunkBytesRead: Long = 0L
    private var chunkIndex: Int = 0

    class Factory(private val client: OkHttpClient = sharedClient()) : HttpDataSource.Factory {
        private val requestProperties = HashMap<String, String>()
        private var userAgent =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

        constructor() : this(sharedClient())
        constructor(client: OkHttpClient, defaultHeaders: Map<String, String> = emptyMap()) : this(client) {
            requestProperties.putAll(defaultHeaders)
        }

        override fun createDataSource(): HttpDataSource = YouTubeHttpDataSource(userAgent, requestProperties.toMap(), client)

        override fun setDefaultRequestProperties(defaultRequestProperties: MutableMap<String, String>): HttpDataSource.Factory {
            requestProperties.clear()
            requestProperties.putAll(defaultRequestProperties)
            return this
        }
    }

    companion object {
        private const val TAG = "YouTubeHttpDataSource"
        private const val FALLBACK_VISIONOS_UA =
            "com.google.visionos.youtube/1.02(RealityDevice14,1; U; CPU visionOS 25_6_0 like Mac OS X; US)"
        private const val FALLBACK_IOS_UA =
            "com.google.ios.youtube/21.03.2(iPhone16,2; U; CPU iOS 18_7_2 like Mac OS X; US)"
        private const val FALLBACK_ANDROID_UA =
            "com.google.android.youtube/21.03.36 (Linux; U; Android 15; US) gzip"

        private val clientLock = Any()
        @Volatile private var cachedClient: OkHttpClient? = null

        private fun sharedClient(): OkHttpClient {
            cachedClient?.let { return it }
            return synchronized(clientLock) {
                cachedClient ?: com.example.tsuki.network.SharedHttpClient.newBuilder()
                    .connectionPool(okhttp3.ConnectionPool(16, 3, TimeUnit.MINUTES))
                    .fastFallback(true)
                    .connectTimeout(8, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .retryOnConnectionFailure(true)
                    .build().also { cachedClient = it }
            }
        }
    }

    @UnstableApi
    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val uri = dataSpec.uri
        currentUri = uri
        val isYt = isYouTubeUri(uri)
        val clientParam = if (isYt) uri.getQueryParameter("c") else null
        val requestUserAgent = if (isYt) resolveYouTubeUserAgent(clientParam) else userAgent
        val factory = OkHttpDataSource.Factory(client).setUserAgent(requestUserAgent)
        val requestHeaders = LinkedHashMap<String, String>()
        requestHeaders.putAll(defaultRequestProperties)
        if (isYt) requestHeaders.putAll(YouTubeStreamRequestPolicy.headersForClient(clientParam))
        if (requestHeaders.isNotEmpty()) factory.setDefaultRequestProperties(requestHeaders)

        val isDataSaverAudio = isYt &&
            com.example.tsuki.network.AudioQualityPolicy.isActive() &&
            (uri.getQueryParameter("mime")?.startsWith("audio/", ignoreCase = true) == true)
        val shouldChunk = YouTubeStreamRequestPolicy.shouldChunkGooglevideo(
            host = uri.host,
            path = uri.path,
            sourceParam = uri.getQueryParameter("source"),
            rangeParam = uri.getQueryParameter("range"),
            requestLength = dataSpec.length,
            isDataSaverAudio = isDataSaverAudio
        )

        if (!shouldChunk) {
            chunkingEnabled = false
            dataSaverAudioChunking = false
            originalDataSpec = null
            activeFactory = null
            val newDataSource = factory.createDataSource()
            dataSource = newDataSource
            val bytesToRead = try {
                newDataSource.open(dataSpec)
            } catch (e: HttpDataSource.InvalidResponseCodeException) {
                if (e.responseCode == 403) logForbidden(dataSpec)
                throw e
            }
            isTransferStarted = true
            transferStarted(dataSpec)
            return bytesToRead
        }

        val queryClen = uri.getQueryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }
        val requestedEndExclusive = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            val reqEnd = dataSpec.position + dataSpec.length
            if (queryClen != null) minOf(reqEnd, queryClen) else reqEnd
        } else {
            queryClen ?: -1L
        }
        if (requestedEndExclusive > 0L && dataSpec.position >= requestedEndExclusive) {
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }

        chunkingEnabled = true
        dataSaverAudioChunking = isDataSaverAudio
        originalDataSpec = dataSpec
        activeFactory = factory
        nextReadPosition = dataSpec.position
        endPositionExclusive = requestedEndExclusive
        chunkIndex = 0
        currentChunkBytesRead = 0L

        openCurrentChunk()

        if (endPositionExclusive <= 0L) {
            val contentRange = getResponseHeaders().entries
                .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
                ?.value
                ?.firstOrNull()
            val totalFromHeader = YouTubeStreamRequestPolicy.parseTotalLengthFromContentRange(contentRange)
            if (totalFromHeader != null) {
                endPositionExclusive = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                    minOf(dataSpec.position + dataSpec.length, totalFromHeader)
                } else {
                    totalFromHeader
                }
            }
        }

        isTransferStarted = true
        transferStarted(dataSpec)
        return if (endPositionExclusive > 0L) {
            (endPositionExclusive - dataSpec.position).coerceAtLeast(0L)
        } else {
            C.LENGTH_UNSET.toLong()
        }
    }

    private fun openCurrentChunk(): Boolean {
        val baseSpec = originalDataSpec ?: return false
        val factory = activeFactory ?: return false
        val chunkLen = YouTubeStreamRequestPolicy.computeNextChunkLength(
            position = nextReadPosition,
            endPositionExclusive = endPositionExclusive,
            chunkIndex = chunkIndex,
            isDataSaverAudio = dataSaverAudioChunking
        )
        if (chunkLen <= 0L) return false
        val chunkSpec = baseSpec.buildUpon()
            .setPosition(nextReadPosition)
            .setLength(chunkLen)
            .build()
        val newDataSource = factory.createDataSource()
        dataSource = newDataSource
        currentChunkBytesRead = 0L
        try {
            newDataSource.open(chunkSpec)
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (e.responseCode == 403) logForbidden(chunkSpec)
            closeCurrentChunkOnly()
            throw e
        } catch (e: Exception) {
            closeCurrentChunkOnly()
            throw e
        }
        return true
    }

    private fun closeCurrentChunkOnly() {
        runCatching { dataSource?.close() }
        dataSource = null
    }

    private fun logForbidden(dataSpec: DataSpec) {
        val uri = dataSpec.uri
        val expire = uri.getQueryParameter("expire")?.toLongOrNull()
        val nowSec = System.currentTimeMillis() / 1000
        val expiry = when {
            expire == null -> "expire=absent"
            expire < nowSec -> "expire=PASSED ${nowSec - expire}s ago"
            else -> "expire=valid ${expire - nowSec}s left"
        }
        com.example.tsuki.network.YouTubeExtractor.notifyStreamForbidden(uri.toString())
        Log.w(TAG, "HTTP 403 c=${uri.getQueryParameter("c")} itag=${uri.getQueryParameter("itag")} mime=${uri.getQueryParameter("mime")} pot=${uri.getQueryParameter("pot") != null} range=${dataSpec.position}+${dataSpec.length} $expiry")
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (!chunkingEnabled) {
            val bytesRead = dataSource?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
            if (bytesRead > 0) {
                bytesTransferred(bytesRead)
            }
            return bytesRead
        }
        while (true) {
            if (endPositionExclusive > 0L && nextReadPosition >= endPositionExclusive) {
                return C.RESULT_END_OF_INPUT
            }
            if (dataSource == null) {
                val opened = try {
                    openCurrentChunk()
                } catch (e: HttpDataSource.InvalidResponseCodeException) {
                    if (e.responseCode == 416 && chunkIndex > 0) {
                        return C.RESULT_END_OF_INPUT
                    }
                    throw e
                }
                if (!opened) return C.RESULT_END_OF_INPUT
            }
            val bytesRead = dataSource?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
            if (bytesRead == C.RESULT_END_OF_INPUT) {
                closeCurrentChunkOnly()
                if ((endPositionExclusive > 0L && nextReadPosition >= endPositionExclusive) || currentChunkBytesRead == 0L) {
                    return C.RESULT_END_OF_INPUT
                }
                chunkIndex++
                continue
            }
            if (bytesRead > 0) {
                nextReadPosition += bytesRead
                currentChunkBytesRead += bytesRead
                bytesTransferred(bytesRead)
            }
            return bytesRead
        }
    }

    override fun close() {
        closeCurrentChunkOnly()
        chunkingEnabled = false
        originalDataSpec = null
        activeFactory = null
        nextReadPosition = 0L
        endPositionExclusive = -1L
        currentChunkBytesRead = 0L
        chunkIndex = 0
        if (isTransferStarted) {
            isTransferStarted = false
            transferEnded()
        }
    }

    override fun getUri(): Uri? = currentUri

    override fun getResponseCode(): Int = (dataSource as? HttpDataSource)?.responseCode ?: -1

    override fun getResponseHeaders(): Map<String, List<String>> = (dataSource as? HttpDataSource)?.responseHeaders ?: emptyMap()

    override fun clearAllRequestProperties() {}

    override fun clearRequestProperty(name: String) {}

    override fun setRequestProperty(name: String, value: String) {}

    private fun isYouTubeUri(uri: Uri): Boolean {
        val host = uri.host ?: return false
        return host.contains("youtube.com") || host.contains("googlevideo.com") || host.contains("ytimg.com")
    }

    private fun resolveYouTubeUserAgent(clientParam: String?): String =
        YouTubeStreamRequestPolicy.resolveUserAgentForClient(
            clientParam = clientParam,
            fallbackUserAgent = userAgent,
            androidUa = { runCatching { YoutubeParsingHelper.getAndroidUserAgent(null) }.getOrDefault(FALLBACK_ANDROID_UA) },
            iosUa = { runCatching { YoutubeParsingHelper.getIosUserAgent(null) }.getOrDefault(FALLBACK_IOS_UA) },
            visionOsUa = { runCatching { YoutubeParsingHelper.getVisionOsUserAgent(null) }.getOrDefault(FALLBACK_VISIONOS_UA) }
        )
}

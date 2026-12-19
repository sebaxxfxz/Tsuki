package com.example.tsuki.playback

object YouTubeStreamRequestPolicy {

    const val INITIAL_CHUNK_BYTES: Long = 1L * 1024L * 1024L
    const val REGULAR_CHUNK_BYTES: Long = 2L * 1024L * 1024L
    const val DATA_SAVER_AUDIO_INITIAL_CHUNK_BYTES: Long = 256L * 1024L
    const val DATA_SAVER_AUDIO_REGULAR_CHUNK_BYTES: Long = 384L * 1024L
    const val DEFAULT_EXPIRY_SAFETY_MARGIN_SEC: Long = 300L

    private val CONTENT_RANGE_TOTAL_REGEX = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE)
    private val EXPIRE_QUERY_REGEX = Regex("""(?:[?&])expire=(\d+)""")

    private val NATIVE_CLIENTS = setOf(
        "ANDROID",
        "ANDROID_CREATOR",
        "ANDROID_VR",
        "IOS",
        "VISIONOS"
    )

    fun isNativeYouTubeClient(clientParam: String?): Boolean {
        val normalized = clientParam?.trim()?.uppercase() ?: return false
        return normalized in NATIVE_CLIENTS
    }

    fun resolveUserAgentForClient(
        clientParam: String?,
        fallbackUserAgent: String,
        androidUa: () -> String,
        iosUa: () -> String,
        visionOsUa: () -> String
    ): String = when (clientParam?.trim()?.uppercase()) {
        "VISIONOS" -> visionOsUa()
        "IOS" -> iosUa()
        "ANDROID", "ANDROID_CREATOR" -> androidUa()
        "ANDROID_VR" -> "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)"
        "TVHTML5", "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> "Mozilla/5.0 (PlayStation; PlayStation 4/12.02) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.4 Safari/605.1.15"
        "MWEB" -> "Mozilla/5.0 (iPad; CPU OS 16_7_10 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1,gzip(gfe)"
        "WEB", "WEB_REMIX", "WEB_EMBEDDED_PLAYER" -> "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
        else -> fallbackUserAgent
    }

    fun headersForClient(clientParam: String?): Map<String, String> =
        if (isNativeYouTubeClient(clientParam)) {
            mapOf(
                "Accept-Encoding" to "identity",
                "Accept" to "*/*"
            )
        } else {
            mapOf(
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/",
                "Sec-Fetch-Dest" to "empty",
                "Sec-Fetch-Mode" to "cors",
                "Sec-Fetch-Site" to "cross-site",
                "Accept-Encoding" to "identity",
                "Accept" to "*/*"
            )
        }

    fun shouldChunkGooglevideo(
        host: String?,
        path: String?,
        sourceParam: String?,
        rangeParam: String?,
        requestLength: Long,
        isDataSaverAudio: Boolean = false
    ): Boolean {
        val normalizedHost = host?.lowercase() ?: return false
        if (!normalizedHost.contains("googlevideo.com")) return false
        val normalizedPath = path?.lowercase().orEmpty()
        if (normalizedPath.endsWith(".m3u8") || normalizedPath.endsWith(".mpd")) return false
        if (sourceParam.equals("yt_live_broadcast", ignoreCase = true)) return false
        if (!rangeParam.isNullOrBlank()) return false
        val regularThreshold = if (isDataSaverAudio) DATA_SAVER_AUDIO_REGULAR_CHUNK_BYTES else REGULAR_CHUNK_BYTES
        return requestLength < 0L || requestLength > regularThreshold
    }

    fun computeNextChunkLength(
        position: Long,
        endPositionExclusive: Long,
        chunkIndex: Int,
        isDataSaverAudio: Boolean = false
    ): Long {
        val base = if (isDataSaverAudio) {
            if (chunkIndex == 0) DATA_SAVER_AUDIO_INITIAL_CHUNK_BYTES else DATA_SAVER_AUDIO_REGULAR_CHUNK_BYTES
        } else {
            if (chunkIndex == 0) INITIAL_CHUNK_BYTES else REGULAR_CHUNK_BYTES
        }
        if (endPositionExclusive > 0L) {
            val remaining = endPositionExclusive - position
            if (remaining <= 0L) return 0L
            return minOf(base, remaining)
        }
        return base
    }

    fun parseTotalLengthFromContentRange(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val match = CONTENT_RANGE_TOTAL_REGEX.find(header) ?: return null
        return match.groupValues[1].toLongOrNull()?.takeIf { it > 0L }
    }

    fun isStreamUrlNearExpiry(
        url: String?,
        nowEpochSec: Long,
        safetyMarginSec: Long = DEFAULT_EXPIRY_SAFETY_MARGIN_SEC
    ): Boolean {
        if (url.isNullOrBlank()) return false
        val expireSec = EXPIRE_QUERY_REGEX.find(url)?.groupValues?.get(1)?.toLongOrNull() ?: return false
        return (expireSec - nowEpochSec) < safetyMarginSec
    }
}

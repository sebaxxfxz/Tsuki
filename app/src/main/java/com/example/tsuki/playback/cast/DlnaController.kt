package com.example.tsuki.playback.cast

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

private const val AV_TRANSPORT = "urn:schemas-upnp-org:service:AVTransport:1"
private const val RENDERING_CONTROL = "urn:schemas-upnp-org:service:RenderingControl:1"
private const val MAX_RESPONSE_BYTES = 256L * 1024L
private const val VOLUME_POLL_INTERVAL = 3

internal fun escapeXml(value: String): String = value
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("'", "&apos;")

internal fun buildSoapEnvelope(service: String, action: String, arguments: List<Pair<String, String>>): String {
    val body = arguments.joinToString("") { (name, value) -> "<$name>${escapeXml(value)}</$name>" }
    return "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
        "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" " +
        "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
        "<s:Body><u:$action xmlns:u=\"$service\">$body</u:$action></s:Body></s:Envelope>"
}

internal fun formatUpnpTime(positionMs: Long): String {
    val seconds = positionMs.coerceAtLeast(0L) / 1000L
    return "%02d:%02d:%02d".format(java.util.Locale.ROOT, seconds / 3600L, seconds / 60L % 60L, seconds % 60L)
}

internal fun parseUpnpTime(value: String?): Long? {
    val parts = value?.substringBefore('.')?.split(':')?.map { it.toLongOrNull() ?: return null } ?: return null
    if (parts.size != 3) return null
    return (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
}

internal fun buildDidl(media: LanMedia): String {
    val creator = media.artist?.let { "<dc:creator>${escapeXml(it)}</dc:creator><upnp:artist>${escapeXml(it)}</upnp:artist>" }.orEmpty()
    val art = media.artworkUrl?.let { "<upnp:albumArtURI>${escapeXml(it)}</upnp:albumArtURI>" }.orEmpty()
    val itemClass = if (media.mimeType.startsWith("video/")) "videoItem" else "audioItem.musicTrack"
    return "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" " +
        "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">" +
        "<item id=\"0\" parentID=\"-1\" restricted=\"1\"><dc:title>${escapeXml(media.title)}</dc:title>$creator$art" +
        "<upnp:class>object.item.$itemClass</upnp:class>" +
        "<res protocolInfo=\"http-get:*:${escapeXml(media.mimeType)}:$DLNA_CONTENT_FEATURES\">${escapeXml(media.url)}</res>" +
        "</item></DIDL-Lite>"
}

internal class DlnaController(private val device: CastDevice) : LanController {
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()
    private val instance = "InstanceID" to "0"
    private var pollCount = 0

    override suspend fun connect() {
        transport("GetTransportInfo")
    }

    override suspend fun load(media: LanMedia, positionMs: Long) {
        runCatching { transport("Stop") }
        transport("SetAVTransportURI", "CurrentURI" to media.url, "CurrentURIMetaData" to buildDidl(media))
        transport("Play", "Speed" to "1")
        if (positionMs < 1000L) return
        for (attempt in 0 until 10) {
            if (readState() == LanPlaybackState.PLAYING) break
            delay(500L)
        }
        seek(positionMs)
    }

    override suspend fun play() {
        transport("Play", "Speed" to "1")
    }

    override suspend fun pause() {
        transport("Pause")
    }

    override suspend fun stop() {
        transport("Stop")
    }

    override suspend fun seek(positionMs: Long) {
        transport("Seek", "Unit" to "REL_TIME", "Target" to formatUpnpTime(positionMs))
    }

    override suspend fun setVolume(percent: Int) {
        val url = device.renderingControlUrl ?: return
        soap(url, RENDERING_CONTROL, "SetVolume", "Channel" to "Master", "DesiredVolume" to percent.toString())
    }

    override suspend fun poll(): LanStatus {
        val state = readState()
        val position = transport("GetPositionInfo")
        val volume = if (pollCount++ % VOLUME_POLL_INTERVAL == 0) readVolume() else null
        return LanStatus(
            state = state,
            positionMs = parseUpnpTime(position.childText("RelTime")),
            durationMs = parseUpnpTime(position.childText("TrackDuration"))?.takeIf { it > 0L },
            volumePercent = volume
        )
    }

    override fun close() {
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
    }

    private suspend fun readState(): LanPlaybackState =
        when (transport("GetTransportInfo").childText("CurrentTransportState")) {
            "PLAYING" -> LanPlaybackState.PLAYING
            "PAUSED_PLAYBACK" -> LanPlaybackState.PAUSED
            "TRANSITIONING" -> LanPlaybackState.BUFFERING
            else -> LanPlaybackState.STOPPED
        }

    private suspend fun readVolume(): Int? {
        val url = device.renderingControlUrl ?: return null
        return try {
            soap(url, RENDERING_CONTROL, "GetVolume", "Channel" to "Master").childText("CurrentVolume")?.toIntOrNull()
        } catch (_: IOException) {
            null
        }
    }

    private suspend fun transport(action: String, vararg arguments: Pair<String, String>) =
        soap(requireNotNull(device.controlUrl), AV_TRANSPORT, action, *arguments)

    private suspend fun soap(url: String, service: String, action: String, vararg arguments: Pair<String, String>) =
        withContext(Dispatchers.IO) {
            val envelope = buildSoapEnvelope(service, action, listOf(instance) + arguments)
            val request = Request.Builder()
                .url(url)
                .header("SOAPACTION", "\"$service#$action\"")
                .post(envelope.toByteArray().toRequestBody("text/xml; charset=\"utf-8\"".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("$action failed with ${response.code}")
                val source = response.body.source()
                if (source.request(MAX_RESPONSE_BYTES + 1L)) throw IOException("$action response too large")
                parseXml(source.readUtf8()) ?: throw IOException("$action returned invalid XML")
            }
        }
}

package com.example.tsuki.playback.cast

import android.util.Log
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

private const val TAG = "FcastController"
private const val CONNECT_TIMEOUT_MS = 5_000
private const val MAX_PACKET_BYTES = 64 * 1024
private const val PROTOCOL_VERSION = 2

internal enum class FcastOpcode(val code: Int) {
    PLAY(1),
    PAUSE(2),
    RESUME(3),
    STOP(4),
    SEEK(5),
    PLAYBACK_UPDATE(6),
    VOLUME_UPDATE(7),
    SET_VOLUME(8),
    PLAYBACK_ERROR(9),
    VERSION(11),
    PING(12),
    PONG(13)
}

internal data class FcastPacket(val opcode: Int, val body: String)

internal fun encodeFcastPacket(opcode: FcastOpcode, body: JSONObject? = null): ByteArray {
    val payload = body?.toString()?.toByteArray() ?: ByteArray(0)
    return ByteBuffer.allocate(5 + payload.size)
        .order(ByteOrder.LITTLE_ENDIAN)
        .putInt(1 + payload.size)
        .put(opcode.code.toByte())
        .put(payload)
        .array()
}

internal fun readFcastPacket(input: InputStream): FcastPacket {
    val data = DataInputStream(input)
    val size = Integer.reverseBytes(data.readInt())
    if (size !in 1..MAX_PACKET_BYTES) throw IOException("Invalid FCast packet size $size")
    val opcode = data.readUnsignedByte()
    val body = ByteArray(size - 1).also(data::readFully)
    return FcastPacket(opcode, String(body))
}

internal fun buildFcastPlay(media: LanMedia, positionMs: Long): JSONObject = JSONObject()
    .put("container", media.mimeType)
    .put("url", media.url)
    .put("time", positionMs / 1000.0)
    .put("speed", 1.0)

internal fun parseFcastPlaybackUpdate(body: String): LanStatus {
    val json = JSONObject(body)
    fun millis(name: String): Long? = json.optDouble(name).takeIf { it.isFinite() && it >= 0.0 }?.let { (it * 1000.0).toLong() }
    return LanStatus(
        state = when (json.optInt("state")) {
            1 -> LanPlaybackState.PLAYING
            2 -> LanPlaybackState.PAUSED
            else -> LanPlaybackState.STOPPED
        },
        positionMs = millis("time"),
        durationMs = millis("duration")?.takeIf { it > 0L }
    )
}

internal class FcastController(private val device: CastDevice) : LanController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()
    private val socket = Socket()
    @Volatile private var status = LanStatus(LanPlaybackState.STOPPED)
    @Volatile private var statusAtMs = 0L
    @Volatile private var volumePercent: Int? = null
    @Volatile private var failure: IOException? = null

    override suspend fun connect() {
        withContext(Dispatchers.IO) {
            socket.connect(InetSocketAddress(device.host, device.port), CONNECT_TIMEOUT_MS)
            socket.tcpNoDelay = true
            socket.keepAlive = true
        }
        scope.launch { readLoop() }
        send(FcastOpcode.VERSION, JSONObject().put("version", PROTOCOL_VERSION))
    }

    override suspend fun load(media: LanMedia, positionMs: Long) {
        status = LanStatus(LanPlaybackState.BUFFERING)
        send(FcastOpcode.PLAY, buildFcastPlay(media, positionMs))
    }

    override suspend fun play() = send(FcastOpcode.RESUME)
    override suspend fun pause() = send(FcastOpcode.PAUSE)
    override suspend fun stop() = send(FcastOpcode.STOP)

    override suspend fun seek(positionMs: Long) =
        send(FcastOpcode.SEEK, JSONObject().put("time", positionMs / 1000.0))

    override suspend fun setVolume(percent: Int) =
        send(FcastOpcode.SET_VOLUME, JSONObject().put("volume", percent / 100.0))

    override suspend fun poll(): LanStatus {
        failure?.let { throw it }
        val current = status
        val elapsed = if (current.state == LanPlaybackState.PLAYING) nowMs() - statusAtMs else 0L
        return current.copy(positionMs = current.positionMs?.plus(elapsed), volumePercent = volumePercent)
    }

    override fun close() {
        scope.cancel()
        runCatching { socket.close() }
    }

    private suspend fun readLoop() {
        try {
            val input = socket.getInputStream().buffered()
            while (scope.isActive) {
                handle(readFcastPacket(input))
            }
        } catch (e: IOException) {
            failure = e
        }
    }

    private suspend fun handle(packet: FcastPacket) {
        try {
            when (packet.opcode) {
                FcastOpcode.PLAYBACK_UPDATE.code -> {
                    status = parseFcastPlaybackUpdate(packet.body)
                    statusAtMs = nowMs()
                }
                FcastOpcode.VOLUME_UPDATE.code -> {
                    val volume = JSONObject(packet.body).getDouble("volume")
                    volumePercent = (volume * 100.0).toInt().coerceIn(0, 100)
                }
                FcastOpcode.PLAYBACK_ERROR.code -> status = status.copy(failed = true)
                FcastOpcode.PING.code -> send(FcastOpcode.PONG)
            }
        } catch (e: JSONException) {
            Log.w(TAG, "Ignored malformed packet ${packet.opcode}: ${e.message}")
        }
    }

    private suspend fun send(opcode: FcastOpcode, body: JSONObject? = null) {
        writeMutex.withLock {
            withContext(Dispatchers.IO) {
                socket.getOutputStream().run {
                    write(encodeFcastPacket(opcode, body))
                    flush()
                }
            }
        }
    }

    private fun nowMs(): Long = System.nanoTime() / 1_000_000L
}

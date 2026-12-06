package com.example.tsuki.discord

import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class DiscordGatewayClient {

    companion object {
        private const val TAG = "DiscordGatewayClient"
        private const val GATEWAY_URL = "wss://gateway.discord.gg/?v=9&encoding=json"
        private const val HELLO_TIMEOUT_MS = 20_000L

        private const val OP_DISPATCH = 0
        private const val OP_HEARTBEAT = 1
        private const val OP_IDENTIFY = 2
        private const val OP_PRESENCE_UPDATE = 3
        private const val OP_RECONNECT = 7
        private const val OP_INVALID_SESSION = 9
        private const val OP_HELLO = 10
        private const val OP_HEARTBEAT_ACK = 11

        private val CAPABILITIES_FLAGS = (1 shl 4) or (1 shl 5) or (1 shl 12) or (1 shl 16)
        private val INTENTS_FLAGS = (1 shl 12) or (1 shl 18) or (1 shl 19) or (1 shl 22) or (1 shl 23) or (1 shl 27) or (1 shl 28) or (1 shl 29)

        private val sharedHttpClient: OkHttpClient by lazy {
            com.example.tsuki.network.SharedHttpClient.newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .build()
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var wsSession: WebSocket? = null

    @Volatile
    private var closed = false

    @Volatile
    private var readyCompleted = false

    @Volatile
    private var lastAck = true

    @Volatile
    private var liveSeq = 0

    private var heartbeatJob: Job? = null
    private var token: String = ""

    var onInvalidAuth: (() -> Unit)? = null

    val isReady: Boolean
        get() = !closed && readyCompleted && wsSession != null

    suspend fun connect(accessToken: String) {
        if (wsSession != null) {
            disconnect()
        }

        token = accessToken.trim()
        liveSeq = 0
        closed = false
        readyCompleted = false
        lastAck = true

        val ready = CompletableDeferred<Unit>()
        val request = Request.Builder().url(GATEWAY_URL).build()

        wsSession = sharedHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    response.close()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleMessage(text, ready)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    handleSocketClose(code, reason, ready)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    handleSocketClose(code, reason, ready)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    response?.close()
                    handleSocketClose(1006, t.message ?: "websocket failure", ready)
                }
            }
        )

        try {
            withTimeout(HELLO_TIMEOUT_MS) {
                ready.await()
            }
        } catch (e: Exception) {
            disconnect()
            throw e
        }
    }

    fun sendPresenceUpdate(presencePayloadJson: String): Boolean {
        val session = wsSession ?: return false
        if (closed || !readyCompleted) return false
        return try {
            val frame = """{"op":$OP_PRESENCE_UPDATE,"d":$presencePayloadJson}"""
            session.send(frame)
        } catch (e: Exception) {
            Log.w(TAG, "sendPresenceUpdate error: ${e.message}")
            false
        }
    }

    fun disconnect() {
        closed = true
        readyCompleted = false
        stopHeartbeat()
        val session = wsSession
        wsSession = null
        try {
            session?.close(1000, "Client disconnect")
        } catch (_: Exception) {}
    }

    private fun handleMessage(raw: String, ready: CompletableDeferred<Unit>) {
        try {
            val json = JSONObject(raw)
            val op = json.optInt("op", -1)
            val d = json.opt("d")
            val s = if (json.has("s") && !json.isNull("s")) json.optInt("s", -1) else -1
            val t = json.optString("t", "")

            if (s > liveSeq) {
                liveSeq = s
            }

            when (op) {
                OP_HELLO -> {
                    val dObj = d as? JSONObject ?: return
                    val intervalMs = dObj.optLong("heartbeat_interval", 41250L).coerceAtLeast(5000L)
                    startHeartbeat(intervalMs)
                    sendIdentify()
                }
                OP_HEARTBEAT_ACK -> {
                    lastAck = true
                }
                OP_HEARTBEAT -> {
                    sendHeartbeat(force = true)
                }
                OP_RECONNECT -> {
                    forceClose(4000, "server reconnect")
                }
                OP_INVALID_SESSION -> {
                    val resumable = d as? Boolean ?: false
                    forceClose(if (resumable) 4000 else 1000, "invalid session")
                }
                OP_DISPATCH -> {
                    if (t == "READY" || t == "RESUMED") {
                        readyCompleted = true
                        if (!ready.isCompleted) {
                            ready.complete(Unit)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "handleMessage error: ${e.message}")
        }
    }

    private fun sendIdentify() {
        val d = JSONObject().apply {
            put("capabilities", CAPABILITIES_FLAGS)
            put("intents", INTENTS_FLAGS)
            put("token", token)
            put(
                "properties",
                JSONObject().apply {
                    put("os", "Android")
                    put("browser", "Tsuki")
                    put("device", "Android")
                    put("browser_user_agent", "Tsuki")
                    put("browser_version", "1.0")
                    put("client_version", "1.0")
                    put("client_build_number", 1)
                    put("native_build_number", 1)
                    put("release_channel", "unknown")
                }
            )
        }
        val frame = JSONObject().apply {
            put("op", OP_IDENTIFY)
            put("d", d)
        }
        wsSession?.send(frame.toString())
    }

    private fun startHeartbeat(intervalMs: Long) {
        stopHeartbeat()
        val firstDelay = (intervalMs * Random.nextDouble()).toLong().coerceAtLeast(500L)
        heartbeatJob = scope.launch {
            delay(firstDelay)
            while (isActive && !closed) {
                sendHeartbeat(force = false)
                delay(intervalMs)
            }
        }
    }

    private fun sendHeartbeat(force: Boolean) {
        val session = wsSession ?: return
        if (!force && !lastAck) {
            forceClose(4009, "heartbeat ack missed")
            return
        }
        lastAck = false
        val seqPart = if (liveSeq > 0) liveSeq.toString() else "null"
        session.send("""{"op":$OP_HEARTBEAT,"d":$seqPart}""")
    }

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    private fun forceClose(code: Int, reason: String) {
        try {
            wsSession?.close(code, reason)
        } catch (_: Exception) {}
    }

    private fun handleSocketClose(code: Int, reason: String, ready: CompletableDeferred<Unit>) {
        if (closed) return
        closed = true
        readyCompleted = false
        stopHeartbeat()
        wsSession = null
        if (code == 4004) {
            onInvalidAuth?.invoke()
        }
        if (!ready.isCompleted) {
            ready.completeExceptionally(Exception("Gateway closed ($code): $reason"))
        }
    }
}

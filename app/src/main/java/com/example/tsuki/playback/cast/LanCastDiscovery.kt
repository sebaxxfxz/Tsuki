package com.example.tsuki.playback.cast

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.w3c.dom.Element

private const val TAG = "LanCastDiscovery"
private const val SSDP_ADDRESS = "239.255.255.250"
private const val SSDP_PORT = 1900
private const val SSDP_TARGET = "urn:schemas-upnp-org:device:MediaRenderer:1"
private const val SEARCH_INTERVAL_MS = 5_000L
private const val RECEIVE_TIMEOUT_MS = 1_000
private const val RESOLVE_TIMEOUT_MS = 5_000L
private const val MAX_XML_BYTES = 256L * 1024L
private const val FCAST_SERVICE = "_fcast._tcp."

internal fun buildSsdpSearch(): String = listOf(
    "M-SEARCH * HTTP/1.1",
    "HOST: $SSDP_ADDRESS:$SSDP_PORT",
    "MAN: \"ssdp:discover\"",
    "MX: 2",
    "ST: $SSDP_TARGET",
    "",
    ""
).joinToString("\r\n")

internal fun parseSsdpLocation(response: String): String? {
    val lines = response.split("\r\n", "\n")
    if (!lines.first().startsWith("HTTP/1.1 200", ignoreCase = true)) return null
    return lines.drop(1)
        .firstOrNull { it.substringBefore(':').trim().equals("LOCATION", ignoreCase = true) }
        ?.substringAfter(':')
        ?.trim()
        ?.takeIf { it.startsWith("http://", ignoreCase = true) }
}

internal fun parseXml(xml: String): Element? {
    if (xml.contains("<!DOCTYPE", ignoreCase = true)) return null
    return runCatching {
        DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(xml.trim().byteInputStream())
            .documentElement
    }.getOrNull()
}

internal fun Element.elements(name: String): List<Element> {
    val nodes = getElementsByTagName("*")
    return (0 until nodes.length)
        .mapNotNull { nodes.item(it) as? Element }
        .filter { it.tagName.substringAfterLast(':') == name }
}

internal fun Element.childText(name: String): String? =
    elements(name).firstOrNull()?.textContent?.trim()?.takeIf { it.isNotEmpty() }

internal fun parseDlnaDevice(xml: String, location: String): CastDevice? {
    val root = parseXml(xml) ?: return null
    val base = URI(location)
    val resolveBase = root.childText("URLBase")
        ?.let { runCatching { URI(it) }.getOrNull() }
        ?.takeIf { it.host == base.host }
        ?: base
    fun controlUrl(type: String): String? = root.elements("service")
        .firstOrNull { it.childText("serviceType")?.contains(":service:$type:") == true }
        ?.childText("controlURL")
        ?.let { runCatching { resolveBase.resolve(it) }.getOrNull() }
        ?.takeIf { it.scheme == "http" && it.host == base.host }
        ?.toString()
        ?.toHttpUrlOrNull()
        ?.toString()

    val control = controlUrl("AVTransport") ?: return null
    val host = base.host ?: return null
    return CastDevice(
        id = "dlna:${root.childText("UDN") ?: location}",
        name = root.childText("friendlyName") ?: host,
        protocol = CastProtocol.DLNA,
        host = host,
        port = base.port.takeIf { it > 0 } ?: 80,
        controlUrl = control,
        renderingControlUrl = controlUrl("RenderingControl")
    )
}

class LanCastDiscovery(context: Context) {
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client by lazy {
        OkHttpClient.Builder()
            .callTimeout(5, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
    }
    private val _devices = MutableStateFlow<List<CastDevice>>(emptyList())
    val devices: StateFlow<List<CastDevice>> = _devices.asStateFlow()
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        _devices.value = emptyList()
        job = scope.launch {
            val lock = wifiManager?.createMulticastLock("tsuki:cast_discovery")?.apply { setReferenceCounted(false) }
            try {
                runCatching { lock?.acquire() }
                coroutineScope {
                    launch { searchDlna() }
                    launch { searchFcast() }
                }
            } finally {
                runCatching { if (lock?.isHeld == true) lock.release() }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private fun addDevice(device: CastDevice) {
        _devices.update { list -> list.filterNot { it.id == device.id } + device }
    }

    private suspend fun searchDlna() = coroutineScope {
        val seen = mutableSetOf<String>()
        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = RECEIVE_TIMEOUT_MS
                val payload = buildSsdpSearch().toByteArray()
                val target = InetAddress.getByName(SSDP_ADDRESS)
                val buffer = ByteArray(4096)
                var lastSearch = 0L
                while (isActive) {
                    val now = System.nanoTime() / 1_000_000L
                    if (lastSearch == 0L || now - lastSearch >= SEARCH_INTERVAL_MS) {
                        lastSearch = now
                        socket.send(DatagramPacket(payload, payload.size, target, SSDP_PORT))
                    }
                    val packet = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(packet)
                    } catch (_: SocketTimeoutException) {
                        continue
                    }
                    val location = parseSsdpLocation(String(packet.data, 0, packet.length)) ?: continue
                    val sender = packet.address.hostAddress
                    if (runCatching { URI(location).host }.getOrNull() != sender || !seen.add(location)) continue
                    launch { fetchDlna(location) }
                }
            }
        } catch (e: java.io.IOException) {
            Log.w(TAG, "SSDP failed: ${e.message}")
        }
    }

    private fun fetchDlna(location: String) {
        runCatching {
            client.newCall(Request.Builder().url(location).build()).execute().use { response ->
                if (!response.isSuccessful) return
                val source = response.body.source()
                if (source.request(MAX_XML_BYTES + 1L)) return
                parseDlnaDevice(source.readUtf8(), location)?.let(::addDevice)
            }
        }.onFailure { Log.w(TAG, "DLNA description failed: ${it.message}") }
    }

    private suspend fun searchFcast() {
        val manager = nsdManager ?: return
        fcastServices(manager).collect { service ->
            val resolved = withTimeoutOrNull(RESOLVE_TIMEOUT_MS) { resolve(manager, service) } ?: return@collect
            val host = resolved.preferredAddress() ?: return@collect
            addDevice(
                CastDevice(
                    id = "fcast:${resolved.serviceName}",
                    name = resolved.serviceName,
                    protocol = CastProtocol.FCAST,
                    host = host,
                    port = resolved.port
                )
            )
        }
    }

    private fun fcastServices(manager: NsdManager): Flow<NsdServiceInfo> = callbackFlow {
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                trySend(serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                _devices.update { list -> list.filterNot { it.id == "fcast:${serviceInfo.serviceName}" } }
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                close()
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
        }
        val started = runCatching {
            manager.discoverServices(FCAST_SERVICE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.isSuccess
        if (!started) close()
        awaitClose { runCatching { manager.stopServiceDiscovery(listener) } }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(manager: NsdManager, service: NsdServiceInfo): NsdServiceInfo? =
        suspendCancellableCoroutine { continuation ->
            manager.resolveService(service, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    if (continuation.isActive) continuation.resumeWith(Result.success(null))
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    if (continuation.isActive) continuation.resumeWith(Result.success(serviceInfo))
                }
            })
        }

    @Suppress("DEPRECATION")
    private fun NsdServiceInfo.preferredAddress(): String? {
        val addresses = if (Build.VERSION.SDK_INT >= 34) hostAddresses else listOfNotNull(host)
        return (addresses.firstOrNull { it is Inet4Address } ?: addresses.firstOrNull())?.hostAddress
    }
}

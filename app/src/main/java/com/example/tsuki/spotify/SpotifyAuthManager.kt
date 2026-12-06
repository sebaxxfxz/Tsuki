package com.example.tsuki.spotify

import android.content.Context
import android.net.Uri
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebViewDatabase
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.floor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

internal val Context.spotifyAuthDataStore: DataStore<Preferences> by preferencesDataStore(name = "tsuki_spotify_auth")

data class SpotifyAuthState(
    val isConnected: Boolean = false,
    val displayName: String = "",
    val userId: String = "",
    val avatarUrl: String? = null
)

object SpotifyTotp {
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun base32Decode(input: String): ByteArray {
        val cleaned = input.uppercase().replace("=", "")
        val output = mutableListOf<Byte>()
        var buffer = 0
        var bitsLeft = 0
        for (c in cleaned) {
            val value = BASE32_ALPHABET.indexOf(c)
            if (value < 0) continue
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                output.add(((buffer shr bitsLeft) and 0xFF).toByte())
            }
        }
        return output.toByteArray()
    }

    fun generateTotp(secretBase32: String, epochSeconds: Long, intervalSec: Long = 30L): String {
        val key = base32Decode(secretBase32)
        val timeStep = floor(epochSeconds.toDouble() / intervalSec).toLong()
        val timeBytes = ByteArray(8)
        var value = timeStep
        for (i in 7 downTo 0) {
            timeBytes[i] = (value and 0xFF).toByte()
            value = value shr 8
        }
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key, "HmacSHA1"))
        val hash = mac.doFinal(timeBytes)
        val offset = hash[hash.size - 1].toInt() and 0x0F
        val code =
            ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)
        return (code % 1_000_000).toString().padStart(6, '0')
    }
}

object SpotifyCookieHelper {
    private val SPOTIFY_DOMAINS = listOf(
        "https://open.spotify.com",
        "https://accounts.spotify.com",
        "https://spotify.com"
    )
    private val SPOTIFY_COOKIE_NAMES = listOf("sp_dc", "sp_key", "sp_t", "sp_landing", "sp_new")

    fun readSpotifyCookies(
        cookieManager: CookieManager,
        currentUrl: String?
    ): Map<String, String> {
        val urls = linkedSetOf<String>().apply {
            addAll(SPOTIFY_DOMAINS)
            currentUrl?.toSpotifyCookieOrigin()?.let(::add)
        }
        val cookies = linkedMapOf<String, String>()
        cookieManager.flush()
        for (url in urls) {
            val raw = cookieManager.getCookie(url) ?: continue
            for (part in raw.split(";")) {
                val trimmed = part.trim()
                val eq = trimmed.indexOf('=')
                if (eq <= 0) continue
                val key = trimmed.substring(0, eq).trim()
                val value = trimmed.substring(eq + 1).trim()
                if (key.isNotBlank()) {
                    cookies[key] = value
                }
            }
        }
        return cookies
    }

    fun clearSpotifyCookies(cookieManager: CookieManager = CookieManager.getInstance()) {
        runCatching {
            for (url in SPOTIFY_DOMAINS) {
                for (name in SPOTIFY_COOKIE_NAMES) {
                    cookieManager.setCookie(url, "$name=; Max-Age=0; path=/")
                }
            }
            cookieManager.flush()
        }
    }

    private fun String.toSpotifyCookieOrigin(): String? {
        val uri = runCatching { Uri.parse(this) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (host != "spotify.com" && !host.endsWith(".spotify.com")) return null
        val scheme = uri.scheme?.takeIf {
            it.equals("https", ignoreCase = true) || it.equals("http", ignoreCase = true)
        } ?: "https"
        return "$scheme://$host"
    }
}

class SpotifyAuthManager(context: Context) {
    private val appContext = context.applicationContext
    private val dataStore = appContext.spotifyAuthDataStore
    private val refreshMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val httpClient = com.example.tsuki.network.SharedHttpClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    @Serializable
    private data class Nuance(val s: String, val v: Int)

    @Serializable
    private data class ServerTimeResponse(val serverTime: Long)

    @Serializable
    private data class SpotifyInternalToken(
        val accessToken: String = "",
        val accessTokenExpirationTimestampMs: Long = 0L,
        val isAnonymous: Boolean = true
    )

    val authState: Flow<SpotifyAuthState> = dataStore.data.map { prefs ->
        val spDc = prefs[KEY_SP_DC].orEmpty()
        val accessToken = prefs[KEY_ACCESS_TOKEN].orEmpty()
        SpotifyAuthState(
            isConnected = spDc.isNotBlank() || accessToken.isNotBlank(),
            displayName = prefs[KEY_DISPLAY_NAME].orEmpty(),
            userId = prefs[KEY_USER_ID].orEmpty(),
            avatarUrl = prefs[KEY_AVATAR_URL]?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun connectWithCookies(spDc: String, spKey: String = ""): Result<SpotifyUserProfile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanDc = spDc.trim()
                val cleanKey = spKey.trim()
                require(cleanDc.isNotBlank()) { "Cookie sp_dc vacía" }
                dataStore.edit { prefs ->
                    prefs[KEY_SP_DC] = cleanDc
                    prefs[KEY_SP_KEY] = cleanKey
                }
                val token = fetchInternalToken(cleanDc, cleanKey)
                dataStore.edit { prefs ->
                    prefs[KEY_ACCESS_TOKEN] = token.accessToken
                    prefs[KEY_EXPIRES_AT_MS] = token.accessTokenExpirationTimestampMs
                }
                val profile = runCatching {
                    SpotifyApiClient.getCurrentUser(token.accessToken)
                }.onFailure { err ->
                    Log.w("SpotifyAuth", "Profile fetch failed after token: ${err.message}")
                }.getOrElse {
                    SpotifyUserProfile(id = "", displayName = "Spotify", imageUrl = null)
                }
                dataStore.edit { prefs ->
                    prefs[KEY_USER_ID] = profile.id
                    prefs[KEY_DISPLAY_NAME] = profile.displayName
                    prefs[KEY_AVATAR_URL] = profile.imageUrl.orEmpty()
                }
                profile
            }.onFailure { err ->
                Log.w("SpotifyAuth", "connectWithCookies failed: ${err.message}")
            }
        }

    suspend fun getValidAccessToken(forceRefresh: Boolean = false): String? = refreshMutex.withLock {
        val prefs = dataStore.data.first()
        val cachedToken = prefs[KEY_ACCESS_TOKEN].orEmpty()
        val expiresAt = prefs[KEY_EXPIRES_AT_MS] ?: 0L
        val spDc = prefs[KEY_SP_DC].orEmpty()
        val spKey = prefs[KEY_SP_KEY].orEmpty()

        if (!forceRefresh && cachedToken.isNotBlank() && expiresAt > System.currentTimeMillis() + 60_000L) {
            return@withLock cachedToken
        }
        if (spDc.isBlank()) return@withLock null

        withContext(Dispatchers.IO) {
            val result = runCatching { fetchInternalToken(spDc, spKey) }
            val token = result.getOrNull()
            if (token == null) {
                val err = result.exceptionOrNull()?.message.orEmpty()
                if (err.contains("401") || err.contains("inválida", ignoreCase = true)) {
                    clearStoredSession()
                }
                return@withContext null
            }
            dataStore.edit { editPrefs ->
                editPrefs[KEY_ACCESS_TOKEN] = token.accessToken
                editPrefs[KEY_EXPIRES_AT_MS] = token.accessTokenExpirationTimestampMs
            }
            token.accessToken
        }
    }

    suspend fun disconnect() {
        clearStoredSession()
        withContext(Dispatchers.Main) {
            runCatching {
                WebStorage.getInstance().deleteAllData()
                WebViewDatabase.getInstance(appContext).apply {
                    clearFormData()
                    clearHttpAuthUsernamePassword()
                }
                val cm = CookieManager.getInstance()
                cm.removeSessionCookies {
                    cm.removeAllCookies {
                        cm.flush()
                    }
                }
            }
        }
    }

    private suspend fun clearStoredSession() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_SP_DC)
            prefs.remove(KEY_SP_KEY)
            prefs.remove(KEY_ACCESS_TOKEN)
            prefs.remove(KEY_EXPIRES_AT_MS)
            prefs.remove(KEY_USER_ID)
            prefs.remove(KEY_DISPLAY_NAME)
            prefs.remove(KEY_AVATAR_URL)
        }
    }

    private fun fetchNuance(): Nuance {
        val body = runCatching { httpGet(NUANCE_GIST_URL, emptyMap()) }.getOrNull()
        if (!body.isNullOrBlank()) {
            val parsed = runCatching { json.decodeFromString<List<Nuance>>(body) }.getOrNull()
            parsed?.maxByOrNull { it.v }?.let { return it }
        }
        return Nuance(FALLBACK_TOTP_SECRET, FALLBACK_TOTP_VER)
    }

    private fun fetchServerTimeSec(): Long {
        val body = runCatching { httpGet(SERVER_TIME_URL, emptyMap()) }.getOrNull()
        if (!body.isNullOrBlank()) {
            val parsed = runCatching { json.decodeFromString<ServerTimeResponse>(body) }.getOrNull()
            if (parsed != null && parsed.serverTime > 0L) return parsed.serverTime
        }
        return System.currentTimeMillis() / 1000L
    }

    private fun fetchInternalToken(spDc: String, spKey: String): SpotifyInternalToken {
        val nuance = fetchNuance()
        val serverTime = fetchServerTimeSec()
        val totp = SpotifyTotp.generateTotp(nuance.s, serverTime)
        val url = "$TOKEN_URL?reason=transport&productType=web-player&totp=$totp&totpServer=$totp&totpVer=${nuance.v}"
        val cookieHeader = buildString {
            append("sp_dc=$spDc")
            if (spKey.isNotEmpty()) append("; sp_key=$spKey")
        }
        val body = httpGet(url, mapOf("Cookie" to cookieHeader))
        val token = json.decodeFromString<SpotifyInternalToken>(body)
        if (token.isAnonymous || token.accessToken.isBlank()) {
            throw IllegalStateException("Sesión de Spotify inválida o expirada (401)")
        }
        return token
    }

    private fun httpGet(url: String, headers: Map<String, String>): String {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "en")
        for ((k, v) in headers) {
            builder.header(k, v)
        }
        return httpClient.newCall(builder.build()).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: $text")
            }
            text
        }
    }

    companion object {
        const val LOGIN_URL = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
        const val TOKEN_URL = "https://open.spotify.com/api/token"
        const val SERVER_TIME_URL = "https://open.spotify.com/api/server-time"
        const val NUANCE_GIST_URL = "https://gist.githubusercontent.com/sonic-liberation/22ed9c6ba463899e933427f7de1f0eef/raw/"
        const val FALLBACK_TOTP_SECRET = "GM3TMMJTGYZTQNZVGM4DINJZHA4TGOBYGMZTCMRTGEYDSMJRHE4TEOBUG4YTCMRUGQ4DQOJUGQYTAMRRGA2TCMJSHE3TCMBY"
        const val FALLBACK_TOTP_VER = 61
        const val DESKTOP_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private val KEY_SP_DC = stringPreferencesKey("spotify_sp_dc")
        private val KEY_SP_KEY = stringPreferencesKey("spotify_sp_key")
        private val KEY_ACCESS_TOKEN = stringPreferencesKey("spotify_access_token")
        private val KEY_EXPIRES_AT_MS = longPreferencesKey("spotify_expires_at_ms")
        private val KEY_USER_ID = stringPreferencesKey("spotify_user_id")
        private val KEY_DISPLAY_NAME = stringPreferencesKey("spotify_display_name")
        private val KEY_AVATAR_URL = stringPreferencesKey("spotify_avatar_url")
    }
}

package com.example.tsuki.discord

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

internal val Context.discordDataStore: DataStore<Preferences> by preferencesDataStore(name = "tsuki_discord_rpc")

class DiscordAuthStore private constructor(private val appContext: Context) {

    companion object {
        private val KEY_TOKEN = stringPreferencesKey("discord_token")
        private val KEY_USERNAME = stringPreferencesKey("discord_username")
        private val KEY_DISPLAY_NAME = stringPreferencesKey("discord_display_name")
        private val KEY_AVATAR_URL = stringPreferencesKey("discord_avatar_url")
        private val KEY_ENABLED = booleanPreferencesKey("discord_enabled")
        private val KEY_SHOW_WHEN_PAUSED = booleanPreferencesKey("discord_show_when_paused")
        private val KEY_SHOW_TIMESTAMPS = booleanPreferencesKey("discord_show_timestamps")
        private val KEY_ONLINE_STATUS = stringPreferencesKey("discord_online_status")

        @Volatile
        private var instance: DiscordAuthStore? = null

        fun getInstance(context: Context): DiscordAuthStore {
            return instance ?: synchronized(this) {
                instance ?: DiscordAuthStore(context.applicationContext).also { instance = it }
            }
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    private val httpClient = com.example.tsuki.network.SharedHttpClient.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    val settingsFlow: Flow<DiscordSettingsState> = appContext.discordDataStore.data.map { prefs ->
        DiscordSettingsState(
            token = prefs[KEY_TOKEN].orEmpty(),
            username = prefs[KEY_USERNAME].orEmpty(),
            displayName = prefs[KEY_DISPLAY_NAME].orEmpty(),
            avatarUrl = prefs[KEY_AVATAR_URL].orEmpty(),
            enabled = prefs[KEY_ENABLED] ?: true,
            showWhenPaused = prefs[KEY_SHOW_WHEN_PAUSED] ?: false,
            showTimestamps = prefs[KEY_SHOW_TIMESTAMPS] ?: true,
            onlineStatus = DiscordOnlineStatus.fromWire(prefs[KEY_ONLINE_STATUS])
        )
    }

    suspend fun currentSettings(): DiscordSettingsState = settingsFlow.first()

    suspend fun fetchAccount(token: String): Result<DiscordAccountInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanToken = token.trim().removeSurrounding("\"")
            require(cleanToken.isNotBlank()) { "Token vacío" }
            val authHeader = if (cleanToken.contains(".")) cleanToken else "Bearer $cleanToken"
            val request = Request.Builder()
                .url("https://discord.com/api/v10/users/@me")
                .addHeader("Authorization", authHeader)
                .addHeader("Accept", "application/json")
                .get()
                .build()
            val response = httpClient.newCall(request).execute()
            val body = response.body?.string().orEmpty()
            val code = response.code
            response.close()
            if (code !in 200..299) {
                throw IOException("HTTP $code")
            }
            val dto = json.decodeFromString<DiscordUserDto>(body)
            val id = dto.id.orEmpty()
            val username = dto.username.orEmpty().ifBlank { id }
            val displayName = dto.globalName?.takeIf { it.isNotBlank() } ?: username
            val avatarUrl = buildAvatarUrl(id, dto.avatar, dto.discriminator)
            DiscordAccountInfo(
                id = id,
                username = username,
                displayName = displayName,
                avatarUrl = avatarUrl
            )
        }
    }

    suspend fun saveTokenAndProfile(token: String, account: DiscordAccountInfo?) {
        val cleanToken = token.trim().removeSurrounding("\"")
        appContext.discordDataStore.edit { prefs ->
            prefs[KEY_TOKEN] = cleanToken
            if (account != null) {
                prefs[KEY_USERNAME] = account.username
                prefs[KEY_DISPLAY_NAME] = account.displayName
                prefs[KEY_AVATAR_URL] = account.avatarUrl.orEmpty()
            }
        }
    }

    suspend fun setEnabled(value: Boolean) {
        appContext.discordDataStore.edit { it[KEY_ENABLED] = value }
    }

    suspend fun setShowWhenPaused(value: Boolean) {
        appContext.discordDataStore.edit { it[KEY_SHOW_WHEN_PAUSED] = value }
    }

    suspend fun setShowTimestamps(value: Boolean) {
        appContext.discordDataStore.edit { it[KEY_SHOW_TIMESTAMPS] = value }
    }

    suspend fun setOnlineStatus(status: DiscordOnlineStatus) {
        appContext.discordDataStore.edit { it[KEY_ONLINE_STATUS] = status.wireValue }
    }

    suspend fun disconnect() {
        appContext.discordDataStore.edit { prefs ->
            prefs.remove(KEY_TOKEN)
            prefs.remove(KEY_USERNAME)
            prefs.remove(KEY_DISPLAY_NAME)
            prefs.remove(KEY_AVATAR_URL)
        }
    }

    private fun buildAvatarUrl(userId: String, avatarHash: String?, discriminator: String?): String? {
        if (userId.isBlank()) return null
        val hash = avatarHash?.takeIf { it.isNotBlank() }
        if (hash != null) {
            val ext = if (hash.startsWith("a_")) "gif" else "png"
            return "https://cdn.discordapp.com/avatars/$userId/$hash.$ext?size=256"
        }
        val idx = discriminator?.toIntOrNull()?.takeIf { it > 0 }?.rem(5)
            ?: userId.toLongOrNull()?.let { ((it shr 22) % 6L).toInt() }
            ?: 0
        return "https://cdn.discordapp.com/embed/avatars/$idx.png"
    }

    @Serializable
    private data class DiscordUserDto(
        @SerialName("id") val id: String? = null,
        @SerialName("username") val username: String? = null,
        @SerialName("global_name") val globalName: String? = null,
        @SerialName("avatar") val avatar: String? = null,
        @SerialName("discriminator") val discriminator: String? = null
    )
}

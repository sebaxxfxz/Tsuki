package com.example.tsuki.data.backup

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.example.tsuki.auth.authDataStore
import com.example.tsuki.data.local.appearanceDataStore
import com.example.tsuki.data.local.homeDataStore
import com.example.tsuki.data.local.playerDataStore
import com.example.tsuki.data.local.searchHistoryDataStore
import com.example.tsuki.discord.discordDataStore
import com.example.tsuki.spotify.spotifyAuthDataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

object DataStoreBackupHelper {

    val SENSITIVE_PREFERENCE_KEYS = setOf(
        "innerTubeCookie",
        "visitorData",
        "dataSyncId",
        "yt_cookie",
        "yt_visitor_data",
        "yt_data_sync_id",
        "yt_account_info",
        "poToken",
        "poTokenGvs",
        "poTokenPlayer",
        "poTokenSourceUrl",
        "webClientPoTokenEnabled",
        "accountName",
        "accountEmail",
        "accountChannelHandle",
        "lastfmSession",
        "lastfmUsername",
        "lastfmApiKeyOverride",
        "lastfmSecretOverride",
        "paxsenixApiKey",
        "listenbrainz_token",
        "discordToken",
        "discordUsername",
        "discordName",
        "proxyUsername",
        "proxyPassword",
        "spotify_sp_dc",
        "spotify_sp_key",
        "spotify_access_token",
        "together_last_join_link"
    )

    fun isSensitiveKey(keyName: String): Boolean {
        if (keyName in SENSITIVE_PREFERENCE_KEYS) return true
        val lower = keyName.lowercase()
        return lower.contains("cookie") ||
            lower.contains("token") ||
            lower.contains("secret") ||
            lower.contains("password") ||
            lower.contains("auth") ||
            lower.contains("visitordata") ||
            lower.contains("session")
    }

    private val CREDENTIAL_SECTIONS = setOf("discord", "youtube", "spotify")

    fun filterSettings(settings: JsonObject, general: Boolean, credentials: Boolean): JsonObject {
        val sections = LinkedHashMap<String, JsonObject>()
        settings.forEach { (section, value) ->
            if (section == "search" || value !is JsonObject) return@forEach
            val kept = value.filterKeys { key ->
                if (section in CREDENTIAL_SECTIONS || isSensitiveKey(key)) credentials else general
            }
            if (kept.isNotEmpty()) sections[section] = JsonObject(kept)
        }
        return JsonObject(sections)
    }

    suspend fun exportSettings(
        context: Context,
        includeSensitive: Boolean = false,
        includeGeneralSettings: Boolean = true
    ): JsonObject = buildJsonObject {
        val homePrefs = context.homeDataStore.data.first().asMap()
        val appearancePrefs = context.appearanceDataStore.data.first().asMap()
        val playerPrefs = context.playerDataStore.data.first().asMap()
        val searchPrefs = context.searchHistoryDataStore.data.first().asMap()

        if (includeGeneralSettings) {
            put("home", preferencesToJson(homePrefs, includeSensitive = includeSensitive))
            put("appearance", preferencesToJson(appearancePrefs, includeSensitive = includeSensitive))
            put("player", preferencesToJson(playerPrefs, includeSensitive = includeSensitive))
            put("search", preferencesToJson(searchPrefs, includeSensitive = includeSensitive))
        } else if (includeSensitive) {
            val homeSens = homePrefs.filterKeys { isSensitiveKey(it.name) }
            if (homeSens.isNotEmpty()) put("home", preferencesToJson(homeSens, includeSensitive = true))
            val appSens = appearancePrefs.filterKeys { isSensitiveKey(it.name) }
            if (appSens.isNotEmpty()) put("appearance", preferencesToJson(appSens, includeSensitive = true))
            val playerSens = playerPrefs.filterKeys { isSensitiveKey(it.name) }
            if (playerSens.isNotEmpty()) put("player", preferencesToJson(playerSens, includeSensitive = true))
            val searchSens = searchPrefs.filterKeys { isSensitiveKey(it.name) }
            if (searchSens.isNotEmpty()) put("search", preferencesToJson(searchSens, includeSensitive = true))
        }

        if (includeSensitive) {
            val discordPrefs = runCatching { context.discordDataStore.data.first().asMap() }.getOrDefault(emptyMap())
            val ytPrefs = runCatching { context.authDataStore.data.first().asMap() }.getOrDefault(emptyMap())
            val spotifyPrefs = runCatching { context.spotifyAuthDataStore.data.first().asMap() }.getOrDefault(emptyMap())
            put("discord", preferencesToJson(discordPrefs, includeSensitive = true))
            put("youtube", preferencesToJson(ytPrefs, includeSensitive = true))
            put("spotify", preferencesToJson(spotifyPrefs, includeSensitive = true))
        }
    }

    suspend fun restoreSettings(
        context: Context,
        settingsObj: JsonObject,
        includeSensitive: Boolean = true
    ) {
        val homeObj = settingsObj["home"] as? JsonObject
        if (homeObj != null) {
            restoreJsonToDataStore(context.homeDataStore, homeObj, includeSensitive = includeSensitive)
        }
        val appearanceObj = settingsObj["appearance"] as? JsonObject
        if (appearanceObj != null) {
            restoreJsonToDataStore(context.appearanceDataStore, appearanceObj, includeSensitive = includeSensitive)
        }
        val playerObj = settingsObj["player"] as? JsonObject
        if (playerObj != null) {
            restoreJsonToDataStore(context.playerDataStore, playerObj, includeSensitive = includeSensitive)
        }
        val searchObj = settingsObj["search"] as? JsonObject
        if (searchObj != null) {
            restoreJsonToDataStore(context.searchHistoryDataStore, searchObj, includeSensitive = includeSensitive)
        }
        if (includeSensitive) {
            val discordObj = settingsObj["discord"] as? JsonObject
            if (discordObj != null) {
                restoreJsonToDataStore(context.discordDataStore, discordObj, includeSensitive = true)
            }
            val ytObj = settingsObj["youtube"] as? JsonObject
            if (ytObj != null) {
                restoreJsonToDataStore(context.authDataStore, ytObj, includeSensitive = true)
            }
            val spotifyObj = settingsObj["spotify"] as? JsonObject
            if (spotifyObj != null) {
                restoreJsonToDataStore(context.spotifyAuthDataStore, spotifyObj, includeSensitive = true)
            }
        }
    }

    fun preferencesToJson(
        prefs: Map<Preferences.Key<*>, Any>,
        includeSensitive: Boolean = false
    ): JsonObject = buildJsonObject {
        prefs.forEach { (key, value) ->
            if (includeSensitive || !isSensitiveKey(key.name)) {
                when (value) {
                    is Boolean -> put(key.name, buildJsonObject { put("t", "b"); put("v", value) })
                    is Int -> put(key.name, buildJsonObject { put("t", "i"); put("v", value) })
                    is Long -> put(key.name, buildJsonObject { put("t", "l"); put("v", value) })
                    is Float -> put(key.name, buildJsonObject { put("t", "f"); put("v", value.toDouble()) })
                    is Double -> put(key.name, buildJsonObject { put("t", "d"); put("v", value) })
                    is String -> put(key.name, buildJsonObject { put("t", "s"); put("v", value) })
                    is Set<*> -> put(
                        key.name,
                        buildJsonObject {
                            put("t", "set")
                            put(
                                "v",
                                buildJsonArray {
                                    value.forEach { item ->
                                        if (item is String) add(JsonPrimitive(item))
                                    }
                                }
                            )
                        }
                    )
                }
            }
        }
    }

    suspend fun restoreJsonToDataStore(
        dataStore: DataStore<Preferences>,
        jsonObject: JsonObject,
        includeSensitive: Boolean = false
    ) {
        dataStore.edit { prefs ->
            jsonObject.forEach { (keyName, element) ->
                if (includeSensitive || !isSensitiveKey(keyName)) {
                    if (element is JsonObject && element.containsKey("t") && element.containsKey("v")) {
                        val t = element["t"]?.jsonPrimitive?.content
                        val v = element["v"]
                        when (t) {
                            "b" -> v?.jsonPrimitive?.booleanOrNull?.let { prefs[booleanPreferencesKey(keyName)] = it }
                            "i" -> v?.jsonPrimitive?.intOrNull?.let { prefs[intPreferencesKey(keyName)] = it }
                            "l" -> v?.jsonPrimitive?.longOrNull?.let { prefs[longPreferencesKey(keyName)] = it }
                            "f" -> v?.jsonPrimitive?.floatOrNull?.let { prefs[floatPreferencesKey(keyName)] = it }
                            "d" -> v?.jsonPrimitive?.doubleOrNull?.let { prefs[doublePreferencesKey(keyName)] = it }
                            "s" -> v?.jsonPrimitive?.content?.let { prefs[stringPreferencesKey(keyName)] = it }
                            "set" -> (v as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }?.toSet()?.let {
                                prefs[stringSetPreferencesKey(keyName)] = it
                            }
                            else -> {}
                        }
                    } else if (element is JsonPrimitive) {
                        val boolVal = element.booleanOrNull
                        val intVal = element.intOrNull
                        val longVal = element.longOrNull
                        val floatVal = element.floatOrNull
                        when {
                            boolVal != null -> prefs[booleanPreferencesKey(keyName)] = boolVal
                            intVal != null -> prefs[intPreferencesKey(keyName)] = intVal
                            longVal != null -> prefs[longPreferencesKey(keyName)] = longVal
                            floatVal != null -> prefs[floatPreferencesKey(keyName)] = floatVal
                            element.isString -> prefs[stringPreferencesKey(keyName)] = element.content
                        }
                    } else if (element is JsonArray) {
                        val stringSet = element.mapNotNull {
                            (it as? JsonPrimitive)?.content
                        }.toSet()
                        prefs[stringSetPreferencesKey(keyName)] = stringSet
                    }
                }
            }
        }
    }
}

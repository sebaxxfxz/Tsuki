package com.example.tsuki.data.backup

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataStoreBackupHelperTest {

    @Test
    fun sensitiveKeysAreCorrectlyIdentified() {
        assertTrue(DataStoreBackupHelper.isSensitiveKey("yt_cookie"))
        assertTrue(DataStoreBackupHelper.isSensitiveKey("yt_visitor_data"))
        assertTrue(DataStoreBackupHelper.isSensitiveKey("yt_data_sync_id"))
        assertTrue(DataStoreBackupHelper.isSensitiveKey("visitorData"))
        assertTrue(DataStoreBackupHelper.isSensitiveKey("innerTubeCookie"))
        assertTrue(DataStoreBackupHelper.isSensitiveKey("poToken"))
        assertTrue(DataStoreBackupHelper.isSensitiveKey("discordToken"))
        assertTrue(DataStoreBackupHelper.isSensitiveKey("proxyPassword"))
        assertTrue(DataStoreBackupHelper.isSensitiveKey("spotify_sp_dc"))
        assertTrue(DataStoreBackupHelper.isSensitiveKey("lastfmSession"))
    }

    @Test
    fun safeKeysAreNotMarkedSensitive() {
        assertFalse(DataStoreBackupHelper.isSensitiveKey("dark_mode"))
        assertFalse(DataStoreBackupHelper.isSensitiveKey("pure_black"))
        assertFalse(DataStoreBackupHelper.isSensitiveKey("app_theme_mode"))
        assertFalse(DataStoreBackupHelper.isSensitiveKey("audio_quality"))
        assertFalse(DataStoreBackupHelper.isSensitiveKey("home_layout_mode"))
        assertFalse(DataStoreBackupHelper.isSensitiveKey("crossfade_duration"))
    }

    @Test
    fun preferencesToJsonFiltersSensitiveKeys() {
        val map = mutableMapOf<Preferences.Key<*>, Any>()
        map[stringPreferencesKey("yt_cookie")] = "SID=abc123xyz"
        map[stringPreferencesKey("visitorData")] = "Cgt2aXNpdG9y"
        map[booleanPreferencesKey("dark_mode")] = true
        map[intPreferencesKey("equalizer_preset")] = 3
        map[longPreferencesKey("last_wrapped_week")] = 1700000000000L
        map[stringSetPreferencesKey("selected_topics")] = setOf("Rock", "Jazz")
        val json = DataStoreBackupHelper.preferencesToJson(map)

        assertFalse(json.containsKey("yt_cookie"))
        assertFalse(json.containsKey("visitorData"))
        assertTrue(json.containsKey("dark_mode"))
        assertTrue(json.containsKey("equalizer_preset"))
        assertTrue(json.containsKey("last_wrapped_week"))
        assertTrue(json.containsKey("selected_topics"))

        val darkObj = json["dark_mode"] as JsonObject
        assertEquals("b", darkObj["t"]?.jsonPrimitive?.content)
        assertEquals("true", darkObj["v"]?.jsonPrimitive?.content)

        val eqObj = json["equalizer_preset"] as JsonObject
        assertEquals("i", eqObj["t"]?.jsonPrimitive?.content)
        assertEquals("3", eqObj["v"]?.jsonPrimitive?.content)
    }

    @Test
    fun preferencesToJsonIncludesSensitiveKeysWhenRequested() {
        val map = mutableMapOf<Preferences.Key<*>, Any>()
        map[stringPreferencesKey("yt_cookie")] = "SID=abc123xyz"
        map[stringPreferencesKey("visitorData")] = "Cgt2aXNpdG9y"
        map[stringPreferencesKey("discord_token")] = "disc.token.123"
        map[booleanPreferencesKey("dark_mode")] = true

        val withoutSensitive = DataStoreBackupHelper.preferencesToJson(map, includeSensitive = false)
        assertFalse(withoutSensitive.containsKey("yt_cookie"))
        assertFalse(withoutSensitive.containsKey("visitorData"))
        assertFalse(withoutSensitive.containsKey("discord_token"))
        assertTrue(withoutSensitive.containsKey("dark_mode"))

        val withSensitive = DataStoreBackupHelper.preferencesToJson(map, includeSensitive = true)
        assertTrue(withSensitive.containsKey("yt_cookie"))
        assertTrue(withSensitive.containsKey("visitorData"))
        assertTrue(withSensitive.containsKey("discord_token"))
        assertTrue(withSensitive.containsKey("dark_mode"))
        assertEquals(
            "disc.token.123",
            (withSensitive["discord_token"] as JsonObject)["v"]?.jsonPrimitive?.content
        )
    }
}

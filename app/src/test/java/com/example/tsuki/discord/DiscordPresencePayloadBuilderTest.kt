package com.example.tsuki.discord

import com.example.tsuki.domain.model.MediaTrack
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscordPresencePayloadBuilderTest {

    private val defaultAppId = "1518210534070292541"

    @Test
    fun `buildActivity and serializePresenceUpdate match Listening Tsuki structure`() {
        val track = MediaTrack(
            id = "dQw4w9WgXcQ",
            title = "Never Gonna Give You Up",
            artist = "Rick Astley",
            album = "Whenever You Need Somebody",
            durationMs = 213_000L,
            videoId = "dQw4w9WgXcQ"
        )
        val settings = DiscordSettingsState(token = "token.123")
        val nowMs = 1_795_970_725_000L

        val activity = DiscordPresencePayloadBuilder.buildActivity(
            track = track,
            positionMs = 13_000L,
            durationMs = 213_000L,
            isPlaying = true,
            settings = settings,
            defaultApplicationId = defaultAppId,
            nowEpochMs = nowMs,
            resolvedLargeImage = "mp:external/abc/cover.jpg"
        )

        assertNotNull(activity)
        val nonNull = activity!!
        assertEquals(DiscordActivityType.LISTENING, nonNull.type)
        assertEquals("Tsuki", nonNull.name)
        assertEquals(defaultAppId, nonNull.applicationId)
        assertEquals("Never Gonna Give You Up", nonNull.details)
        assertEquals("Rick Astley • Tsuki", nonNull.state)
        assertEquals("Whenever You Need Somebody", nonNull.assets.largeText)
        assertEquals("Tsuki", nonNull.assets.smallText)
        assertEquals(nowMs - 13_000L, nonNull.timestamps.startMs)
        assertEquals((nowMs - 13_000L) + 213_000L, nonNull.timestamps.endMs)

        val rawJson = DiscordPresencePayloadBuilder.serializePresenceUpdate(nonNull)
        val root = Json.parseToJsonElement(rawJson).jsonObject
        assertEquals("online", root["status"]?.jsonPrimitive?.content)
        val actJson = root["activities"]!!.jsonArray[0].jsonObject
        assertEquals("2", actJson["type"]?.jsonPrimitive?.content)
        assertEquals(defaultAppId, actJson["application_id"]?.jsonPrimitive?.content)
        assertEquals("Never Gonna Give You Up", actJson["details"]?.jsonPrimitive?.content)
        assertEquals("Rick Astley • Tsuki", actJson["state"]?.jsonPrimitive?.content)
        assertEquals("android", actJson["platform"]?.jsonPrimitive?.content)
        assertNull(actJson["buttons"])
        assertNull(actJson["metadata"])
    }

    @Test
    fun `paused track returns null when showWhenPaused is false and omits end when true`() {
        val track = MediaTrack(
            id = "abc12345678",
            title = "Song",
            artist = "Artist",
            album = "Album",
            durationMs = 180_000L
        )

        val hidden = DiscordPresencePayloadBuilder.buildActivity(
            track = track,
            positionMs = 40_000L,
            durationMs = 180_000L,
            isPlaying = false,
            settings = DiscordSettingsState(token = "t", showWhenPaused = false),
            defaultApplicationId = defaultAppId,
            nowEpochMs = 1_000_000L
        )
        assertNull(hidden)

        val shown = DiscordPresencePayloadBuilder.buildActivity(
            track = track,
            positionMs = 40_000L,
            durationMs = 180_000L,
            isPlaying = false,
            settings = DiscordSettingsState(token = "t", showWhenPaused = true),
            defaultApplicationId = defaultAppId,
            nowEpochMs = 1_000_000L
        )
        assertNotNull(shown)
        assertNull(shown!!.timestamps.endMs)
        assertEquals("Pausado • Tsuki", shown.assets.smallText)
    }

    @Test
    fun `local and remote tracks produce identical structure without buttons`() {
        val localTrack = MediaTrack(
            id = "local_99",
            title = "Shared Title",
            artist = "Shared Artist",
            album = "Shared Album",
            isLocal = true,
            durationMs = 120_000L
        )
        val remoteTrack = MediaTrack(
            id = "dQw4w9WgXcQ",
            videoId = "dQw4w9WgXcQ",
            title = "Shared Title",
            artist = "Shared Artist",
            album = "Shared Album",
            isLocal = false,
            durationMs = 120_000L
        )
        val settings = DiscordSettingsState(token = "t")

        val localActivity = DiscordPresencePayloadBuilder.buildActivity(
            track = localTrack,
            positionMs = 10_000L,
            durationMs = 120_000L,
            isPlaying = true,
            settings = settings,
            defaultApplicationId = defaultAppId,
            nowEpochMs = 1_000_000L
        )
        val remoteActivity = DiscordPresencePayloadBuilder.buildActivity(
            track = remoteTrack,
            positionMs = 10_000L,
            durationMs = 120_000L,
            isPlaying = true,
            settings = settings,
            defaultApplicationId = defaultAppId,
            nowEpochMs = 1_000_000L
        )

        assertNotNull(localActivity)
        assertNotNull(remoteActivity)
        assertEquals(remoteActivity, localActivity)

        val localJson = Json.parseToJsonElement(
            DiscordPresencePayloadBuilder.serializePresenceUpdate(localActivity!!)
        ).jsonObject["activities"]!!.jsonArray[0].jsonObject
        val remoteJson = Json.parseToJsonElement(
            DiscordPresencePayloadBuilder.serializePresenceUpdate(remoteActivity!!)
        ).jsonObject["activities"]!!.jsonArray[0].jsonObject

        assertEquals(remoteJson, localJson)
        assertNull(localJson["buttons"])
        assertNull(localJson["metadata"])
        assertEquals(defaultAppId, localJson["application_id"]?.jsonPrimitive?.content)
    }

    @Test
    fun `blank artist falls back to Tsuki state`() {
        val track = MediaTrack(
            id = "abc12345678",
            title = "Instrumental",
            artist = "   ",
            album = "",
            durationMs = 90_000L
        )
        val activity = DiscordPresencePayloadBuilder.buildActivity(
            track = track,
            positionMs = 0L,
            durationMs = 90_000L,
            isPlaying = true,
            settings = DiscordSettingsState(token = "t"),
            defaultApplicationId = defaultAppId,
            nowEpochMs = 1_000_000L
        )

        assertNotNull(activity)
        assertEquals("Instrumental", activity!!.details)
        assertEquals("Tsuki", activity.state)
    }

    @Test
    fun `shouldSkipUpdate skips small drift and triggers on seek past threshold`() {
        val sig = DiscordPresencePayloadBuilder.settingsSignature(DiscordSettingsState())
        assertTrue(
            DiscordPresencePayloadBuilder.shouldSkipUpdate(
                force = false,
                gatewayReady = true,
                trackId = "track1",
                isPlaying = true,
                settingsSignature = sig,
                lastTrackId = "track1",
                lastPlaying = true,
                lastSettingsSignature = sig,
                lastAnchorEpochMs = 10_000L,
                lastAnchorPositionMs = 20_000L,
                nowEpochMs = 15_000L,
                currentPositionMs = 25_500L
            )
        )
        assertFalse(
            DiscordPresencePayloadBuilder.shouldSkipUpdate(
                force = false,
                gatewayReady = true,
                trackId = "track1",
                isPlaying = true,
                settingsSignature = sig,
                lastTrackId = "track1",
                lastPlaying = true,
                lastSettingsSignature = sig,
                lastAnchorEpochMs = 10_000L,
                lastAnchorPositionMs = 20_000L,
                nowEpochMs = 15_000L,
                currentPositionMs = 45_000L
            )
        )
    }

    @Test
    fun `shouldSkipUpdate returns false when switching from song A to song B`() {
        val sig = DiscordPresencePayloadBuilder.settingsSignature(DiscordSettingsState())
        assertFalse(
            DiscordPresencePayloadBuilder.shouldSkipUpdate(
                force = false,
                gatewayReady = true,
                trackId = "trackB",
                isPlaying = true,
                settingsSignature = sig,
                lastTrackId = "trackA",
                lastPlaying = true,
                lastSettingsSignature = sig,
                lastAnchorEpochMs = 10_000L,
                lastAnchorPositionMs = 30_000L,
                nowEpochMs = 10_500L,
                currentPositionMs = 0L
            )
        )
    }
}

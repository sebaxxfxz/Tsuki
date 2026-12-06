package com.example.tsuki.discord

import com.example.tsuki.domain.model.MediaTrack
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.abs

object DiscordPresencePayloadBuilder {

    const val SEEK_RESYNC_THRESHOLD_MS = 4_000L

    fun buildActivity(
        track: MediaTrack,
        positionMs: Long,
        durationMs: Long,
        isPlaying: Boolean,
        settings: DiscordSettingsState,
        defaultApplicationId: String,
        nowEpochMs: Long,
        resolvedLargeImage: String? = null,
        resolvedSmallImage: String? = null
    ): DiscordPresenceActivity? {
        if (!isPlaying && !settings.showWhenPaused) {
            return null
        }

        val rawTitle = track.title.trim().ifBlank { "Tsuki" }
        val details = clampDiscordText(rawTitle, fallback = rawTitle)

        val rawArtist = track.artist.trim()
        val stateRaw = if (rawArtist.isNotBlank()) "$rawArtist • Tsuki" else "Tsuki"
        val state = clampDiscordText(stateRaw, fallback = "Tsuki")

        val effectiveDurationMs = when {
            durationMs > 0L -> durationMs
            track.durationMs > 0L -> track.durationMs
            track.effectiveDurationSeconds > 0 -> track.effectiveDurationSeconds * 1000L
            else -> 0L
        }

        val safePosMs = positionMs.coerceAtLeast(0L)
        val timestamps = if (!settings.showTimestamps) {
            DiscordPresenceTimestamps()
        } else if (isPlaying && effectiveDurationMs > 0L) {
            val start = (nowEpochMs - safePosMs).coerceAtLeast(0L)
            DiscordPresenceTimestamps(
                startMs = start,
                endMs = start + effectiveDurationMs
            )
        } else {
            val start = (nowEpochMs - safePosMs).coerceAtLeast(0L)
            DiscordPresenceTimestamps(startMs = start, endMs = null)
        }

        val albumText = track.album.trim().ifBlank { rawTitle }
        val largeText = clampDiscordText(albumText, fallback = rawTitle)
        val smallText = if (isPlaying) "Tsuki" else "Pausado • Tsuki"

        return DiscordPresenceActivity(
            applicationId = defaultApplicationId,
            name = "Tsuki",
            type = DiscordActivityType.LISTENING,
            details = details,
            state = state,
            assets = DiscordPresenceAssets(
                largeImage = resolvedLargeImage,
                largeText = largeText,
                smallImage = resolvedSmallImage,
                smallText = smallText
            ),
            timestamps = timestamps,
            onlineStatus = settings.onlineStatus
        )
    }

    fun serializePresenceUpdate(activity: DiscordPresenceActivity): String {
        val activityJson = buildJsonObject {
            put("name", activity.name)
            put("type", activity.type.code)
            activity.details?.let { put("details", it) }
            activity.state?.let { put("state", it) }
            put("application_id", activity.applicationId)

            val startMs = activity.timestamps.startMs
            val endMs = activity.timestamps.endMs
            if (startMs != null || endMs != null) {
                put(
                    "timestamps",
                    buildJsonObject {
                        startMs?.let { put("start", it) }
                        endMs?.let { put("end", it) }
                    }
                )
            }

            val hasAssets = activity.assets.largeImage != null ||
                activity.assets.largeText != null ||
                activity.assets.smallImage != null ||
                activity.assets.smallText != null
            if (hasAssets) {
                put(
                    "assets",
                    buildJsonObject {
                        activity.assets.largeImage?.let { put("large_image", it) }
                        activity.assets.largeText?.let { put("large_text", it) }
                        activity.assets.smallImage?.let { put("small_image", it) }
                        activity.assets.smallText?.let { put("small_text", it) }
                    }
                )
            }

            put("platform", "android")
        }

        val payload = buildJsonObject {
            put("activities", buildJsonArray { add(activityJson) })
            put("afk", false)
            put("since", JsonNull)
            put("status", activity.onlineStatus.wireValue)
        }
        return payload.toString()
    }

    fun serializeClearPresence(status: DiscordOnlineStatus = DiscordOnlineStatus.ONLINE): String {
        return buildJsonObject {
            put("activities", buildJsonArray {})
            put("afk", false)
            put("since", JsonNull)
            put("status", status.wireValue)
        }.toString()
    }

    fun shouldSkipUpdate(
        force: Boolean,
        gatewayReady: Boolean,
        trackId: String,
        isPlaying: Boolean,
        settingsSignature: String,
        lastTrackId: String?,
        lastPlaying: Boolean?,
        lastSettingsSignature: String?,
        lastAnchorEpochMs: Long,
        lastAnchorPositionMs: Long,
        nowEpochMs: Long,
        currentPositionMs: Long
    ): Boolean {
        if (force || !gatewayReady) return false
        if (trackId != lastTrackId || isPlaying != lastPlaying || settingsSignature != lastSettingsSignature) {
            return false
        }
        if (!isPlaying) return true
        val elapsedSinceAnchor = (nowEpochMs - lastAnchorEpochMs).coerceAtLeast(0L)
        val expectedPosMs = lastAnchorPositionMs + elapsedSinceAnchor
        return abs(expectedPosMs - currentPositionMs) < SEEK_RESYNC_THRESHOLD_MS
    }

    fun settingsSignature(settings: DiscordSettingsState): String {
        return listOf(
            settings.enabled,
            settings.showWhenPaused,
            settings.showTimestamps,
            settings.onlineStatus.wireValue
        ).joinToString("|")
    }

    private fun clampDiscordText(raw: String, fallback: String): String {
        val trimmed = raw.trim().ifBlank { fallback.trim() }.ifBlank { "Tsuki" }
        val safe = if (trimmed.length < 2) trimmed.padEnd(2, ' ') else trimmed
        return safe.take(128)
    }
}

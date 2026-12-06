package com.example.tsuki.discord

import androidx.compose.runtime.Immutable

enum class DiscordActivityType(val code: Int) {
    PLAYING(0),
    STREAMING(1),
    LISTENING(2),
    WATCHING(3),
    COMPETING(5)
}

enum class DiscordOnlineStatus(val wireValue: String) {
    ONLINE("online"),
    IDLE("idle"),
    DND("dnd");

    companion object {
        fun fromWire(value: String?): DiscordOnlineStatus =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: ONLINE
    }
}

@Immutable
data class DiscordPresenceAssets(
    val largeImage: String? = null,
    val largeText: String? = null,
    val smallImage: String? = null,
    val smallText: String? = null
)

@Immutable
data class DiscordPresenceTimestamps(
    val startMs: Long? = null,
    val endMs: Long? = null
)

@Immutable
data class DiscordPresenceActivity(
    val applicationId: String,
    val name: String,
    val type: DiscordActivityType,
    val details: String?,
    val state: String?,
    val assets: DiscordPresenceAssets = DiscordPresenceAssets(),
    val timestamps: DiscordPresenceTimestamps = DiscordPresenceTimestamps(),
    val onlineStatus: DiscordOnlineStatus = DiscordOnlineStatus.ONLINE
)

@Immutable
data class DiscordAccountInfo(
    val id: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String?
)

@Immutable
data class DiscordSettingsState(
    val token: String = "",
    val username: String = "",
    val displayName: String = "",
    val avatarUrl: String = "",
    val enabled: Boolean = true,
    val showWhenPaused: Boolean = false,
    val showTimestamps: Boolean = true,
    val onlineStatus: DiscordOnlineStatus = DiscordOnlineStatus.ONLINE
) {
    val isConnected: Boolean
        get() = token.isNotBlank()
}

enum class DiscordConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

@Immutable
data class DiscordRuntimeState(
    val status: DiscordConnectionStatus = DiscordConnectionStatus.DISCONNECTED,
    val lastError: String? = null,
    val lastTrackTitle: String? = null
)

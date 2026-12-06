package com.example.tsuki.spotify

enum class SpotifyResourceType(val pathSegment: String) {
    PLAYLIST("playlist"),
    ALBUM("album"),
    TRACK("track")
}

data class SpotifyResource(
    val type: SpotifyResourceType,
    val id: String
)

object SpotifyUrlParser {
    private val URL_EXTRACT_REGEX = Regex(
        """(https?://(?:open\.spotify\.com|spotify\.link|spoti\.fi)/[^\s]+|spotify:(?:playlist|album|track):[A-Za-z0-9]+)"""
    )
    private val WEB_PATH_REGEX = Regex(
        """open\.spotify\.com/(?:intl-[a-z-]+/)?(playlist|album|track)/([A-Za-z0-9]+)"""
    )
    private val URI_REGEX = Regex(
        """^spotify:(playlist|album|track):([A-Za-z0-9]+)$"""
    )
    private val SHORT_HOST_REGEX = Regex(
        """^https?://(?:spotify\.link|spoti\.fi)/[A-Za-z0-9_-]+"""
    )
    private val BARE_ID_REGEX = Regex("""^[A-Za-z0-9]{16,26}$""")

    fun extractUrlFromText(text: String): String? {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return null
        val match = URL_EXTRACT_REGEX.find(cleaned) ?: return null
        return match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '>')
    }

    fun isShortSpotifyLink(input: String): Boolean {
        return SHORT_HOST_REGEX.containsMatchIn(input.trim())
    }

    fun parse(input: String): SpotifyResource? {
        val candidate = extractUrlFromText(input) ?: input.trim()
        if (candidate.isEmpty()) return null

        URI_REGEX.find(candidate)?.let { m ->
            val type = typeFromSegment(m.groupValues[1]) ?: return null
            return SpotifyResource(type, m.groupValues[2])
        }

        WEB_PATH_REGEX.find(candidate)?.let { m ->
            val type = typeFromSegment(m.groupValues[1]) ?: return null
            return SpotifyResource(type, m.groupValues[2])
        }

        if (BARE_ID_REGEX.matches(candidate)) {
            return SpotifyResource(SpotifyResourceType.PLAYLIST, candidate)
        }

        return null
    }

    private fun typeFromSegment(segment: String): SpotifyResourceType? {
        return when (segment.lowercase()) {
            "playlist" -> SpotifyResourceType.PLAYLIST
            "album" -> SpotifyResourceType.ALBUM
            "track" -> SpotifyResourceType.TRACK
            else -> null
        }
    }
}

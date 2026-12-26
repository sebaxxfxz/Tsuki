package com.example.tsuki.data.local

import com.example.tsuki.domain.model.MediaTrack
import kotlinx.coroutines.flow.first

data class AiFilterConfig(
    val detectAi: Boolean = true,
    val hiddenArtists: Set<String> = emptySet()
) {
    companion object {
        val OFF = AiFilterConfig(detectAi = false)
    }
}

object AiContentFilter {
    private val knownAiArtists = setOf("the velvet sundown", "breaking rust", "xania monet", "aventhis")
    private val aiTools = setOf("suno", "suno ai", "udio", "udio ai")
    private val nonWord = Regex("[^\\p{L}\\p{N}]+")
    private val artistSeparator = Regex("[,•]|\\b(?:feat|ft)\\b\\.?", RegexOption.IGNORE_CASE)
    private val topicSuffix = Regex("\\s+-\\s+topic$", RegexOption.IGNORE_CASE)
    private val aiPhrases = listOf(
        "\\bai[ -](?:voice[ -])?covers?\\b",
        "\\bai[ -]generated\\b",
        "\\bgenerad[oa] (?:por|con) (?:ia|inteligencia artificial)\\b",
        "\\bcover (?:hecho )?(?:por|con) (?:ia|inteligencia artificial)\\b",
        "\\b(?:made|created|generated) (?:with|by|using) (?:ai|suno|udio)\\b",
        "\\b(?:suno|udio)[ .]ai\\b",
        "[(\\[]\\s*(?:suno|udio)(?:\\s+v?\\d+(?:\\.\\d+)?)?\\s*[)\\]]"
    ).map { Regex(it, RegexOption.IGNORE_CASE) }

    fun isLikelyAiTrack(track: MediaTrack, config: AiFilterConfig = AiFilterConfig()): Boolean {
        val credits = credits(track.artist)
        val hidden = config.hiddenArtists.any { entry ->
            val channelId = entry.substringBefore('|')
            (channelId.isNotBlank() && channelId == track.channelId) || normalize(artistName(entry)) in credits
        }
        if (hidden) return true
        if (!config.detectAi) return false
        return credits.any { it in knownAiArtists || it in aiTools } ||
            listOf(track.title, track.album, track.artist).any { text -> aiPhrases.any { it.containsMatchIn(text) } }
    }

    fun filter(tracks: List<MediaTrack>, config: AiFilterConfig): List<MediaTrack> =
        if (!config.detectAi && config.hiddenArtists.isEmpty()) tracks
        else tracks.filterNot { isLikelyAiTrack(it, config) }

    fun hiddenEntry(track: MediaTrack): String? {
        val name = track.artist.split(artistSeparator).first().trim().replace(topicSuffix, "")
        return if (normalize(name).isEmpty()) null else hiddenEntry(name, track.channelId)
    }

    fun hiddenEntry(name: String, channelId: String? = null): String = "${channelId.orEmpty()}|${name.trim()}"

    fun artistName(entry: String): String = entry.substringAfter('|')

    fun credits(artist: String): Set<String> =
        (listOf(artist) + artist.split(artistSeparator)).map(::normalize).filter { it.isNotEmpty() }.toSet()

    private fun normalize(text: String): String =
        text.trim().replace(topicSuffix, "").lowercase().replace(nonWord, " ").trim()
}

suspend fun HomePreferences.withoutAi(tracks: List<MediaTrack>): List<MediaTrack> =
    AiContentFilter.filter(tracks, aiFilterConfig.first())

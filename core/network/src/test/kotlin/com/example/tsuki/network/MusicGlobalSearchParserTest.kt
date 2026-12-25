package com.example.tsuki.network

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicGlobalSearchParserTest {

    private fun column(text: String) =
        """{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$text"}]}}}"""

    private fun row(id: String, type: String, vararg columns: String) =
        """{"musicResponsiveListItemRenderer":{"flexColumns":[${columns.joinToString(",") { column(it) }}],
        "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{"musicPlayButtonRenderer":{"playNavigationEndpoint":
        {"watchEndpoint":{"videoId":"$id","watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":
        {"musicVideoType":"MUSIC_VIDEO_TYPE_$type"}}}}}}}}}}"""

    @Test
    fun artistCardSongsKeepArtistAndPlaysAndEpisodesAreSkipped() {
        val page = MusicSearchParser.parseMusicGlobalSearchPage(
            Json.parseToJsonElement(
                """{"contents":{"tabbedSearchResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
                {"musicCardShelfRenderer":{"title":{"runs":[{"text":"Shakira","navigationEndpoint":{"browseEndpoint":{"browseId":"UC123"}}}]},
                "contents":[${row("aaaaaaaaaaa", "ATV", "Soltera", "684 M reproducciones")}]}},
                {"musicShelfRenderer":{"contents":[${row("bbbbbbbbbbb", "PODCAST_EPISODE", "Historia de Shakira", "6 jun 2025")},
                ${row("ccccccccccc", "ATV", "Antología", "Shakira", "619 M reproducciones")}]}}
                ]}}}}]}}}"""
            )
        )
        assertEquals(
            listOf(Triple("Soltera", "Shakira", 684_000_000L), Triple("Antología", "Shakira", 619_000_000L)),
            page.songs.map { Triple(it.title, it.artist, it.viewCount) }
        )
    }
}

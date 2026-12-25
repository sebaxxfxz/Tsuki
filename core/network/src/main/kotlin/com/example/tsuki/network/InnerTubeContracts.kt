package com.example.tsuki.network

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.search.MusicSearchPage
import com.example.tsuki.search.VideoSearchPage
import kotlinx.serialization.json.JsonElement

interface InnerTubeSearchApi {
    suspend fun searchMusic(
        query: String,
        filter: MusicSearchFilter = MusicSearchFilter.SONGS,
        visitorData: String? = null,
        cookie: String? = null
    ): List<MediaTrack>
    suspend fun searchMusicTyped(
        query: String,
        visitorData: String? = null,
        cookie: String? = null,
        throwOnAllFailed: Boolean = false
    ): MusicTypedSearchResult
    suspend fun searchMusicPage(
        query: String,
        filter: MusicSearchFilter,
        continuation: String? = null,
        visitorData: String? = null,
        cookie: String? = null
    ): MusicSearchPage
    suspend fun searchVideosWeb(
        query: String,
        params: String? = null,
        continuation: String? = null,
        visitorData: String? = null,
        cookie: String? = null,
        dataSyncId: String? = null
    ): VideoSearchPage
    suspend fun fetchMusicSearchSuggestionsRaw(query: String): JsonElement?
}

interface InnerTubeBrowseApi {
    suspend fun fetchGuestHomeFeed(visitorData: String? = null): TSukiHomeFeed
    suspend fun fetchMusicExploreFeed(
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null,
        kind: String = "explore"
    ): List<TSukiFeedSection>
    suspend fun fetchPlaylistTracks(
        playlistId: String,
        cookie: String = "",
        visitorData: String? = null,
        dataSyncId: String? = null,
        maxTracks: Int = Int.MAX_VALUE
    ): List<MediaTrack>
    suspend fun fetchAlbumTracks(
        browseId: String,
        visitorData: String? = null,
        cookie: String? = null
    ): AlbumDetail?
    suspend fun fetchForYouVideos(
        cookie: String,
        visitorData: String? = null,
        continuation: String? = null,
        dataSyncId: String? = null
    ): ForYouPage
}

interface InnerTubePlayerApi {
    suspend fun fetchMixTracks(seedId: String): List<MediaTrack>
    suspend fun fetchRelatedTracks(videoId: String, visitorData: String? = null): List<MediaTrack>
    suspend fun fetchRelatedVideos(videoId: String, visitorData: String? = null): List<MediaTrack>
    suspend fun fetchPlayerAudioConfig(videoId: String): TSukiInnerTubeClient.PlayerAudioConfig?
    fun getCachedLoudnessDb(videoId: String): Double?
    fun cacheLoudnessDb(videoId: String, loudnessDb: Double): Unit
}

interface InnerTubeChannelApi {
    suspend fun fetchChannelMetadata(channelId: String): TSukiInnerTubeClient.ChannelMetadata?
    suspend fun fetchChannelPlaylists(channelId: String): List<TSukiInnerTubeClient.ChannelPlaylist>
    suspend fun fetchChannelVideos(
        channelId: String,
        maxPages: Int = 10,
        onPageLoaded: suspend (List<MediaTrack>) -> Unit = {}
    ): List<MediaTrack>
}

interface InnerTubeMutationsApi {
    suspend fun setChannelSubscribed(
        channelId: String,
        subscribe: Boolean,
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): Boolean
    suspend fun setVideoRating(
        videoId: String,
        rating: String,
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): Boolean
    suspend fun setLikedVideo(
        videoId: String,
        liked: Boolean,
        cookie: String,
        visitorData: String? = null
    ): Boolean
}

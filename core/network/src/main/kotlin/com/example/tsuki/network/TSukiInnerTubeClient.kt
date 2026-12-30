package com.example.tsuki.network

import com.example.tsuki.artist.ArtistLoadResult
import com.example.tsuki.artist.ArtistPage
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.search.MusicSearchPage
import com.example.tsuki.search.VideoSearchPage
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

class TSukiInnerTubeClient() :
    InnerTubeSearchApi,
    InnerTubeBrowseApi,
    InnerTubePlayerApi,
    InnerTubeChannelApi,
    InnerTubeMutationsApi {

    companion object {
        @Volatile private var shared: TSukiInnerTubeClient? = null

        fun registerShared(instance: TSukiInnerTubeClient) {
            shared = instance
        }

        fun getInstance(): TSukiInnerTubeClient =
            shared ?: synchronized(this) {
                shared ?: TSukiInnerTubeClient().also { shared = it }
            }
    }

    private val http = InnerTubeHttp()
    private val searchClient = SearchInnerTubeClient(http)
    private val channelClient = ChannelInnerTubeClient(http)
    private val playerClient = PlayerInnerTubeClient(http, channelClient)
    private val lyricsClient = LyricsInnerTubeClient(http)
    private val browseClient = BrowseInnerTubeClient(http)

    val artistCache: ArtistCache
        get() = browseClient.artistCache

    @Serializable
    data class ChannelPlaylist(
        val id: String,
        val title: String,
        val thumbnailUrl: String? = null,
        val videoCountText: String? = null
    )

    @Serializable
    enum class ChannelTabKind { HOME, VIDEOS, SHORTS, LIVE, PLAYLISTS, ABOUT }

    @Serializable
    data class ChannelLink(
        val title: String,
        val url: String
    )

    @Serializable
    data class ChannelHomeShelf(
        val title: String,
        val tracks: List<MediaTrack>,
        val isShortsShelf: Boolean = false
    )

    @Serializable
    data class ChannelTabEndpoint(
        val kind: ChannelTabKind,
        val title: String,
        val browseId: String,
        val params: String? = null
    )

    @Serializable
    data class ChannelSortChip(
        val title: String,
        val continuationToken: String,
        val isSelected: Boolean = false
    )

    @Serializable
    data class ChannelMetadata(
        val title: String,
        val avatarUrl: String? = null,
        val bannerUrl: String? = null,
        val subscriberText: String? = null,
        val videoCountText: String? = null,
        val description: String? = null,
        val handle: String? = null,
        val viewCountText: String? = null,
        val joinedDateText: String? = null,
        val country: String? = null,
        val links: List<ChannelLink> = emptyList(),
        val aboutContinuationToken: String? = null,
        val availableTabs: List<ChannelTabEndpoint> = emptyList(),
        val homeShelves: List<ChannelHomeShelf> = emptyList()
    )

    data class ChannelPlaylistsPage(
        val playlists: List<ChannelPlaylist>,
        val continuation: String? = null
    )

    data class PlayerAudioConfig(
        val loudnessDb: Double?,
        val perceptualLoudnessDb: Double? = null
    )

    data class ChannelVideosPage(
        val tracks: List<MediaTrack>,
        val continuation: String?,
        val sortChips: List<ChannelSortChip> = emptyList()
    )

    @Serializable
    data class YouTubeComment(
        val id: String,
        val author: String,
        val avatarUrl: String? = null,
        val text: String,
        val likesText: String? = null,
        val publishedText: String? = null
    )

    fun clearArtistCache() = browseClient.clearArtistCache()

    fun invalidateArtistCache(browseId: String) = browseClient.invalidateArtistCache(browseId)

    override suspend fun fetchGuestHomeFeed(visitorData: String?): TSukiHomeFeed = browseClient.fetchGuestHomeFeed(visitorData)
    override suspend fun fetchMusicExploreFeed(cookie: String, visitorData: String?, dataSyncId: String?, kind: String): List<TSukiFeedSection> = browseClient.fetchMusicExploreFeed(cookie, visitorData, dataSyncId, kind)
    suspend fun fetchAccountInfo(
        cookie: String,
        visitorData: String? = null
    ): YouTubeAccountInfo? = browseClient.fetchAccountInfo(cookie, visitorData)
    suspend fun fetchPersonalizedHomeFeed(
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): TSukiHomeFeed = browseClient.fetchPersonalizedHomeFeed(cookie, visitorData, dataSyncId)
    suspend fun fetchLikedMusicTracks(
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): List<MediaTrack> = browseClient.fetchLikedMusicTracks(cookie, visitorData, dataSyncId)
    suspend fun fetchMusicPersonalizedFeed(
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null,
        params: String? = null
    ): MusicPersonalizedFeed = browseClient.fetchMusicPersonalizedFeed(cookie, visitorData, dataSyncId, params)
    suspend fun fetchMusicHomeContinuation(
        continuation: String,
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): MusicPersonalizedFeed = browseClient.fetchMusicHomeContinuation(continuation, cookie, visitorData, dataSyncId)
    suspend fun fetchUserPlaylists(
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): List<TSukiPlaylist> = browseClient.fetchUserPlaylists(cookie, visitorData, dataSyncId)
    suspend fun fetchMusicHistory(
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): List<MediaTrack> = browseClient.fetchMusicHistory(cookie, visitorData, dataSyncId)
    override suspend fun fetchPlaylistTracks(playlistId: String, cookie: String, visitorData: String?, dataSyncId: String?, maxTracks: Int): List<MediaTrack> = browseClient.fetchPlaylistTracks(playlistId, cookie, visitorData, dataSyncId, maxTracks)
    override suspend fun fetchAlbumTracks(browseId: String, visitorData: String?, cookie: String?): AlbumDetail? = browseClient.fetchAlbumTracks(browseId, visitorData, cookie)
    suspend fun fetchArtistPage(
        browseId: String,
        accountKey: String,
        visitorData: String? = null,
        cookie: String? = null,
        isOnline: Boolean = true,
        forceRefresh: Boolean = false
    ): ArtistLoadResult = browseClient.fetchArtistPage(browseId, accountKey, visitorData, cookie, isOnline, forceRefresh)
    suspend fun fetchArtistContent(
        browseId: String,
        visitorData: String? = null,
        cookie: String? = null
    ): ArtistPage? = browseClient.fetchArtistContent(browseId, visitorData, cookie)
    override suspend fun fetchForYouVideos(cookie: String, visitorData: String?, continuation: String?, dataSyncId: String?): ForYouPage = browseClient.fetchForYouVideos(cookie, visitorData, continuation, dataSyncId)
    suspend fun fetchSubscriptionsFeed(
        cookie: String,
        visitorData: String? = null,
        continuation: String? = null,
        dataSyncId: String? = null
    ): ForYouPage = browseClient.fetchSubscriptionsFeed(cookie, visitorData, continuation, dataSyncId)
    suspend fun fetchAccountSubscriptions(
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): List<TSukiAccountChannel> = browseClient.fetchAccountSubscriptions(cookie, visitorData, dataSyncId)
    override suspend fun setChannelSubscribed(channelId: String, subscribe: Boolean, cookie: String, visitorData: String?, dataSyncId: String?): Boolean = browseClient.setChannelSubscribed(channelId, subscribe, cookie, visitorData, dataSyncId)
    override suspend fun setVideoRating(videoId: String, rating: String, cookie: String, visitorData: String?, dataSyncId: String?): Boolean = browseClient.setVideoRating(videoId, rating, cookie, visitorData, dataSyncId)
    suspend fun setPlaylistRating(playlistId: String, liked: Boolean, cookie: String, visitorData: String? = null, dataSyncId: String? = null): Boolean = browseClient.setPlaylistRating(playlistId, liked, cookie, visitorData, dataSyncId)
    override suspend fun setLikedVideo(videoId: String, liked: Boolean, cookie: String, visitorData: String?): Boolean = browseClient.setLikedVideo(videoId, liked, cookie, visitorData)
    suspend fun createYTMPlaylist(
        title: String,
        videoIds: List<String>,
        cookie: String,
        visitorData: String? = null,
        onProgress: ((Int, Int) -> Unit)? = null
    ): String? = browseClient.createYTMPlaylist(title, videoIds, cookie, visitorData, onProgress)
    override suspend fun searchMusic(query: String, filter: MusicSearchFilter, visitorData: String?, cookie: String?): List<MediaTrack> = searchClient.searchMusic(query, filter, visitorData, cookie)
    override suspend fun searchMusicTyped(query: String, visitorData: String?, cookie: String?, throwOnAllFailed: Boolean): MusicTypedSearchResult = searchClient.searchMusicTyped(query, visitorData, cookie, throwOnAllFailed)
    suspend fun searchCommunityPlaylists(
        query: String,
        visitorData: String? = null,
        cookie: String? = null
    ): List<TSukiPlaylist> = searchClient.searchCommunityPlaylists(query, visitorData, cookie)
    suspend fun searchArtists(
        query: String,
        visitorData: String? = null,
        cookie: String? = null
    ): List<MusicArtistItem> = searchClient.searchArtists(query, visitorData, cookie)
    suspend fun searchAlbums(
        query: String,
        visitorData: String? = null,
        cookie: String? = null
    ): List<MusicAlbumItem> = searchClient.searchAlbums(query, visitorData, cookie)
    override suspend fun searchVideosWeb(query: String, params: String?, continuation: String?, visitorData: String?, cookie: String?, dataSyncId: String?): VideoSearchPage = searchClient.searchVideosWeb(query, params, continuation, visitorData, cookie, dataSyncId)
    override suspend fun searchMusicPage(query: String, filter: MusicSearchFilter, continuation: String?, visitorData: String?, cookie: String?): MusicSearchPage = searchClient.searchMusicPage(query, filter, continuation, visitorData, cookie)
    suspend fun searchMusicGlobal(query: String, visitorData: String? = null, cookie: String? = null): MusicSearchPage = searchClient.searchMusicGlobal(query, visitorData, cookie)
    override suspend fun fetchMusicSearchSuggestionsRaw(query: String): JsonElement? = searchClient.fetchMusicSearchSuggestionsRaw(query)
    suspend fun fetchGoogleSuggestRaw(query: String, hl: String = http.getClientHl()): String? = searchClient.fetchGoogleSuggestRaw(query, hl)
    suspend fun fetchMoodsAndGenres(visitorData: String? = null, cookie: String? = null): List<MusicMoodGenreItem> = searchClient.fetchMoodsAndGenres(visitorData, cookie)
    suspend fun fetchMoodCategoryArtwork(params: String, visitorData: String? = null, cookie: String? = null): String? = searchClient.fetchMoodCategoryArtwork(params, visitorData, cookie)
    fun parseMoodsAndGenres(root: JsonElement): List<MusicMoodGenreItem> = MusicSearchParser.parseMoodsAndGenres(root)
    fun parseFirstCategoryArtwork(root: JsonElement): String? = MusicSearchParser.parseFirstCategoryArtwork(root)
    override suspend fun fetchChannelPlaylists(channelId: String): List<ChannelPlaylist> = channelClient.fetchChannelPlaylists(channelId)
    suspend fun fetchYouTubePlaylistVideos(playlistId: String): List<MediaTrack> = channelClient.fetchYouTubePlaylistVideos(playlistId)
    override suspend fun fetchChannelMetadata(channelId: String): ChannelMetadata? = channelClient.fetchChannelMetadata(channelId)
    suspend fun fetchChannelAbout(channelId: String, continuationToken: String? = null): ChannelMetadata? = channelClient.fetchChannelAbout(channelId, continuationToken)
    suspend fun fetchChannelTabPage(
        channelId: String,
        tab: ChannelTabKind,
        tabParams: String? = null,
        continuation: String? = null
    ): ChannelVideosPage = channelClient.fetchChannelTabPage(channelId, tab, tabParams, continuation)
    suspend fun fetchChannelPlaylistsPage(
        channelId: String,
        tabParams: String? = null,
        continuation: String? = null
    ): ChannelPlaylistsPage = channelClient.fetchChannelPlaylistsPage(channelId, tabParams, continuation)
    override suspend fun fetchChannelVideos(channelId: String, maxPages: Int, onPageLoaded: suspend (List<MediaTrack>) -> Unit): List<MediaTrack> = channelClient.fetchChannelVideos(channelId, maxPages, onPageLoaded)
    override suspend fun fetchMixTracks(seedId: String): List<MediaTrack> = playerClient.fetchMixTracks(seedId)
    override suspend fun fetchRelatedTracks(videoId: String, visitorData: String?): List<MediaTrack> = playerClient.fetchRelatedTracks(videoId, visitorData)
    suspend fun fetchRadioBatch(
        videoId: String,
        continuation: String? = null,
        playlistId: String? = null,
        visitorData: String? = null
    ): RadioTracksBatch = playerClient.fetchRadioBatch(videoId, continuation, playlistId, visitorData)
    fun parseWatchNextRadioBatch(root: JsonElement): Pair<RadioTracksBatch, String?> = playerClient.parseWatchNextRadioBatch(root)
    override suspend fun fetchRelatedVideos(videoId: String, visitorData: String?): List<MediaTrack> = playerClient.fetchRelatedVideos(videoId, visitorData)
    override fun getCachedLoudnessDb(videoId: String): Double? = playerClient.getCachedLoudnessDb(videoId)
    override fun cacheLoudnessDb(videoId: String, loudnessDb: Double): Unit = playerClient.cacheLoudnessDb(videoId, loudnessDb)
    override suspend fun fetchPlayerAudioConfig(videoId: String): PlayerAudioConfig? = playerClient.fetchPlayerAudioConfig(videoId)
    suspend fun fetchVideoDescription(videoId: String): String? = playerClient.fetchVideoDescription(videoId)
    suspend fun fetchComments(videoId: String, visitorData: String? = null, cookie: String? = null): List<YouTubeComment> = playerClient.fetchComments(videoId, visitorData, cookie)
    suspend fun fetchSimilarBlocks(
        seedTracks: List<MediaTrack>,
        visitorData: String? = null,
        maxBlocks: Int = 5,
        perBlock: Int = 8
    ): List<Pair<String, List<MediaTrack>>> = playerClient.fetchSimilarBlocks(seedTracks, visitorData, maxBlocks, perBlock)
    suspend fun fetchLyricsForVideo(
        videoId: String,
        cookie: String? = null,
        visitorData: String? = null,
        dataSyncId: String? = null
    ): String? = lyricsClient.fetchLyricsForVideo(videoId, cookie, visitorData, dataSyncId)

    fun sanitizeDataSyncId(dataSyncId: String?): String? = http.sanitizeDataSyncId(dataSyncId)
    fun parseChannelMetadata(response: JsonElement, fallbackName: String): ChannelMetadata = ChannelInnerTubeParser.parseChannelMetadata(response, fallbackName)
    fun parseChannelAboutResponse(root: JsonObject): ChannelMetadata = ChannelInnerTubeParser.parseChannelAboutResponse(root)
    fun parseChannelPlaylists(root: JsonElement): List<ChannelPlaylist> = ChannelInnerTubeParser.parseChannelPlaylists(root)
    fun parseChannelTabResponse(
        root: JsonObject,
        tab: ChannelTabKind,
        isContinuation: Boolean
    ): ChannelVideosPage = ChannelInnerTubeParser.parseChannelTabResponse(root, tab, isContinuation)
    fun parseAlbumBrowse(root: JsonElement): AlbumDetail? = AlbumArtistParser.parseAlbumBrowse(root)
    fun parseArtistBrowse(root: JsonElement, browseId: String = ""): ArtistPage? = AlbumArtistParser.parseArtistBrowse(root, browseId)
    fun parseWebGridFeedResponse(root: JsonObject, isContinuation: Boolean): ForYouPage = BrowseFeedParser.parseWebGridFeedResponse(root, isContinuation)
    fun parseAccountChannels(response: JsonElement): List<TSukiAccountChannel> = BrowseFeedParser.parseAccountChannels(response)
    fun parseFEChannelsResponse(root: JsonObject): Pair<List<TSukiAccountChannel>, String?> = BrowseFeedParser.parseFEChannelsResponse(root)
    fun parseMusicSearchPage(root: JsonElement, filter: MusicSearchFilter): MusicSearchPage = MusicSearchParser.parseMusicSearchPage(root, filter)
    fun parseTypedSearchResults(root: JsonElement): List<MusicSearchResult> = MusicSearchParser.parseTypedSearchResults(root)
    fun parseMusicRendererTyped(renderer: JsonObject, sectionTitle: String): MusicSearchResult? = MusicSearchParser.parseMusicRendererTyped(renderer, sectionTitle)
    fun parseVideoSearchPage(root: JsonElement): VideoSearchPage = VideoSearchParser.parseVideoSearchPage(root)
}

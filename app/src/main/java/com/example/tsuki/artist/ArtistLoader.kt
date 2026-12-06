package com.example.tsuki.artist

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.network.ArtistCache
import kotlinx.coroutines.CancellationException

sealed interface ArtistBrowseOutcome {
    data class Success(val page: ArtistPage) : ArtistBrowseOutcome
    data object NetworkError : ArtistBrowseOutcome
    data object ParseError : ArtistBrowseOutcome
}

interface ArtistRemoteFetcher {
    suspend fun fetchArtistBrowse(
        browseId: String,
        visitorData: String?,
        cookie: String?
    ): ArtistBrowseOutcome

    suspend fun fetchTopSongsPlaylist(
        playlistId: String,
        visitorData: String?,
        cookie: String?
    ): List<MediaTrack>
}

class ArtistLoader(
    private val fetcher: ArtistRemoteFetcher,
    private val cache: ArtistCache
) {
    suspend fun load(
        browseId: String,
        accountKey: String,
        visitorData: String?,
        cookie: String?,
        isOnline: Boolean,
        forceRefresh: Boolean = false
    ): ArtistLoadResult {
        if (browseId.isBlank()) {
            return ArtistLoadResult.Failure(ArtistError.PARSE)
        }
        if (forceRefresh) {
            cache.invalidate(browseId)
        } else {
            cache.get(browseId, accountKey)?.let { cached ->
                return ArtistLoadResult.Success(cached, fromCache = true)
            }
        }
        if (!isOnline) {
            return ArtistLoadResult.Failure(ArtistError.NETWORK)
        }

        val browseOutcome = try {
            fetcher.fetchArtistBrowse(browseId, visitorData, cookie)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ArtistBrowseOutcome.NetworkError
        }

        val parsed = when (browseOutcome) {
            is ArtistBrowseOutcome.Success -> browseOutcome.page
            ArtistBrowseOutcome.NetworkError -> return ArtistLoadResult.Failure(ArtistError.NETWORK)
            ArtistBrowseOutcome.ParseError -> return ArtistLoadResult.Failure(ArtistError.PARSE)
        }

        val resolvedTopSongs = if (!parsed.topSongsPlaylistId.isNullOrBlank()) {
            val fromPlaylist = try {
                fetcher.fetchTopSongsPlaylist(parsed.topSongsPlaylistId, visitorData, cookie)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            if (fromPlaylist.isNotEmpty()) fromPlaylist else parsed.topSongs
        } else {
            parsed.topSongs
        }

        val finalTopSongs = ArtistReleaseClassifier.normalizeTopSongs(resolvedTopSongs, MAX_TOP_SONGS)
        val finalReleases = ArtistReleaseClassifier.dedupeReleases(parsed.releases)

        if (finalTopSongs.isEmpty() && finalReleases.isEmpty()) {
            return ArtistLoadResult.Failure(ArtistError.EMPTY)
        }

        val finalPage = parsed.copy(
            browseId = parsed.browseId.ifBlank { browseId },
            topSongs = finalTopSongs,
            releases = finalReleases
        )
        cache.put(browseId, accountKey, finalPage)
        return ArtistLoadResult.Success(finalPage, fromCache = false)
    }

    companion object {
        const val MAX_TOP_SONGS = 25
    }
}

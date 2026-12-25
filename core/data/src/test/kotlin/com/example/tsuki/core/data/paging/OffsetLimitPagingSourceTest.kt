package com.example.tsuki.core.data.paging

import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.example.tsuki.core.data.db.dao.ArtistAlbumRow
import com.example.tsuki.core.data.db.dao.AudioEventAggregateRow
import com.example.tsuki.core.data.db.dao.FavoriteDao
import com.example.tsuki.core.data.db.dao.LocalPlaylistCountRow
import com.example.tsuki.core.data.db.dao.LocalPlaylistDao
import com.example.tsuki.core.data.db.dao.LocalPlaylistSummaryRow
import com.example.tsuki.core.data.db.dao.RollupUpdatedRow
import com.example.tsuki.core.data.db.dao.TimeBucketRow
import com.example.tsuki.core.data.db.dao.WatchHistoryDao
import com.example.tsuki.core.data.db.entities.FavoriteEntity
import com.example.tsuki.core.data.db.entities.LocalPlaylistEntity
import com.example.tsuki.core.data.db.entities.LocalPlaylistSongEntity
import com.example.tsuki.core.data.db.entities.MonthlyRollupEntity
import com.example.tsuki.core.data.db.entities.PlayEventEntity
import com.example.tsuki.core.data.db.entities.WatchHistoryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OffsetLimitPagingSourceTest {

    @Test
    fun loadsSequentialPagesAndStopsAtEnd() = runBlocking {
        val dataset = (1..5).map { "item-$it" }
        val source = OffsetLimitPagingSource { limit, offset ->
            dataset.drop(offset).take(limit)
        }

        val page1 = source.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 2, placeholdersEnabled = false))
        assertTrue(page1 is PagingSource.LoadResult.Page)
        page1 as PagingSource.LoadResult.Page
        assertEquals(listOf("item-1", "item-2"), page1.data)
        assertNull(page1.prevKey)
        assertEquals(2, page1.nextKey)

        val page2 = source.load(PagingSource.LoadParams.Append(key = 2, loadSize = 2, placeholdersEnabled = false))
        assertTrue(page2 is PagingSource.LoadResult.Page)
        page2 as PagingSource.LoadResult.Page
        assertEquals(listOf("item-3", "item-4"), page2.data)
        assertEquals(0, page2.prevKey)
        assertEquals(4, page2.nextKey)

        val page3 = source.load(PagingSource.LoadParams.Append(key = 4, loadSize = 2, placeholdersEnabled = false))
        assertTrue(page3 is PagingSource.LoadResult.Page)
        page3 as PagingSource.LoadResult.Page
        assertEquals(listOf("item-5"), page3.data)
        assertEquals(2, page3.prevKey)
        assertNull(page3.nextKey)
    }

    @Test
    fun returnsEmptyPageWithNullKeysForEmptyDataset() = runBlocking {
        val source = OffsetLimitPagingSource<String> { _, _ -> emptyList() }
        val result = source.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false))
        assertTrue(result is PagingSource.LoadResult.Page)
        result as PagingSource.LoadResult.Page
        assertTrue(result.data.isEmpty())
        assertNull(result.prevKey)
        assertNull(result.nextKey)
    }

    @Test
    fun wrapsExceptionsIntoLoadResultError() = runBlocking {
        val source = OffsetLimitPagingSource<String> { _, _ -> throw IllegalStateException("boom") }
        val result = source.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 10, placeholdersEnabled = false))
        assertTrue(result is PagingSource.LoadResult.Error)
        assertEquals("boom", (result as PagingSource.LoadResult.Error).throwable.message)
    }

    @Test
    fun refreshKeyAlignsAnchorToPageBoundary() {
        val source = OffsetLimitPagingSource<String> { _, _ -> emptyList() }
        val state = PagingState<Int, String>(
            pages = emptyList(),
            anchorPosition = 47,
            config = PagingConfig(pageSize = 20),
            leadingPlaceholderCount = 0
        )
        assertEquals(40, source.getRefreshKey(state))
    }

    @Test
    fun localLibraryPagerQueriesFavoritesHistoryAndPlaylistsBySortAndFilter() = runBlocking {
        val favDao = StubFavoriteDao(
            listOf(
                FavoriteEntity("v1", "Zeta", "Beta", null, 0, 300L),
                FavoriteEntity("v2", "Alpha", "Charlie", null, 0, 200L),
                FavoriteEntity("v3", "Alpha Acoustic", "Alpha", null, 0, 100L)
            )
        )
        val historyDao = StubWatchHistoryDao(
            listOf(
                WatchHistoryEntity("h1", "Recent 1", "A", null, 0, 2, 500L, 1000L),
                WatchHistoryEntity("h2", "Recent 2", "B", null, 0, 1, 400L, 1000L)
            )
        )
        val playlistDao = StubLocalPlaylistDao(
            listOf(
                LocalPlaylistSummaryRow(1L, "Workout", 12, null),
                LocalPlaylistSummaryRow(2L, "Ambient", 25, null)
            )
        )
        val pager = LocalLibraryPager(favDao, historyDao, playlistDao)

        val favResult = pager.createFavoritesPagingSource("alpha", FavoriteSortOrder.TITLE)
            .load(PagingSource.LoadParams.Refresh(null, 10, false)) as PagingSource.LoadResult.Page
        assertEquals(listOf("Alpha", "Alpha Acoustic"), favResult.data.map { it.title })

        val histResult = pager.createWatchHistoryPagingSource()
            .load(PagingSource.LoadParams.Refresh(null, 1, false)) as PagingSource.LoadResult.Page
        assertEquals(listOf("Recent 1"), histResult.data.map { it.title })
        assertEquals(1, histResult.nextKey)

        val plResult = pager.createLocalPlaylistsPagingSource("", PlaylistSortOrder.COUNT)
            .load(PagingSource.LoadParams.Refresh(null, 10, false)) as PagingSource.LoadResult.Page
        assertEquals(listOf("Ambient", "Workout"), plResult.data.map { it.name })
    }

    private class StubFavoriteDao(private val rows: List<FavoriteEntity>) : FavoriteDao {
        private fun filtered(query: String) = if (query.isBlank()) rows else rows.filter {
            it.title.contains(query, true) || it.artist.contains(query, true)
        }
        override fun observeAll(): Flow<List<FavoriteEntity>> = emptyFlow()
        override suspend fun getAll(): List<FavoriteEntity> = rows
        override suspend fun getPagedRecent(query: String, limit: Int, offset: Int): List<FavoriteEntity> =
            filtered(query).sortedByDescending { it.addedTimestamp }.drop(offset).take(limit)
        override suspend fun getPagedByTitle(query: String, limit: Int, offset: Int): List<FavoriteEntity> =
            filtered(query).sortedBy { it.title.lowercase() }.drop(offset).take(limit)
        override suspend fun getPagedByArtist(query: String, limit: Int, offset: Int): List<FavoriteEntity> =
            filtered(query).sortedBy { it.artist.lowercase() }.drop(offset).take(limit)
        override suspend fun getAddedTimestamp(videoId: String): Long? = null
        override suspend fun exists(videoId: String): Boolean = false
        override suspend fun upsert(entity: FavoriteEntity) {}
        override suspend fun upsertAll(entities: List<FavoriteEntity>) {}
        override suspend fun deleteById(videoId: String) {}
        override suspend fun deleteAll() {}
    }

    private class StubWatchHistoryDao(private val rows: List<WatchHistoryEntity>) : WatchHistoryDao {
        override fun observeRecentHistory(limit: Int): Flow<List<WatchHistoryEntity>> = emptyFlow()
        override suspend fun getRecentHistory(limit: Int): List<WatchHistoryEntity> = rows.take(limit)
        override suspend fun getHistoryPaged(limit: Int, offset: Int): List<WatchHistoryEntity> =
            rows.sortedByDescending { it.lastPlayed }.drop(offset).take(limit)
        override suspend fun getRecentAudioHistory(limit: Int): List<WatchHistoryEntity> = emptyList()
        override suspend fun getTopWatchDurationAudio(limit: Int): List<WatchHistoryEntity> = emptyList()
        override suspend fun getTopPlayedAudio(limit: Int): List<WatchHistoryEntity> = emptyList()
        override suspend fun getMostPlayedSince(cutoff: Long, limit: Int): List<WatchHistoryEntity> = emptyList()
        override suspend fun getForgottenFavorites(cutoff: Long, limit: Int): List<WatchHistoryEntity> = emptyList()
        override suspend fun getHistoryById(videoId: String): WatchHistoryEntity? = null
        override suspend fun upsertHistory(entity: WatchHistoryEntity) {}
        override suspend fun mergeExistingHistory(videoId: String, playCount: Int, lastPlayed: Long, watchDuration: Long): Int = 0
        override suspend fun deleteAllHistory() {}
        override suspend fun insertPlayEvent(entity: PlayEventEntity): Long = 0L
        override suspend fun prunePlayEvents(maxEntries: Int) {}
        override suspend fun getAllPlayEvents(limit: Int): List<PlayEventEntity> = emptyList()
        override suspend fun existsPlayEvent(videoId: String, timestamp: Long, playTimeMs: Long): Boolean = false
        override suspend fun getPlayEventsFrom(fromMs: Long): List<PlayEventEntity> = emptyList()
        override suspend fun getPlayEventsInRange(fromMs: Long, toMs: Long): List<PlayEventEntity> = emptyList()
        override suspend fun getSustainedAudioFromEvents(windowStart: Long, minTotalMs: Long, limit: Int): List<AudioEventAggregateRow> = emptyList()
        override suspend fun getTopListeningTimeAudio(windowStart: Long, limit: Int): List<AudioEventAggregateRow> = emptyList()
        override suspend fun getHourDistribution(fromMs: Long): List<TimeBucketRow> = emptyList()
        override suspend fun getWeekdayDistribution(fromMs: Long): List<TimeBucketRow> = emptyList()
        override suspend fun getDistinctArtistAlbumsBefore(beforeMs: Long): List<ArtistAlbumRow> = emptyList()
        override suspend fun getEarliestEventTimestamp(): Long? = null
        override suspend fun getEarliestEventTimestampBefore(beforeMs: Long): Long? = null
        override suspend fun deleteAllPlayEvents() {}
        override suspend fun getAllRollups(): List<MonthlyRollupEntity> = emptyList()
        override suspend fun getRollupsInRange(fromMs: Long, toMs: Long): List<MonthlyRollupEntity> = emptyList()
        override suspend fun getRollupUpdatedRows(): List<RollupUpdatedRow> = emptyList()
        override suspend fun upsertRollup(entity: MonthlyRollupEntity) {}
        override suspend fun deleteAllRollups() {}
    }

    private class StubLocalPlaylistDao(private val rows: List<LocalPlaylistSummaryRow>) : LocalPlaylistDao {
        private fun filtered(query: String) = if (query.isBlank()) rows else rows.filter { it.name.contains(query, true) }
        override suspend fun insertPlaylist(playlist: LocalPlaylistEntity): Long = 0L
        override suspend fun upsertSongs(songs: List<LocalPlaylistSongEntity>) {}
        override suspend fun getNextPosition(playlistId: Long): Int = 0
        override suspend fun getTrackJsons(playlistId: Long): List<String> = emptyList()
        override suspend fun getAllSongs(): List<LocalPlaylistSongEntity> = emptyList()
        override suspend fun getAllPlaylists(): List<LocalPlaylistEntity> = emptyList()
        override suspend fun getPlaylistById(playlistId: Long): LocalPlaylistEntity? = null
        override suspend fun renamePlaylist(playlistId: Long, newName: String) {}
        override suspend fun deleteSongsByPlaylist(playlistId: Long) {}
        override suspend fun deletePlaylistById(playlistId: Long) {}
        override suspend fun getPlaylistsWithCount(): List<LocalPlaylistCountRow> = emptyList()
        override suspend fun getPlaylistSummaries(): List<LocalPlaylistSummaryRow> = rows
        override suspend fun getPlaylistSummariesPagedRecent(query: String, limit: Int, offset: Int): List<LocalPlaylistSummaryRow> =
            filtered(query).drop(offset).take(limit)
        override suspend fun getPlaylistSummariesPagedByName(query: String, limit: Int, offset: Int): List<LocalPlaylistSummaryRow> =
            filtered(query).sortedBy { it.name.lowercase() }.drop(offset).take(limit)
        override suspend fun getPlaylistSummariesPagedByCount(query: String, limit: Int, offset: Int): List<LocalPlaylistSummaryRow> =
            filtered(query).sortedByDescending { it.trackCount }.drop(offset).take(limit)
    }
}

package com.example.tsuki.core.data.paging

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import com.example.tsuki.core.data.db.dao.FavoriteDao
import com.example.tsuki.core.data.db.dao.LocalPlaylistDao
import com.example.tsuki.core.data.db.dao.LocalPlaylistSummaryRow
import com.example.tsuki.core.data.db.dao.WatchHistoryDao
import com.example.tsuki.core.data.mapper.RoomEntityMappers.toMediaTrack
import com.example.tsuki.domain.model.MediaTrack
import kotlinx.coroutines.flow.Flow

enum class FavoriteSortOrder {
    RECENT, TITLE, ARTIST
}

enum class PlaylistSortOrder {
    RECENT, NAME, COUNT
}

class LocalLibraryPager(
    private val favoriteDao: FavoriteDao,
    private val watchHistoryDao: WatchHistoryDao,
    private val localPlaylistDao: LocalPlaylistDao
) {

    fun createFavoritesPagingSource(
        query: String = "",
        sortOrder: FavoriteSortOrder = FavoriteSortOrder.RECENT
    ): PagingSource<Int, MediaTrack> {
        val trimmed = query.trim()
        return OffsetLimitPagingSource { limit, offset ->
            val entities = when (sortOrder) {
                FavoriteSortOrder.RECENT -> favoriteDao.getPagedRecent(trimmed, limit, offset)
                FavoriteSortOrder.TITLE -> favoriteDao.getPagedByTitle(trimmed, limit, offset)
                FavoriteSortOrder.ARTIST -> favoriteDao.getPagedByArtist(trimmed, limit, offset)
            }
            entities.map { it.toMediaTrack() }
        }
    }

    fun favoritesPagingFlow(
        query: String = "",
        sortOrder: FavoriteSortOrder = FavoriteSortOrder.RECENT,
        pageSize: Int = DEFAULT_PAGE_SIZE
    ): Flow<PagingData<MediaTrack>> = Pager(
        config = PagingConfig(
            pageSize = pageSize,
            initialLoadSize = pageSize,
            enablePlaceholders = false
        ),
        pagingSourceFactory = { createFavoritesPagingSource(query, sortOrder) }
    ).flow

    fun createWatchHistoryPagingSource(): PagingSource<Int, MediaTrack> =
        OffsetLimitPagingSource { limit, offset ->
            watchHistoryDao.getHistoryPaged(limit, offset).map { it.toMediaTrack() }
        }

    fun watchHistoryPagingFlow(pageSize: Int = DEFAULT_PAGE_SIZE): Flow<PagingData<MediaTrack>> = Pager(
        config = PagingConfig(
            pageSize = pageSize,
            initialLoadSize = pageSize,
            enablePlaceholders = false
        ),
        pagingSourceFactory = { createWatchHistoryPagingSource() }
    ).flow

    fun createLocalPlaylistsPagingSource(
        query: String = "",
        sortOrder: PlaylistSortOrder = PlaylistSortOrder.RECENT
    ): PagingSource<Int, LocalPlaylistSummaryRow> {
        val trimmed = query.trim()
        return OffsetLimitPagingSource { limit, offset ->
            when (sortOrder) {
                PlaylistSortOrder.RECENT -> localPlaylistDao.getPlaylistSummariesPagedRecent(trimmed, limit, offset)
                PlaylistSortOrder.NAME -> localPlaylistDao.getPlaylistSummariesPagedByName(trimmed, limit, offset)
                PlaylistSortOrder.COUNT -> localPlaylistDao.getPlaylistSummariesPagedByCount(trimmed, limit, offset)
            }
        }
    }

    fun localPlaylistsPagingFlow(
        query: String = "",
        sortOrder: PlaylistSortOrder = PlaylistSortOrder.RECENT,
        pageSize: Int = DEFAULT_PAGE_SIZE
    ): Flow<PagingData<LocalPlaylistSummaryRow>> = Pager(
        config = PagingConfig(
            pageSize = pageSize,
            initialLoadSize = pageSize,
            enablePlaceholders = false
        ),
        pagingSourceFactory = { createLocalPlaylistsPagingSource(query, sortOrder) }
    ).flow

    companion object {
        const val DEFAULT_PAGE_SIZE = 40
    }
}

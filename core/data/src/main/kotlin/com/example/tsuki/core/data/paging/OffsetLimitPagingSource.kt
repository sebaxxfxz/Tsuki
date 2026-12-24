package com.example.tsuki.core.data.paging

import androidx.paging.PagingSource
import androidx.paging.PagingState

class OffsetLimitPagingSource<T : Any>(
    private val fetchPage: suspend (limit: Int, offset: Int) -> List<T>
) : PagingSource<Int, T>() {

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> {
        val offset = (params.key ?: 0).coerceAtLeast(0)
        val limit = params.loadSize.coerceAtLeast(1)
        return try {
            val items = fetchPage(limit, offset)
            val prevKey = if (offset == 0) null else (offset - limit).coerceAtLeast(0)
            val nextKey = if (items.size < limit) null else offset + items.size
            LoadResult.Page(
                data = items,
                prevKey = prevKey,
                nextKey = nextKey
            )
        } catch (t: Throwable) {
            LoadResult.Error(t)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, T>): Int? {
        val anchor = state.anchorPosition ?: return null
        val pageSize = state.config.pageSize.coerceAtLeast(1)
        return ((anchor / pageSize) * pageSize).coerceAtLeast(0)
    }
}

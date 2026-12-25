package com.example.tsuki.search

enum class VideoSearchType {
    ALL,
    VIDEOS,
    CHANNELS,
    PLAYLISTS
}

enum class VideoDateFilter {
    TODAY,
    THIS_WEEK,
    THIS_MONTH,
    THIS_YEAR
}

enum class VideoDurationFilter {
    SHORT,
    MEDIUM,
    LONG
}

enum class VideoOrder {
    RELEVANCE,
    UPLOAD_DATE,
    VIEW_COUNT,
    RATING
}

data class VideoSearchFilters(
    val type: VideoSearchType = VideoSearchType.ALL,
    val date: VideoDateFilter? = null,
    val duration: VideoDurationFilter? = null,
    val order: VideoOrder = VideoOrder.RELEVANCE
) {
    val hasSecondaryFilters: Boolean
        get() = date != null || duration != null || order != VideoOrder.RELEVANCE

    val activeSecondaryFilterCount: Int
        get() = (if (date != null) 1 else 0) +
            (if (duration != null) 1 else 0) +
            (if (order != VideoOrder.RELEVANCE) 1 else 0)
}

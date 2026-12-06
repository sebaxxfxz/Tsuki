package com.example.tsuki.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeSearchParamsTest {

    @Test
    fun defaultFiltersReturnNull() {
        assertNull(YouTubeSearchParams.encode(VideoSearchFilters()))
    }

    @Test
    fun singleTypeFiltersMatchReferenceBase64() {
        assertEquals("EgIQAQ==", YouTubeSearchParams.encode(VideoSearchFilters(type = VideoSearchType.VIDEOS)))
        assertEquals("EgIQAg==", YouTubeSearchParams.encode(VideoSearchFilters(type = VideoSearchType.CHANNELS)))
        assertEquals("EgIQAw==", YouTubeSearchParams.encode(VideoSearchFilters(type = VideoSearchType.PLAYLISTS)))
    }

    @Test
    fun singleDurationFiltersMatchReferenceBase64() {
        assertEquals("EgIYAQ==", YouTubeSearchParams.encode(VideoSearchFilters(duration = VideoDurationFilter.SHORT)))
        assertEquals("EgIYAg==", YouTubeSearchParams.encode(VideoSearchFilters(duration = VideoDurationFilter.MEDIUM)))
        assertEquals("EgIYAw==", YouTubeSearchParams.encode(VideoSearchFilters(duration = VideoDurationFilter.LONG)))
    }

    @Test
    fun singleDateFiltersMatchReferenceBase64() {
        assertEquals("EgQIAhAB", YouTubeSearchParams.encode(VideoSearchFilters(date = VideoDateFilter.TODAY)))
        assertEquals("EgQIAxAB", YouTubeSearchParams.encode(VideoSearchFilters(date = VideoDateFilter.THIS_WEEK)))
        assertEquals("EgQIBBAB", YouTubeSearchParams.encode(VideoSearchFilters(date = VideoDateFilter.THIS_MONTH)))
        assertEquals("EgQIBRAB", YouTubeSearchParams.encode(VideoSearchFilters(date = VideoDateFilter.THIS_YEAR)))
    }

    @Test
    fun singleSortOrdersMatchReferenceBase64() {
        assertEquals("CAI=", YouTubeSearchParams.encode(VideoSearchFilters(order = VideoOrder.UPLOAD_DATE)))
        assertEquals("CAM=", YouTubeSearchParams.encode(VideoSearchFilters(order = VideoOrder.VIEW_COUNT)))
        assertEquals("CAE=", YouTubeSearchParams.encode(VideoSearchFilters(order = VideoOrder.RATING)))
    }

    @Test
    fun combinedFiltersEncodeSortAndNestedFields() {
        val combined = YouTubeSearchParams.encode(
            VideoSearchFilters(
                type = VideoSearchType.VIDEOS,
                date = VideoDateFilter.THIS_WEEK,
                duration = VideoDurationFilter.SHORT,
                order = VideoOrder.UPLOAD_DATE
            )
        )
        assertEquals("CAISBggDEAEYAQ==", combined)

        val channelAndDate = YouTubeSearchParams.encode(
            VideoSearchFilters(
                type = VideoSearchType.CHANNELS,
                date = VideoDateFilter.TODAY
            )
        )
        assertEquals("EgQIAhAC", channelAndDate)
    }
}

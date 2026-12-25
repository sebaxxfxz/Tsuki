package com.example.tsuki.domain.repository

import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.search.VideoSearchFilters
import kotlinx.coroutines.flow.Flow

interface SearchRepository {
    val searchHistory: Flow<List<String>>
    suspend fun addSearchHistory(query: String)
    suspend fun removeSearchHistory(query: String)
    suspend fun clearSearchHistory()
    suspend fun fetchSuggestions(query: String): List<String>
    suspend fun searchTracks(query: String, filters: VideoSearchFilters = VideoSearchFilters()): List<MediaTrack>
}

package com.example.tsuki.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.tsuki.data.local.SearchHistoryPolicy
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.domain.repository.SearchRepository
import com.example.tsuki.search.VideoSearchFilters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DataStoreSearchRepository(
    private val dataStore: DataStore<Preferences>,
    private val suggestionsFetcher: suspend (String) -> List<String> = { emptyList() },
    private val tracksSearcher: suspend (String, VideoSearchFilters) -> List<MediaTrack> = { _, _ -> emptyList() }
) : SearchRepository {

    override val searchHistory: Flow<List<String>> = dataStore.data.map { prefs ->
        readEntries(prefs[KEY_HISTORY])
    }

    override suspend fun addSearchHistory(query: String) {
        dataStore.edit { prefs ->
            prefs[KEY_HISTORY] = SearchHistoryPolicy.merge(readEntries(prefs[KEY_HISTORY]), query)
                .joinToString(SEPARATOR)
        }
    }

    override suspend fun removeSearchHistory(query: String) {
        dataStore.edit { prefs ->
            prefs[KEY_HISTORY] = readEntries(prefs[KEY_HISTORY])
                .filterNot { it.equals(query, ignoreCase = true) }
                .joinToString(SEPARATOR)
        }
    }

    override suspend fun clearSearchHistory() {
        dataStore.edit { prefs -> prefs.remove(KEY_HISTORY) }
    }

    override suspend fun fetchSuggestions(query: String): List<String> = suggestionsFetcher(query)

    override suspend fun searchTracks(query: String, filters: VideoSearchFilters): List<MediaTrack> =
        tracksSearcher(query, filters)

    private fun readEntries(raw: String?): List<String> =
        raw?.split(SEPARATOR)?.filter { it.isNotBlank() } ?: emptyList()

    companion object {
        private val KEY_HISTORY = stringPreferencesKey("recent_searches")
        private const val SEPARATOR = "\u0000"
    }
}

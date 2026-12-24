package com.example.tsuki.core.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.tsuki.core.data.db.dao.ArtistAlbumRow
import com.example.tsuki.core.data.db.dao.AudioEventAggregateRow
import com.example.tsuki.core.data.db.dao.FavoriteDao
import com.example.tsuki.core.data.db.dao.LyricsDao
import com.example.tsuki.core.data.db.dao.RollupUpdatedRow
import com.example.tsuki.core.data.db.dao.StoredLyricsRow
import com.example.tsuki.core.data.db.dao.TimeBucketRow
import com.example.tsuki.core.data.db.dao.WatchHistoryDao
import com.example.tsuki.core.data.db.entities.FavoriteEntity
import com.example.tsuki.core.data.db.entities.LyricsEntity
import com.example.tsuki.core.data.db.entities.LyricsSyncOffsetEntity
import com.example.tsuki.core.data.db.entities.MonthlyRollupEntity
import com.example.tsuki.core.data.db.entities.PlayEventEntity
import com.example.tsuki.core.data.db.entities.WatchHistoryEntity
import com.example.tsuki.domain.model.LyricsResult
import com.example.tsuki.domain.model.MediaTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RoomRepositoriesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun libraryRepositoryPreservesFavoriteTimestampAndRecordsHistory() = runBlocking {
        var now = 1000L
        val favDao = FakeFavoriteDao()
        val historyDao = FakeWatchHistoryDao()
        val repo = RoomLibraryRepository(favDao, historyDao, clockMs = { now })

        val track = MediaTrack(id = "id1", videoId = "v1", title = "Song", artist = "Artist")
        repo.addFavorite(track)
        assertTrue(repo.isFavorite("v1"))
        assertEquals(1000L, favDao.getAddedTimestamp("v1"))

        now = 9000L
        repo.addFavorite(track.copy(title = "Song Updated"))
        assertEquals(1000L, favDao.getAddedTimestamp("v1"))
        assertEquals("Song Updated", repo.observeFavorites().first().single().title)

        repo.removeFavorite("v1")
        assertFalse(repo.isFavorite("v1"))

        repo.recordWatchHistory(track)
        now = 12000L
        repo.recordWatchHistory(track)
        assertEquals(2, historyDao.getHistoryById("v1")?.playCount)
        assertEquals(1, repo.observeWatchHistory(10).first().size)

        repo.clearWatchHistory()
        assertTrue(repo.observeWatchHistory(10).first().isEmpty())
    }

    @Test
    fun lyricsRepositoryCachesValidLyricsAndRejectsNotFoundMarker() = runBlocking {
        val dao = FakeLyricsDao()
        val repo = RoomLyricsRepository(dao, clockMs = { 500L })

        repo.saveLyrics("v1", LyricsResult("REMOTE", "LYRICS_NOT_FOUND"))
        assertNull(repo.getCachedLyrics("v1"))

        repo.saveLyrics("v1", LyricsResult("LRCLIB", "[00:02.00]Lyrics"))
        val cached = repo.getCachedLyrics("v1")
        assertEquals("LRCLIB", cached?.providerName)
        assertEquals("[00:02.00]Lyrics", cached?.lyrics)
        assertTrue(dao.pruned)
    }

    @Test
    fun jsonPlaybackQueueRepositoryRoundTripsClampsIndexAndExpiresAfterTtl() = runBlocking {
        var now = 10_000L
        val repo = JsonPlaybackQueueRepository(tempFolder.newFolder("queue"), clockMs = { now })
        val tracks = listOf(
            MediaTrack(id = "1", title = "A", artist = "X"),
            MediaTrack(id = "2", title = "B", artist = "Y")
        )

        repo.saveQueue(tracks, currentIndex = 99, positionMs = 5000L)
        val loaded = repo.loadQueue()
        assertEquals(2, loaded?.first?.size)
        assertEquals(1, loaded?.second)

        now += 31L * 24L * 60L * 60L * 1000L
        assertNull(repo.loadQueue())

        repo.saveQueue(tracks, currentIndex = 0, positionMs = 0L)
        repo.clearQueue()
        assertNull(repo.loadQueue())
    }

    @Test
    fun dataStoreSettingsAndSearchRepositoriesPersistValues() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val settingsStore = PreferenceDataStoreFactory.create(scope = scope) {
                File(tempFolder.root, "settings.preferences_pb")
            }
            val settingsRepo = DataStoreSettingsRepository(settingsStore)
            assertEquals("AUTO", settingsRepo.audioQuality.first())
            settingsRepo.setAudioQuality("HIGH")
            settingsRepo.setDataSaverEnabled(true)
            settingsRepo.setCrossfadeDurationSec(8)
            assertEquals("HIGH", settingsRepo.audioQuality.first())
            assertTrue(settingsRepo.dataSaverEnabled.first())
            assertEquals(8, settingsRepo.crossfadeDurationSec.first())

            val searchStore = PreferenceDataStoreFactory.create(scope = scope) {
                File(tempFolder.root, "search.preferences_pb")
            }
            val searchRepo = DataStoreSearchRepository(searchStore)
            searchRepo.addSearchHistory("daft punk")
            searchRepo.addSearchHistory("nujabes")
            searchRepo.addSearchHistory("Daft Punk")
            assertEquals(listOf("Daft Punk", "nujabes"), searchRepo.searchHistory.first())
            searchRepo.removeSearchHistory("nujabes")
            assertEquals(listOf("Daft Punk"), searchRepo.searchHistory.first())
            searchRepo.clearSearchHistory()
            assertTrue(searchRepo.searchHistory.first().isEmpty())
        } finally {
            scope.cancel()
        }
    }

    private class FakeFavoriteDao : FavoriteDao {
        private val items = LinkedHashMap<String, FavoriteEntity>()
        private val flow = MutableStateFlow<List<FavoriteEntity>>(emptyList())

        private fun emit() {
            flow.value = items.values.sortedByDescending { it.addedTimestamp }
        }

        override fun observeAll(): Flow<List<FavoriteEntity>> = flow
        override suspend fun getAll(): List<FavoriteEntity> = flow.value
        override suspend fun getPagedRecent(query: String, limit: Int, offset: Int): List<FavoriteEntity> =
            filterFavorites(flow.value, query).drop(offset).take(limit)
        override suspend fun getPagedByTitle(query: String, limit: Int, offset: Int): List<FavoriteEntity> =
            filterFavorites(flow.value, query).sortedBy { it.title.lowercase() }.drop(offset).take(limit)
        override suspend fun getPagedByArtist(query: String, limit: Int, offset: Int): List<FavoriteEntity> =
            filterFavorites(flow.value, query).sortedBy { it.artist.lowercase() }.drop(offset).take(limit)
        private fun filterFavorites(list: List<FavoriteEntity>, query: String): List<FavoriteEntity> {
            if (query.isBlank()) return list
            return list.filter { it.title.contains(query, true) || it.artist.contains(query, true) }
        }
        override suspend fun getAddedTimestamp(videoId: String): Long? = items[videoId]?.addedTimestamp
        override suspend fun exists(videoId: String): Boolean = videoId in items
        override suspend fun upsert(entity: FavoriteEntity) { items[entity.videoId] = entity; emit() }
        override suspend fun upsertAll(entities: List<FavoriteEntity>) { entities.forEach { items[it.videoId] = it }; emit() }
        override suspend fun deleteById(videoId: String) { items.remove(videoId); emit() }
        override suspend fun deleteAll() { items.clear(); emit() }
    }

    private class FakeWatchHistoryDao : WatchHistoryDao {
        private val items = LinkedHashMap<String, WatchHistoryEntity>()
        private val flow = MutableStateFlow<List<WatchHistoryEntity>>(emptyList())

        private fun emit() {
            flow.value = items.values.sortedByDescending { it.lastPlayed }
        }

        override fun observeRecentHistory(limit: Int): Flow<List<WatchHistoryEntity>> = flow.map { it.take(limit) }
        override suspend fun getRecentHistory(limit: Int): List<WatchHistoryEntity> = flow.value.take(limit)
        override suspend fun getHistoryPaged(limit: Int, offset: Int): List<WatchHistoryEntity> =
            flow.value.drop(offset).take(limit)
        override suspend fun getRecentAudioHistory(limit: Int): List<WatchHistoryEntity> = emptyList()
        override suspend fun getTopWatchDurationAudio(limit: Int): List<WatchHistoryEntity> = emptyList()
        override suspend fun getTopPlayedAudio(limit: Int): List<WatchHistoryEntity> = emptyList()
        override suspend fun getMostPlayedSince(cutoff: Long, limit: Int): List<WatchHistoryEntity> = emptyList()
        override suspend fun getForgottenFavorites(cutoff: Long, limit: Int): List<WatchHistoryEntity> = emptyList()
        override suspend fun getHistoryById(videoId: String): WatchHistoryEntity? = items[videoId]
        override suspend fun upsertHistory(entity: WatchHistoryEntity) { items[entity.videoId] = entity; emit() }
        override suspend fun mergeExistingHistory(videoId: String, playCount: Int, lastPlayed: Long, watchDuration: Long): Int = 0
        override suspend fun deleteAllHistory() { items.clear(); emit() }
        override suspend fun insertPlayEvent(entity: PlayEventEntity): Long = 1L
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

    private class FakeLyricsDao : LyricsDao {
        private val map = LinkedHashMap<String, LyricsEntity>()
        var pruned: Boolean = false

        override fun getAllStoredBlocking(): List<StoredLyricsRow> = emptyList()
        override fun getByIdBlocking(videoId: String): LyricsEntity? = map[videoId]
        override suspend fun getById(videoId: String): LyricsEntity? = map[videoId]
        override fun upsertBlocking(entity: LyricsEntity) { map[entity.videoId] = entity }
        override suspend fun upsert(entity: LyricsEntity) { map[entity.videoId] = entity }
        override fun pruneBlocking(maxEntries: Int) { pruned = true }
        override suspend fun prune(maxEntries: Int) { pruned = true }
        override fun getSyncOffsetBlocking(videoId: String): Long? = null
        override fun upsertSyncOffsetBlocking(entity: LyricsSyncOffsetEntity) {}
        override fun deleteSyncOffsetBlocking(videoId: String) {}
    }
}

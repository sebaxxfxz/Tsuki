package com.example.tsuki.di

import com.example.tsuki.ui.components.deletePlaylistCovers
import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.core.data.db.TsukiDatabase
import com.example.tsuki.core.data.db.TsukiDatabaseProvider
import com.example.tsuki.core.data.paging.LocalLibraryPager
import com.example.tsuki.core.data.repository.DataStoreSearchRepository
import com.example.tsuki.core.data.repository.DataStoreSettingsRepository
import com.example.tsuki.core.data.repository.JsonPlaybackQueueRepository
import com.example.tsuki.core.data.repository.RoomLibraryRepository
import com.example.tsuki.core.data.repository.RoomLyricsRepository
import com.example.tsuki.data.local.AppearancePreferences
import com.example.tsuki.data.local.DownloadsDatabase
import com.example.tsuki.data.local.FavoritesManager
import com.example.tsuki.data.local.HomePreferences
import com.example.tsuki.data.local.LocalAudioScanner
import com.example.tsuki.data.local.LocalPlaylistManager
import com.example.tsuki.data.local.LyricsDatabase
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.data.local.QueuePersistenceManager
import com.example.tsuki.data.local.RecognitionHistoryManager
import com.example.tsuki.data.local.SearchHistoryStore
import com.example.tsuki.data.local.TSukiSubscriptionRepository
import com.example.tsuki.data.local.TrackTagsManager
import com.example.tsuki.data.local.VideoWatchProgressStore
import com.example.tsuki.data.local.WatchHistoryManager
import com.example.tsuki.data.local.playerDataStore
import com.example.tsuki.data.local.searchHistoryDataStore
import com.example.tsuki.data.recommendation.MusicTasteRepository
import com.example.tsuki.data.recommendation.TSukiNeuroEngine
import com.example.tsuki.data.repository.TSukiFeedRepository
import com.example.tsuki.data.scrobble.ScrobbleCoordinator
import com.example.tsuki.data.scrobble.ScrobbleCredentialsStore
import com.example.tsuki.data.scrobble.ScrobbleDatabaseHelper
import com.example.tsuki.data.shorts.TSukiShortsDiscoveryEngine
import com.example.tsuki.data.shorts.TSukiShortsRepository
import com.example.tsuki.discord.DiscordAuthStore
import com.example.tsuki.domain.repository.LibraryRepository
import com.example.tsuki.domain.repository.LyricsRepository
import com.example.tsuki.domain.repository.PlaybackQueueRepository
import com.example.tsuki.domain.repository.SearchRepository
import com.example.tsuki.domain.repository.SettingsRepository
import com.example.tsuki.util.ConnectivityObserver
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val dataModule = module {
    single<TsukiDatabase> { TsukiDatabaseProvider.getInstance(androidContext()) }
    single { get<TsukiDatabase>().favoriteDao() }
    single { get<TsukiDatabase>().localPlaylistDao() }
    single { get<TsukiDatabase>().trackTagDao() }
    single { get<TsukiDatabase>().lyricsDao() }
    single { get<TsukiDatabase>().recognitionHistoryDao() }
    single { get<TsukiDatabase>().downloadDao() }
    single { get<TsukiDatabase>().watchHistoryDao() }
    single { get<TsukiDatabase>().scrobbleDao() }

    single<LibraryRepository> { RoomLibraryRepository(get(), get(), get()) }
    single { LocalLibraryPager(get(), get(), get()) }
    single<LyricsRepository> { RoomLyricsRepository(get(), clockMs = get()) }
    single<PlaybackQueueRepository> { JsonPlaybackQueueRepository(androidContext().filesDir, get()) }
    single<SettingsRepository> { DataStoreSettingsRepository(androidContext().playerDataStore) }
    single<SearchRepository> { DataStoreSearchRepository(androidContext().searchHistoryDataStore) }

    single { PlayerPreferences(androidContext()) }
    single { HomePreferences(androidContext()) }
    single { AppearancePreferences(androidContext()) }
    single { SearchHistoryStore(androidContext()) }
    single { LocalAudioScanner(androidContext()) }

    single { YouTubeAuthManager(androidContext()) }
    single { ConnectivityObserver(androidContext()) }
    single { DiscordAuthStore(androidContext()) }

    single { DownloadsDatabase(get()) }
    single { FavoritesManager(get()) }
    single { com.example.tsuki.data.local.OfflinePlaylistSyncStore(androidContext()) }
    single {
        val context = androidContext()
        LocalPlaylistManager(get(), get(), { deletePlaylistCovers(context, it.toString()) }) { tracks ->
            get<com.example.tsuki.playback.DownloadEngine>().syncMissingInBackground(tracks)
        }
    }
    single { LyricsDatabase(get()) }
    single { QueuePersistenceManager(androidContext()) }
    single { RecognitionHistoryManager(get()) }
    single { TrackTagsManager(get()) }
    single { TSukiSubscriptionRepository(androidContext(), get(), get()) }
    single { VideoWatchProgressStore(androidContext()) }
    single { ScrobbleDatabaseHelper(get()) }
    single { ScrobbleCredentialsStore(androidContext()) }
    single { ScrobbleCoordinator(androidContext(), get(), get()) }
    single { WatchHistoryManager(androidContext(), get(), get()) }

    single { MusicTasteRepository(androidContext()) }
    single { TSukiNeuroEngine(androidContext()) }
    single { TSukiShortsDiscoveryEngine(androidContext()) }
    single { TSukiShortsRepository(androidContext(), get()) }
    single { TSukiFeedRepository(androidContext(), get(), get(), get(), get()) }
}

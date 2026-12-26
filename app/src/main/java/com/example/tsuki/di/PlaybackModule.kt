package com.example.tsuki.di

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.example.tsuki.data.local.HomePreferences
import com.example.tsuki.data.local.withoutAi
import com.example.tsuki.playback.AutoQueueHelper
import com.example.tsuki.playback.DownloadEngine
import com.example.tsuki.playback.PlayerController
import com.example.tsuki.playback.RadioBuilderEngine
import com.example.tsuki.playback.cast.CastCoordinator
import com.example.tsuki.playback.cast.GoogleCastBackend
import com.example.tsuki.playback.cast.GoogleCastBackendImpl
import com.example.tsuki.playback.cast.LanCastDiscovery
import com.example.tsuki.playback.cast.LanStreamProxyServer
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

@OptIn(UnstableApi::class)
val playbackModule = module {
    single {
        val homePrefs = get<HomePreferences>()
        AutoQueueHelper(get()) { homePrefs.withoutAi(it) }
    }
    single { RadioBuilderEngine(androidContext(), get(), get(), get(), get()) }
    single { DownloadEngine(androidContext(), get(), get(), get()) }
    single<GoogleCastBackend> { GoogleCastBackendImpl(androidContext()) }
    single { LanCastDiscovery(androidContext()) }
    single { LanStreamProxyServer(androidContext()) }
    single { CastCoordinator(androidContext(), get(), get(), get()) }
    single {
        PlayerController(
            context = androidContext(),
            youtubeExtractor = get(),
            historyManager = get(),
            sponsorBlockClient = get(),
            downloadEngine = get(),
            lyricsHelper = get(),
            autoQueueHelper = get(),
            connectivityObserver = get(),
            queuePersistence = get(),
            innerTubeClient = get(),
            musicTasteRepository = get(),
            authManager = get(),
            lyricsDatabase = get(),
            castCoordinator = get()
        )
    }
}

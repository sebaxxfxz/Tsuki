package com.example.tsuki.di

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.example.tsuki.playback.AutoQueueHelper
import com.example.tsuki.playback.DownloadEngine
import com.example.tsuki.playback.PlayerController
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

@OptIn(UnstableApi::class)
val playbackModule = module {
    single { AutoQueueHelper(get()) }
    single { DownloadEngine(androidContext(), get(), get(), get()) }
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
            lyricsDatabase = get()
        )
    }
}

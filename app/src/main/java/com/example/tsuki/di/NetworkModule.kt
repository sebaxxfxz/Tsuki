package com.example.tsuki.di

import com.example.tsuki.auth.YouTubeAuthManager
import com.example.tsuki.lyrics.LyricsHelper
import com.example.tsuki.network.InnerTubeBrowseApi
import com.example.tsuki.network.InnerTubeChannelApi
import com.example.tsuki.network.InnerTubeMutationsApi
import com.example.tsuki.network.InnerTubePlayerApi
import com.example.tsuki.network.InnerTubeSearchApi
import com.example.tsuki.network.NewPipeDownloader
import com.example.tsuki.network.SponsorBlockClient
import com.example.tsuki.network.TSukiInnerTubeClient
import com.example.tsuki.network.YouTubeExtractor
import com.example.tsuki.search.SearchSuggestClient
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.binds
import org.koin.dsl.module

val networkModule = module {
    single { NewPipeDownloader(androidContext()) }
    single { TSukiInnerTubeClient().also { TSukiInnerTubeClient.registerShared(it) } } binds arrayOf(
        InnerTubeSearchApi::class,
        InnerTubeBrowseApi::class,
        InnerTubePlayerApi::class,
        InnerTubeChannelApi::class,
        InnerTubeMutationsApi::class
    )
    single { SponsorBlockClient() }
    factory {
        val authManager: YouTubeAuthManager = get()
        val innerTube: TSukiInnerTubeClient = get()
        YouTubeExtractor(
            appContext = androidContext(),
            visitorDataProvider = { authManager.activeAccount.value?.visitorData },
            loudnessCacheCallback = { id, db -> innerTube.cacheLoudnessDb(id, db) }
        )
    }
    single { LyricsHelper(androidContext(), get()) }
    single { SearchSuggestClient(get()) }
}

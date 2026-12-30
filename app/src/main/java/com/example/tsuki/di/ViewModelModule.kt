package com.example.tsuki.di

import org.koin.android.ext.koin.androidContext
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.playback.audio.activeAudioOutputFlow
import com.example.tsuki.ui.viewmodels.ArtistViewModel
import com.example.tsuki.ui.viewmodels.ChannelViewModel
import com.example.tsuki.ui.viewmodels.EqualizerViewModel
import com.example.tsuki.ui.viewmodels.ImportPlaylistViewModel
import com.example.tsuki.ui.viewmodels.LibraryViewModel
import com.example.tsuki.ui.viewmodels.MusicFeedViewModel
import com.example.tsuki.ui.viewmodels.MusicPlayerViewModel
import com.example.tsuki.ui.viewmodels.PlaylistDetailViewModel
import com.example.tsuki.ui.viewmodels.MusicSearchViewModel
import com.example.tsuki.ui.viewmodels.SettingsViewModel
import com.example.tsuki.ui.viewmodels.TSukiHomeViewModel
import com.example.tsuki.ui.viewmodels.VideoPlayerViewModel
import com.example.tsuki.ui.viewmodels.VideoSearchViewModel
import org.koin.android.ext.koin.androidApplication
import com.example.tsuki.ui.viewmodels.RadioBuilderViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val viewModelModule = module {
    viewModel {
        MusicSearchViewModel(
            savedStateHandle = get(),
            connectivity = get(),
            historyStore = get(),
            authManager = get(),
            innerTubeClient = get(),
            suggestClient = get(),
            extractor = get(),
            favoritesManager = get(),
            localPlaylistManager = get()
        )
    }
    viewModel {
        VideoSearchViewModel(
            savedStateHandle = get(),
            connectivity = get(),
            historyStore = get(),
            authManager = get(),
            innerTubeClient = get(),
            suggestClient = get(),
            extractor = get()
        )
    }
    viewModel {
        ArtistViewModel(
            savedStateHandle = get(),
            connectivity = get(),
            authManager = get(),
            innerTubeClient = get(),
            appContext = androidContext()
        )
    }
    viewModel {
        TSukiHomeViewModel(
            feedRepository = get(),
            historyManager = get(),
            downloadEngine = get(),
            authManager = get(),
            homePreferences = get(),
            neuroEngine = get(),
            connectivity = get()
        )
    }
    viewModel {
        MusicFeedViewModel(
            application = androidApplication(),
            authManager = get(),
            innerTubeClient = get(),
            historyManager = get(),
            localPlaylistManager = get(),
            favManager = get(),
            tasteRepository = get(),
            playerPrefs = get(),
            homePrefs = get(),
            connectivity = get()
        )
    }
    viewModel {
        LibraryViewModel(
            connectivity = get(),
            downloadEngine = get(),
            playlistManager = get(),
            tagsManager = get(),
            authManager = get(),
            playerPrefs = get(),
            favManager = get(),
            innerTubeClient = get(),
            localLibraryPager = get()
        )
    }
    viewModel {
        PlaylistDetailViewModel(
            application = androidApplication(),
            connectivity = get(),
            downloadEngine = get(),
            favoritesManager = get(),
            localManager = get(),
            playerPrefs = get(),
            syncStore = get(),
            autoQueueHelper = get(),
            savedPlaylists = get()
        )
    }
    viewModel {
        EqualizerViewModel(
            prefs = get(),
            audioOutput = activeAudioOutputFlow(androidApplication(), get<PlayerPreferences>().preferredAudioOutput)
        )
    }
    viewModel {
        MusicPlayerViewModel(
            application = androidApplication(),
            playerPrefs = get(),
            favoritesManager = get(),
            authManager = get(),
            innerTubeClient = get(),
            downloadEngine = get()
        )
    }
    viewModel {
        VideoPlayerViewModel(
            subscriptionRepo = get(),
            favoritesManager = get(),
            innerTubeClient = get(),
            authManager = get(),
            watchProgressStore = get(),
            youtubeExtractor = get()
        )
    }
    viewModel {
        ChannelViewModel(
            innerTube = get(),
            subscriptionRepo = get(),
            savedPlaylists = get(),
            authManager = get()
        )
    }
    viewModel {
        ImportPlaylistViewModel(
            application = androidApplication(),
            localPlaylistManager = get(),
            favoritesManager = get(),
            authManager = get(),
            innerTubeClient = get()
        )
    }
    viewModel {
        SettingsViewModel(
            application = androidApplication(),
            playerPrefs = get(),
            homePrefs = get(),
            appearancePrefs = get(),
            lyricsHelper = get(),
            scanner = get(),
            watchHistoryManager = get(),
            discordAuthStore = get(),
            automationPrefs = get()
        )
    }
    viewModel {
        RadioBuilderViewModel(
            engine = get(),
            innerTubeClient = get(),
            authManager = get(),
            historyManager = get(),
            favoritesManager = get(),
            localPlaylistManager = get()
        )
    }
}

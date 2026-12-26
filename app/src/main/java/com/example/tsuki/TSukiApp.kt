package com.example.tsuki

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.example.tsuki.di.appModules
import com.example.tsuki.network.NewPipeDownloader
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class TSukiApp : Application(), SingletonImageLoader.Factory {

    private val playerPrefs: com.example.tsuki.data.local.PlayerPreferences by inject()
    private val homePrefs: com.example.tsuki.data.local.HomePreferences by inject()
    private val automationPrefs: com.example.tsuki.data.local.AutomationPreferences by inject()
    private val authManager: com.example.tsuki.auth.YouTubeAuthManager by inject()
    private val newPipeDownloader: NewPipeDownloader by inject()
    private val subRepo: com.example.tsuki.data.local.TSukiSubscriptionRepository by inject()
    private val neuroEngine: com.example.tsuki.data.recommendation.TSukiNeuroEngine by inject()

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(com.example.tsuki.util.AppLocale.wrap(base, com.example.tsuki.util.AppLocale.readStored(base)))
    }

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@TSukiApp)
            modules(appModules)
        }
        com.example.tsuki.util.AppForegroundState.register(this)
        com.example.tsuki.crash.CrashRecorder.install(this)
        createNotificationChannels()
        com.example.tsuki.util.UpdateCheckWorker.schedule(this)
        MainScope().launch(Dispatchers.IO) {
            runCatching {
                val automation = automationPrefs.settings.first()
                com.example.tsuki.playback.SmartDownloadsScheduler.apply(this@TSukiApp, automation)
                com.example.tsuki.data.backup.ScheduledBackupScheduler.apply(this@TSukiApp, automation)
            }
        }
        com.example.tsuki.ui.player.canvas.CanvasDiskCache.init(this)
        MainScope().launch(Dispatchers.IO) {
            runCatching {
                val saver = playerPrefs.dataSaver.first()
                val quality = playerPrefs.audioQuality.first()
                com.example.tsuki.network.AudioQualityPolicy.setDataSaverActive(saver)
                com.example.tsuki.network.AudioQualityPolicy.effectiveQuality =
                    com.example.tsuki.network.AudioQualityPolicy.computeEffective(quality, saver, metered = false)
                com.example.tsuki.playback.PlayerCacheProvider.persistSizeMb(
                    this@TSukiApp,
                    playerPrefs.cacheSizeMb.first()
                )
            }
        }
        applyContentLocale("es", "ES")
        MainScope().launch(Dispatchers.IO) {
            combine(homePrefs.contentLanguageTag, homePrefs.contentCountry) { lang, country -> lang to country }
                .collect { (lang, country) -> applyContentLocale(lang, country) }
        }
        initTSukiBrain()
        MainScope().launch(Dispatchers.IO) {
            try {
                authManager.cookie.collect { cookie ->
                    newPipeDownloader.sessionCookie = cookie
                    Log.d("TSukiApp", "NewPipe session cookie ${if (cookie.isNullOrBlank()) "cleared" else "applied (${cookie.length} chars)"}")
                }
            } catch (e: Exception) {
                Log.e("TSukiApp", "Failed to sync NewPipe cookie", e)
            }
        }
        MainScope().launch(Dispatchers.IO) {
            try {
                val fav = homePrefs.favoriteChannels.first()
                if (subRepo.getAllIds().isEmpty() && fav.isNotEmpty()) {
                    val toImport = fav.mapNotNull { entry: String ->
                        val p = entry.split("|")
                        if (p[0].isBlank()) null else com.example.tsuki.data.local.TSukiChannelSubscription(p[0], p.getOrNull(1) ?: p[0], p.getOrNull(2) ?: "")
                    }
                    toImport.forEach { subRepo.subscribe(it) }
                    try { neuroEngine.bootstrapFromSubscriptions(toImport.map { it.channelName }) } catch (_: Exception) {}
                }
            } catch (_: Exception) {}
        }
    }

    private fun initTSukiBrain() {
        MainScope().launch {
            delay(900)
            withContext(Dispatchers.IO) {
                neuroEngine.initialize()
            }
        }
    }

    @Synchronized
    private fun applyContentLocale(languageTag: String, country: String) {
        try {
            val previous = Pair(
                com.example.tsuki.network.TSukiContentLocale.languageTag,
                com.example.tsuki.network.TSukiContentLocale.countryCode
            )
            com.example.tsuki.network.TSukiContentLocale.languageTag = languageTag
            com.example.tsuki.network.TSukiContentLocale.countryCode = country
            if (previous.first != null && previous != languageTag to country) {

                java.io.File(cacheDir, "tsuki_home_feed_cache.json").delete()
            }
            val languagePart = languageTag.substringBefore('-')
            val regionPart = languageTag.substringAfter('-', "").takeIf { it.isNotEmpty() }
            val localization = if (regionPart != null) Localization(languagePart, regionPart) else Localization(languagePart)
            NewPipe.init(newPipeDownloader, localization, ContentCountry(country))
            Log.d("TSukiApp", "Content locale applied: hl=$languageTag gl=$country")
        } catch (e: Exception) {
            Log.e("TSukiApp", "Failed to apply content locale", e)
            initNewPipe()
        }
    }

    private fun initNewPipe() {
        try {
            val locale = java.util.Locale.getDefault()
            val localization = Localization.fromLocale(locale)
            val countryCode = locale.country.takeIf { it.isNotBlank() } ?: "ES"
            val country = ContentCountry(countryCode)
            NewPipe.init(newPipeDownloader, localization, country)
            Log.d("TSukiApp", "NewPipe initialized: ${localization.localizationCode} ${country.countryCode}")
        } catch (e: Exception) {
            Log.e("TSukiApp", "Failed to init NewPipe", e)
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val playbackChannel = NotificationChannel(
            "tsuki_playback",
            getString(R.string.notification_channel_playback),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_playback_desc)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(playbackChannel)
    }

    private val imageHttpClient: OkHttpClient by lazy {
        com.example.tsuki.network.SharedHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    override fun newImageLoader(context: android.content.Context): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(120L * 1024L * 1024L)
                    .build()
            }
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = { imageHttpClient }
                    )
                )
            }
            .build()
    }
}
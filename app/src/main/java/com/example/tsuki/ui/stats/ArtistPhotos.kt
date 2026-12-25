package com.example.tsuki.ui.stats

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.example.tsuki.di.koinGetOrNull
import com.example.tsuki.network.MusicArtistItem
import com.example.tsuki.network.MusicSearchFilter
import com.example.tsuki.network.TSukiInnerTubeClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private val diacriticsRegex = Regex("\\p{Mn}+")

private fun artistPhotoKey(name: String): String =
    Normalizer.normalize(name.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(diacriticsRegex, "")

internal fun pickArtistPhoto(name: String, artists: List<MusicArtistItem>): String? {
    val key = artistPhotoKey(name)
    return artists.firstOrNull { artistPhotoKey(it.name) == key && it.thumbnails.any(String::isNotBlank) }
        ?.thumbnails?.last(String::isNotBlank)
}

internal object ArtistPhotos {
    private const val PREFS = "artist_photo_cache"
    private const val NOT_FOUND = ""
    private val memory = ConcurrentHashMap<String, String>()
    private val requests = Semaphore(3)

    fun cached(name: String): String? = memory[artistPhotoKey(name)]

    suspend fun load(context: Context, name: String): String = withContext(Dispatchers.IO) {
        val key = artistPhotoKey(name)
        if (key.isBlank()) return@withContext NOT_FOUND
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        requests.withPermit {
            memory[key] ?: prefs.getString(key, null)?.also { memory[key] = it } ?: try {
                val client = koinGetOrNull<TSukiInnerTubeClient>() ?: TSukiInnerTubeClient()
                val artists = client.searchMusicPage(query = name, filter = MusicSearchFilter.ARTISTS).artists
                val photo = pickArtistPhoto(name, artists)
                if (photo != null) {
                    memory[key] = photo
                    prefs.edit().putString(key, photo).apply()
                } else if (artists.isNotEmpty()) {
                    memory[key] = NOT_FOUND
                }
                photo ?: NOT_FOUND
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                NOT_FOUND
            }
        }
    }
}

@Composable
internal fun rememberArtistPhoto(name: String, fallback: String?): String? = key(name) {
    val context = LocalContext.current.applicationContext
    val photo by produceState(initialValue = ArtistPhotos.cached(name), name) {
        value = ArtistPhotos.load(context, name)
    }
    photo?.ifEmpty { fallback }
}

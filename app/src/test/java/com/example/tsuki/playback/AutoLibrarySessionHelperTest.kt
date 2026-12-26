package com.example.tsuki.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoLibrarySessionHelperTest {

    @Test
    fun mainTabsComeFirst() {
        assertEquals(
            listOf(
                AutoLibrarySessionCallback.QUICK_PICKS_ID,
                AutoLibrarySessionCallback.FAVORITES_ID,
                AutoLibrarySessionCallback.PLAYLISTS_ID,
                AutoLibrarySessionCallback.DOWNLOADS_ID
            ),
            AUTO_ROOT_ORDER.take(4)
        )
        assertEquals(7, AUTO_ROOT_ORDER.distinct().size)
    }

    @Test
    fun shuffleIdsRoundTripToTheirFolder() {
        val playlist = AutoLibrarySessionCallback.PLAYLIST_PREFIX + 42
        for (folder in listOf(AutoLibrarySessionCallback.FAVORITES_ID, AutoLibrarySessionCallback.DOWNLOADS_ID, playlist)) {
            assertEquals(folder, autoShuffleSource(autoShuffleIdFor(folder)!!))
        }
        assertEquals(playlist, autoShuffleSource(AutoLibrarySessionCallback.SHUFFLE_PLAYLIST_PREFIX + 42))
    }

    @Test
    fun otherIdsAreNotShuffle() {
        assertNull(autoShuffleSource(AutoLibrarySessionCallback.SHUFFLE_PLAYLIST_PREFIX + "abc"))
        assertNull(autoShuffleSource(AutoLibrarySessionCallback.FAVORITES_PREFIX + "dQw4w9WgXcQ"))
        assertNull(autoShuffleIdFor(AutoLibrarySessionCallback.RECENT_ID))
        assertNull(autoShuffleIdFor(AutoLibrarySessionCallback.PLAYLISTS_ID))
    }

    @Test
    fun paginateHandlesLimits() {
        val items = (0 until 25).toList()
        assertEquals((0 until 10).toList(), paginate(items, 0, 10))
        assertEquals((10 until 20).toList(), paginate(items, 1, 10))
        assertEquals((20 until 25).toList(), paginate(items, 2, 10))
        assertEquals(items, paginate(items, 0, Int.MAX_VALUE))
        assertTrue(paginate(items, 3, 10).isEmpty())
        assertTrue(paginate(items, 2, Int.MAX_VALUE).isEmpty())
        assertTrue(paginate(items, -1, 10).isEmpty())
        assertTrue(paginate(items, 0, 0).isEmpty())
    }
}

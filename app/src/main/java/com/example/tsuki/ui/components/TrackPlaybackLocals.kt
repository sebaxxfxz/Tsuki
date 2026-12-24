package com.example.tsuki.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import com.example.tsuki.domain.model.MediaTrack

data class NowPlaying(val trackId: String?, val videoId: String?, val isPlaying: Boolean)

fun NowPlaying.matches(track: MediaTrack): Boolean =
    trackId == track.id || (videoId != null && videoId == track.videoId)

val LocalNowPlaying = compositionLocalOf { NowPlaying(null, null, false) }

data class TrackFlightRequest(val track: MediaTrack, val bounds: Rect, val cornerDp: Float)

@Stable
class TrackFlight {
    var enabled = true
    var request by mutableStateOf<TrackFlightRequest?>(null)
        private set
    var target by mutableStateOf<Rect?>(null)

    fun start(track: MediaTrack, bounds: Rect, cornerDp: Float) {
        if (!enabled || bounds.width <= 0f) return
        target = null
        request = TrackFlightRequest(track, bounds, cornerDp)
    }

    fun clear() {
        request = null
        target = null
    }
}

val LocalTrackFlight = compositionLocalOf<TrackFlight?> { null }

internal class FlightSource(val modifier: Modifier, val launch: () -> Unit)

@Composable
internal fun rememberFlightSource(track: MediaTrack, cornerDp: Float): FlightSource {
    val flight = LocalTrackFlight.current
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return FlightSource(Modifier.onGloballyPositioned { coords[0] = it }) {
        coords[0]?.takeIf { it.isAttached }?.let { flight?.start(track, it.unclippedBoundsInRoot(), cornerDp) }
    }
}

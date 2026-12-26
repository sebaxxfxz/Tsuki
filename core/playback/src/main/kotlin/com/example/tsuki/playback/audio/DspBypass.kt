package com.example.tsuki.playback.audio

object DspBypass {
    @Volatile
    var active: Boolean = false

    internal val neutralSpatial = SpatialDspConfig()
}

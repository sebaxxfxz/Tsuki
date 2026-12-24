package com.example.tsuki.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object AudioQualityPolicy {

    const val QUALITY_AUTO = "AUTO"
    const val QUALITY_HIGH = "HIGH"
    const val QUALITY_MEDIUM = "MEDIUM"
    const val QUALITY_LOW = "LOW"

    @Volatile
    var effectiveQuality: String = QUALITY_HIGH

    @Volatile
    var dataSaverActive: Boolean = false
        private set

    private val _dataSaverActiveFlow = MutableStateFlow(false)
    val dataSaverActiveFlow: StateFlow<Boolean> = _dataSaverActiveFlow

    const val DATA_SAVER_TARGET_BITRATE = 60_000
    const val LOW_TARGET_BITRATE = 72_000
    const val MEDIUM_TARGET_BITRATE = 128_000

    fun isActive(): Boolean = dataSaverActive

    fun setDataSaverActive(active: Boolean) {
        dataSaverActive = active
        _dataSaverActiveFlow.value = active
    }

    fun normalizeBitrateBps(raw: Int): Int = if (raw in 1..2_000) raw * 1_000 else raw

    fun audioCacheKey(trackId: String, qualityTier: String = effectiveQuality): String =
        "${trackId}_audio_${qualityTier.lowercase()}"

    fun computeEffective(userQuality: String, dataSaver: Boolean, metered: Boolean): String =
        when {
            dataSaver -> QUALITY_LOW
            userQuality == QUALITY_AUTO ->
                if (metered) QUALITY_MEDIUM else QUALITY_HIGH
            else -> userQuality
        }

    fun <T> selectStream(streams: List<T>, bitrateOf: (T) -> Int): T? =
        selectStream(streams, bitrateOf) { false }

    fun <T> selectStream(
        streams: List<T>,
        bitrateOf: (T) -> Int,
        isOpus: (T) -> Boolean
    ): T? {
        if (streams.isEmpty()) return null
        return when (effectiveQuality) {
            QUALITY_LOW -> pickClosest(
                streams,
                bitrateOf,
                isOpus,
                if (dataSaverActive) DATA_SAVER_TARGET_BITRATE else LOW_TARGET_BITRATE
            )
            QUALITY_MEDIUM -> pickClosest(streams, bitrateOf, isOpus, MEDIUM_TARGET_BITRATE)
            else -> streams.first()
        }
    }

    private fun <T> pickClosest(
        streams: List<T>,
        bitrateOf: (T) -> Int,
        isOpus: (T) -> Boolean,
        target: Int
    ): T? {
        val eligible = streams.filter { normalizeBitrateBps(bitrateOf(it)) <= target }
        if (eligible.isNotEmpty()) {
            val pool = eligible.filter(isOpus).ifEmpty { eligible }
            return pool.minByOrNull { kotlin.math.abs(normalizeBitrateBps(bitrateOf(it)) - target) }
        }
        return streams.minWithOrNull(
            compareBy<T> { normalizeBitrateBps(bitrateOf(it)) }
                .thenByDescending { if (isOpus(it)) 1 else 0 }
        )
    }
}

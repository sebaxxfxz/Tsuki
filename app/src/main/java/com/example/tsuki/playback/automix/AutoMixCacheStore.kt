package com.example.tsuki.playback.automix

import android.content.Context

object AutoMixCacheStore {

    private const val PREFS = "tsuki_automix_cache"
    private const val MAX_ENTRIES = 400

    private var memory: LinkedHashMap<String, AutoMixTrackFeatures>? = null

    @Synchronized
    fun get(context: Context, trackId: String, isOutro: Boolean): AutoMixTrackFeatures? =
        load(context)[key(trackId, isOutro)]

    @Synchronized
    fun put(context: Context, trackId: String, isOutro: Boolean, features: AutoMixTrackFeatures) {
        val map = load(context)
        val key = key(trackId, isOutro)
        map[key] = features
        val editor = prefs(context).edit()
        editor.putString(
            key,
            "${features.bpm ?: ""};${features.bpmConfidence};${features.outroDropMs};${features.introBeatMs}"
        )
        trim(map).forEach { editor.remove(it) }
        editor.apply()
    }

    private fun key(trackId: String, isOutro: Boolean) = "$trackId|${if (isOutro) "out" else "in"}"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun load(context: Context): LinkedHashMap<String, AutoMixTrackFeatures> =
        memory ?: LinkedHashMap<String, AutoMixTrackFeatures>(16, 0.75f, true).also { map ->
            prefs(context).all.forEach { (key, value) ->
                decode(value as? String)?.let { map[key] = it }
            }
            val evicted = trim(map)
            if (evicted.isNotEmpty()) {
                val editor = prefs(context).edit()
                evicted.forEach { editor.remove(it) }
                editor.apply()
            }
            memory = map
        }

    private fun trim(map: LinkedHashMap<String, AutoMixTrackFeatures>): List<String> {
        val evicted = map.keys.take((map.size - MAX_ENTRIES).coerceAtLeast(0))
        evicted.forEach { map.remove(it) }
        return evicted
    }

    private fun decode(raw: String?): AutoMixTrackFeatures? {
        val parts = raw?.split(';') ?: return null
        if (parts.size != 4) return null
        return AutoMixTrackFeatures(
            bpm = parts[0].toFloatOrNull(),
            bpmConfidence = parts[1].toFloatOrNull() ?: return null,
            outroDropMs = parts[2].toLongOrNull() ?: return null,
            introBeatMs = parts[3].toLongOrNull() ?: return null
        )
    }
}

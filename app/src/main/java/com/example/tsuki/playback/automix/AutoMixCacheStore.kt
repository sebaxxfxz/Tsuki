package com.example.tsuki.playback.automix

import android.content.Context

object AutoMixCacheStore {

    private const val PREFS = "tsuki_automix_cache"
    private const val MAX_ENTRIES = 400
    private const val MAX_DOWNBEATS = 24
    private const val V2_PREFIX = "v2|"
    private const val V3_PREFIX = "v3|"
    private const val V4_PREFIX = "v4|"
    private const val V1_FIELDS = 4
    private const val V2_FIELDS = 13
    private const val V3_FIELDS = 15
    private const val V4_FIELDS = 16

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
        editor.putString(key, encode(features))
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

    internal fun encode(features: AutoMixTrackFeatures): String = with(features) {
        V4_PREFIX + listOf(
            bpm ?: "",
            bpmConfidence,
            outroDropMs,
            introBeatMs,
            if (neuralAnalyzed) 1 else 0,
            lastVocalEndMs ?: "",
            firstVocalStartMs ?: "",
            camelotKey.orEmpty(),
            keyConfidence,
            loudnessDb ?: "",
            audibleStartMs,
            audibleEndMs,
            downbeatsMs.take(MAX_DOWNBEATS).joinToString(","),
            outroStartMs ?: "",
            firstDropMs ?: "",
            if (vocalsAnalyzed) 1 else 0
        ).joinToString(";")
    }

    internal fun decode(raw: String?): AutoMixTrackFeatures? {
        if (raw == null) return null
        val v4 = raw.startsWith(V4_PREFIX)
        val v3 = v4 || raw.startsWith(V3_PREFIX)
        val v2 = v3 || raw.startsWith(V2_PREFIX)
        val parts = raw.removePrefix(V4_PREFIX).removePrefix(V3_PREFIX).removePrefix(V2_PREFIX).split(';')
        val expected = when {
            v4 -> V4_FIELDS
            v3 -> V3_FIELDS
            v2 -> V2_FIELDS
            else -> V1_FIELDS
        }
        if (parts.size != expected) return null
        val base = AutoMixTrackFeatures(
            bpm = parts[0].toFloatOrNull(),
            bpmConfidence = parts[1].toFloatOrNull() ?: return null,
            outroDropMs = parts[2].toLongOrNull() ?: return null,
            introBeatMs = parts[3].toLongOrNull() ?: return null
        )
        if (!v2) return base
        return base.copy(
            neuralAnalyzed = parts[4] == "1",
            lastVocalEndMs = parts[5].toLongOrNull(),
            firstVocalStartMs = parts[6].toLongOrNull(),
            camelotKey = parts[7].ifEmpty { null },
            keyConfidence = parts[8].toFloatOrNull() ?: 0f,
            loudnessDb = parts[9].toFloatOrNull(),
            audibleStartMs = parts[10].toLongOrNull() ?: return null,
            audibleEndMs = parts[11].toLongOrNull() ?: return null,
            downbeatsMs = parts[12].split(',').mapNotNull { it.toLongOrNull() },
            outroStartMs = parts.getOrNull(13)?.toLongOrNull(),
            firstDropMs = parts.getOrNull(14)?.toLongOrNull(),
            vocalsAnalyzed = parts.getOrNull(15) == "1"
        )
    }
}

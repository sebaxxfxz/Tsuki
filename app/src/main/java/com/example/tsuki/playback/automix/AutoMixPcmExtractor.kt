package com.example.tsuki.playback.automix

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.ContentMetadata
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.playback.PlayerCacheProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder

@UnstableApi
object AutoMixPcmExtractor {

    private const val TAG = "AutoMixPcmExtractor"
    private const val TIMEOUT_MS = 18_000L
    private const val WINDOW_US = 22_000_000L
    private const val NEURAL_WINDOW_US = 28_000_000L
    private const val DEQUEUE_TIMEOUT_US = 5_000L
    private const val OUTRO_STRUCTURE_US = 55_000_000L
    private const val INTRO_STRUCTURE_US = 45_000_000L
    private const val MIX_DECODE_TIMEOUT_MS = 3_000L

    private class Pcm(
        val left: FloatArray,
        val right: FloatArray,
        val mono: FloatArray,
        val sampleRate: Int,
        val offsetMs: Long,
        val stereoFrom: Int = 0
    )

    suspend fun getOrAnalyze(context: Context, track: MediaTrack, isOutro: Boolean): AutoMixTrackFeatures? =
        withContext(Dispatchers.Default) {
            val neural = neuralAllowed(context)
            val cached = AutoMixCacheStore.get(context, track.id, isOutro)
            val vocalsReady = cached?.vocalsAnalyzed == true || AutoMixModelManager.vocalModelFile(context) == null
            if (cached != null && cached.audibleEndMs > 0L && (!neural || (cached.neuralAnalyzed && vocalsReady))) {
                return@withContext cached
            }
            val startedAt = SystemClock.elapsedRealtime()
            val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
            val windowUs = if (neural) NEURAL_WINDOW_US else WINDOW_US
            try {
                val structureUs = if (isOutro) OUTRO_STRUCTURE_US else INTRO_STRUCTURE_US
                val fresh = decode(context, track, isOutro, deadline, structureUs, if (neural) windowUs else 0L)?.let { full ->
                    val structure = TrackStructureAnalyzer.analyzeStructure(
                        full.mono, full.sampleRate, full.offsetMs, isOutro
                    )
                    analyze(context, window(full, windowUs, isOutro), isOutro, neural, deadline)
                        .copy(outroStartMs = structure.outroStartMs, firstDropMs = structure.firstDropMs)
                        .also { AutoMixCacheStore.put(context, track.id, isOutro, it) }
                }
                val elapsedMs = SystemClock.elapsedRealtime() - startedAt
                Log.d(
                    TAG,
                    "Analysis outro=$isOutro in $elapsedMs ms: neural=${fresh?.neuralAnalyzed} bpm=${fresh?.bpm} " +
                        "key=${fresh?.camelotKey} downbeats=${fresh?.downbeatsMs?.size} " +
                        "vocals=${fresh?.firstVocalStartMs ?: fresh?.lastVocalEndMs}"
                )
                fresh ?: cached
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "Analysis failed: ${e.message}")
                cached
            }
        }

    suspend fun decodeMixRegionStereo(
        context: Context,
        track: MediaTrack,
        startMs: Long,
        durationMs: Long
    ): Pair<ShortArray, Int>? = withContext(Dispatchers.Default) {
        try {
            val deadline = SystemClock.elapsedRealtime() + MIX_DECODE_TIMEOUT_MS
            decode(context, track, false, deadline, durationMs * 1000L, durationMs * 1000L, startMs * 1000L)?.let { pcm ->
                val frames = minOf(pcm.mono.size.toLong(), durationMs * pcm.sampleRate / 1000L).toInt()
                val stereo = ShortArray(frames * 2)
                for (frame in 0 until frames) {
                    stereo[frame * 2] = (pcm.left[frame] * 32768f).toInt().coerceIn(-32768, 32767).toShort()
                    stereo[frame * 2 + 1] = (pcm.right[frame] * 32768f).toInt().coerceIn(-32768, 32767).toShort()
                }
                stereo to pcm.sampleRate
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "Mix region decode failed: ${e.message}")
            null
        }
    }

    private fun window(pcm: Pcm, windowUs: Long, isOutro: Boolean): Pcm {
        val stereo = pcm.left !== pcm.mono
        val size = if (stereo) pcm.left.size else (windowUs / 1_000_000L * pcm.sampleRate).toInt()
        if (pcm.mono.size <= size) return pcm
        val from = if (stereo) pcm.stereoFrom else if (isOutro) pcm.mono.size - size else 0
        val mono = pcm.mono.copyOfRange(from, from + size)
        return Pcm(
            left = if (stereo) pcm.left else mono,
            right = if (stereo) pcm.right else mono,
            mono = mono,
            sampleRate = pcm.sampleRate,
            offsetMs = pcm.offsetMs + from * 1000L / pcm.sampleRate
        )
    }

    private fun neuralAllowed(context: Context): Boolean {
        if (AutoMixModelManager.beatModelFile(context) == null) return false
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        if (power.isPowerSaveMode) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            power.currentThermalStatus < PowerManager.THERMAL_STATUS_MODERATE
    }

    private suspend fun analyze(
        context: Context,
        pcm: Pcm,
        isOutro: Boolean,
        neural: Boolean,
        deadline: Long
    ): AutoMixTrackFeatures {
        val samples = ShortArray(pcm.mono.size) { (pcm.mono[it] * 32767f).toInt().toShort() }
        val key = HarmonicKeyDetector.detectKey(pcm.mono, pcm.sampleRate)
        val audible = NeuralPostProcessor.computeAudibleStats(pcm.mono, pcm.sampleRate, pcm.offsetMs)
        val base = AutoMixAnalyzer.analyzePcmMono(samples, pcm.sampleRate, pcm.offsetMs, isOutro).copy(
            camelotKey = key?.camelot,
            keyConfidence = key?.confidence ?: 0f,
            loudnessDb = audible.loudnessDb,
            audibleStartMs = audible.audibleStartMs,
            audibleEndMs = audible.audibleEndMs
        )
        if (!neural || SystemClock.elapsedRealtime() > deadline) return base
        val grid = NeuralAutoMixEngine.analyzeBeats(context, pcm.mono, pcm.sampleRate, pcm.offsetMs)
        if (grid?.bpm == null) return base
        val vocals = if (SystemClock.elapsedRealtime() > deadline) {
            null
        } else {
            NeuralAutoMixEngine.analyzeVocals(context, pcm.left, pcm.right, pcm.sampleRate, pcm.offsetMs, isOutro)
        }
        return base.copy(
            bpm = grid.bpm,
            bpmConfidence = grid.confidence,
            beatsMs = grid.beatsMs,
            downbeatsMs = grid.downbeatsMs,
            lastVocalEndMs = vocals?.lastVocalEndMs,
            firstVocalStartMs = vocals?.firstVocalStartMs,
            neuralAnalyzed = true,
            vocalsAnalyzed = vocals != null
        )
    }

    private fun setLocalSource(context: Context, extractor: MediaExtractor, track: MediaTrack): Boolean {
        val raw = track.streamUrl.orEmpty()
        when {
            raw.startsWith("content://") || raw.startsWith("file://") -> {
                extractor.setDataSource(context, Uri.parse(raw), null)
                return true
            }
            raw.startsWith("/") -> {
                extractor.setDataSource(raw)
                return true
            }
        }
        return false
    }

    private fun cachedSource(context: Context, trackId: String, requireComplete: Boolean): CachedSpanDataSource? {
        val cache = PlayerCacheProvider.get(context)
        val prefix = "${trackId}_audio_"
        val (key, length) = cache.keys.filter { it.startsWith(prefix) }.mapNotNull { key ->
            val cached = cache.getCachedLength(key, 0L, Long.MAX_VALUE)
            val total = ContentMetadata.getContentLength(cache.getContentMetadata(key))
            if (cached <= 0L || (requireComplete && (total <= 0L || cached < total))) null else key to cached
        }.maxByOrNull { it.second } ?: return null
        val spans = cache.getCachedSpans(key).takeWhile { it.position < length }.map { span ->
            span.position to (span.file ?: return null)
        }
        return CachedSpanDataSource(spans, length)
    }

    private suspend fun decode(
        context: Context,
        track: MediaTrack,
        isOutro: Boolean,
        deadline: Long,
        windowUs: Long,
        stereoUs: Long,
        regionStartUs: Long? = null
    ): Pcm? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var spans: CachedSpanDataSource? = null
        try {
            if (!setLocalSource(context, extractor, track)) {
                spans = cachedSource(context, track.id, isOutro) ?: return null
                extractor.setDataSource(spans)
            }
            val index = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            val format = extractor.getTrackFormat(index)
            extractor.selectTrack(index)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }
            if (isOutro) {
                if (durationUs <= 0L) return null
                extractor.seekTo((durationUs - windowUs).coerceAtLeast(0L), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }
            if (regionStartUs != null) extractor.seekTo(regionStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val startUs = extractor.sampleTime
            if (startUs < 0L || (isOutro && durationUs - startUs > windowUs * 2)) return null
            val targetUs = regionStartUs ?: if (isOutro) durationUs - windowUs else 0L
            val stereoStartUs = if (isOutro) durationUs - stereoUs else targetUs
            var stereoFrom = -1
            var offsetUs = -1L

            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME) ?: return null)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var left = FloatArray(0)
            var right = left
            var mono = left
            var chunk = ShortArray(0)
            var count = 0
            var inputDone = false
            val info = MediaCodec.BufferInfo()
            while (true) {
                currentCoroutineContext().ensureActive()
                if (SystemClock.elapsedRealtime() > deadline) return null
                while (!inputDone) {
                    val input = decoder.dequeueInputBuffer(0L)
                    if (input < 0) break
                    val buffer = decoder.getInputBuffer(input) ?: return null
                    val size = extractor.readSampleData(buffer, 0)
                    val timeUs = extractor.sampleTime
                    if (size < 0 || timeUs - startUs > windowUs * 2) {
                        decoder.queueInputBuffer(input, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(input, 0, size, timeUs, 0)
                        extractor.advance()
                    }
                }
                val output = decoder.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)
                if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val actual = decoder.outputFormat
                    sampleRate = actual.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (actual.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        actual.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT
                    ) {
                        return null
                    }
                } else if (output >= 0) {
                    val buffer = decoder.getOutputBuffer(output) ?: return null
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    val pcm = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
                    if (channels <= 0 || sampleRate <= 0) return null
                    val limit = (windowUs / 1_000_000L + 1L).toInt() * sampleRate
                    if (mono.isEmpty()) {
                        mono = FloatArray(limit)
                        val stereoLimit = minOf(limit.toLong(), stereoUs * sampleRate / 1_000_000L).toInt()
                        left = if (channels > 1 && stereoLimit > 0) FloatArray(stereoLimit) else mono
                        right = if (channels > 1 && stereoLimit > 0) FloatArray(stereoLimit) else mono
                    }
                    if (regionStartUs != null && info.presentationTimeUs < targetUs) {
                        val skip = (targetUs - info.presentationTimeUs) * sampleRate / 1_000_000L * channels
                        pcm.position(minOf(skip, pcm.limit().toLong()).toInt())
                    }
                    val keep = regionStartUs != null || info.presentationTimeUs >= targetUs
                    val frames = if (keep) minOf(pcm.remaining() / channels, mono.size - count) else 0
                    if (frames > 0 && offsetUs < 0L) offsetUs = info.presentationTimeUs
                    if (frames > 0) {
                        if (chunk.size < frames * channels) chunk = ShortArray(frames * channels)
                        pcm.get(chunk, 0, frames * channels)
                        if (stereoFrom < 0 && (regionStartUs != null || info.presentationTimeUs >= stereoStartUs)) {
                            stereoFrom = count
                        }
                        val stereo = left !== mono && stereoFrom >= 0
                        var index = 0
                        for (frame in count until count + frames) {
                            val side = frame - stereoFrom
                            if (stereo && side < left.size) {
                                left[side] = chunk[index] / 32768f
                                right[side] = chunk[index + 1] / 32768f
                            }
                            var sum = 0
                            for (channel in 0 until channels) sum += chunk[index++]
                            mono[frame] = sum / (32768f * channels)
                        }
                        count += frames
                    }
                    decoder.releaseOutputBuffer(output, false)
                    val ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    if (ended || count >= mono.size) break
                }
            }
            if (count < sampleRate) return null
            val trimmed = mono.copyOf(count)
            val stereoFrames = minOf(count - stereoFrom.coerceAtLeast(0), left.size)
            return Pcm(
                left = if (left === mono) trimmed else left.copyOf(stereoFrames),
                right = if (right === mono) trimmed else right.copyOf(stereoFrames),
                mono = trimmed,
                sampleRate = sampleRate,
                offsetMs = offsetUs.coerceAtLeast(0L) / 1000L,
                stereoFrom = stereoFrom.coerceAtLeast(0)
            )
        } finally {
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            runCatching { spans?.close() }
        }
    }
}

package com.example.tsuki.playback.automix

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import com.example.tsuki.domain.model.MediaTrack
import com.example.tsuki.playback.PlayerCacheProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.RandomAccessFile
import java.nio.ByteOrder

@UnstableApi
object AutoMixPcmExtractor {

    private const val TAG = "AutoMixPcmExtractor"
    private const val TIMEOUT_MS = 1_800L
    private const val WINDOW_US = 22_000_000L
    private const val DEQUEUE_TIMEOUT_US = 5_000L

    private class Pcm(val samples: ShortArray, val sampleRate: Int, val offsetMs: Long)

    suspend fun getOrAnalyze(context: Context, track: MediaTrack, isOutro: Boolean): AutoMixTrackFeatures? =
        withContext(Dispatchers.Default) {
            val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (power?.isPowerSaveMode == true) return@withContext null
            AutoMixCacheStore.get(context, track.id, isOutro)?.let { return@withContext it }
            val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
            runCatching {
                decode(context, track, isOutro, deadline)?.let { pcm ->
                    AutoMixAnalyzer.analyzePcmMono(pcm.samples, pcm.sampleRate, pcm.offsetMs, isOutro)
                        .also { AutoMixCacheStore.put(context, track.id, isOutro, it) }
                }
            }.onFailure { Log.w(TAG, "Analysis failed: ${it.message}") }.getOrNull()
        }

    private fun setLocalSource(
        context: Context,
        extractor: MediaExtractor,
        track: MediaTrack,
        isOutro: Boolean
    ): Boolean {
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
        val source = cachedSource(context, track.id, isOutro) ?: return false
        extractor.setDataSource(source)
        return true
    }

    private fun cachedSource(context: Context, trackId: String, requireComplete: Boolean): MediaDataSource? {
        val cache = PlayerCacheProvider.get(context)
        val prefix = "${trackId}_audio_"
        val (key, length) = cache.keys.filter { it.startsWith(prefix) }.mapNotNull { key ->
            val cached = cache.getCachedLength(key, 0L, Long.MAX_VALUE)
            val total = ContentMetadata.getContentLength(cache.getContentMetadata(key))
            if (cached <= 0L || (requireComplete && (total <= 0L || cached < total))) null else key to cached
        }.maxByOrNull { it.second } ?: return null
        return CachedSpansSource(cache.getCachedSpans(key).toList(), length)
    }

    private class CachedSpansSource(
        private val spans: List<CacheSpan>,
        private val length: Long
    ) : MediaDataSource() {
        private var openSpan: CacheSpan? = null
        private var file: RandomAccessFile? = null

        override fun getSize(): Long = length

        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= length) return -1
            val span = spans.firstOrNull { position >= it.position && position < it.position + it.length }
                ?: return -1
            if (span != openSpan) {
                file?.close()
                file = RandomAccessFile(span.file ?: return -1, "r")
                openSpan = span
            }
            val reader = file ?: return -1
            reader.seek(position - span.position)
            return reader.read(buffer, offset, minOf(size.toLong(), span.position + span.length - position).toInt())
        }

        override fun close() {
            file?.close()
            file = null
            openSpan = null
        }
    }

    private fun decode(context: Context, track: MediaTrack, isOutro: Boolean, deadline: Long): Pcm? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (!setLocalSource(context, extractor, track, isOutro)) return null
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
                extractor.seekTo((durationUs - WINDOW_US).coerceAtLeast(0L), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }
            val startUs = extractor.sampleTime
            if (startUs < 0L || (isOutro && durationUs - startUs > WINDOW_US * 2)) return null
            val targetUs = if (isOutro) durationUs - WINDOW_US else 0L
            var offsetUs = -1L

            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME) ?: return null)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var samples = ShortArray(0)
            var count = 0
            var inputDone = false
            val info = MediaCodec.BufferInfo()
            while (true) {
                if (SystemClock.elapsedRealtime() > deadline) return null
                if (!inputDone) {
                    val input = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (input >= 0) {
                        val buffer = decoder.getInputBuffer(input) ?: return null
                        val size = extractor.readSampleData(buffer, 0)
                        val timeUs = extractor.sampleTime
                        if (size < 0 || timeUs - startUs > WINDOW_US * 2) {
                            decoder.queueInputBuffer(input, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(input, 0, size, timeUs, 0)
                            extractor.advance()
                        }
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
                    val limit = (WINDOW_US / 1_000_000L + 1L).toInt() * sampleRate
                    if (samples.isEmpty()) samples = ShortArray(limit)
                    val keep = info.presentationTimeUs >= targetUs
                    val frames = if (keep) minOf(pcm.remaining() / channels, samples.size - count) else 0
                    if (frames > 0 && offsetUs < 0L) offsetUs = info.presentationTimeUs
                    repeat(frames) {
                        var sum = 0
                        repeat(channels) { sum += pcm.get() }
                        samples[count++] = (sum / channels).toShort()
                    }
                    decoder.releaseOutputBuffer(output, false)
                    val ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    if (ended || count >= samples.size) break
                }
            }
            if (count < sampleRate) return null
            return Pcm(samples.copyOf(count), sampleRate, offsetUs.coerceAtLeast(0L) / 1000L)
        } finally {
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}

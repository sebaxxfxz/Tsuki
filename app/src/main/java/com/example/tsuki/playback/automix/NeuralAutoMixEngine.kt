package com.example.tsuki.playback.automix

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

object NeuralAutoMixEngine {

    private const val TAG = "NeuralAutoMixEngine"
    private val mutex = Mutex()
    private var beatSession: OrtSession? = null
    private var vocalSession: OrtSession? = null
    @Volatile private var intraOpThreads: Int = 2

    suspend fun analyzeBeats(
        context: Context,
        mono: FloatArray,
        sampleRate: Int,
        offsetMs: Long
    ): NeuralPostProcessor.BeatGridResult? = guarded("Beat") {
        val model = AutoMixModelManager.beatModelFile(context) ?: return@guarded null
        val mel = AudioSpectralFrontend.computeBeatLogMel(mono, sampleRate) ?: return@guarded null
        val session = beatSession ?: openSession(model).also { beatSession = it }
        val shape = longArrayOf(1L, mel.frames.toLong(), mel.bins.toLong())
        val outputs = run(session, mel.data, shape)
        val downbeat = outputs.entries.firstOrNull { it.key.contains("down", ignoreCase = true) }
            ?: outputs.entries.elementAtOrNull(1)
            ?: return@guarded null
        val beat = outputs.entries.firstOrNull { it.key != downbeat.key } ?: return@guarded null
        if (beat.value.size != mel.frames || downbeat.value.size != mel.frames) return@guarded null
        NeuralPostProcessor.extractBeatGrid(beat.value, downbeat.value, AudioSpectralFrontend.BEAT_FPS, offsetMs)
    }

    suspend fun analyzeVocals(
        context: Context,
        left: FloatArray,
        right: FloatArray,
        sampleRate: Int,
        offsetMs: Long,
        isOutro: Boolean
    ): NeuralPostProcessor.VocalBoundaryResult? = guarded("Vocal") {
        val model = AutoMixModelManager.vocalModelFile(context) ?: return@guarded null
        val session = vocalSession ?: openSession(model).also { vocalSession = it }
        val fixedFrames = (session.inputInfo.values.first().info as TensorInfo).shape.last().toInt()
        val size = if (fixedFrames > 0) {
            AudioSpectralFrontend.vocalSamplesFor(fixedFrames, sampleRate)
        } else {
            left.size
        }
        val fittedLeft = AudioSpectralFrontend.fit(left, size, isOutro)
        val fittedRight = if (right === left) fittedLeft else AudioSpectralFrontend.fit(right, size, isOutro)
        val skippedMs = if (isOutro) (left.size - size).coerceAtLeast(0) * 1000L / sampleRate else 0L
        val mix = AudioSpectralFrontend.computeVocalMagnitudeStft(fittedLeft, fittedRight, sampleRate)
            ?: return@guarded null
        val shape = longArrayOf(1L, 2L, mix.bins.toLong(), mix.frames.toLong())
        val vocals = run(session, mix.data, shape).values.firstOrNull() ?: return@guarded null
        if (vocals.size != mix.data.size) return@guarded null
        val fps = AudioSpectralFrontend.VOCAL_SAMPLE_RATE.toFloat() / AudioSpectralFrontend.VOCAL_HOP
        NeuralPostProcessor.extractVocalBoundaries(vocals, mix.data, mix.frames, mix.bins, fps, offsetMs + skippedMs, isOutro)
    }

    suspend fun setThreads(threads: Int) = mutex.withLock {
        val clamped = threads.coerceIn(1, 4)
        if (clamped != intraOpThreads) {
            intraOpThreads = clamped
            closeSessions()
        }
    }

    suspend fun release() = mutex.withLock { closeSessions() }

    private fun closeSessions() {
        runCatching { beatSession?.close() }
        runCatching { vocalSession?.close() }
        beatSession = null
        vocalSession = null
    }

    private suspend fun <T> guarded(name: String, block: () -> T?): T? = mutex.withLock {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "$name inference failed: ${e.message}")
            null
        }
    }

    private fun openSession(model: File): OrtSession =
        OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(intraOpThreads)
            options.setInterOpNumThreads(1)
            options.setCPUArenaAllocator(false)
            options.setMemoryPatternOptimization(false)
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
            OrtEnvironment.getEnvironment().createSession(model.absolutePath, options)
        }

    private fun run(session: OrtSession, data: FloatArray, shape: LongArray): Map<String, FloatArray> {
        val buffer: FloatBuffer = ByteBuffer.allocateDirect(data.size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        buffer.put(data)
        buffer.rewind()
        return OnnxTensor.createTensor(OrtEnvironment.getEnvironment(), buffer, shape).use { input ->
            session.run(mapOf(session.inputNames.first() to input)).use { result ->
                val outputs = LinkedHashMap<String, FloatArray>()
                for ((name, value) in result) {
                    val floats = (value as? OnnxTensor)?.floatBuffer ?: continue
                    outputs[name] = FloatArray(floats.remaining()).also { floats.get(it) }
                }
                outputs
            }
        }
    }
}

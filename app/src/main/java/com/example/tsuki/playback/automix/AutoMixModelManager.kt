package com.example.tsuki.playback.automix

import android.content.Context
import android.util.Log
import com.example.tsuki.BuildConfig
import com.example.tsuki.R
import com.example.tsuki.network.SharedHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

sealed interface AutoMixModelsState {
    data object NotDownloaded : AutoMixModelsState
    data class Downloading(val progress: Float, val currentModel: String) : AutoMixModelsState
    data class Ready(val totalBytes: Long, val hasVocals: Boolean) : AutoMixModelsState
    data class Error(val message: String) : AutoMixModelsState
}

object AutoMixModelManifest {
    const val BEAT_FILE = "beat_this_final0_q8.onnx"
    const val VOCAL_FILE = "vocals_umxhq_int8.onnx"
    const val BEAT_URL = BuildConfig.AUTOMIX_BEAT_URL
    const val BEAT_SHA256 = BuildConfig.AUTOMIX_BEAT_SHA256
    const val VOCAL_URL = BuildConfig.AUTOMIX_VOCAL_URL
    const val VOCAL_SHA256 = BuildConfig.AUTOMIX_VOCAL_SHA256
}

object AutoMixModelManager {

    private class Model(val file: String, val url: String, val sha256: String)

    private const val TAG = "AutoMixModelManager"
    private const val DIRECTORY = "automix_models"
    private val models = listOf(
        Model(AutoMixModelManifest.BEAT_FILE, AutoMixModelManifest.BEAT_URL, AutoMixModelManifest.BEAT_SHA256),
        Model(AutoMixModelManifest.VOCAL_FILE, AutoMixModelManifest.VOCAL_URL, AutoMixModelManifest.VOCAL_SHA256)
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null
    private val _state = MutableStateFlow<AutoMixModelsState>(AutoMixModelsState.NotDownloaded)
    val state: StateFlow<AutoMixModelsState> = _state.asStateFlow()

    private fun directory(context: Context) = File(context.applicationContext.filesDir, DIRECTORY)

    private fun modelFile(context: Context, name: String): File? =
        File(directory(context), name).takeIf { it.isFile && it.length() > 0L }

    fun beatModelFile(context: Context): File? = modelFile(context, AutoMixModelManifest.BEAT_FILE)

    fun vocalModelFile(context: Context): File? = modelFile(context, AutoMixModelManifest.VOCAL_FILE)

    @Synchronized
    fun refresh(context: Context) {
        if (downloadJob?.isActive != true) _state.value = diskState(context)
    }

    private fun diskState(context: Context): AutoMixModelsState {
        val beat = beatModelFile(context) ?: return AutoMixModelsState.NotDownloaded
        val vocal = vocalModelFile(context)
        return AutoMixModelsState.Ready(beat.length() + (vocal?.length() ?: 0L), vocal != null)
    }

    @Synchronized
    fun downloadModels(context: Context) {
        if (downloadJob?.isActive == true) return
        val app = context.applicationContext
        if (beatModelFile(app) == null && AutoMixModelManifest.BEAT_URL.isBlank()) {
            _state.value = AutoMixModelsState.Error(app.getString(R.string.set_automix_models_no_source))
            return
        }
        val pending = models.filter { it.url.isNotBlank() && modelFile(app, it.file) == null }
        _state.value = AutoMixModelsState.Downloading(0f, pending.firstOrNull()?.file.orEmpty())
        downloadJob = scope.launch {
            try {
                pending.forEachIndexed { index, model ->
                    download(app, model) { fraction ->
                        _state.value = AutoMixModelsState.Downloading((index + fraction) / pending.size, model.file)
                    }
                }
                _state.value = diskState(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Model download failed: ${e.message}")
                _state.value = AutoMixModelsState.Error(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private suspend fun download(context: Context, model: Model, onProgress: (Float) -> Unit) {
        if (!model.url.startsWith("https://")) throw IOException("HTTPS required: ${model.file}")
        val folder = directory(context)
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Cannot create $DIRECTORY")
        val temporary = File(folder, "${model.file}.tmp")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            SharedHttpClient.base.newCall(Request.Builder().url(model.url).build()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body ?: throw IOException("Empty response")
                val total = body.contentLength()
                var received = 0L
                var reported = 0
                body.byteStream().use { input ->
                    temporary.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            received += read
                            val percent = if (total > 0L) (received * 100 / total).toInt() else 0
                            if (percent != reported) {
                                reported = percent
                                onProgress(percent / 100f)
                            }
                        }
                    }
                }
                if (received == 0L || (total > 0L && received != total)) throw IOException("Incomplete download")
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (model.sha256.isNotBlank() && !hash.equals(model.sha256, ignoreCase = true)) {
                throw IOException("SHA-256 mismatch: ${model.file}")
            }
            if (!temporary.renameTo(File(folder, model.file))) throw IOException("Cannot save ${model.file}")
        } finally {
            temporary.delete()
        }
    }

    suspend fun deleteModels(context: Context) {
        val job = synchronized(this) { downloadJob }
        job?.cancelAndJoin()
        NeuralAutoMixEngine.release()
        directory(context).listFiles()?.forEach { it.delete() }
        refresh(context)
    }
}

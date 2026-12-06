package com.example.tsuki.data.scrobble

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

class ScrobbleCredentialsStore private constructor(private val context: Context) {

    companion object {
        private const val CREDENTIALS_FILE_NAME = "tsuki_scrobble_secure.json"
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        private val mutex = Mutex()

        @Volatile
        private var instance: ScrobbleCredentialsStore? = null

        fun getInstance(context: Context): ScrobbleCredentialsStore =
            instance ?: synchronized(this) {
                instance ?: ScrobbleCredentialsStore(context.applicationContext).also { instance = it }
            }
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val credentialsFile: File = File(context.filesDir, CREDENTIALS_FILE_NAME)

    private val _credentials = MutableStateFlow(ScrobbleCredentials())
    val credentials: StateFlow<ScrobbleCredentials> = _credentials.asStateFlow()

    init {
        scope.launch {
            loadCredentials()
        }
    }

    suspend fun updateCredentials(transform: (ScrobbleCredentials) -> ScrobbleCredentials): ScrobbleCredentials =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val current = readFromFile()
                val updated = transform(current)
                writeToFile(updated)
                _credentials.value = updated
                updated
            }
        }

    suspend fun setLastFmConsent(enabled: Boolean, userConsent: Boolean) {
        updateCredentials {
            it.copy(
                lastFmEnabled = enabled && userConsent,
                lastFmUserConsent = userConsent
            )
        }
    }

    suspend fun setListenBrainzConsent(enabled: Boolean, userConsent: Boolean) {
        updateCredentials {
            it.copy(
                listenBrainzEnabled = enabled && userConsent,
                listenBrainzUserConsent = userConsent
            )
        }
    }

    suspend fun setLastFmSession(sessionKey: String?, username: String?) {
        updateCredentials {
            it.copy(
                lastFmSessionKey = sessionKey,
                lastFmUsername = username
            )
        }
    }

    suspend fun setListenBrainzToken(token: String?, username: String?) {
        updateCredentials {
            it.copy(
                listenBrainzToken = token,
                listenBrainzUsername = username
            )
        }
    }

    private suspend fun loadCredentials() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val loaded = readFromFile()
            _credentials.value = loaded
        }
    }

    private fun readFromFile(): ScrobbleCredentials {
        return try {
            if (!credentialsFile.exists()) return ScrobbleCredentials()
            val text = credentialsFile.readText()
            if (text.isBlank()) ScrobbleCredentials() else json.decodeFromString(text)
        } catch (_: Exception) {
            ScrobbleCredentials()
        }
    }

    private fun writeToFile(creds: ScrobbleCredentials) {
        try {
            val tempFile = File(context.filesDir, "$CREDENTIALS_FILE_NAME.tmp")
            val text = json.encodeToString(ScrobbleCredentials.serializer(), creds)
            tempFile.writeText(text)
            tempFile.renameTo(credentialsFile)
        } catch (_: Exception) {}
    }
}

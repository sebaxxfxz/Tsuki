package com.example.tsuki.auth

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.tsuki.network.YouTubeAccountInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

internal val Context.authDataStore by preferencesDataStore(
    name = "youtube_auth_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler(produceNewData = { emptyPreferences() })
)

fun hasValidAuthCookie(cookie: String?): Boolean =
    !cookie.isNullOrBlank() && (cookie.contains("SAPISID=") || cookie.contains("__Secure-3PAPISID="))

class YouTubeAuthManager private constructor(context: Context) {

    private val appContext: Context = context.applicationContext

    companion object {
        private val KEY_COOKIE = stringPreferencesKey("yt_cookie")
        private val KEY_VISITOR_DATA = stringPreferencesKey("yt_visitor_data")
        private val KEY_DATA_SYNC_ID = stringPreferencesKey("yt_data_sync_id")
        private val KEY_ACCOUNT_INFO = stringPreferencesKey("yt_account_info")
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        private const val ACCOUNTS_FILE_NAME = "tsuki_youtube_accounts.json"
        private val fileLock = Mutex()

        @Volatile
        private var instance: YouTubeAuthManager? = null

        fun getInstance(context: Context): YouTubeAuthManager =
            instance ?: synchronized(this) {
                instance ?: YouTubeAuthManager(context.applicationContext).also { instance = it }
            }

        operator fun invoke(context: Context): YouTubeAuthManager = getInstance(context)
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val accountsFile: File = File(appContext.filesDir, ACCOUNTS_FILE_NAME)
    private val initialized = CompletableDeferred<Unit>()

    private val _accounts = MutableStateFlow<List<YouTubeAccount>>(emptyList())
    val accounts: StateFlow<List<YouTubeAccount>> = _accounts.asStateFlow()

    private val _activeAccount = MutableStateFlow<YouTubeAccount?>(null)
    val activeAccount: StateFlow<YouTubeAccount?> = _activeAccount.asStateFlow()

    init {
        scope.launch {
            loadInitialAccounts()
        }
    }

    val cookie: Flow<String?> = _activeAccount.map { it?.cookie }
    val visitorData: Flow<String?> = _activeAccount.map { it?.visitorData }
    val dataSyncId: Flow<String?> = _activeAccount.map { it?.dataSyncId }
    val accountInfo: Flow<YouTubeAccountInfo?> = _activeAccount.map { it?.accountInfo }
    val isLoggedIn: Flow<Boolean> = _activeAccount.map { hasValidAuthCookie(it?.cookie) }

    suspend fun awaitInitialized() {
        initialized.await()
    }

    suspend fun getActiveAccount(): YouTubeAccount? {
        initialized.await()
        return _activeAccount.value
    }

    suspend fun getCookie(): String? = getActiveAccount()?.cookie

    suspend fun getVisitorData(): String? = getActiveAccount()?.visitorData

    suspend fun getDataSyncId(): String? = getActiveAccount()?.dataSyncId

    suspend fun saveSession(
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null,
        accountInfo: YouTubeAccountInfo? = null
    ) {
        if (!hasValidAuthCookie(cookie)) return
        val alias = accountInfo?.name?.ifBlank { null }
            ?: accountInfo?.channelHandle?.ifBlank { null }
            ?: "Cuenta"
        addOrUpdateAccount(
            alias = alias,
            cookie = cookie,
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            accountInfo = accountInfo,
            makeActive = true
        )
    }

    suspend fun addOrUpdateAccount(
        alias: String,
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null,
        accountInfo: YouTubeAccountInfo? = null,
        makeActive: Boolean = true
    ): YouTubeAccount = withContext(Dispatchers.IO) {
        val accountId = YouTubeAccountSelector.generateAccountId(cookie, accountInfo?.channelHandle)
        val newAccount = YouTubeAccount(
            id = accountId,
            alias = alias,
            cookie = cookie,
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            accountInfo = accountInfo,
            isActive = makeActive,
            addedAtMs = System.currentTimeMillis()
        )

        fileLock.withLock {
            val current = readAccountsFromFile()
            val updated = YouTubeAccountSelector.upsertAccount(current, newAccount, makeActive)
            writeAccountsToFile(updated)
            _accounts.value = updated
            _activeAccount.value = YouTubeAccountSelector.findActive(updated)
        }

        if (makeActive) {
            notifyAccountChanged()
        }
        newAccount
    }

    suspend fun switchAccount(accountId: String): Boolean = withContext(Dispatchers.IO) {
        val changed = fileLock.withLock {
            val current = readAccountsFromFile()
            if (current.none { it.id == accountId }) return@withContext false
            val updated = YouTubeAccountSelector.switchAccount(current, accountId)
            writeAccountsToFile(updated)
            _accounts.value = updated
            _activeAccount.value = YouTubeAccountSelector.findActive(updated)
            true
        }
        if (changed) {
            notifyAccountChanged()
        }
        changed
    }

    suspend fun removeAccount(accountId: String): Boolean = withContext(Dispatchers.IO) {
        val hadActive = _activeAccount.value?.id == accountId
        val changed = fileLock.withLock {
            val current = readAccountsFromFile()
            if (current.none { it.id == accountId }) return@withContext false
            val updated = YouTubeAccountSelector.removeAccount(current, accountId)
            writeAccountsToFile(updated)
            _accounts.value = updated
            _activeAccount.value = YouTubeAccountSelector.findActive(updated)
            true
        }
        if (changed && hadActive) {
            notifyAccountChanged()
        }
        changed
    }

    suspend fun renameAccount(accountId: String, newAlias: String): Boolean = withContext(Dispatchers.IO) {
        fileLock.withLock {
            val current = readAccountsFromFile()
            if (current.none { it.id == accountId }) return@withContext false
            val updated = YouTubeAccountSelector.renameAccount(current, accountId, newAlias)
            writeAccountsToFile(updated)
            _accounts.value = updated
            _activeAccount.value = YouTubeAccountSelector.findActive(updated)
            true
        }
    }

    suspend fun updateActiveAccountInfo(info: YouTubeAccountInfo): Boolean = withContext(Dispatchers.IO) {
        fileLock.withLock {
            val current = readAccountsFromFile()
            val active = YouTubeAccountSelector.findActive(current) ?: return@withContext false
            if (active.accountInfo == info) return@withContext false
            val updatedAlias = info.name.ifBlank { active.alias }
            val updated = current.map { acc ->
                if (acc.id == active.id) acc.copy(alias = updatedAlias, accountInfo = info) else acc
            }
            writeAccountsToFile(updated)
            _accounts.value = updated
            _activeAccount.value = YouTubeAccountSelector.findActive(updated)
            true
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        val active = _activeAccount.value
        if (active != null) {
            removeAccount(active.id)
        } else {
            fileLock.withLock {
                writeAccountsToFile(emptyList())
                _accounts.value = emptyList()
                _activeAccount.value = null
            }
        }
        notifyAccountChanged()
    }

    private suspend fun loadInitialAccounts() = withContext(Dispatchers.IO) {
        try {
            fileLock.withLock {
                val rawAccounts = readAccountsFromFile()
                if (rawAccounts.isNotEmpty()) {
                    val validAccounts = rawAccounts.filter { acc ->
                        val hasAuth = hasValidAuthCookie(acc.cookie)
                        val isBrokenPlaceholder = !acc.cookie.contains("LOGIN_INFO=") &&
                            acc.accountInfo?.channelHandle.isNullOrBlank() &&
                            (acc.accountInfo == null || acc.accountInfo.name == "Usuario")
                        hasAuth && !isBrokenPlaceholder
                    }
                    val normalized = if (validAccounts.isNotEmpty() && validAccounts.none { it.isActive }) {
                        validAccounts.mapIndexed { idx, acc -> if (idx == 0) acc.copy(isActive = true) else acc }
                    } else {
                        validAccounts
                    }
                    if (normalized != rawAccounts) {
                        writeAccountsToFile(normalized)
                    }
                    _accounts.value = normalized
                    _activeAccount.value = YouTubeAccountSelector.findActive(normalized)
                } else {
                    migrateFromDataStoreIfPresent()
                }
            }
        } finally {
            initialized.complete(Unit)
        }
    }

    private suspend fun migrateFromDataStoreIfPresent() {
        try {
            val prefs = appContext.authDataStore.data.firstOrNull() ?: return
            val legacyCookie = prefs[KEY_COOKIE]
            if (!legacyCookie.isNullOrBlank()) {
                val legacyVisitorData = prefs[KEY_VISITOR_DATA]
                val legacyDataSyncId = prefs[KEY_DATA_SYNC_ID]
                val legacyAccountInfo = prefs[KEY_ACCOUNT_INFO]?.let {
                    try {
                        json.decodeFromString<YouTubeAccountInfo>(it)
                    } catch (_: Exception) {
                        null
                    }
                }
                val alias = legacyAccountInfo?.name ?: "Principal"
                val id = YouTubeAccountSelector.generateAccountId(legacyCookie, legacyAccountInfo?.channelHandle)
                val migrated = listOf(
                    YouTubeAccount(
                        id = id,
                        alias = alias,
                        cookie = legacyCookie,
                        visitorData = legacyVisitorData,
                        dataSyncId = legacyDataSyncId,
                        accountInfo = legacyAccountInfo,
                        isActive = true,
                        addedAtMs = System.currentTimeMillis()
                    )
                )
                writeAccountsToFile(migrated)
                _accounts.value = migrated
                _activeAccount.value = migrated.first()

                appContext.authDataStore.edit {
                    it.remove(KEY_COOKIE)
                    it.remove(KEY_VISITOR_DATA)
                    it.remove(KEY_DATA_SYNC_ID)
                    it.remove(KEY_ACCOUNT_INFO)
                }
            }
        } catch (_: Exception) {}
    }

    private fun readAccountsFromFile(): List<YouTubeAccount> {
        return try {
            if (!accountsFile.exists()) return emptyList()
            val text = accountsFile.readText()
            if (text.isBlank()) emptyList() else json.decodeFromString(text)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeAccountsToFile(accounts: List<YouTubeAccount>) {
        try {
            val tempFile = File(appContext.filesDir, "$ACCOUNTS_FILE_NAME.tmp")
            val text = json.encodeToString(kotlinx.serialization.builtins.ListSerializer(YouTubeAccount.serializer()), accounts)
            tempFile.writeText(text)
            tempFile.renameTo(accountsFile)
        } catch (_: Exception) {}
    }

    private fun notifyAccountChanged() {
        try {
            File(appContext.cacheDir, "tsuki_home_feed_cache.json").delete()
        } catch (_: Exception) {}
        try {
            com.example.tsuki.data.subscriptions.TSukiSubscriptionFeedRepository.invalidateCache()
        } catch (_: Exception) {}
        try {
            com.example.tsuki.ui.screens.MusicHomeMemory.invalidate()
        } catch (_: Exception) {}
        try {
            com.example.tsuki.ui.screens.MusicRefreshBus.trigger()
        } catch (_: Exception) {}
    }
}

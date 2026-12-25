package com.example.tsuki.domain.repository

import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val audioQuality: Flow<String>
    val dataSaverEnabled: Flow<Boolean>
    val crossfadeDurationSec: Flow<Int>
    suspend fun setAudioQuality(quality: String)
    suspend fun setDataSaverEnabled(enabled: Boolean)
    suspend fun setCrossfadeDurationSec(seconds: Int)
}

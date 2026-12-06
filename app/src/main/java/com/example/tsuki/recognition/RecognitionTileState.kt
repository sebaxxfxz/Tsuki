package com.example.tsuki.recognition

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface RecognitionTileStatus {
    data object Idle : RecognitionTileStatus
    data object Listening : RecognitionTileStatus
    data object Processing : RecognitionTileStatus
    data class Success(val title: String, val artist: String) : RecognitionTileStatus
    data class Failed(val message: String?) : RecognitionTileStatus
}

object RecognitionTileState {
    private val _status = MutableStateFlow<RecognitionTileStatus>(RecognitionTileStatus.Idle)
    val status: StateFlow<RecognitionTileStatus> = _status.asStateFlow()

    fun update(newStatus: RecognitionTileStatus) {
        _status.value = newStatus
    }

    fun reset() {
        _status.value = RecognitionTileStatus.Idle
    }
}

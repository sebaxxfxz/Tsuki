package com.example.tsuki.auth

import com.example.tsuki.network.YouTubeAccountInfo
import kotlinx.serialization.Serializable

@Serializable
data class YouTubeAccount(
    val id: String,
    val alias: String,
    val cookie: String,
    val visitorData: String? = null,
    val dataSyncId: String? = null,
    val accountInfo: YouTubeAccountInfo? = null,
    val isActive: Boolean = false,
    val addedAtMs: Long = 0L
)

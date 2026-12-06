package com.example.tsuki.crash

data class CrashRecord(
    val id: String,
    val timestampMs: Long,
    val formattedDate: String,
    val appVersionName: String,
    val appVersionCode: Long,
    val deviceManufacturer: String,
    val deviceModel: String,
    val osRelease: String,
    val osSdkInt: Int,
    val threadName: String,
    val exceptionType: String,
    val exceptionMessage: String,
    val stackTrace: String,
    val fullReportText: String
)

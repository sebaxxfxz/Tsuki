package com.example.tsuki.playback

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

@UnstableApi
class YouTubeLoadErrorHandlingPolicy(
    minimumLoadableRetryCount: Int = 3
) : DefaultLoadErrorHandlingPolicy(minimumLoadableRetryCount) {

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        if (shouldFailFast(loadErrorInfo.exception)) {
            return C.TIME_UNSET
        }
        return capRetryDelayMs(super.getRetryDelayMsFor(loadErrorInfo))
    }

    companion object {
        private const val MAX_RETRY_DELAY_MS = 2_000L

        fun isFailFastHttpStatus(statusCode: Int): Boolean =
            statusCode == 403 || statusCode == 410

        fun capRetryDelayMs(baseDelayMs: Long): Long =
            if (baseDelayMs == C.TIME_UNSET) C.TIME_UNSET else baseDelayMs.coerceAtMost(MAX_RETRY_DELAY_MS)

        fun shouldFailFast(throwable: Throwable?): Boolean {
            var current = throwable
            while (current != null) {
                if (current is HttpDataSource.InvalidResponseCodeException) {
                    if (isFailFastHttpStatus(current.responseCode)) return true
                }
                current = current.cause
            }
            return false
        }
    }
}

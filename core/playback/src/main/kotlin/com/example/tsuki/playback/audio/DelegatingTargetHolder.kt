package com.example.tsuki.playback.audio

class DelegatingTargetHolder<T : Any>(initial: T) {

    @Volatile
    var current: T = initial
        private set

    fun shouldSwap(candidate: T?): Boolean {
        return candidate != null && candidate !== current
    }

    fun swap(
        newTarget: T,
        onBeforeSwap: (T) -> Unit = {},
        onAfterSwap: (T) -> Unit = {}
    ): Boolean {
        if (!shouldSwap(newTarget)) return false
        val old = current
        onBeforeSwap(old)
        current = newTarget
        onAfterSwap(newTarget)
        return true
    }
}

package com.example.tsuki.data.local

object SearchHistoryPolicy {
    const val MAX_ENTRIES = 10

    fun merge(current: List<String>, query: String): List<String> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return current
        return (listOf(trimmed) + current.filterNot { it.equals(trimmed, ignoreCase = true) }).take(MAX_ENTRIES)
    }
}

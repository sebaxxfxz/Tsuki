package com.example.tsuki.auth

import java.security.MessageDigest

object YouTubeAccountSelector {

    fun generateAccountId(cookie: String, channelHandle: String?): String {
        if (!channelHandle.isNullOrBlank()) {
            return "handle_" + channelHandle.trim().lowercase().replace("@", "")
        }
        val sapisidMatch = Regex("(?:SAPISID|__Secure-3PAPISID)=([^;\\s]+)").find(cookie)
        val seed = sapisidMatch?.groupValues?.get(1) ?: cookie.take(64)
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(seed.toByteArray(Charsets.UTF_8))
        return "acc_" + digest.take(8).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
    }

    fun findActive(accounts: List<YouTubeAccount>): YouTubeAccount? {
        return accounts.firstOrNull { it.isActive } ?: accounts.firstOrNull()
    }

    fun switchAccount(accounts: List<YouTubeAccount>, targetId: String): List<YouTubeAccount> {
        val exists = accounts.any { it.id == targetId }
        if (!exists) return accounts
        return accounts.map { account ->
            account.copy(isActive = (account.id == targetId))
        }
    }

    fun upsertAccount(
        accounts: List<YouTubeAccount>,
        account: YouTubeAccount,
        makeActive: Boolean
    ): List<YouTubeAccount> {
        val existingIndex = accounts.indexOfFirst { it.id == account.id }
        val updatedList = accounts.toMutableList()
        val accountToStore = if (makeActive || accounts.isEmpty()) {
            account.copy(isActive = true)
        } else {
            account.copy(isActive = account.isActive)
        }

        if (existingIndex >= 0) {
            updatedList[existingIndex] = accountToStore
        } else {
            updatedList.add(accountToStore)
        }

        return if (accountToStore.isActive) {
            updatedList.map {
                if (it.id == accountToStore.id) it else it.copy(isActive = false)
            }
        } else {
            if (updatedList.none { it.isActive } && updatedList.isNotEmpty()) {
                updatedList.mapIndexed { idx, acc -> if (idx == 0) acc.copy(isActive = true) else acc }
            } else {
                updatedList
            }
        }
    }

    fun removeAccount(accounts: List<YouTubeAccount>, targetId: String): List<YouTubeAccount> {
        val remaining = accounts.filterNot { it.id == targetId }
        if (remaining.isEmpty()) return emptyList()
        val hadActive = accounts.any { it.id == targetId && it.isActive }
        return if (hadActive) {
            remaining.mapIndexed { idx, acc ->
                acc.copy(isActive = (idx == 0))
            }
        } else {
            remaining
        }
    }

    fun renameAccount(accounts: List<YouTubeAccount>, targetId: String, newAlias: String): List<YouTubeAccount> {
        if (newAlias.isBlank()) return accounts
        return accounts.map {
            if (it.id == targetId) it.copy(alias = newAlias.trim()) else it
        }
    }
}

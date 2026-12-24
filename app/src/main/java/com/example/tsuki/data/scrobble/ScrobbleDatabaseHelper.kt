package com.example.tsuki.data.scrobble

import com.example.tsuki.core.data.db.TsukiDatabase
import com.example.tsuki.core.data.db.entities.PendingScrobbleEntity

class ScrobbleDatabaseHelper(db: TsukiDatabase) {

    private val dao = db.scrobbleDao()

    companion object {
        const val DATABASE_NAME = "tsuki_scrobbles.db"
        const val DATABASE_VERSION = 1
        const val TABLE_PENDING = "pending_scrobbles"
    }

    fun enqueue(service: ScrobbleService, track: ScrobbleTrack): Long {
        return dao.insertBlocking(
            PendingScrobbleEntity(
                service = service.name,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationSeconds = track.durationSeconds,
                timestampSeconds = track.timestampSeconds,
                retryCount = 0,
                createdAtMs = System.currentTimeMillis()
            )
        )
    }

    fun fetchPending(limit: Int = 50): List<PendingScrobble> {
        return dao.fetchPendingBlocking(limit).map { entity ->
            val service = try {
                ScrobbleService.valueOf(entity.service)
            } catch (_: Exception) {
                ScrobbleService.LASTFM
            }
            PendingScrobble(
                id = entity.id,
                service = service,
                title = entity.title,
                artist = entity.artist,
                album = entity.album,
                durationSeconds = entity.durationSeconds,
                timestampSeconds = entity.timestampSeconds,
                retryCount = entity.retryCount,
                createdAtMs = entity.createdAtMs
            )
        }
    }

    fun delete(id: Long): Boolean = dao.deleteByIdBlocking(id) > 0

    fun incrementRetry(id: Long): Boolean = dao.incrementRetryBlocking(id) > 0

    fun count(): Int = dao.countBlocking()

    fun clear() {
        dao.clearBlocking()
    }
}

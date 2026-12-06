package com.example.tsuki.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

object PendingDatabaseRestore {

    fun prepare(context: Context, databaseFile: File, maxSupportedVersion: Int? = null) {
        check(databaseFile.isFile) { "Database file does not exist or is invalid" }
        SQLiteDatabase.openDatabase(
            databaseFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        ).use { database ->
            if (maxSupportedVersion != null) {
                check(database.version in 1..maxSupportedVersion) {
                    "Unsupported database version: ${database.version}"
                }
            }
            database.rawQuery("PRAGMA quick_check", null).use { cursor ->
                check(cursor.moveToFirst() && cursor.getString(0) == "ok" && !cursor.moveToNext()) {
                    "Database corruption detected by quick_check"
                }
            }
            database.rawQuery("PRAGMA journal_mode = DELETE", null).use { cursor ->
                check(cursor.moveToFirst() && cursor.getString(0).equals("delete", ignoreCase = true)) {
                    "Failed to consolidate SQLite journal mode to DELETE"
                }
            }
        }
        FileOutputStream(databaseFile, true).use { it.fd.sync() }
    }

    fun commit(context: Context, databaseFile: File, targetDatabaseName: String) {
        val pendingFile = context.getDatabasePath("$targetDatabaseName.restore")
        pendingFile.parentFile?.mkdirs()
        try {
            Files.move(
                databaseFile.toPath(),
                pendingFile.toPath(),
                ATOMIC_MOVE,
                REPLACE_EXISTING
            )
        } catch (_: Exception) {
            databaseFile.copyTo(pendingFile, overwrite = true)
            databaseFile.delete()
        }
    }

    fun install(context: Context, targetDatabaseName: String) {
        val pendingFile = context.getDatabasePath("$targetDatabaseName.restore")
        if (!pendingFile.exists()) return

        listOf("-wal", "-shm", "-journal").forEach { suffix ->
            val sidecar = context.getDatabasePath("$targetDatabaseName$suffix")
            if (sidecar.exists()) {
                check(sidecar.delete()) { "Failed to delete database sidecar: ${sidecar.name}" }
            }
        }
        val targetPath = context.getDatabasePath(targetDatabaseName)
        targetPath.parentFile?.mkdirs()
        try {
            Files.move(
                pendingFile.toPath(),
                targetPath.toPath(),
                ATOMIC_MOVE,
                REPLACE_EXISTING
            )
        } catch (_: Exception) {
            pendingFile.copyTo(targetPath, overwrite = true)
            pendingFile.delete()
        }
    }

    fun restoreDatabase(
        context: Context,
        incomingDbFile: File,
        targetDatabaseName: String,
        maxSupportedVersion: Int? = null
    ) {
        prepare(context, incomingDbFile, maxSupportedVersion)
        commit(context, incomingDbFile, targetDatabaseName)
        install(context, targetDatabaseName)
    }
}

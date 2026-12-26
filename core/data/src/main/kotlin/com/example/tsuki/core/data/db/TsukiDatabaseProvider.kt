package com.example.tsuki.core.data.db

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.tsuki.core.data.db.migration.AndroidLegacyTableSource
import com.example.tsuki.core.data.db.migration.LegacySqliteMigrator
import com.example.tsuki.core.data.db.migration.SharedPrefsLegacyMigrationStateStore
import com.example.tsuki.core.data.db.migration.SupportSqliteMigrationTarget
import java.io.File

object TsukiDatabaseProvider {
    @Volatile
    private var instance: TsukiDatabase? = null

    fun getInstance(context: Context): TsukiDatabase {
        return instance ?: synchronized(this) {
            instance ?: buildDatabase(context.applicationContext).also { instance = it }
        }
    }

    private fun buildDatabase(appContext: Context): TsukiDatabase {
        appContext.deleteDatabase("tsuki_scrobbles.db")
        File(appContext.filesDir, "tsuki_scrobble_secure.json").delete()
        return Room.databaseBuilder(
            appContext,
            TsukiDatabase::class.java,
            TsukiDatabase.DATABASE_NAME
        )
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addMigrations(TsukiDatabase.MIGRATION_1_2)
            .addCallback(object : RoomDatabase.Callback() {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    runCatching {
                        LegacySqliteMigrator.migrateAll(
                            source = AndroidLegacyTableSource(appContext),
                            target = SupportSqliteMigrationTarget(db),
                            stateStore = SharedPrefsLegacyMigrationStateStore(appContext)
                        )
                    }
                }
            })
            .build()
    }
}

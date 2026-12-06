package com.example.tsuki.data.backup

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase

interface BackupTableReader {
    fun tableNames(): Set<String>
    fun columnNames(table: String): Set<String>
    fun queryRows(sql: String): List<Map<String, Any?>>
}

class AndroidSqliteTableReader(private val db: SQLiteDatabase) : BackupTableReader {

    override fun tableNames(): Set<String> {
        val out = LinkedHashSet<String>()
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
            while (cursor.moveToNext()) {
                cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { out.add(it) }
            }
        }
        return out
    }

    override fun columnNames(table: String): Set<String> {
        val safeTable = table.replace("\"", "\"\"")
        val out = LinkedHashSet<String>()
        db.rawQuery("PRAGMA table_info(\"$safeTable\")", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                val col = if (nameIdx >= 0) cursor.getString(nameIdx) else cursor.getString(1)
                col?.takeIf { it.isNotBlank() }?.let { out.add(it) }
            }
        }
        return out
    }

    override fun queryRows(sql: String): List<Map<String, Any?>> {
        val out = ArrayList<Map<String, Any?>>()
        db.rawQuery(sql, null).use { cursor ->
            val cols = cursor.columnNames
            while (cursor.moveToNext()) {
                val row = LinkedHashMap<String, Any?>(cols.size)
                for (i in cols.indices) {
                    row[cols[i]] = when (cursor.getType(i)) {
                        Cursor.FIELD_TYPE_NULL -> null
                        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                        Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(i)
                        Cursor.FIELD_TYPE_STRING -> cursor.getString(i)
                        Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(i)
                        else -> cursor.getString(i)
                    }
                }
                out.add(row)
            }
        }
        return out
    }
}

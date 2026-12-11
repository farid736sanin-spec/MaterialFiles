/*
 * Copyright (c) 2026 Bored Programmer
 * All Rights Reserved.
 */

package me.zhanghai.android.files.audit

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import me.zhanghai.android.files.BuildConfig
import me.zhanghai.android.files.app.application

object AuditStore {
    private const val DB_NAME = "audit.db"
    private const val DB_VERSION = 1
    private const val TABLE = "audit"
    private const val COL_ID = "id"
    private const val COL_TIMESTAMP = "timestamp_millis"
    private const val COL_OPERATION = "operation"
    private const val COL_BUILD = "build"
    private const val COL_DETAILS = "details"

    private val helper by lazy { Helper(application) }

    fun currentBuildLabel(): String =
        "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

    @Synchronized
    fun log(operation: String, details: String = "", build: String = currentBuildLabel()): Long {
        val db = helper.writableDatabase
        val values = ContentValues().apply {
            put(COL_TIMESTAMP, System.currentTimeMillis())
            put(COL_OPERATION, operation.ifBlank { "Unknown" })
            put(COL_BUILD, build.ifBlank { currentBuildLabel() })
            put(COL_DETAILS, details)
        }
        return db.insert(TABLE, null, values)
    }

    @Synchronized
    fun list(limit: Int = 1000): List<AuditEntry> {
        val db = helper.readableDatabase
        val entries = mutableListOf<AuditEntry>()
        db.query(
            TABLE,
            arrayOf(COL_ID, COL_TIMESTAMP, COL_OPERATION, COL_BUILD, COL_DETAILS),
            null,
            null,
            null,
            null,
            "$COL_ID DESC",
            limit.coerceAtLeast(1).toString()
        ).use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(COL_ID)
            val tsIndex = cursor.getColumnIndexOrThrow(COL_TIMESTAMP)
            val opIndex = cursor.getColumnIndexOrThrow(COL_OPERATION)
            val buildIndex = cursor.getColumnIndexOrThrow(COL_BUILD)
            val detailsIndex = cursor.getColumnIndexOrThrow(COL_DETAILS)
            while (cursor.moveToNext()) {
                entries += AuditEntry(
                    id = cursor.getLong(idIndex),
                    timestampMillis = cursor.getLong(tsIndex),
                    operation = cursor.getString(opIndex).orEmpty(),
                    build = cursor.getString(buildIndex).orEmpty(),
                    details = cursor.getString(detailsIndex).orEmpty()
                )
            }
        }
        return entries
    }

    @Synchronized
    fun count(): Int {
        helper.readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    @Synchronized
    fun clear() {
        helper.writableDatabase.delete(TABLE, null, null)
    }

    private class Helper(context: Context) :
        SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE $TABLE (
                    $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                    $COL_TIMESTAMP INTEGER NOT NULL,
                    $COL_OPERATION TEXT NOT NULL,
                    $COL_BUILD TEXT NOT NULL,
                    $COL_DETAILS TEXT NOT NULL DEFAULT ''
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX idx_audit_timestamp ON $TABLE($COL_TIMESTAMP DESC)"
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    }
}

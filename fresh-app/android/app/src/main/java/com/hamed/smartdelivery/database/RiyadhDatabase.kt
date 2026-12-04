package com.hamed.smartdelivery.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.security.MessageDigest

/**
 * Installs the bundled, immutable Riyadh source database and verifies it before use.
 * No fallback database is ever created: a missing or altered source is a hard failure.
 */
object RiyadhDatabase {
    const val DATABASE_NAME = "hamed_smart_delivery_riyadh.sqlite"
    const val EXPECTED_SHA256 =
        "0b3856d9934f08626e39984b4cca9c52ad529b708411d958f6bfd92a651f0fc1"

    data class Verification(
        val sha256: String,
        val userTableCount: Int,
        val tableNames: List<String>
    )

    fun verifyAndOpen(context: Context): Verification {
        val destination = File(context.noBackupFilesDir, DATABASE_NAME)
        if (!destination.exists() || sha256(destination) != EXPECTED_SHA256) {
            val temporary = File(context.noBackupFilesDir, "$DATABASE_NAME.tmp")
            if (temporary.exists()) temporary.delete()
            context.assets.open(DATABASE_NAME).use { input ->
                temporary.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            val copiedHash = sha256(temporary)
            check(copiedHash == EXPECTED_SHA256) {
                "Riyadh database asset checksum mismatch: $copiedHash"
            }
            check(!destination.exists() || destination.delete()) {
                "Unable to replace invalid local Riyadh database copy"
            }
            check(temporary.renameTo(destination)) {
                "Unable to install verified Riyadh database"
            }
        }

        val actualHash = sha256(destination)
        check(actualHash == EXPECTED_SHA256) {
            "Installed Riyadh database checksum mismatch: $actualHash"
        }

        val database = SQLiteDatabase.openDatabase(
            destination.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
        try {
            val integrity = database.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                check(cursor.moveToFirst()) { "SQLite integrity_check returned no result" }
                cursor.getString(0)
            }
            check(integrity.equals("ok", ignoreCase = true)) {
                "Riyadh database integrity check failed: $integrity"
            }

            val tables = mutableListOf<String>()
            database.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) tables += cursor.getString(0)
            }
            check(tables.isNotEmpty()) {
                "Verified Riyadh database contains no application tables"
            }
            return Verification(actualHash, tables.size, tables)
        } finally {
            database.close()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

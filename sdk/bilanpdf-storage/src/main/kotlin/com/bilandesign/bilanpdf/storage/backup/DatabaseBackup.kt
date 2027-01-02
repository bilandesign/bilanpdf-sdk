package com.bilandesign.bilanpdf.storage.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.useWriterConnection
import com.bilandesign.bilanpdf.storage.BilanPdfDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Summary of a validated backup file. */
data class BackupInfo(
    val documents: Int,
    val locations: Int,
    val schemaVersion: Int
)

/**
 * Full-file backup and restore of the BilanPDF Room database.
 *
 * Export takes a consistent snapshot with `VACUUM INTO` through the configured
 * SQLite driver (the bundled one supports it on every API level). Restore never
 * swaps the database while it is open: it validates the file, stores it as
 * pending, and [applyPendingRestore] replaces the database on the next process
 * start (called from `Application.onCreate` before Room opens it).
 */
class DatabaseBackup(context: Context) {

    private val appContext = context.applicationContext

    /** Writes a consistent copy of [database] to [destination]; returns its size. */
    suspend fun export(database: BilanPdfDatabase, destination: Uri): Long =
        withContext(Dispatchers.IO) {
            val temp = File(appContext.cacheDir, "bilanpdf-backup-${System.nanoTime()}.db")
            try {
                database.useWriterConnection { connection ->
                    connection.usePrepared("VACUUM INTO ?") { statement ->
                        statement.bindText(1, temp.absolutePath)
                        statement.step()
                    }
                }
                appContext.contentResolver.openOutputStream(destination, "wt")?.use { output ->
                    temp.inputStream().use { it.copyTo(output) }
                } ?: throw IOException("Cannot open output $destination")
                temp.length()
            } finally {
                temp.delete()
            }
        }

    /**
     * Validates [source] and stores it as the pending restore.
     *
     * @return null when the file is not a compatible BilanPDF database.
     */
    suspend fun prepareRestore(
        database: BilanPdfDatabase,
        source: Uri
    ): BackupInfo? = withContext(Dispatchers.IO) {
        val temp = File(appContext.cacheDir, "bilanpdf-restore-${System.nanoTime()}.db")
        try {
            appContext.contentResolver.openInputStream(source)?.use { input ->
                temp.outputStream().use { input.copyTo(it) }
            } ?: return@withContext null

            val currentVersion = schemaVersion(database)
            val info = inspect(temp, currentVersion) ?: return@withContext null
            temp.copyTo(stagedFile(), overwrite = true)
            info
        } finally {
            temp.delete()
        }
    }

    /** Reads `PRAGMA user_version` through the configured driver. */
    internal suspend fun schemaVersion(database: BilanPdfDatabase): Int =
        database.useWriterConnection { connection ->
            connection.usePrepared("PRAGMA user_version") { statement ->
                if (statement.step()) statement.getInt(0) else 0
            }
        }

    /**
     * Marks the validated restore as pending; it is applied on the next start.
     * Call only after the user confirmed.
     */
    fun commitPendingRestore(): Boolean {
        val staged = stagedFile()
        if (!staged.isFile) return false
        val pending = pendingFile()
        if (pending.exists()) pending.delete()
        if (staged.renameTo(pending)) return true
        staged.copyTo(pending, overwrite = true)
        staged.delete()
        return true
    }

    /** Drops a validated but not confirmed restore. */
    fun discardStagedRestore() {
        stagedFile().delete()
    }

    /**
     * Replaces the database with the pending restore. Must run before Room
     * opens the database (from `Application.onCreate`).
     *
     * @return true when a restore was applied.
     */
    fun applyPendingRestore(): Boolean {
        val pending = pendingFile()
        val target = appContext.getDatabasePath(BilanPdfDatabase.DEFAULT_NAME)
        target.parentFile?.mkdirs()
        val targetWal = File("${target.path}-wal")
        val targetShm = File("${target.path}-shm")
        val previous = File(target.parentFile, "${target.name}.pre-restore")
        val previousWal = File("${previous.path}-wal")
        val previousShm = File("${previous.path}-shm")

        if (!pending.isFile) {
            if (previous.exists() && !target.exists()) {
                // The process died after moving the old database away and before
                // installing the restore: roll back to the previous database.
                rollbackRestore(target, targetWal, targetShm, previous, previousWal, previousShm)
            } else if (target.exists()) {
                // A completed restore left a stale rollback copy; clean it up.
                previous.delete()
                previousWal.delete()
                previousShm.delete()
            }
            return false
        }

        if (target.exists()) {
            if (!previous.exists()) {
                if (!target.renameTo(previous)) return false
                if (!moveOptional(targetWal, previousWal) ||
                    !moveOptional(targetShm, previousShm)
                ) {
                    rollbackRestore(target, targetWal, targetShm, previous, previousWal, previousShm)
                    return false
                }
            } else {
                // Keep the previous rollback copy intact and try installing the
                // pending file over the current target.
                target.delete()
                targetWal.delete()
                targetShm.delete()
            }
        }

        val installed = pending.renameTo(target) || try {
            pending.copyTo(target, overwrite = true)
            pending.delete()
            true
        } catch (_: Throwable) {
            false
        }
        if (!installed) {
            target.delete()
            rollbackRestore(target, targetWal, targetShm, previous, previousWal, previousShm)
            return false
        }

        targetWal.delete()
        targetShm.delete()
        previous.delete()
        previousWal.delete()
        previousShm.delete()
        return true
    }

    private fun moveOptional(from: File, to: File): Boolean {
        if (!from.exists()) return true
        if (from.renameTo(to)) return true
        return try {
            from.copyTo(to, overwrite = true)
            from.delete()
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun rollbackRestore(
        target: File,
        targetWal: File,
        targetShm: File,
        previous: File,
        previousWal: File,
        previousShm: File
    ) {
        if (!previous.exists()) return
        target.delete()
        targetWal.delete()
        targetShm.delete()
        if (previous.renameTo(target)) {
            if (previousWal.exists()) {
                if (!previousWal.renameTo(targetWal)) {
                    runCatching { previousWal.copyTo(targetWal, overwrite = true) }
                }
            }
            if (previousShm.exists()) {
                if (!previousShm.renameTo(targetShm)) {
                    runCatching { previousShm.copyTo(targetShm, overwrite = true) }
                }
            }
        }
    }

    fun hasPendingRestore(): Boolean = pendingFile().isFile

    private fun pendingFile(): File = File(appContext.filesDir, PENDING_NAME)

    private fun stagedFile(): File = File(appContext.filesDir, STAGED_NAME)

    /**
     * Checks the SQLite header, integrity, schema version and required tables.
     * Internal for tests.
     */
    internal fun inspect(file: File, currentVersion: Int): BackupInfo? {
        if (file.length() < MIN_DATABASE_BYTES) return null

        val header = ByteArray(16)
        file.inputStream().use { input ->
            var read = 0
            while (read < header.size) {
                val count = input.read(header, read, header.size - read)
                if (count <= 0) return null
                read += count
            }
        }
        if (String(header, Charsets.US_ASCII) != "SQLite format 3\u0000") return null

        val db = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        } catch (_: Throwable) {
            return null
        }

        return db.use { database ->
            if (database.version > currentVersion) return@use null

            val integrity = database.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
            if (integrity != "ok") return@use null

            val tables = database.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table'",
                null
            ).use { cursor ->
                buildSet {
                    while (cursor.moveToNext()) add(cursor.getString(0))
                }
            }
            if (!tables.containsAll(REQUIRED_TABLES)) return@use null

            BackupInfo(
                documents = database.rawQuery("SELECT COUNT(*) FROM documents", null)
                    .use { if (it.moveToFirst()) it.getInt(0) else 0 },
                locations = database.rawQuery("SELECT COUNT(*) FROM document_locations", null)
                    .use { if (it.moveToFirst()) it.getInt(0) else 0 },
                schemaVersion = database.version
            )
        }
    }

    companion object {
        const val PENDING_NAME = "bilanpdf-pending-restore.db"
        const val STAGED_NAME = "bilanpdf-staged-restore.db"

        private const val MIN_DATABASE_BYTES = 100L
        private val REQUIRED_TABLES = setOf("documents", "document_locations")
    }
}

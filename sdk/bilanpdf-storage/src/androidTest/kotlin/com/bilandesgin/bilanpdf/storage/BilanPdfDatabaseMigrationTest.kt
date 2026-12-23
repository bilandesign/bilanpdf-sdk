package com.bilandesgin.bilanpdf.storage

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BilanPdfDatabaseMigrationTest {

    private val databaseName = "migration-test.db"
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        BilanPdfDatabase::class.java
    )

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    private fun SupportSQLiteDatabase.assertCount(table: String, expected: Int) {
        query("SELECT COUNT(*) FROM `$table`").use { cursor ->
            cursor.moveToFirst()
            assertEquals(expected, cursor.getInt(0))
        }
    }

    /**
     * The legacy FTS4 part is migrated with the platform SQLite (the test
     * helper), then 8→9 runs with the bundled driver because FTS5 is not
     * available in the platform SQLite.
     */
    @Test
    fun migratesFrom1To9AndKeepsExistingRows() {
        helper.createDatabase(databaseName, 1).apply {
            execSQL(
                "INSERT INTO documents (id, title, pageCount, createdAt, updatedAt) " +
                    "VALUES (1, 'book', NULL, 10, 10)"
            )
            execSQL(
                "INSERT INTO document_locations " +
                    "(id, documentId, uri, displayName, sizeBytes, lastModified, folderId, accessState, addedAt, lastSeenAt) " +
                    "VALUES (1, 1, 'file:///book.pdf', 'book.pdf', 100, 20, NULL, 'OK', 10, 10)"
            )
            close()
        }

        helper.runMigrationsAndValidate(
            databaseName,
            8,
            true,
            BilanPdfDatabase.MIGRATION_1_2,
            BilanPdfDatabase.MIGRATION_2_3,
            BilanPdfDatabase.MIGRATION_3_4,
            BilanPdfDatabase.MIGRATION_4_5,
            BilanPdfDatabase.MIGRATION_5_6,
            BilanPdfDatabase.MIGRATION_6_7,
            BilanPdfDatabase.MIGRATION_7_8
        ).apply {
            assertCount("documents", 1)
            assertCount("document_locations", 1)
            assertCount("document_text_fts", 0)
            close()
        }

        val database = Room.databaseBuilder(context, BilanPdfDatabase::class.java, databaseName)
            .addMigrations(BilanPdfDatabase.MIGRATION_8_9)
            .setDriver(BundledSQLiteDriver())
            .build()
        try {
            // The DAO call would fail if the migration ran on the platform
            // SQLite (which has no FTS5); success proves the bundled one.
            runBlocking {
                assertEquals(1, database.libraryDao().documentCount())
            }
        } finally {
            database.close()
        }
    }

    @Test
    fun migrationTo9IndexesExistingText() {
        helper.createDatabase(databaseName, 8).apply {
            execSQL(
                "INSERT INTO documents (id, title, pageCount, createdAt, updatedAt, isFavorite) " +
                    "VALUES (1, 'book', 1, 10, 10, 0)"
            )
            execSQL(
                "INSERT INTO document_text " +
                    "(id, documentId, pageIndex, text, normalizedText, extractedAt) " +
                    "VALUES (1, 1, 0, 'Some Text', 'some text', 10)"
            )
            close()
        }

        val database = Room.databaseBuilder(context, BilanPdfDatabase::class.java, databaseName)
            .addMigrations(BilanPdfDatabase.MIGRATION_8_9)
            .setDriver(BundledSQLiteDriver())
            .build()
        try {
            runBlocking {
                val hits = database.textDao().searchRaw(
                    androidx.sqlite.db.SimpleSQLiteQuery(
                        "SELECT t.documentId, t.pageIndex, t.text FROM document_text_fts " +
                            "JOIN document_text t ON t.id = document_text_fts.rowid " +
                            "WHERE document_text_fts MATCH ? LIMIT ?",
                        arrayOf<Any>("some", 10)
                    )
                )
                assertEquals(1, hits.size)
                assertEquals(0, hits.single().pageIndex)
            }
        } finally {
            database.close()
        }

    }
}

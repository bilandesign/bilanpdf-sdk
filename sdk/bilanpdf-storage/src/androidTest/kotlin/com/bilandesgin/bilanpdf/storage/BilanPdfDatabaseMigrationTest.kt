package com.bilandesgin.bilanpdf.storage

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BilanPdfDatabaseMigrationTest {

    private val databaseName = "migration-test.db"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        BilanPdfDatabase::class.java
    )

    private fun SupportSQLiteDatabase.assertCount(table: String, expected: Int) {
        query("SELECT COUNT(*) FROM `$table`").use { cursor ->
            cursor.moveToFirst()
            assertEquals(expected, cursor.getInt(0))
        }
    }

    @Test
    fun migratesFrom1To8AndKeepsExistingRows() {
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
            assertCount("location_fingerprints", 0)
            assertCount("bookmarks", 0)
            assertCount("annotations", 0)
            assertCount("annotation_rects", 0)
            assertCount("private_notes", 0)
            assertCount("reading_progress", 0)
            assertCount("document_text", 0)
            assertCount("document_text_fts", 0)
            assertCount("reading_sessions", 0)
            assertCount("tags", 0)
            assertCount("document_tags", 0)
            close()
        }
    }
}

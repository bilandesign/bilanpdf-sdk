package com.bilandesgin.bilanpdf.storage

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Proves that the production database uses the bundled SQLite driver and that
 * this SQLite provides FTS5 (the platform one does not).
 */
@RunWith(AndroidJUnit4::class)
class BundledSqliteTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "bundled-sqlite-test.db"

    @Before
    fun setUp() {
        context.deleteDatabase(name)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(name)
    }

    @Test
    fun productionDatabaseUsesTheBundledDriver() = runBlocking {
        val database = BilanPdfDatabase.build(context, name)
        try {
            // A DAO call works through the driver.
            assertEquals(0, database.libraryDao().documentCount())

            // Room throws exactly when a driver is configured instead of the
            // framework SupportSQLiteOpenHelper.
            try {
                database.openHelper
                fail("expected no framework open helper when a driver is configured")
            } catch (_: IllegalStateException) {
                // Expected: the bundled driver is in use.
            }
        } finally {
            database.close()
        }
    }

    @Test
    fun bundledSqliteProvidesFts5() {
        val connection = BundledSQLiteDriver().open(":memory:")
        try {
            connection.exec("CREATE VIRTUAL TABLE fts5_probe USING fts5(text)")
            connection.exec("INSERT INTO fts5_probe VALUES ('hello world')")

            val statement: androidx.sqlite.SQLiteStatement =
                connection.prepare("SELECT text FROM fts5_probe WHERE fts5_probe MATCH 'hello'")
            try {
                assertTrue(statement.step())
                val text: String? = statement.getText(0)
                assertTrue(text!!.contains("hello"))
            } finally {
                statement.close()
            }
        } finally {
            connection.close()
        }
    }

    private fun androidx.sqlite.SQLiteConnection.exec(sql: String) {
        val statement = prepare(sql)
        try {
            statement.step()
        } finally {
            statement.close()
        }
    }
}

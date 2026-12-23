package com.bilandesgin.bilanpdf.storage.backup

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesgin.bilanpdf.storage.BilanPdfDatabase
import com.bilandesgin.bilanpdf.storage.repository.LibraryRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DatabaseBackupTest {

    private lateinit var context: Context
    private lateinit var database: BilanPdfDatabase
    private lateinit var root: File
    private lateinit var backup: DatabaseBackup
    private lateinit var databaseName: String

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        databaseName = "backup-test-${System.nanoTime()}.db"
        database = Room.databaseBuilder(context, BilanPdfDatabase::class.java, databaseName).setDriver(BundledSQLiteDriver()).build()
        root = File(context.filesDir, "backup-test-${System.nanoTime()}").apply { mkdirs() }
        backup = DatabaseBackup(context)
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(databaseName)
        root.deleteRecursively()
    }

    private suspend fun addOneDocument(): File {
        val repository = LibraryRepository(database.libraryDao(), context.contentResolver)
        val pdf = File(root, "book.pdf").apply { writeBytes("%PDF-1.4\n".toByteArray()) }
        repository.addDocument(Uri.fromFile(pdf))
        return pdf
    }

    @Test
    fun exportsAValidBackup() = runBlocking {
        addOneDocument()
        val destination = File(root, "backup.db")

        val size = backup.export(database, Uri.fromFile(destination))

        assertTrue(size > 0)
        val info = backup.inspect(destination, backup.schemaVersion(database))
        assertNotNull(info)
        assertEquals(1, info!!.documents)
        assertEquals(1, info.locations)
    }

    @Test
    fun rejectsGarbage() {
        val garbage = File(root, "garbage.db").apply { writeBytes(ByteArray(256) { 1 }) }
        assertNull(backup.inspect(garbage, 8))
    }

    @Test
    fun rejectsANewerSchema() = runBlocking {
        addOneDocument()
        val destination = File(root, "backup.db")
        backup.export(database, Uri.fromFile(destination))

        assertNull(backup.inspect(destination, currentVersion = 1))
    }

    @Test
    fun preparesAndCommitsARestore() = runBlocking {
        addOneDocument()
        val destination = File(root, "backup.db")
        backup.export(database, Uri.fromFile(destination))

        val info = backup.prepareRestore(database, Uri.fromFile(destination))
        assertNotNull(info)
        assertEquals(1, info!!.documents)
        assertTrue(backup.commitPendingRestore())
        assertTrue(backup.hasPendingRestore())
    }

    @Test
    fun discardsAStagedRestore() = runBlocking {
        addOneDocument()
        val destination = File(root, "backup.db")
        backup.export(database, Uri.fromFile(destination))

        assertNotNull(backup.prepareRestore(database, Uri.fromFile(destination)))
        backup.discardStagedRestore()

        assertTrue(!backup.commitPendingRestore())
    }
}

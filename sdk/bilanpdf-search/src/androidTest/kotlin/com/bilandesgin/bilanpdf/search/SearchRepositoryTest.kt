package com.bilandesgin.bilanpdf.search

import android.net.Uri
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesgin.bilanpdf.storage.BilanPdfDatabase
import com.bilandesgin.bilanpdf.storage.db.SearchIndexCallback
import com.bilandesgin.bilanpdf.storage.repository.LibraryRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SearchRepositoryTest {

    private lateinit var database: BilanPdfDatabase
    private lateinit var library: LibraryRepository
    private lateinit var search: SearchRepository
    private lateinit var file: File

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, BilanPdfDatabase::class.java).setDriver(BundledSQLiteDriver()).addCallback(SearchIndexCallback).build()
        library = LibraryRepository(
            dao = database.libraryDao(),
            contentResolver = context.contentResolver,
            clock = { 1_000L }
        )
        search = SearchRepository(
            dao = database.textDao(),
            extractor = PdfBoxTextExtractor(context),
            clock = { 2_000L }
        )
        file = File(context.filesDir, "arabic-search.pdf").apply {
            writeBytes(
                InstrumentationRegistry.getInstrumentation().context.assets
                    .open("arabic-test.pdf")
                    .use { it.readBytes() }
            )
        }
    }

    @After
    fun tearDown() {
        database.close()
        file.delete()
    }

    @Test
    fun indexesArabicPdfAndFindsText() = runBlocking {
        val documentId = library.addDocument(Uri.fromFile(file))!!.documentId

        val result = search.indexDocument(documentId, Uri.fromFile(file))

        assertEquals(3, result.pageCount)
        assertTrue(result.pagesWithText >= 1)
        assertTrue(search.isIndexed(documentId))

        val arabicHits = search.search("العلم")
        assertTrue("expected an Arabic match", arabicHits.isNotEmpty())
        assertEquals(documentId, arabicHits.first().documentId)

        assertTrue("expected a Latin match", search.search("BilanPDF").isNotEmpty())
        assertTrue(search.search("نص-غير-موجود-xyz").isEmpty())
    }
}

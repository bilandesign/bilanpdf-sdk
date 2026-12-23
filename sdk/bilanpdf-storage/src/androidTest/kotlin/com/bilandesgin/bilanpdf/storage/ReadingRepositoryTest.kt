package com.bilandesgin.bilanpdf.storage

import android.net.Uri
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesgin.bilanpdf.storage.model.AnnotationType
import com.bilandesgin.bilanpdf.storage.model.NormalizedRect
import com.bilandesgin.bilanpdf.storage.repository.LibraryRepository
import com.bilandesgin.bilanpdf.storage.repository.ReadingRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ReadingRepositoryTest {

    private lateinit var database: BilanPdfDatabase
    private lateinit var library: LibraryRepository
    private lateinit var reading: ReadingRepository
    private lateinit var root: File

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, BilanPdfDatabase::class.java).setDriver(BundledSQLiteDriver()).build()
        library = LibraryRepository(
            dao = database.libraryDao(),
            contentResolver = context.contentResolver,
            clock = { 1_000L }
        )
        reading = ReadingRepository(database.readingDao(), clock = { 2_000L })
        root = File(context.filesDir, "reading-test-${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        database.close()
        root.deleteRecursively()
    }

    private suspend fun addDocument(): Long {
        val file = File(root, "doc-${System.nanoTime()}.pdf").apply {
            writeBytes("%PDF-1.4\n".toByteArray())
        }
        return library.addDocument(Uri.fromFile(file))!!.documentId
    }

    @Test
    fun bookmarksRoundTrip() = runBlocking {
        val documentId = addDocument()
        val first = reading.addBookmark(documentId, 2, "chapter 1")
        reading.addBookmark(documentId, 5)

        val bookmarks = reading.bookmarks(documentId)
        assertEquals(2, bookmarks.size)
        assertEquals(listOf(2, 5), bookmarks.map { it.pageIndex })

        reading.removeBookmark(first)
        assertEquals(1, reading.bookmarks(documentId).size)
    }

    @Test
    fun annotationStoresOrderedRectsAndDeletesThem() = runBlocking {
        val documentId = addDocument()
        val rects = listOf(
            NormalizedRect(0.1f, 0.2f, 0.5f, 0.3f),
            NormalizedRect(0.1f, 0.35f, 0.45f, 0.45f)
        )

        val created = reading.addAnnotation(
            documentId = documentId,
            pageIndex = 1,
            type = AnnotationType.HIGHLIGHT,
            color = 0xFFFF00,
            rects = rects
        )
        assertEquals(rects, created.rects)

        val loaded = reading.annotations(documentId, 1).single()
        assertEquals(created.annotation.id, loaded.annotation.id)
        assertEquals(rects, loaded.rects)

        reading.removeAnnotation(created.annotation.id)

        assertTrue(reading.annotations(documentId, 1).isEmpty())
        assertTrue(database.readingDao().annotationRects(created.annotation.id).isEmpty())
    }

    @Test
    fun annotationsForTheWholeDocumentAreOrderedByPage() = runBlocking {
        val documentId = addDocument()
        reading.addAnnotation(
            documentId, 2, AnnotationType.NOTE, -1,
            listOf(NormalizedRect(0f, 0f, 1f, 1f))
        )
        reading.addAnnotation(
            documentId, 0, AnnotationType.HIGHLIGHT, -1,
            listOf(NormalizedRect(0.1f, 0.1f, 0.2f, 0.2f))
        )

        assertEquals(
            listOf(0, 2),
            reading.annotations(documentId).map { it.annotation.pageIndex }
        )
    }

    @Test
    fun invalidRectangleIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            NormalizedRect(0.5f, 0.1f, 0.5f, 0.2f)
        }
    }

    @Test
    fun progressIsUpserted() = runBlocking {
        val documentId = addDocument()

        reading.saveProgress(documentId, 3, scrollY = 100, zoom = 2f, displayMode = "horizontal")
        reading.saveProgress(documentId, 7, scrollY = 0, zoom = 1.5f)

        val progress = reading.progress(documentId)!!
        assertEquals(7, progress.pageIndex)
        assertEquals(1.5f, progress.zoom, 0f)

        reading.clearProgress(documentId)
        assertNull(reading.progress(documentId))
    }

    @Test
    fun notesRoundTrip() = runBlocking {
        val documentId = addDocument()
        val id = reading.addNote(documentId, 1, "important", quote = "quote")

        val notes = reading.notes(documentId)
        assertEquals(1, notes.size)
        assertEquals("important", notes.single().note)

        reading.removeNote(id)
        assertTrue(reading.notes(documentId).isEmpty())
    }

    @Test
    fun quotesAreStoredSeparatelyFromNotes() = runBlocking {
        val documentId = addDocument()
        reading.addNote(documentId, 1, "note")
        reading.addQuote(documentId, 2, "quote")

        val notes = reading.notes(documentId)
        val quotes = reading.quotes(documentId)

        assertEquals(1, notes.size)
        assertEquals("note", notes.single().note)
        assertEquals(1, quotes.size)
        assertEquals("quote", quotes.single().quote)
        assertEquals(2, quotes.single().pageIndex)
    }

    @Test
    fun searchesNotesAndQuotes() = runBlocking {
        val documentId = addDocument()
        reading.addNote(documentId, 0, "مقدمة في النحو")
        reading.addQuote(documentId, 1, "العلم نور")

        assertEquals(1, reading.searchNotes("النحو").size)
        assertEquals(1, reading.searchNotes("العلم").size)
        assertTrue(reading.searchNotes("غير موجود").isEmpty())
    }

    @Test
    fun statisticsCountStoredReadingData() = runBlocking {
        val documentId = addDocument()
        reading.addBookmark(documentId, 0)
        reading.addNote(documentId, 0, "ملاحظة")
        reading.addAnnotation(
            documentId, 0, AnnotationType.NOTE, -1,
            listOf(NormalizedRect(0f, 0f, 1f, 1f))
        )

        val stats = reading.statistics()

        assertEquals(1, stats.bookmarkCount)
        assertEquals(1, stats.noteCount)
        assertEquals(1, stats.annotationCount)
    }

    @Test
    fun deletingDocumentCascadesReadingData() = runBlocking {
        val documentId = addDocument()
        reading.addBookmark(documentId, 0)
        reading.addAnnotation(
            documentId, 0, AnnotationType.NOTE, -1,
            listOf(NormalizedRect(0f, 0f, 1f, 1f))
        )
        reading.addNote(documentId, 0, "note")
        reading.saveProgress(documentId, 0)

        val location = library.listDocuments().single().locations.single()
        library.removeLocation(location.id)

        assertTrue(reading.bookmarks(documentId).isEmpty())
        assertTrue(reading.annotations(documentId, 0).isEmpty())
        assertTrue(reading.notes(documentId).isEmpty())
        assertNull(reading.progress(documentId))
    }
}

package com.bilandesign.bilanpdf.duplicates

import android.net.Uri
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesign.bilanpdf.storage.BilanPdfDatabase
import com.bilandesign.bilanpdf.storage.db.entity.DocumentTextEntity
import com.bilandesign.bilanpdf.storage.model.AnnotationType
import com.bilandesign.bilanpdf.storage.model.NormalizedRect
import com.bilandesign.bilanpdf.storage.repository.LibraryRepository
import com.bilandesign.bilanpdf.storage.repository.ReadingRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest

@RunWith(AndroidJUnit4::class)
class DuplicateDetectorTest {

    private lateinit var database: BilanPdfDatabase
    private lateinit var repository: LibraryRepository
    private lateinit var detector: DuplicateDetector
    private lateinit var root: File

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, BilanPdfDatabase::class.java).setDriver(BundledSQLiteDriver()).build()
        repository = LibraryRepository(
            dao = database.libraryDao(),
            contentResolver = context.contentResolver,
            clock = { 1_000L }
        )
        detector = DuplicateDetector(
            dao = database.libraryDao(),
            hasher = ContentResolverDocumentHasher(context.contentResolver),
            clock = { 2_000L }
        )
        root = File(context.filesDir, "duplicates-test-${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        database.close()
        root.deleteRecursively()
    }

    private val pdfHeader = "%PDF-1.4\n".toByteArray()

    private fun file(path: String, bytes: ByteArray): File =
        File(root, path).apply {
            parentFile?.mkdirs()
            writeBytes(pdfHeader + bytes)
        }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(pdfHeader + bytes)
            .joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    @Test
    fun groupsIdenticalContentFromDifferentFolders() = runBlocking {
        val bytes = "same content".toByteArray()
        repository.addDocument(Uri.fromFile(file("a/one.pdf", bytes)))
        repository.addDocument(Uri.fromFile(file("b/two.pdf", bytes)))

        val summary = detector.scan()

        assertEquals(2, summary.scanned)
        assertEquals(1, summary.duplicateGroups)

        val group = detector.findDuplicateGroups().single()
        assertEquals((pdfHeader.size + bytes.size).toLong(), group.sizeBytes)
        assertEquals(sha256(bytes), group.sha256)
        assertEquals(2, group.locations.size)
    }

    @Test
    fun sameSizeDifferentContentIsNotGrouped() = runBlocking {
        repository.addDocument(Uri.fromFile(file("a.pdf", byteArrayOf(1, 2, 3))))
        repository.addDocument(Uri.fromFile(file("b.pdf", byteArrayOf(4, 5, 6))))

        detector.scan()

        assertTrue(detector.findDuplicateGroups().isEmpty())
    }

    @Test
    fun rescanReusesCachedFingerprints() = runBlocking {
        repository.addDocument(Uri.fromFile(file("a.pdf", byteArrayOf(1, 2, 3))))

        val first = detector.scan()
        assertEquals(1, first.scanned)
        assertEquals(0, first.cached)

        val second = detector.scan()
        assertEquals(0, second.scanned)
        assertEquals(1, second.cached)
    }

    @Test
    fun removingLocationCascadesFingerprint() = runBlocking {
        val file = file("a.pdf", byteArrayOf(1, 2, 3))
        repository.addDocument(Uri.fromFile(file))
        detector.scan()
        assertEquals(1, database.libraryDao().allFingerprints().size)

        val location = repository.listDocuments().single().locations.single()
        repository.removeLocation(location.id)

        assertEquals(0, database.libraryDao().allFingerprints().size)
        assertTrue(file.exists())
    }

    @Test
    fun changedFileIsRehashedInsteadOfUsingTheCachedFingerprint() = runBlocking {
        val file = file("a.pdf", byteArrayOf(1, 2, 3))
        repository.addDocument(Uri.fromFile(file))
        assertEquals(1, detector.scan().scanned)

        file.writeBytes(pdfHeader + byteArrayOf(4, 5, 6))
        file.setLastModified(file.lastModified() + 2_000)

        val second = detector.scan()
        assertEquals(1, second.scanned)
        assertEquals(0, second.cached)
    }

    @Test
    fun identicalFilesAreMergedIntoOneDocument() = runBlocking {
        val bytes = "same content".toByteArray()
        repository.addDocument(Uri.fromFile(file("a/one.pdf", bytes)))
        repository.addDocument(Uri.fromFile(file("b/two.pdf", bytes)))
        assertEquals(2, repository.listDocuments().size)

        detector.scan()

        val documents = repository.listDocuments()
        assertEquals(1, documents.size)
        assertEquals(2, documents.single().locations.size)
    }

    @Test
    fun mergingKeepsReadingDataFromBothDocuments() = runBlocking {
        val bytes = "same content".toByteArray()
        val first = repository.addDocument(Uri.fromFile(file("a/one.pdf", bytes)))!!
        val second = repository.addDocument(Uri.fromFile(file("b/two.pdf", bytes)))!!

        val reading = ReadingRepository(database.readingDao(), clock = { 3_000L })
        reading.addBookmark(first.documentId, 1, "first")
        reading.addBookmark(second.documentId, 2, "second")
        reading.addNote(first.documentId, 0, "note-a")
        reading.saveProgress(first.documentId, 1)
        reading.saveProgress(second.documentId, 2)

        detector.scan()

        val survivor = repository.listDocuments().single().document.id
        assertEquals(2, reading.bookmarks(survivor).size)
        assertEquals(1, reading.notes(survivor).size)
        assertNotNull(reading.progress(survivor))
    }

    @Test
    fun mergingMovesAnnotationsAndTextFromTheDuplicate() = runBlocking {
        val bytes = "same content".toByteArray()
        val first = repository.addDocument(Uri.fromFile(file("a/one.pdf", bytes)))!!
        val second = repository.addDocument(Uri.fromFile(file("b/two.pdf", bytes)))!!
        val reading = ReadingRepository(database.readingDao(), clock = { 3_000L })
        reading.addAnnotation(
            first.documentId,
            0,
            AnnotationType.HIGHLIGHT,
            0xFFFF0000.toInt(),
            listOf(NormalizedRect(0.1f, 0.1f, 0.2f, 0.2f)),
            contents = "first-annotation"
        )
        reading.addAnnotation(
            second.documentId,
            1,
            AnnotationType.NOTE,
            0xFF00FF00.toInt(),
            listOf(NormalizedRect(0.2f, 0.2f, 0.3f, 0.3f)),
            contents = "second-annotation"
        )
        database.textDao().insertAll(
            listOf(
                DocumentTextEntity(
                    documentId = second.documentId,
                    pageIndex = 0,
                    text = "text from second",
                    normalizedText = "text from second",
                    extractedAt = 1_000L
                )
            )
        )

        database.libraryDao().mergeDocuments(
            survivorId = first.documentId,
            duplicateId = second.documentId,
            contentKey = "merge-key-1",
            now = 5_000L
        )

        val annotations = reading.annotations(first.documentId)
        assertEquals(2, annotations.size)
        assertEquals(
            setOf("first-annotation", "second-annotation"),
            annotations.map { it.annotation.contents }.toSet()
        )
        val pages = database.textDao().pages(first.documentId)
        assertEquals(1, pages.size)
        assertEquals("text from second", pages.single().text)
        assertTrue(reading.annotations(second.documentId).isEmpty())
        assertEquals(0, database.textDao().pageCount(second.documentId))
        assertNull(database.libraryDao().documentById(second.documentId))
    }

    @Test
    fun mergingKeepsTheSurvivorTextWhenBothDocumentsAreIndexed() = runBlocking {
        val bytes = "same content".toByteArray()
        val first = repository.addDocument(Uri.fromFile(file("a/one.pdf", bytes)))!!
        val second = repository.addDocument(Uri.fromFile(file("b/two.pdf", bytes)))!!
        database.textDao().insertAll(
            listOf(
                DocumentTextEntity(
                    documentId = first.documentId,
                    pageIndex = 0,
                    text = "survivor text",
                    normalizedText = "survivor text",
                    extractedAt = 1_000L
                ),
                DocumentTextEntity(
                    documentId = second.documentId,
                    pageIndex = 0,
                    text = "duplicate text",
                    normalizedText = "duplicate text",
                    extractedAt = 1_000L
                )
            )
        )

        database.libraryDao().mergeDocuments(
            survivorId = first.documentId,
            duplicateId = second.documentId,
            contentKey = "merge-key-2",
            now = 5_000L
        )

        val pages = database.textDao().pages(first.documentId)
        assertEquals(1, pages.size)
        assertEquals("survivor text", pages.single().text)
        assertEquals(0, database.textDao().pageCount(second.documentId))
    }

    @Test
    fun changedContentIsDetachedFromTheOldDocument() = runBlocking {
        val file = file("a.pdf", "first".toByteArray())
        val added = repository.addDocument(Uri.fromFile(file))!!
        detector.scan()
        val oldDocumentId = added.documentId

        file.writeBytes(pdfHeader + "second".toByteArray())
        file.setLastModified(file.lastModified() + 2_000)
        detector.scan()

        val visible = repository.listDocuments().single()
        assertNotEquals(oldDocumentId, visible.document.id)
        assertEquals(1, visible.locations.size)
        assertTrue(repository.document(oldDocumentId)!!.locations.isEmpty())
    }

    @Test
    fun forgedHashMatchIsRejectedByByteComparison() = runBlocking {
        val first = file("a.pdf", byteArrayOf(1, 2, 3))
        val second = file("b.pdf", byteArrayOf(4, 5, 6))
        repository.addDocument(Uri.fromFile(first))
        repository.addDocument(Uri.fromFile(second))
        detector.scan()

        val locations = repository.listDocuments().flatMap { it.locations }
        val dao = database.libraryDao()
        val firstFingerprint = dao.fingerprint(locations[0].id)!!
        val secondFingerprint = dao.fingerprint(locations[1].id)!!
        // Same size, forged hash: only a byte comparison can tell them apart.
        dao.upsertFingerprint(secondFingerprint.copy(sha256 = firstFingerprint.sha256))

        assertTrue(detector.findDuplicateGroups().isEmpty())
    }

    @Test
    fun algorithmVersionChangeInvalidatesTheCachedFingerprint() = runBlocking {
        val file = file("a.pdf", byteArrayOf(1, 2, 3))
        repository.addDocument(Uri.fromFile(file))
        detector.scan()

        val location = repository.listDocuments().single().locations.single()
        val fingerprint = database.libraryDao().fingerprint(location.id)!!
        database.libraryDao().upsertFingerprint(fingerprint.copy(algorithmVersion = 0))

        val second = detector.scan()
        assertEquals(1, second.scanned)
        assertEquals(0, second.cached)
    }
}

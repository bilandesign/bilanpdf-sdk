package com.bilandesgin.bilanpdf.storage

import android.net.Uri
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesgin.bilanpdf.storage.db.entity.LocationFingerprintEntity
import com.bilandesgin.bilanpdf.storage.model.AccessState
import com.bilandesgin.bilanpdf.storage.repository.LibraryRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class LibraryRepositoryTest {

    private lateinit var database: BilanPdfDatabase
    private lateinit var repository: LibraryRepository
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
        root = File(context.filesDir, "library-test-${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        database.close()
        root.deleteRecursively()
    }

    private fun pdf(relativePath: String): File =
        File(root, relativePath).apply {
            parentFile?.mkdirs()
            writeBytes("%PDF-1.4\n".toByteArray())
        }

    @Test
    fun addsFileAndDeduplicatesSameUri() = runBlocking {
        val uri = Uri.fromFile(pdf("book.pdf"))

        val first = repository.addDocument(uri)
        val second = repository.addDocument(uri)

        assertNotNull(first)
        assertNotNull(second)
        assertEquals(first!!.documentId, second!!.documentId)
        assertTrue(first.isNew)
        assertFalse(second.isNew)
        assertEquals(1, repository.documentCount())
    }

    @Test
    fun indexesPdfFilesRecursivelyAndSkipsDuplicates() = runBlocking {
        val folder = File(root, "folder").apply { mkdirs() }
        pdf("folder/a.pdf")
        File(folder, "notes.txt").writeText("not a pdf")
        pdf("folder/sub/b.pdf")

        val first = repository.addFolder(Uri.fromFile(folder))
        assertEquals(2, first.discovered)
        assertEquals(2, first.added)
        assertEquals(0, first.skipped)

        val second = repository.addFolder(Uri.fromFile(folder))
        assertEquals(2, second.discovered)
        assertEquals(0, second.added)
        assertEquals(second.toString(), 2, second.skipped)

        assertEquals(2, repository.documentCount())
    }

    @Test
    fun removingLastLocationDeletesRecordButKeepsOriginalFile() = runBlocking {
        val file = pdf("keep-me.pdf")
        repository.addDocument(Uri.fromFile(file))

        val document = repository.listDocuments().single()
        val location = document.locations.single()

        assertTrue(repository.removeLocation(location.id))
        assertEquals(0, repository.documentCount())
        assertTrue(file.exists())
    }

    @Test
    fun deletingTheOriginalFileRemovesItAndTheRecord() = runBlocking {
        val file = pdf("delete-me.pdf")
        repository.addDocument(Uri.fromFile(file))
        val location = repository.listDocuments().single().locations.single()

        assertTrue(repository.deleteOriginal(location.id))
        assertFalse(file.exists())
        assertEquals(0, repository.documentCount())
    }

    @Test
    fun deletingAMissingOriginalKeepsTheRecord() = runBlocking {
        val file = pdf("already-gone.pdf")
        repository.addDocument(Uri.fromFile(file))
        val location = repository.listDocuments().single().locations.single()
        assertTrue(file.delete())

        assertFalse(repository.deleteOriginal(location.id))
        assertEquals(1, repository.documentCount())
    }

    @Test
    fun favoritesAreFiltered() = runBlocking {
        val first = repository.addDocument(Uri.fromFile(pdf("fav-a.pdf")))!!.documentId
        repository.addDocument(Uri.fromFile(pdf("fav-b.pdf")))

        repository.setFavorite(first, true)

        assertEquals(listOf(first), repository.listFavorites().map { it.document.id })
    }

    @Test
    fun tagsAreAttachedFilteredAndRemoved() = runBlocking {
        val first = repository.addDocument(Uri.fromFile(pdf("tag-a.pdf")))!!.documentId
        val second = repository.addDocument(Uri.fromFile(pdf("tag-b.pdf")))!!.documentId

        val tag = repository.addTag(first, "دراسة")
        val sameTag = repository.addTag(second, "دراسة")
        assertEquals(tag.id, sameTag.id)

        assertEquals(
            listOf(first, second).sorted(),
            repository.documentsWithTag(tag.id).map { it.document.id }.sorted()
        )
        assertEquals(listOf("دراسة"), repository.tags(first).map { it.name })

        repository.removeTag(first, tag.id)

        assertTrue(repository.tags(first).isEmpty())
        assertEquals(
            listOf(second),
            repository.documentsWithTag(tag.id).map { it.document.id }
        )
    }

    @Test
    fun readingSessionsFeedRecentDocuments() = runBlocking {
        val documentId = repository.addDocument(Uri.fromFile(pdf("history.pdf")))!!.documentId

        val session = repository.recordSessionStart(documentId)
        repository.updateSessionPage(session, 5)

        val recent = repository.recentDocuments(10).single()
        assertEquals(documentId, recent.documentId)
        assertEquals(5, recent.lastPage)
        assertEquals(1_000L, repository.lastOpenedTimes()[documentId])
    }

    @Test
    fun relinkingAMovedFileUpdatesTheLocationAndClearsItsFingerprint() = runBlocking {
        val original = pdf("original.pdf")
        val moved = File(root, "moved.pdf")
        val added = repository.addDocument(Uri.fromFile(original))!!

        database.libraryDao().upsertFingerprint(
            LocationFingerprintEntity(
                locationId = added.locationId,
                sizeBytes = original.length(),
                sha256 = "abc",
                algorithmVersion = 1,
                fileModifiedAt = original.lastModified(),
                verifiedAt = 1L
            )
        )

        assertTrue(original.renameTo(moved))
        assertTrue(repository.relinkLocation(added.locationId, Uri.fromFile(moved)))

        val location = repository.listDocuments().single().locations.single()
        assertEquals(Uri.fromFile(moved).toString(), location.uri)
        assertNull(database.libraryDao().fingerprint(added.locationId))
    }

    @Test
    fun removingAFolderKeepsItsDocuments() = runBlocking {
        pdf("folder/a.pdf")
        val folder = File(root, "folder")

        val scan = repository.addFolder(Uri.fromFile(folder))
        assertEquals(1, repository.folders().size)

        repository.removeFolder(scan.folderId)

        assertTrue(repository.folders().isEmpty())
        assertEquals(1, repository.documentCount())
        assertNull(repository.listDocuments().single().locations.single().folderId)
    }

    @Test
    fun rejectsFilesWithoutAPdfHeader() = runBlocking {
        val fake = File(root, "fake.pdf").apply { writeText("just text") }

        assertNull(repository.addDocument(Uri.fromFile(fake)))
        assertEquals(0, repository.documentCount())
    }

    @Test
    fun renamingADocumentPersists() = runBlocking {
        val documentId = repository.addDocument(Uri.fromFile(pdf("rename.pdf")))!!.documentId

        repository.renameDocument(documentId, "  عنوان جديد  ")

        assertEquals("عنوان جديد", repository.document(documentId)!!.document.title)
    }

    @Test
    fun searchesDocumentsByTitleAndFileName() = runBlocking {
        val documentId = repository.addDocument(Uri.fromFile(pdf("searchable.pdf")))!!.documentId
        repository.renameDocument(documentId, "كتاب النحو")
        assertEquals(1, repository.searchDocuments("النحو").size)

        // The location's file name is matched too.
        assertEquals(1, repository.searchDocuments("searchable").size)

        // Tags are a separate filter, not part of file-name search.
        repository.addTag(documentId, "لغة")
        assertEquals(0, repository.searchDocuments("لغة").size)
    }

    @Test
    fun statisticsReflectTheStoredLibrary() = runBlocking {
        val documentId = repository.addDocument(Uri.fromFile(pdf("stats.pdf")))!!.documentId
        repository.setFavorite(documentId, true)
        repository.addTag(documentId, "وسم")
        repository.recordSessionStart(documentId)

        val stats = repository.statistics()

        assertEquals(1, stats.documentCount)
        assertEquals(1, stats.locationCount)
        assertTrue(stats.totalSizeBytes > 0)
        assertEquals(1, stats.favoriteCount)
        assertEquals(1, stats.tagCount)
        assertEquals(1, stats.sessionCount)
    }

    @Test
    fun markingAccessStatePersists() = runBlocking {
        val uri = Uri.fromFile(pdf("state.pdf"))
        repository.addDocument(uri)

        repository.markAccessState(uri, AccessState.MISSING)

        val location = repository.listDocuments().single().locations.single()
        assertEquals(AccessState.MISSING, location.accessState)
    }
}

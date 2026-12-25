package com.bilandesgin.bilanpdf.compose

import android.content.Context
import android.net.Uri
import com.bilandesgin.bilanpdf.ocr.OcrTextExtractor
import com.bilandesgin.bilanpdf.ocr.Tessdata
import com.bilandesgin.bilanpdf.search.IndexResult
import com.bilandesgin.bilanpdf.search.PdfBoxTextExtractor
import com.bilandesgin.bilanpdf.search.SearchRepository
import com.bilandesgin.bilanpdf.search.TextExtractor
import com.bilandesgin.bilanpdf.storage.BilanPdfDatabase
import com.bilandesgin.bilanpdf.storage.backup.BackupInfo
import com.bilandesgin.bilanpdf.storage.backup.DatabaseBackup
import com.bilandesgin.bilanpdf.storage.db.DocumentWithLocations
import com.bilandesgin.bilanpdf.storage.db.RecentDocument
import com.bilandesgin.bilanpdf.storage.db.SearchHit
import com.bilandesgin.bilanpdf.storage.db.entity.BookmarkEntity
import com.bilandesgin.bilanpdf.storage.db.entity.FolderEntity
import com.bilandesgin.bilanpdf.storage.db.entity.PrivateNoteEntity
import com.bilandesgin.bilanpdf.storage.db.entity.ReadingProgressEntity
import com.bilandesgin.bilanpdf.storage.db.entity.TagEntity
import com.bilandesgin.bilanpdf.storage.model.AccessState
import com.bilandesgin.bilanpdf.storage.model.AnnotationType
import com.bilandesgin.bilanpdf.storage.model.AnnotationWithRects
import com.bilandesgin.bilanpdf.storage.model.NormalizedRect
import com.bilandesgin.bilanpdf.storage.repository.AddDocumentResult
import com.bilandesgin.bilanpdf.storage.repository.FolderScanResult
import com.bilandesgin.bilanpdf.storage.repository.LibraryRepository
import com.bilandesgin.bilanpdf.storage.repository.LibraryStatistics
import com.bilandesgin.bilanpdf.storage.repository.ReadingRepository
import com.bilandesgin.bilanpdf.storage.repository.ReadingStatistics

/**
 * Compose-friendly facade over the search index, local library, reading data
 * and database backup.
 *
 * The caller owns [database] and must close it when it is no longer used;
 * [rememberBilanPdfComposeKit] does that automatically for a composition.
 */
class BilanPdfComposeStorage(
    context: Context,
    val database: BilanPdfDatabase
) {
    private val appContext = context.applicationContext

    private val searchRepository = SearchRepository(
        database.textDao(),
        PdfBoxTextExtractor(appContext)
    )
    private val libraryRepository = LibraryRepository(
        database.libraryDao(),
        appContext.contentResolver
    )
    private val readingRepository = ReadingRepository(database.readingDao())
    private val backup = DatabaseBackup(appContext)

    // Search index

    suspend fun indexDocument(documentId: Long, uri: Uri): IndexResult =
        searchRepository.indexDocument(documentId, uri)

    /**
     * Indexes a document, falling back to OCR on pages that have no text
     * layer. Slower than [indexDocument] but covers scanned documents.
     */
    suspend fun indexDocumentWithOcr(
        documentId: Long,
        uri: Uri,
        languages: List<String> = Tessdata.BUNDLED_LANGUAGES
    ): IndexResult = searchRepository.indexDocument(
        documentId,
        uri,
        OcrTextExtractor(appContext, languages)
    )

    suspend fun indexDocument(
        documentId: Long,
        uri: Uri,
        extractor: TextExtractor
    ): IndexResult = searchRepository.indexDocument(documentId, uri, extractor)

    suspend fun search(query: String, limit: Int = 50): List<SearchHit> =
        searchRepository.search(query, limit)

    suspend fun searchInDocument(
        documentId: Long,
        query: String,
        limit: Int = 50
    ): List<SearchHit> = searchRepository.searchInDocument(documentId, query, limit)

    suspend fun isIndexed(documentId: Long): Boolean =
        searchRepository.isIndexed(documentId)

    // Library

    suspend fun addDocument(uri: Uri, folderId: Long? = null): AddDocumentResult? =
        libraryRepository.addDocument(uri, folderId)

    suspend fun addFolder(treeUri: Uri): FolderScanResult =
        libraryRepository.addFolder(treeUri)

    suspend fun listDocuments(): List<DocumentWithLocations> =
        libraryRepository.listDocuments()

    suspend fun listFavorites(): List<DocumentWithLocations> =
        libraryRepository.listFavorites()

    suspend fun searchDocuments(query: String, limit: Int = 20): List<DocumentWithLocations> =
        libraryRepository.searchDocuments(query, limit)

    suspend fun document(documentId: Long): DocumentWithLocations? =
        libraryRepository.document(documentId)

    suspend fun documentCount(): Int = libraryRepository.documentCount()

    suspend fun setFavorite(documentId: Long, favorite: Boolean) =
        libraryRepository.setFavorite(documentId, favorite)

    suspend fun renameDocument(documentId: Long, title: String) =
        libraryRepository.renameDocument(documentId, title)

    suspend fun updatePageCount(documentId: Long, pageCount: Int) =
        libraryRepository.updatePageCount(documentId, pageCount)

    suspend fun removeLocation(locationId: Long): Boolean =
        libraryRepository.removeLocation(locationId)

    suspend fun deleteOriginal(locationId: Long): Boolean =
        libraryRepository.deleteOriginal(locationId)

    suspend fun relinkLocation(locationId: Long, uri: Uri): Boolean =
        libraryRepository.relinkLocation(locationId, uri)

    suspend fun markAccessState(uri: Uri, state: AccessState) =
        libraryRepository.markAccessState(uri, state)

    suspend fun recentDocuments(limit: Int = 20): List<RecentDocument> =
        libraryRepository.recentDocuments(limit)

    suspend fun addTag(documentId: Long, name: String): TagEntity =
        libraryRepository.addTag(documentId, name)

    suspend fun removeTag(documentId: Long, tagId: Long) =
        libraryRepository.removeTag(documentId, tagId)

    suspend fun tags(documentId: Long): List<TagEntity> =
        libraryRepository.tags(documentId)

    suspend fun allTags(): List<TagEntity> = libraryRepository.allTags()

    suspend fun documentsWithTag(tagId: Long): List<DocumentWithLocations> =
        libraryRepository.documentsWithTag(tagId)

    suspend fun folders(): List<FolderEntity> = libraryRepository.folders()

    suspend fun removeFolder(folderId: Long) = libraryRepository.removeFolder(folderId)

    suspend fun statistics(): LibraryStatistics = libraryRepository.statistics()

    // Reading data

    suspend fun addBookmark(documentId: Long, pageIndex: Int, label: String? = null): Long =
        readingRepository.addBookmark(documentId, pageIndex, label)

    suspend fun bookmarks(documentId: Long): List<BookmarkEntity> =
        readingRepository.bookmarks(documentId)

    suspend fun removeBookmark(id: Long) = readingRepository.removeBookmark(id)

    suspend fun addNote(
        documentId: Long,
        pageIndex: Int,
        note: String,
        quote: String? = null
    ): Long = readingRepository.addNote(documentId, pageIndex, note, quote)

    suspend fun notes(documentId: Long): List<PrivateNoteEntity> =
        readingRepository.notes(documentId)

    suspend fun searchNotes(query: String, limit: Int = 20): List<PrivateNoteEntity> =
        readingRepository.searchNotes(query, limit)

    suspend fun removeNote(id: Long) = readingRepository.removeNote(id)

    suspend fun addQuote(documentId: Long, pageIndex: Int, quote: String): Long =
        readingRepository.addQuote(documentId, pageIndex, quote)

    suspend fun quotes(documentId: Long): List<PrivateNoteEntity> =
        readingRepository.quotes(documentId)

    suspend fun saveProgress(
        documentId: Long,
        pageIndex: Int,
        scrollY: Int = 0,
        zoom: Float = 1f,
        displayMode: String = "vertical"
    ) = readingRepository.saveProgress(documentId, pageIndex, scrollY, zoom, displayMode)

    suspend fun progress(documentId: Long): ReadingProgressEntity? =
        readingRepository.progress(documentId)

    suspend fun clearProgress(documentId: Long) = readingRepository.clearProgress(documentId)

    suspend fun addAnnotation(
        documentId: Long,
        pageIndex: Int,
        type: AnnotationType,
        color: Int,
        rects: List<NormalizedRect>,
        contents: String? = null
    ): AnnotationWithRects = readingRepository.addAnnotation(
        documentId,
        pageIndex,
        type,
        color,
        rects,
        contents
    )

    suspend fun annotations(documentId: Long): List<AnnotationWithRects> =
        readingRepository.annotations(documentId)

    suspend fun removeAnnotation(id: String) = readingRepository.removeAnnotation(id)

    suspend fun readingStatistics(): ReadingStatistics = readingRepository.statistics()

    // Backup

    /** Writes a consistent copy of the database and returns its size in bytes. */
    suspend fun exportBackup(destination: Uri): Long =
        backup.export(database, destination)

    /**
     * Validates a backup and stages it. Call [commitPendingRestore] to confirm
     * it; [applyPendingRestore] then replaces the database on the next process
     * start.
     */
    suspend fun prepareRestore(source: Uri): BackupInfo? =
        backup.prepareRestore(database, source)

    fun commitPendingRestore(): Boolean = backup.commitPendingRestore()

    fun discardStagedRestore() = backup.discardStagedRestore()

    fun applyPendingRestore(): Boolean = backup.applyPendingRestore()

    fun hasPendingRestore(): Boolean = backup.hasPendingRestore()
}

package com.bilandesgin.bilanpdf.storage.repository

import com.bilandesgin.bilanpdf.storage.db.ReadingDao
import com.bilandesgin.bilanpdf.storage.db.entity.AnnotationEntity
import com.bilandesgin.bilanpdf.storage.db.entity.AnnotationRectEntity
import com.bilandesgin.bilanpdf.storage.db.entity.BookmarkEntity
import com.bilandesgin.bilanpdf.storage.db.entity.PrivateNoteEntity
import com.bilandesgin.bilanpdf.storage.db.entity.ReadingProgressEntity
import com.bilandesgin.bilanpdf.storage.model.AnnotationType
import com.bilandesgin.bilanpdf.storage.model.AnnotationWithRects
import com.bilandesgin.bilanpdf.storage.model.NormalizedRect
import java.util.UUID

/**
 * Reading data: bookmarks, annotations, private notes and progress.
 *
 * This repository only stores app-side records. Exporting annotations into a
 * PDF is a separate concern.
 */
class ReadingRepository(
    private val dao: ReadingDao,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    suspend fun addBookmark(documentId: Long, pageIndex: Int, label: String? = null): Long {
        require(pageIndex >= 0) { "pageIndex must be >= 0" }
        return dao.insertBookmark(
            BookmarkEntity(
                documentId = documentId,
                pageIndex = pageIndex,
                label = label,
                createdAt = clock()
            )
        )
    }

    suspend fun bookmarks(documentId: Long): List<BookmarkEntity> = dao.bookmarks(documentId)

    suspend fun removeBookmark(id: Long) = dao.deleteBookmark(id)

    suspend fun addAnnotation(
        documentId: Long,
        pageIndex: Int,
        type: AnnotationType,
        color: Int,
        rects: List<NormalizedRect>,
        contents: String? = null,
        id: String = UUID.randomUUID().toString()
    ): AnnotationWithRects {
        require(pageIndex >= 0) { "pageIndex must be >= 0" }
        require(rects.isNotEmpty()) { "An annotation needs at least one rectangle" }
        require(id.isNotBlank()) { "id must not be blank" }

        val now = clock()
        val annotation = AnnotationEntity(
            id = id,
            documentId = documentId,
            pageIndex = pageIndex,
            type = type,
            color = color,
            contents = contents,
            createdAt = now,
            updatedAt = now
        )

        val rectEntities = rects.mapIndexed { index, rect ->
            AnnotationRectEntity(
                annotationId = annotation.id,
                rectIndex = index,
                left = rect.left,
                top = rect.top,
                right = rect.right,
                bottom = rect.bottom
            )
        }

        dao.insertAnnotationWithRects(annotation, rectEntities)
        return AnnotationWithRects(annotation, rects)
    }

    suspend fun annotations(documentId: Long, pageIndex: Int): List<AnnotationWithRects> {
        require(pageIndex >= 0) { "pageIndex must be >= 0" }
        return dao.annotations(documentId, pageIndex).map { it.withRects() }
    }

    /** Every annotation of a document, ordered by page, for export. */
    suspend fun annotations(documentId: Long): List<AnnotationWithRects> =
        dao.annotations(documentId).map { it.withRects() }

    private suspend fun AnnotationEntity.withRects(): AnnotationWithRects =
        AnnotationWithRects(
            annotation = this,
            rects = dao.annotationRects(id).map {
                NormalizedRect(it.left, it.top, it.right, it.bottom)
            }
        )

    suspend fun removeAnnotation(id: String) = dao.deleteAnnotation(id)

    suspend fun annotationExists(id: String): Boolean = dao.annotationExists(id)

    suspend fun addNote(
        documentId: Long,
        pageIndex: Int,
        note: String,
        quote: String? = null
    ): Long {
        require(pageIndex >= 0) { "pageIndex must be >= 0" }
        require(note.isNotBlank()) { "note must not be blank" }
        val now = clock()
        return dao.insertNote(
            PrivateNoteEntity(
                documentId = documentId,
                pageIndex = pageIndex,
                quote = quote,
                note = note,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun notes(documentId: Long): List<PrivateNoteEntity> =
        dao.notes(documentId).filter { it.quote == null || it.note.isNotEmpty() }

    /** Searches notes and quotes by substring. */
    suspend fun searchNotes(query: String, limit: Int = 20): List<PrivateNoteEntity> {
        require(limit > 0) { "limit must be positive" }
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        return dao.searchNotes(clean, limit)
    }

    suspend fun removeNote(id: Long) = dao.deleteNote(id)

    /** Saves a quote for a page. Quotes use [PrivateNoteEntity.quote] with an empty note. */
    suspend fun addQuote(documentId: Long, pageIndex: Int, quote: String): Long {
        require(pageIndex >= 0) { "pageIndex must be >= 0" }
        require(quote.isNotBlank()) { "quote must not be blank" }
        val now = clock()
        return dao.insertNote(
            PrivateNoteEntity(
                documentId = documentId,
                pageIndex = pageIndex,
                quote = quote,
                note = "",
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun quotes(documentId: Long): List<PrivateNoteEntity> =
        dao.notes(documentId).filter { it.quote != null && it.note.isEmpty() }

    suspend fun saveProgress(
        documentId: Long,
        pageIndex: Int,
        scrollY: Int = 0,
        zoom: Float = 1f,
        displayMode: String = "vertical"
    ) {
        require(pageIndex >= 0) { "pageIndex must be >= 0" }
        require(zoom > 0f) { "zoom must be positive" }
        dao.upsertProgress(
            ReadingProgressEntity(
                documentId = documentId,
                pageIndex = pageIndex,
                scrollY = scrollY,
                zoom = zoom,
                displayMode = displayMode,
                updatedAt = clock()
            )
        )
    }

    suspend fun progress(documentId: Long): ReadingProgressEntity? = dao.progress(documentId)

    suspend fun statistics(): ReadingStatistics = ReadingStatistics(
        bookmarkCount = dao.bookmarkCount(),
        noteCount = dao.noteCount(),
        annotationCount = dao.annotationCount()
    )

    suspend fun clearProgress(documentId: Long) = dao.deleteProgress(documentId)
}

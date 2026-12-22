package com.bilandesgin.bilanpdf.storage.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.bilandesgin.bilanpdf.storage.db.entity.AnnotationEntity
import com.bilandesgin.bilanpdf.storage.db.entity.AnnotationRectEntity
import com.bilandesgin.bilanpdf.storage.db.entity.BookmarkEntity
import com.bilandesgin.bilanpdf.storage.db.entity.PrivateNoteEntity
import com.bilandesgin.bilanpdf.storage.db.entity.ReadingProgressEntity

@Dao
interface ReadingDao {

    @Insert
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("SELECT * FROM bookmarks WHERE documentId = :documentId ORDER BY pageIndex, createdAt")
    suspend fun bookmarks(documentId: Long): List<BookmarkEntity>

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmark(id: Long)

    @Insert
    suspend fun insertAnnotation(annotation: AnnotationEntity)

    @Insert
    suspend fun insertAnnotationRects(rects: List<AnnotationRectEntity>)

    @Transaction
    suspend fun insertAnnotationWithRects(
        annotation: AnnotationEntity,
        rects: List<AnnotationRectEntity>
    ) {
        insertAnnotation(annotation)
        insertAnnotationRects(rects)
    }

    @Query(
        "SELECT * FROM annotations " +
            "WHERE documentId = :documentId AND pageIndex = :pageIndex ORDER BY createdAt"
    )
    suspend fun annotations(documentId: Long, pageIndex: Int): List<AnnotationEntity>

    @Query("SELECT * FROM annotations WHERE documentId = :documentId ORDER BY pageIndex, createdAt")
    suspend fun annotations(documentId: Long): List<AnnotationEntity>

    @Query("SELECT * FROM annotation_rects WHERE annotationId = :annotationId ORDER BY rectIndex")
    suspend fun annotationRects(annotationId: String): List<AnnotationRectEntity>

    @Query("DELETE FROM annotations WHERE id = :id")
    suspend fun deleteAnnotation(id: String)

    @Query("SELECT EXISTS(SELECT 1 FROM annotations WHERE id = :id)")
    suspend fun annotationExists(id: String): Boolean

    @Insert
    suspend fun insertNote(note: PrivateNoteEntity): Long

    @Query("SELECT * FROM private_notes WHERE documentId = :documentId ORDER BY pageIndex, createdAt")
    suspend fun notes(documentId: Long): List<PrivateNoteEntity>

    @Query(
        "SELECT * FROM private_notes " +
            "WHERE note LIKE '%' || :query || '%' OR quote LIKE '%' || :query || '%' " +
            "ORDER BY createdAt DESC LIMIT :limit"
    )
    suspend fun searchNotes(query: String, limit: Int): List<PrivateNoteEntity>

    @Query("DELETE FROM private_notes WHERE id = :id")
    suspend fun deleteNote(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(progress: ReadingProgressEntity)

    @Query("SELECT * FROM reading_progress WHERE documentId = :documentId")
    suspend fun progress(documentId: Long): ReadingProgressEntity?

    @Query("DELETE FROM reading_progress WHERE documentId = :documentId")
    suspend fun deleteProgress(documentId: Long)

    @Query("SELECT COUNT(*) FROM bookmarks")
    suspend fun bookmarkCount(): Int

    @Query("SELECT COUNT(*) FROM private_notes WHERE quote IS NULL OR note != ''")
    suspend fun noteCount(): Int

    @Query("SELECT COUNT(*) FROM annotations")
    suspend fun annotationCount(): Int
}

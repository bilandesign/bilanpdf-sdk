package com.bilandesgin.bilanpdf.storage.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentEntity
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentLocationEntity
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentTagEntity
import com.bilandesgin.bilanpdf.storage.db.entity.FolderEntity
import com.bilandesgin.bilanpdf.storage.db.entity.LocationFingerprintEntity
import com.bilandesgin.bilanpdf.storage.db.entity.ReadingProgressEntity
import com.bilandesgin.bilanpdf.storage.db.entity.ReadingSessionEntity
import com.bilandesgin.bilanpdf.storage.db.entity.TagEntity

@Dao
interface LibraryDao {

    @Insert
    suspend fun insertDocument(document: DocumentEntity): Long

    @Insert
    suspend fun insertLocation(location: DocumentLocationEntity): Long

    /**
     * Inserts a document and its first location atomically.
     *
     * [location] may carry any `documentId`; it is replaced with the id of the
     * newly inserted document. Returns `[documentId, locationId]`.
     */
    @Transaction
    suspend fun insertDocumentWithLocation(
        document: DocumentEntity,
        location: DocumentLocationEntity
    ): LongArray {
        val documentId = insertDocument(document)
        val locationId = insertLocation(location.copy(documentId = documentId))
        return longArrayOf(documentId, locationId)
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFolder(folder: FolderEntity): Long

    @Update
    suspend fun updateLocation(location: DocumentLocationEntity)

    @Update
    suspend fun updateDocument(document: DocumentEntity)

    @Query("SELECT * FROM document_locations WHERE uri = :uri LIMIT 1")
    suspend fun findLocation(uri: String): DocumentLocationEntity?

    @Query("SELECT * FROM document_locations WHERE id = :id")
    suspend fun locationById(id: Long): DocumentLocationEntity?

    @Query("DELETE FROM document_locations WHERE id = :id")
    suspend fun deleteLocation(id: Long)

    /**
     * Deletes one location and, only when it was the last one, its document.
     * Runs in one transaction so a crash cannot leave an orphan document.
     */
    @Transaction
    suspend fun deleteLocationAndDocumentIfEmpty(locationId: Long): Boolean {
        val location = locationById(locationId) ?: return false
        deleteLocation(locationId)
        if (locationCount(location.documentId) == 0) {
            deleteDocument(location.documentId)
        }
        return true
    }

    @Query("SELECT COUNT(*) FROM document_locations WHERE documentId = :documentId")
    suspend fun locationCount(documentId: Long): Int

    @Query("SELECT * FROM documents WHERE id = :documentId")
    suspend fun documentById(documentId: Long): DocumentEntity?

    @Query("DELETE FROM documents WHERE id = :documentId")
    suspend fun deleteDocument(documentId: Long)

    @Query("UPDATE documents SET pageCount = :pageCount, updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun updatePageCount(documentId: Long, pageCount: Int, updatedAt: Long)

    @Query("UPDATE documents SET title = :title, updatedAt = :updatedAt WHERE id = :documentId")
    suspend fun updateDocumentTitle(documentId: Long, title: String, updatedAt: Long)

    @Query("SELECT * FROM documents WHERE contentKey = :contentKey AND id != :excludeId LIMIT 1")
    suspend fun documentByContentKey(contentKey: String, excludeId: Long): DocumentEntity?

    @Query("UPDATE documents SET contentKey = :contentKey, updatedAt = :now WHERE id = :documentId")
    suspend fun setContentKey(documentId: Long, contentKey: String, now: Long)

    @Query("UPDATE documents SET contentKey = NULL, updatedAt = :now WHERE id = :documentId")
    suspend fun clearContentKey(documentId: Long, now: Long)

    @Query("UPDATE document_locations SET documentId = :targetId WHERE documentId = :sourceId")
    suspend fun moveLocations(sourceId: Long, targetId: Long)

    @Query("UPDATE document_locations SET documentId = :targetId WHERE id = :locationId")
    suspend fun moveLocation(locationId: Long, targetId: Long)

    @Query("UPDATE bookmarks SET documentId = :targetId WHERE documentId = :sourceId")
    suspend fun moveBookmarks(sourceId: Long, targetId: Long)

    @Query("UPDATE annotations SET documentId = :targetId WHERE documentId = :sourceId")
    suspend fun moveAnnotations(sourceId: Long, targetId: Long)

    @Query("UPDATE private_notes SET documentId = :targetId WHERE documentId = :sourceId")
    suspend fun moveNotes(sourceId: Long, targetId: Long)

    @Query("SELECT * FROM reading_progress WHERE documentId = :documentId")
    suspend fun progress(documentId: Long): ReadingProgressEntity?

    @Query("DELETE FROM reading_progress WHERE documentId = :documentId")
    suspend fun deleteProgress(documentId: Long)

    @Query("UPDATE reading_progress SET documentId = :targetId WHERE documentId = :sourceId")
    suspend fun moveProgress(sourceId: Long, targetId: Long)

    @Query("SELECT COUNT(*) FROM document_text WHERE documentId = :documentId")
    suspend fun textCount(documentId: Long): Int

    @Query("DELETE FROM document_text WHERE documentId = :documentId")
    suspend fun deleteText(documentId: Long)

    @Query("UPDATE document_text SET documentId = :targetId WHERE documentId = :sourceId")
    suspend fun moveText(sourceId: Long, targetId: Long)

    /**
     * Merges [duplicateId] into [survivorId] in one transaction, moving every
     * reading-data row. Conflicting rows follow the documented policy:
     * newer reading progress wins, and an existing text index wins.
     */
    @Transaction
    suspend fun mergeDocuments(
        survivorId: Long,
        duplicateId: Long,
        contentKey: String,
        now: Long
    ) {
        moveLocations(duplicateId, survivorId)
        moveBookmarks(duplicateId, survivorId)
        moveAnnotations(duplicateId, survivorId)
        moveNotes(duplicateId, survivorId)

        val survivorProgress = progress(survivorId)
        val duplicateProgress = progress(duplicateId)
        if (duplicateProgress != null &&
            (survivorProgress == null || duplicateProgress.updatedAt > survivorProgress.updatedAt)
        ) {
            if (survivorProgress != null) deleteProgress(survivorId)
            moveProgress(duplicateId, survivorId)
        } else if (duplicateProgress != null) {
            deleteProgress(duplicateId)
        }

        if (textCount(survivorId) == 0) {
            moveText(duplicateId, survivorId)
        } else {
            deleteText(duplicateId)
        }

        val survivor = documentById(survivorId)
        val duplicate = documentById(duplicateId)
        if (survivor?.pageCount == null && duplicate?.pageCount != null) {
            updatePageCount(survivorId, duplicate.pageCount, now)
        }

        // Clear first: the unique index cannot hold the key twice.
        clearContentKey(duplicateId, now)
        setContentKey(survivorId, contentKey, now)
        deleteDocument(duplicateId)
    }

    /** Creates a document for one location that no longer matches its old content. */
    @Transaction
    suspend fun createDocumentForLocation(
        locationId: Long,
        title: String,
        contentKey: String,
        now: Long
    ): Long {
        val documentId = insertDocument(
            DocumentEntity(
                title = title,
                contentKey = contentKey,
                createdAt = now,
                updatedAt = now
            )
        )
        moveLocation(locationId, documentId)
        return documentId
    }

    @Query("SELECT * FROM folders WHERE treeUri = :treeUri LIMIT 1")
    suspend fun findFolder(treeUri: String): FolderEntity?

    @Query("SELECT * FROM folders ORDER BY displayName")
    suspend fun allFolders(): List<FolderEntity>

    @Query("SELECT COUNT(*) FROM document_locations WHERE folderId = :folderId")
    suspend fun locationCountInFolder(folderId: Long): Int

    @Query("UPDATE document_locations SET folderId = NULL WHERE folderId = :folderId")
    suspend fun clearFolder(folderId: Long)

    @Query("DELETE FROM folders WHERE id = :folderId")
    suspend fun deleteFolder(folderId: Long)

    /** Removes the folder record only; its documents and files stay in the library. */
    @Transaction
    suspend fun removeFolder(folderId: Long) {
        clearFolder(folderId)
        deleteFolder(folderId)
    }

    /** Library listing; documents that lost every location stay hidden but keep their data. */
    @Transaction
    @Query(
        "SELECT * FROM documents " +
            "WHERE EXISTS (SELECT 1 FROM document_locations WHERE documentId = documents.id) " +
            "ORDER BY title"
    )
    suspend fun documentsWithLocations(): List<DocumentWithLocations>

    @Transaction
    @Query("SELECT * FROM documents WHERE id = :documentId")
    suspend fun documentWithLocations(documentId: Long): DocumentWithLocations?

    /** Matches the title or one of the document's tag names. */
    @Transaction
    @Query(
        "SELECT * FROM documents " +
            "WHERE (title LIKE '%' || :query || '%' OR id IN (" +
            "  SELECT documentId FROM document_tags WHERE tagId IN (" +
            "    SELECT id FROM tags WHERE name LIKE '%' || :query || '%'))) " +
            "AND EXISTS (SELECT 1 FROM document_locations WHERE documentId = documents.id) " +
            "ORDER BY title LIMIT :limit"
    )
    suspend fun searchDocuments(query: String, limit: Int): List<DocumentWithLocations>

    @Query("SELECT COUNT(*) FROM documents")
    suspend fun documentCount(): Int

    @Query("SELECT COUNT(*) FROM document_locations")
    suspend fun locationCount(): Int

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM document_locations")
    suspend fun totalSizeBytes(): Long

    @Query("SELECT COUNT(*) FROM documents WHERE isFavorite = 1")
    suspend fun favoriteCount(): Int

    @Query("SELECT COUNT(*) FROM tags")
    suspend fun tagCount(): Int

    @Query("SELECT COUNT(*) FROM reading_sessions")
    suspend fun sessionCount(): Int

    @Query("UPDATE documents SET isFavorite = :favorite, updatedAt = :now WHERE id = :documentId")
    suspend fun setFavorite(documentId: Long, favorite: Boolean, now: Long)

    @Transaction
    @Query(
        "SELECT * FROM documents " +
            "WHERE isFavorite = 1 " +
            "AND EXISTS (SELECT 1 FROM document_locations WHERE documentId = documents.id) " +
            "ORDER BY title"
    )
    suspend fun favoriteDocumentsWithLocations(): List<DocumentWithLocations>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity): Long

    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
    suspend fun findTag(name: String): TagEntity?

    @Query("SELECT * FROM tags ORDER BY name")
    suspend fun allTags(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDocumentTag(documentTag: DocumentTagEntity)

    @Query("DELETE FROM document_tags WHERE documentId = :documentId AND tagId = :tagId")
    suspend fun deleteDocumentTag(documentId: Long, tagId: Long)

    @Query(
        "SELECT t.* FROM tags t JOIN document_tags dt ON dt.tagId = t.id " +
            "WHERE dt.documentId = :documentId ORDER BY t.name"
    )
    suspend fun tagsForDocument(documentId: Long): List<TagEntity>

    @Transaction
    @Query(
        "SELECT * FROM documents " +
            "WHERE id IN (SELECT documentId FROM document_tags WHERE tagId = :tagId) " +
            "AND EXISTS (SELECT 1 FROM document_locations WHERE documentId = documents.id) " +
            "ORDER BY title"
    )
    suspend fun documentsWithTag(tagId: Long): List<DocumentWithLocations>

    @Insert
    suspend fun insertSession(session: ReadingSessionEntity): Long

    @Query("UPDATE reading_sessions SET lastPage = :page WHERE id = :sessionId")
    suspend fun updateSessionPage(sessionId: Long, page: Int)

    @Query(
        "SELECT documentId, MAX(startedAt) AS lastOpenedAt " +
            "FROM reading_sessions GROUP BY documentId"
    )
    suspend fun lastOpenedTimes(): List<DocumentOpenTime>

    /** Latest session per visible document, newest first. */
    @Query(
        "SELECT d.id AS documentId, d.title AS title, s.startedAt AS startedAt, s.lastPage AS lastPage " +
            "FROM documents d " +
            "JOIN reading_sessions s ON s.id = (" +
            "  SELECT id FROM reading_sessions WHERE documentId = d.id " +
            "  ORDER BY startedAt DESC LIMIT 1" +
            ") " +
            "WHERE EXISTS (SELECT 1 FROM document_locations l WHERE l.documentId = d.id) " +
            "ORDER BY s.startedAt DESC LIMIT :limit"
    )
    suspend fun recentDocuments(limit: Int): List<RecentDocument>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFingerprint(fingerprint: LocationFingerprintEntity)

    @Query("SELECT * FROM location_fingerprints WHERE locationId = :locationId")
    suspend fun fingerprint(locationId: Long): LocationFingerprintEntity?

    @Query("SELECT * FROM location_fingerprints")
    suspend fun allFingerprints(): List<LocationFingerprintEntity>

    @Query("DELETE FROM location_fingerprints WHERE locationId = :locationId")
    suspend fun deleteFingerprint(locationId: Long)
}

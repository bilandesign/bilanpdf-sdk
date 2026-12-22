package com.bilandesgin.bilanpdf.storage.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentTextEntity

@Dao
interface DocumentTextDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(pages: List<DocumentTextEntity>)

    @Query("DELETE FROM document_text WHERE documentId = :documentId")
    suspend fun deleteDocument(documentId: Long)

    @Transaction
    suspend fun replaceDocument(documentId: Long, pages: List<DocumentTextEntity>) {
        deleteDocument(documentId)
        insertAll(pages)
    }

    @Query("SELECT COUNT(*) FROM document_text WHERE documentId = :documentId")
    suspend fun pageCount(documentId: Long): Int

    @Query("SELECT * FROM document_text WHERE documentId = :documentId ORDER BY pageIndex")
    suspend fun pages(documentId: Long): List<DocumentTextEntity>

    @Query(
        "SELECT t.documentId, t.pageIndex, t.text FROM document_text t " +
            "JOIN document_text_fts f ON t.id = f.rowid " +
            "WHERE document_text_fts MATCH :query " +
            "ORDER BY t.documentId, t.pageIndex LIMIT :limit"
    )
    suspend fun search(query: String, limit: Int): List<SearchHit>

    @Query(
        "SELECT t.documentId, t.pageIndex, t.text FROM document_text t " +
            "JOIN document_text_fts f ON t.id = f.rowid " +
            "WHERE document_text_fts MATCH :query AND t.documentId = :documentId " +
            "ORDER BY t.pageIndex LIMIT :limit"
    )
    suspend fun searchInDocument(documentId: Long, query: String, limit: Int): List<SearchHit>
}

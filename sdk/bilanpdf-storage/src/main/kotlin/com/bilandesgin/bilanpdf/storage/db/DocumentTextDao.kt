package com.bilandesgin.bilanpdf.storage.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.sqlite.db.SupportSQLiteQuery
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

    /**
     * Runs an FTS5 search built by the search layer:
     * `SELECT ... FROM document_text_fts ... MATCH ? ORDER BY bm25(...)`.
     */
    @RawQuery
    suspend fun searchRaw(query: SupportSQLiteQuery): List<SearchHit>
}

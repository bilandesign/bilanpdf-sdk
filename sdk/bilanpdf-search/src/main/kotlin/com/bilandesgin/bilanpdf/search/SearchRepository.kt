package com.bilandesgin.bilanpdf.search

import android.net.Uri
import androidx.sqlite.db.SupportSQLiteQuery
import androidx.sqlite.db.SimpleSQLiteQuery
import com.bilandesgin.bilanpdf.storage.db.DocumentTextDao
import com.bilandesgin.bilanpdf.storage.db.SearchHit
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentTextEntity

data class IndexResult(
    val pageCount: Int,
    val pagesWithText: Int
)

/**
 * Extracts, normalizes and stores page text, then searches it.
 *
 * Matching uses the FTS5 index over normalized text (whole tokens, implicitly
 * ANDed) and SQLite's native `bm25()` orders the hits; callers build snippets
 * separately.
 */
class SearchRepository(
    private val dao: DocumentTextDao,
    private val extractor: TextExtractor,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    suspend fun indexDocument(documentId: Long, uri: Uri): IndexResult =
        indexDocument(documentId, uri, extractor)

    /**
     * Indexes with a specific extractor, e.g. an OCR-based one for scanned
     * documents when [indexDocument] returned no text pages.
     */
    suspend fun indexDocument(
        documentId: Long,
        uri: Uri,
        extractor: TextExtractor
    ): IndexResult {
        val extracted = extractor.extract(uri)

        val pages = extracted.pages.map { page ->
            DocumentTextEntity(
                documentId = documentId,
                pageIndex = page.pageIndex,
                text = page.text,
                normalizedText = TextNormalizer.normalize(page.text),
                extractedAt = clock()
            )
        }

        dao.replaceDocument(documentId, pages)

        return IndexResult(
            pageCount = extracted.pageCount,
            pagesWithText = pages.count { it.text.isNotBlank() }
        )
    }

    suspend fun search(query: String, limit: Int = 50): List<SearchHit> {
        require(limit > 0) { "limit must be positive" }
        val ftsQuery = toFtsQuery(query) ?: return emptyList()
        return searchWithFallback(query, ftsQuery, limit) { q, l ->
            dao.searchRaw(contentQuery(q, l))
        }
    }

    /** Searches one document, without letting other documents consume [limit]. */
    suspend fun searchInDocument(
        documentId: Long,
        query: String,
        limit: Int = 50
    ): List<SearchHit> {
        require(limit > 0) { "limit must be positive" }
        val ftsQuery = toFtsQuery(query) ?: return emptyList()
        return searchWithFallback(query, ftsQuery, limit) { q, l ->
            dao.searchRaw(contentQuery(q, l, documentId))
        }
    }

    /**
     * FTS5 query ordered by bm25. `document_text_fts` is an external-content
     * index over `document_text.normalizedText`.
     */
    private fun contentQuery(
        ftsQuery: String,
        limit: Int,
        documentId: Long? = null
    ): SupportSQLiteQuery {
        val sql = StringBuilder(
            "SELECT t.documentId, t.pageIndex, t.text FROM document_text_fts " +
                "JOIN document_text t ON t.id = document_text_fts.rowid " +
                "WHERE document_text_fts MATCH ?"
        )
        val args = mutableListOf<Any>(ftsQuery)
        if (documentId != null) {
            sql.append(" AND t.documentId = ?")
            args.add(documentId)
        }
        sql.append(" ORDER BY bm25(document_text_fts) LIMIT ?")
        args.add(limit)
        return SimpleSQLiteQuery(sql.toString(), args.toTypedArray())
    }

    suspend fun isIndexed(documentId: Long): Boolean = dao.pageCount(documentId) > 0

    private fun toFtsQuery(query: String): String? {
        val normalized = TextNormalizer.normalize(query)
        return if (normalized.isBlank()) null else normalized.toFtsQuery()
    }

    /**
     * Runs the exact query first, then a prefix query when it found nothing.
     */
    private suspend fun searchWithFallback(
        query: String,
        ftsQuery: String,
        limit: Int,
        run: suspend (query: String, limit: Int) -> List<SearchHit>
    ): List<SearchHit> {
        val exact = run(ftsQuery, limit)
        if (exact.isNotEmpty()) return exact

        val prefix = TextNormalizer.normalize(query).toFtsPrefixQuery() ?: return emptyList()
        if (prefix == ftsQuery) return emptyList()
        return run(prefix, limit)
    }
}

package com.bilandesgin.bilanpdf.search

import android.net.Uri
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
 * Matching uses the FTS4 index over normalized text (whole tokens, implicitly
 * ANDed); hits are reordered with BM25 and callers build snippets separately.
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
        val fetch = fetchLimit(limit)
        val hits = searchWithFallback(query, ftsQuery, fetch) { q, l -> dao.search(q, l) }
        return SearchRanker.rank(hits, query, limit)
    }

    /** Searches one document, without letting other documents consume [limit]. */
    suspend fun searchInDocument(
        documentId: Long,
        query: String,
        limit: Int = 50
    ): List<SearchHit> {
        require(limit > 0) { "limit must be positive" }
        val ftsQuery = toFtsQuery(query) ?: return emptyList()
        val fetch = fetchLimit(limit)
        val hits = searchWithFallback(query, ftsQuery, fetch) { q, l ->
            dao.searchInDocument(documentId, q, l)
        }
        return SearchRanker.rank(hits, query, limit)
    }

    suspend fun isIndexed(documentId: Long): Boolean = dao.pageCount(documentId) > 0

    private fun toFtsQuery(query: String): String? {
        val normalized = TextNormalizer.normalize(query)
        return if (normalized.isBlank()) null else normalized.toFtsQuery()
    }

    /**
     * Runs the exact query first, then a prefix query when it found nothing.
     * More rows are fetched than requested so [SearchRanker] has room to sort.
     */
    private suspend fun searchWithFallback(
        query: String,
        ftsQuery: String,
        fetchLimit: Int,
        run: suspend (query: String, limit: Int) -> List<SearchHit>
    ): List<SearchHit> {
        val exact = run(ftsQuery, fetchLimit)
        if (exact.isNotEmpty()) return exact

        val prefix = TextNormalizer.normalize(query).toFtsPrefixQuery() ?: return emptyList()
        if (prefix == ftsQuery) return emptyList()
        return run(prefix, fetchLimit)
    }

    private fun fetchLimit(limit: Int): Int =
        (limit.toLong() * RANK_FACTOR).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    private companion object {
        const val RANK_FACTOR = 4
    }
}

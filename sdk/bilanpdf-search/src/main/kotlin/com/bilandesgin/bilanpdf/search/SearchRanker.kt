package com.bilandesgin.bilanpdf.search

import com.bilandesgin.bilanpdf.storage.db.SearchHit
import kotlin.math.ln

/**
 * Orders FTS4 hits with Okapi BM25.
 *
 * FTS4 has no native `bm25` (that arrived with FTS5), so term statistics are
 * computed over the candidate hits returned by the index. That is a close
 * approximation of corpus-wide IDF, and it still rewards pages where query
 * terms repeat and penalizes very long pages.
 */
internal object SearchRanker {

    /** Term-frequency saturation. */
    private const val K1 = 1.2

    /** Length-normalization strength. */
    private const val B = 0.75

    fun rank(hits: List<SearchHit>, query: String, limit: Int): List<SearchHit> {
        require(limit > 0) { "limit must be positive" }
        if (hits.size <= limit) return hits

        val tokens = TextNormalizer.normalize(query)
            .split(' ')
            .filter { it.isNotBlank() }
            .distinct()
        if (tokens.isEmpty()) return hits.take(limit)

        val documents = hits.map { tokenize(it.text) }
        val documentCount = documents.size.toDouble()
        val averageLength = documents.sumOf { it.size }.toDouble() / documentCount
        val documentFrequencies = tokens.associateWith { token ->
            documents.count { it.contains(token) }.toDouble()
        }

        return hits.zip(documents)
            .map { (hit, terms) ->
                hit to bm25(terms, tokens, documentFrequencies, documentCount, averageLength)
            }
            .sortedWith(
                compareByDescending<Pair<SearchHit, Double>> { it.second }
                    .thenBy { it.first.documentId }
                    .thenBy { it.first.pageIndex }
            )
            .take(limit)
            .map { it.first }
    }

    private fun bm25(
        terms: List<String>,
        queryTokens: List<String>,
        documentFrequencies: Map<String, Double>,
        documentCount: Double,
        averageLength: Double
    ): Double {
        if (terms.isEmpty() || averageLength <= 0.0) return 0.0
        val termFrequencies = terms.groupingBy { it }.eachCount()
        val lengthRatio = terms.size / averageLength
        var score = 0.0
        for (token in queryTokens) {
            val frequency = termFrequencies[token]?.toDouble() ?: continue
            val documentFrequency = documentFrequencies[token] ?: 0.0
            val idf = ln(1.0 + (documentCount - documentFrequency + 0.5) / (documentFrequency + 0.5))
            val denominator = frequency + K1 * (1.0 - B + B * lengthRatio)
            score += idf * frequency * (K1 + 1.0) / denominator
        }
        return score
    }

    private fun tokenize(text: String): List<String> =
        TextNormalizer.normalize(text).split(' ').filter { it.isNotBlank() }
}

package com.bilandesgin.bilanpdf.search

import android.net.Uri

data class ExtractedPage(
    val pageIndex: Int,
    val text: String
)

data class ExtractedText(
    val pageCount: Int,
    val pages: List<ExtractedPage>
)

/**
 * Extracts text from a PDF. Implementations may use PDFBox today and a
 * PDFium-backed extractor later without changing callers.
 */
interface TextExtractor {
    suspend fun extract(uri: Uri): ExtractedText
}

package com.bilandesgin.bilanpdf.engine

/**
 * A link rectangle on a page, normalized to the page (0..1) with a top-left
 * origin. [pageIndex] is a zero-based destination page for internal links, and
 * [uri] is set for external links.
 */
data class PdfLink @JvmOverloads constructor(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val pageIndex: Int? = null,
    val uri: String? = null
)

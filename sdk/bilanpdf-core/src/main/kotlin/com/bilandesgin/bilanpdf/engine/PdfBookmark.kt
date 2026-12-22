package com.bilandesgin.bilanpdf.engine

/** One entry of a document outline (table of contents). */
data class PdfBookmark @JvmOverloads constructor(
    val title: String,
    val pageIndex: Int,
    val children: List<PdfBookmark> = emptyList()
)

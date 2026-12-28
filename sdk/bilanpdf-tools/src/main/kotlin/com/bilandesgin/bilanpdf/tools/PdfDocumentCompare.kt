package com.bilandesgin.bilanpdf.tools

/** A per-page text comparison for a pair of PDFs. */
data class PdfPageTextDiff(
    val pageIndex: Int,
    val leftText: String,
    val rightText: String,
    val changed: Boolean,
    val similarity: Double
)

data class PdfDocumentComparison(
    val identicalText: Boolean,
    val pages: List<PdfPageTextDiff>,
    val leftPageCount: Int,
    val rightPageCount: Int
)

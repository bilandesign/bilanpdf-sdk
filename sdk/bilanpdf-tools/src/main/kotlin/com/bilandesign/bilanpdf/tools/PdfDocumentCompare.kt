package com.bilandesign.bilanpdf.tools

/** A per-page text comparison for a pair of PDFs. */
data class PdfPageTextDiff(
    val pageIndex: Int,
    val leftText: String,
    val rightText: String,
    val changed: Boolean,
    /**
     * Similarity in 0..1 computed from the common prefix and suffix of the
     * two page texts over the longer length. It is a fast approximation, not
     * an edit distance or a visual/layout diff.
     */
    val similarity: Double
)

data class PdfDocumentComparison(
    val identicalText: Boolean,
    val pages: List<PdfPageTextDiff>,
    val leftPageCount: Int,
    val rightPageCount: Int
)

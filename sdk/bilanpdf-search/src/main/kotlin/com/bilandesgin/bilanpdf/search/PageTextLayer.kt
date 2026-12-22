package com.bilandesgin.bilanpdf.search

/** One word-like run of text with its rectangle normalized to the page (0..1). */
data class PageTextRun(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/** Text runs of one page, with the page size they were normalized against. */
data class PageTextLayer(
    val widthPoints: Float,
    val heightPoints: Float,
    val runs: List<PageTextRun>
)

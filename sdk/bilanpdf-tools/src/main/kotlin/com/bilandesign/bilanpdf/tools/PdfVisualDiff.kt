package com.bilandesign.bilanpdf.tools

/**
 * Options for [PdfTools.visualDiff].
 *
 * [maxDimension] is the longest bitmap side in pixels used to render a page
 * before comparison. [colorTolerance] is the per-channel difference (0..255)
 * ignored as anti-aliasing noise. A page is marked changed when the fraction of
 * changed pixels exceeds [changeThreshold] (0..1), or when its page count or
 * rendered size differs.
 */
data class PdfVisualDiffOptions @JvmOverloads constructor(
    val maxDimension: Int = 1024,
    val colorTolerance: Int = 16,
    val changeThreshold: Float = 0.0005f
) {
    init {
        require(maxDimension in 64..4096) { "maxDimension must be in 64..4096" }
        require(colorTolerance in 0..255) { "colorTolerance must be in 0..255" }
        require(changeThreshold.isFinite() && changeThreshold in 0f..1f) {
            "changeThreshold must be in 0..1"
        }
    }
}

/** Visual comparison result for one display page index. */
data class PdfPageVisualDiff @JvmOverloads constructor(
    val pageIndex: Int,
    val presentInLeft: Boolean,
    val presentInRight: Boolean,
    val leftWidth: Int,
    val leftHeight: Int,
    val rightWidth: Int,
    val rightHeight: Int,
    /** Fraction of pixels that differ, in 0..1. 1 when a page is missing or sizes differ. */
    val differenceRatio: Float,
    val changed: Boolean
)

/** Page-by-page visual comparison of two PDF documents. */
data class PdfDocumentVisualDiff @JvmOverloads constructor(
    val identical: Boolean,
    val leftPageCount: Int,
    val rightPageCount: Int,
    val pages: List<PdfPageVisualDiff>
)

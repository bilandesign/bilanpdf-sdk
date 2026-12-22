package com.bilandesgin.bilanpdf.tools

/**
 * Placement of a stamped image on a page, normalized to the crop box with a
 * top-left origin.
 */
data class PdfStampPlacement(
    val pageIndex: Int,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
) {
    init {
        require(pageIndex >= 0) { "pageIndex must be >= 0" }
        require(left in 0f..1f && top in 0f..1f) { "left/top must be within 0..1" }
        require(width > 0f && height > 0f) { "width/height must be positive" }
        require(left + width <= 1.0001f && top + height <= 1.0001f) {
            "The stamp must fit inside the page"
        }
    }
}

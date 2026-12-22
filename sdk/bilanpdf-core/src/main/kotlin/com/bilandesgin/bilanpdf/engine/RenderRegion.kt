package com.bilandesgin.bilanpdf.engine

/**
 * A rectangle of the full-page render, in pixels of the coordinate space
 * defined by [RenderOptions.width]/[RenderOptions.height].
 *
 * Engines render only this region into a bitmap of exactly [width]×[height],
 * which lets a viewer build large pages from tiles without allocating the full
 * page bitmap.
 */
data class RenderRegion(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
) {
    init {
        require(left >= 0) { "left must be >= 0" }
        require(top >= 0) { "top must be >= 0" }
        require(width > 0) { "width must be positive" }
        require(height > 0) { "height must be positive" }
    }
}

package com.bilandesgin.bilanpdf.storage.model

/**
 * Rectangle relative to the page, where 0..1 spans its width and height.
 * Independent from zoom and screen density.
 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    init {
        require(left in 0f..1f && top in 0f..1f && right in 0f..1f && bottom in 0f..1f) {
            "Rectangle coordinates must be within 0..1"
        }
        require(left < right) { "left must be smaller than right" }
        require(top < bottom) { "top must be smaller than bottom" }
    }
}

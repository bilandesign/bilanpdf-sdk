package com.bilandesgin.bilanpdf.engine

/**
 * Geometry of a single page, in PDF points (1/72 inch) and independent of screen density.
 */
data class PdfPageInfo @JvmOverloads constructor(
    val index: Int,
    val widthPoints: Float,
    val heightPoints: Float,
    val rotation: Int = 0
)

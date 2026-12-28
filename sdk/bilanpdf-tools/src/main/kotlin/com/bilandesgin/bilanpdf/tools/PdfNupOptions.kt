package com.bilandesgin.bilanpdf.tools

/** Layout options for raster-based N-up page composition. */
enum class PdfNupColumns(val columns: Int) {
    ONE(1), TWO(2), THREE(3), FOUR(4)
}

data class PdfNupOptions(
    val columns: Int = 2,
    val rows: Int = 2,
    val dpi: Int = 150,
    val marginPoints: Float = 18f,
    val gutterPoints: Float = 8f
)

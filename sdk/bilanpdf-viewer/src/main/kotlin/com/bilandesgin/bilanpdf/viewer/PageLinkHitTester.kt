package com.bilandesgin.bilanpdf.viewer

import android.graphics.Matrix
import com.bilandesgin.bilanpdf.engine.PdfLink

/**
 * Maps a touch in ImageView coordinates to a normalized page link.
 *
 * Using the ImageView matrix makes this correct for the vertical mode (identity
 * at zoom 1) and the horizontal mode (FIT_CENTER with letterboxing).
 */
internal object PageLinkHitTester {

    fun hit(
        links: List<PdfLink>,
        x: Float,
        y: Float,
        imageMatrix: Matrix,
        drawableWidth: Int,
        drawableHeight: Int
    ): PdfLink? {
        if (links.isEmpty() || drawableWidth <= 0 || drawableHeight <= 0) return null

        val inverse = Matrix()
        if (!imageMatrix.invert(inverse)) return null

        val point = floatArrayOf(x, y)
        inverse.mapPoints(point)

        val nx = point[0] / drawableWidth
        val ny = point[1] / drawableHeight

        return links.firstOrNull {
            nx >= it.left && nx <= it.right && ny >= it.top && ny <= it.bottom
        }
    }
}

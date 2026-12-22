package com.bilandesgin.bilanpdf.viewer

import android.graphics.RectF

/**
 * One annotation to draw over a page.
 *
 * [rects] are normalized to the page (0..1) and [color] is ARGB; only its RGB
 * channels are used, the overlay applies its own transparency.
 */
data class PageAnnotationMark(
    val rects: List<RectF>,
    val color: Int
)

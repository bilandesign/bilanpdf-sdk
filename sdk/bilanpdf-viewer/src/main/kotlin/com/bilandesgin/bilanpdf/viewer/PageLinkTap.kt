package com.bilandesgin.bilanpdf.viewer

import com.bilandesgin.bilanpdf.engine.PdfLink

/**
 * A link tap over a displayed page.
 *
 * Coordinates are in the page view's coordinate space, with the page's
 * top-left corner at ([pageLeft], [pageTop]). [linkLeft]..[linkBottom] are the
 * tapped link's mapped bounds in the same space.
 */
data class PageLinkTap(
    val displayPage: Int,
    val link: PdfLink,
    val tapX: Float,
    val tapY: Float,
    val pageLeft: Float,
    val pageTop: Float,
    val pageWidth: Float,
    val pageHeight: Float,
    val linkLeft: Float,
    val linkTop: Float,
    val linkRight: Float,
    val linkBottom: Float
)

package com.bilandesgin.bilanpdf.viewer

/** How a page is sized inside the viewer. */
enum class PageFitMode {
    /** Page width follows the viewport (continuous vertical reading). */
    WIDTH,

    /** Page height follows the viewport (slides, landscape pages, one page per screen). */
    HEIGHT,

    /** Page fits inside both viewport dimensions, preserving its aspect ratio. */
    BOTH
}

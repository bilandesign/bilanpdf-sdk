package com.bilandesgin.bilanpdf.tools

/**
 * How [PdfTools.redact] removes the selected regions.
 */
enum class RedactionMode {
    /**
     * Rasterizes each affected page, paints the regions black and replaces the
     * whole page content. Guaranteed removal of text and images under the
     * regions, but the page stops being vector/text.
     */
    SECURE,

    /**
     * Removes page objects and annotations that intersect the regions through
     * PDFium and paints black rectangles over them. The rest of the page keeps
     * its text and vector content; an object that crosses a region boundary is
     * removed as a whole.
     */
    SURGICAL
}

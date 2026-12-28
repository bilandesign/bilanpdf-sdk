package com.bilandesign.bilanpdf.tools

/**
 * How [PdfTools.redact] removes the selected regions.
 */
enum class RedactionMode {
    /**
     * Rasterizes each affected page, paints the regions black and replaces the
     * whole page content. Guaranteed removal of page text and images under the
     * regions, but the page stops being vector/text.
     *
     * Document-level data is scrubbed in this mode too: `/Info`, XMP metadata,
     * `/Thumb` page thumbnails, `/PieceInfo`, `/LastModified`, `/AcroForm` and
     * widgets, embedded files, JavaScript, actions, outlines, structure tree
     * and page/resource metadata.
     */
    SECURE,

    /**
     * **Experimental.** Removes page objects and annotations that intersect
     * the regions through PDFium and paints black rectangles over them. The
     * rest of the page keeps its text and vector content; an object that
     * crosses a region boundary is removed as a whole. Document-level data is
     * scrubbed with the same pass as [SECURE].
     *
     * It is approximate at object boundaries, has not been checked by an
     * external validator (Adobe/veraPDF), and is not a guarantee against every
     * hidden construct; [SECURE] remains the default for high-assurance
     * redaction.
     */
    SURGICAL
}

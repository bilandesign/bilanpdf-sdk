package com.bilandesign.bilanpdf.engine

import com.bilandesign.bilanpdf.BilanPdfException
import com.bilandesign.bilanpdf.source.DocumentSource

/**
 * A pluggable PDF engine (PDFium, or any future implementation).
 *
 * The public SDK never exposes engine-specific types.
 */
interface PdfEngine {

    /**
     * Opens [source] and returns a handle owned by the caller.
     *
     * @param password optional document password, or null.
     */
    @Throws(BilanPdfException::class)
    fun open(source: DocumentSource, password: String?): PdfDocumentHandle
}

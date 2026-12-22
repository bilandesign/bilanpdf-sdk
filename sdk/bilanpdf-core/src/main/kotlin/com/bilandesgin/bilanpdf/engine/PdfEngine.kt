package com.bilandesgin.bilanpdf.engine

import com.bilandesgin.bilanpdf.BilanPdfException
import com.bilandesgin.bilanpdf.source.DocumentSource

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

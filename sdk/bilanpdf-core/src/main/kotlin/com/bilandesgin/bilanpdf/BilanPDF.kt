package com.bilandesgin.bilanpdf

import com.bilandesgin.bilanpdf.engine.PdfEngine
import com.bilandesgin.bilanpdf.source.DocumentSource

/**
 * Entry point of the BilanPDF core API.
 */
object BilanPDF {

    @JvmStatic
    @Throws(BilanPdfException::class)
    fun open(engine: PdfEngine, source: DocumentSource): BilanPdfDocument =
        open(engine, source, null)

    /**
     * Opens [source] with [engine] and wraps the engine handle in a managed document.
     */
    @JvmStatic
    @Throws(BilanPdfException::class)
    fun open(engine: PdfEngine, source: DocumentSource, password: String?): BilanPdfDocument {
        val handle = try {
            engine.open(source, password)
        } catch (e: BilanPdfException) {
            throw e
        } catch (e: Exception) {
            throw BilanPdfException("Failed to open document from ${source.id}", e)
        }
        return BilanPdfDocument(handle)
    }
}

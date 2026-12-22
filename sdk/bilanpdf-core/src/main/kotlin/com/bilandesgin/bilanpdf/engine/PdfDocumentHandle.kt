package com.bilandesgin.bilanpdf.engine

/**
 * An open PDF document owned by an engine.
 *
 * Implementations are not required to be thread-safe; [com.bilandesgin.bilanpdf.BilanPdfDocument]
 * serializes access to a handle.
 */
interface PdfDocumentHandle : AutoCloseable {

    val pageCount: Int

    fun pageInfo(pageIndex: Int): PdfPageInfo

    fun renderPage(pageIndex: Int, options: RenderOptions): RenderResult

    /** Document information dictionary; empty fields when absent. */
    fun metadata(): PdfMetadata

    /** Link rectangles of one page, in reading coordinates. */
    fun links(pageIndex: Int): List<PdfLink>

    /** Document outline; empty when the PDF has none. */
    fun tableOfContents(): List<PdfBookmark>

    /** Releases all native resources. Must be idempotent. */
    override fun close()
}

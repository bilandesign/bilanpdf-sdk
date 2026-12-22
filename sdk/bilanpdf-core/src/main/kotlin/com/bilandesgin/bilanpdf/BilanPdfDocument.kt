package com.bilandesgin.bilanpdf

import com.bilandesgin.bilanpdf.engine.PdfBookmark
import com.bilandesgin.bilanpdf.engine.PdfDocumentHandle
import com.bilandesgin.bilanpdf.engine.PdfLink
import com.bilandesgin.bilanpdf.engine.PdfMetadata
import com.bilandesgin.bilanpdf.engine.PdfPageInfo
import com.bilandesgin.bilanpdf.engine.RenderOptions
import com.bilandesgin.bilanpdf.engine.RenderResult

/**
 * A PDF document with a well-defined lifecycle.
 *
 * All operations are serialized internally, so one document may be used from
 * multiple threads (one operation at a time). [close] is idempotent. After it,
 * every other operation throws [DocumentClosedException].
 */
class BilanPdfDocument internal constructor(
    private val handle: PdfDocumentHandle
) : AutoCloseable {

    private val lock = Any()

    @Volatile
    private var closed = false

    internal var onClosed: (() -> Unit)? = null

    val isClosed: Boolean
        get() = closed

    val pageCount: Int
        get() = synchronized(lock) {
            ensureOpen()
            handle.pageCount
        }

    @Throws(BilanPdfException::class)
    fun pageInfo(pageIndex: Int): PdfPageInfo = synchronized(lock) {
        ensureOpen()
        checkPageIndex(pageIndex)
        handle.pageInfo(pageIndex)
    }

    @Throws(BilanPdfException::class)
    fun renderPage(pageIndex: Int, options: RenderOptions): RenderResult = synchronized(lock) {
        ensureOpen()
        checkPageIndex(pageIndex)
        handle.renderPage(pageIndex, options)
    }

    @Throws(BilanPdfException::class)
    fun metadata(): PdfMetadata = synchronized(lock) {
        ensureOpen()
        handle.metadata()
    }

    @Throws(BilanPdfException::class)
    fun links(pageIndex: Int): List<PdfLink> = synchronized(lock) {
        ensureOpen()
        checkPageIndex(pageIndex)
        handle.links(pageIndex)
    }

    @Throws(BilanPdfException::class)
    fun tableOfContents(): List<PdfBookmark> = synchronized(lock) {
        ensureOpen()
        handle.tableOfContents()
    }

    override fun close() {
        synchronized(lock) {
            if (closed) {
                return
            }
            closed = true
            try {
                handle.close()
            } finally {
                val callback = onClosed
                onClosed = null
                callback?.invoke()
            }
        }
    }

    private fun ensureOpen() {
        if (closed) {
            throw DocumentClosedException()
        }
    }

    private fun checkPageIndex(pageIndex: Int) {
        val count = handle.pageCount
        if (pageIndex < 0 || pageIndex >= count) {
            throw PageIndexOutOfBoundsException(pageIndex, count)
        }
    }
}

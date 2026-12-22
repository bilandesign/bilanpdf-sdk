package com.bilandesgin.bilanpdf

import com.bilandesgin.bilanpdf.engine.PdfEngine
import com.bilandesgin.bilanpdf.source.DocumentSource
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Owns a set of open documents and closes them together.
 *
 * Useful for an application-level scope (for example a ViewModel or a test):
 * every document opened through the manager is tracked until it is closed.
 */
class DocumentManager(
    private val engine: PdfEngine
) : AutoCloseable {

    private val lock = Any()

    private val documents: MutableSet<BilanPdfDocument> =
        Collections.newSetFromMap(ConcurrentHashMap<BilanPdfDocument, Boolean>())

    private var closed = false

    val openDocumentCount: Int
        get() = documents.size

    @Throws(BilanPdfException::class)
    @JvmOverloads
    fun open(source: DocumentSource, password: String? = null): BilanPdfDocument {
        synchronized(lock) {
            if (closed) {
                throw BilanPdfException("DocumentManager is closed")
            }
        }

        val document = BilanPDF.open(engine, source, password)

        val accepted = synchronized(lock) {
            if (closed) {
                false
            } else {
                document.onClosed = { documents.remove(document) }
                documents.add(document)
                true
            }
        }

        if (!accepted) {
            document.close()
            throw BilanPdfException("DocumentManager was closed while opening ${source.id}")
        }

        return document
    }

    /**
     * Closes every tracked document. Idempotent.
     *
     * Every document is closed even if one of them fails; the first failure is
     * rethrown after the rest are closed, with later failures suppressed.
     */
    fun closeAll() {
        val snapshot = synchronized(lock) {
            val copy = documents.toList()
            documents.clear()
            copy
        }

        var failure: Throwable? = null
        snapshot.forEach { document ->
            try {
                document.close()
            } catch (t: Throwable) {
                val first = failure
                if (first == null) {
                    failure = t
                } else {
                    first.addSuppressed(t)
                }
            }
        }
        failure?.let { throw it }
    }

    override fun close() {
        synchronized(lock) {
            closed = true
        }
        closeAll()
    }
}

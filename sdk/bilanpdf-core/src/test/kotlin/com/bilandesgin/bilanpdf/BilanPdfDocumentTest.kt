package com.bilandesgin.bilanpdf

import com.bilandesgin.bilanpdf.engine.PdfDocumentHandle
import com.bilandesgin.bilanpdf.engine.PdfEngine
import com.bilandesgin.bilanpdf.engine.RenderOptions
import com.bilandesgin.bilanpdf.source.DocumentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BilanPdfDocumentTest {

    private fun openDocument(pageCount: Int = 3): Pair<BilanPdfDocument, FakeDocumentHandle> {
        val engine = FakeEngine(pageCount)
        val document = BilanPDF.open(engine, DocumentSource.Bytes(byteArrayOf(1, 2, 3)))
        return document to engine.lastHandle!!
    }

    @Test
    fun `exposes page count and page info`() {
        val (document, _) = openDocument(5)

        assertEquals(5, document.pageCount)

        val info = document.pageInfo(2)
        assertEquals(2, info.index)
        assertEquals(595f, info.widthPoints, 0f)
        assertEquals(842f, info.heightPoints, 0f)

        document.close()
    }

    @Test
    fun `close is idempotent and closes the handle once`() {
        val (document, handle) = openDocument()

        document.close()
        document.close()

        assertTrue(document.isClosed)
        assertEquals(1, handle.closeCalls)
    }

    @Test
    fun `operations after close throw DocumentClosedException`() {
        val (document, _) = openDocument()
        document.close()

        assertThrows(DocumentClosedException::class.java) { document.pageCount }
        assertThrows(DocumentClosedException::class.java) { document.pageInfo(0) }
        assertThrows(DocumentClosedException::class.java) {
            document.renderPage(0, RenderOptions(10, 10))
        }
    }

    @Test
    fun `invalid page index throws PageIndexOutOfBoundsException`() {
        val (document, _) = openDocument(3)

        assertThrows(PageIndexOutOfBoundsException::class.java) { document.pageInfo(-1) }
        assertThrows(PageIndexOutOfBoundsException::class.java) { document.pageInfo(3) }

        document.close()
    }

    @Test
    fun `exposes the table of contents`() {
        val (document, _) = openDocument()

        val toc = document.tableOfContents()
        assertEquals(1, toc.size)
        assertEquals("Chapter 1", toc[0].title)
        assertEquals(1, toc[0].children.single().pageIndex)

        document.close()
    }

    @Test
    fun `exposes document metadata`() {
        val (document, _) = openDocument()

        val metadata = document.metadata()
        assertEquals("Fake", metadata.title)
        assertEquals("Test", metadata.author)

        document.close()
    }

    @Test
    fun `exposes page links and validates the page index`() {
        val (document, _) = openDocument()

        val link = document.links(0).single()
        assertEquals(1, link.pageIndex)
        assertEquals("https://example.com", link.uri)

        assertThrows(PageIndexOutOfBoundsException::class.java) { document.links(99) }

        document.close()
    }

    @Test
    fun `table of contents after close throws`() {
        val (document, _) = openDocument()
        document.close()

        assertThrows(DocumentClosedException::class.java) { document.tableOfContents() }
    }

    @Test
    fun `render delegates the requested size`() {
        val (document, handle) = openDocument()

        val result = document.renderPage(0, RenderOptions(100, 200))

        assertEquals(100, result.width)
        assertEquals(200, result.height)
        assertEquals(100, handle.lastRenderOptions!!.width)

        document.close()
    }

    @Test
    fun `engine failure is wrapped in BilanPdfException`() {
        val failingEngine = object : PdfEngine {
            override fun open(source: DocumentSource, password: String?): PdfDocumentHandle =
                throw IllegalStateException("boom")
        }

        val error = assertThrows(BilanPdfException::class.java) {
            BilanPDF.open(failingEngine, DocumentSource.Bytes(byteArrayOf()))
        }

        assertTrue(error.cause is IllegalStateException)
    }
}

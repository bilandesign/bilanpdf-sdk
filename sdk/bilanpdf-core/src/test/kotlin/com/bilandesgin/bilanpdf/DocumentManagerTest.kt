package com.bilandesgin.bilanpdf

import com.bilandesgin.bilanpdf.engine.PdfBookmark
import com.bilandesgin.bilanpdf.engine.PdfDocumentHandle
import com.bilandesgin.bilanpdf.engine.PdfEngine
import com.bilandesgin.bilanpdf.engine.PdfLink
import com.bilandesgin.bilanpdf.engine.PdfMetadata
import com.bilandesgin.bilanpdf.engine.PdfPageInfo
import com.bilandesgin.bilanpdf.engine.RenderOptions
import com.bilandesgin.bilanpdf.engine.RenderResult
import com.bilandesgin.bilanpdf.source.DocumentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentManagerTest {

    private fun source(value: Int) = DocumentSource.Bytes(byteArrayOf(value.toByte()))

    @Test
    fun `tracks and closes all documents`() {
        val manager = DocumentManager(FakeEngine())

        val first = manager.open(source(1))
        val second = manager.open(source(2))

        assertEquals(2, manager.openDocumentCount)

        manager.closeAll()

        assertTrue(first.isClosed)
        assertTrue(second.isClosed)
        assertEquals(0, manager.openDocumentCount)
    }

    @Test
    fun `closing one document removes it from the manager`() {
        val manager = DocumentManager(FakeEngine())

        manager.open(source(1))
        val second = manager.open(source(2))

        second.close()

        assertEquals(1, manager.openDocumentCount)
    }

    @Test
    fun `open after close throws`() {
        val manager = DocumentManager(FakeEngine())
        manager.close()

        assertThrows(BilanPdfException::class.java) {
            manager.open(source(1))
        }
    }

    @Test
    fun `tracks and closes a thousand documents`() {
        val manager = DocumentManager(FakeEngine())

        repeat(1_000) { index ->
            manager.open(DocumentSource.Bytes(byteArrayOf((index % 256).toByte())))
        }
        assertEquals(1_000, manager.openDocumentCount)

        manager.closeAll()
        assertEquals(0, manager.openDocumentCount)
    }

    @Test
    fun `closeAll closes every document even when one fails`() {
        val engine = object : PdfEngine {
            private var opens = 0

            override fun open(source: DocumentSource, password: String?): PdfDocumentHandle {
                opens++
                val failOnClose = opens == 1
                return object : PdfDocumentHandle {
                    override val pageCount: Int = 1

                    override fun pageInfo(pageIndex: Int): PdfPageInfo =
                        PdfPageInfo(pageIndex, 100f, 100f)

                    override fun renderPage(pageIndex: Int, options: RenderOptions): RenderResult =
                        FakeRenderResult(options.width, options.height)

                    override fun metadata(): PdfMetadata = PdfMetadata()

                    override fun links(pageIndex: Int): List<PdfLink> = emptyList()

                    override fun tableOfContents(): List<PdfBookmark> = emptyList()

                    override fun close() {
                        if (failOnClose) throw IllegalStateException("close failed")
                    }
                }
            }
        }

        val manager = DocumentManager(engine)
        val first = manager.open(source(1))
        val second = manager.open(source(2))

        assertThrows(IllegalStateException::class.java) { manager.closeAll() }

        assertTrue(first.isClosed)
        assertTrue(second.isClosed)
        assertEquals(0, manager.openDocumentCount)
    }
}

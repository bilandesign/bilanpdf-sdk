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

class FakeRenderResult(
    override val width: Int,
    override val height: Int
) : RenderResult {
    override val timeMillis: Long = 0L
}

class FakeDocumentHandle(
    override val pageCount: Int
) : PdfDocumentHandle {

    var closeCalls: Int = 0
        private set

    var lastRenderOptions: RenderOptions? = null
        private set

    override fun pageInfo(pageIndex: Int): PdfPageInfo =
        PdfPageInfo(pageIndex, 595f, 842f)

    override fun renderPage(pageIndex: Int, options: RenderOptions): RenderResult {
        lastRenderOptions = options
        return FakeRenderResult(options.width, options.height)
    }

    override fun metadata(): PdfMetadata = PdfMetadata(title = "Fake", author = "Test")

    override fun links(pageIndex: Int): List<PdfLink> = listOf(
        PdfLink(0.1f, 0.2f, 0.3f, 0.4f, pageIndex = 1, uri = "https://example.com")
    )

    override fun tableOfContents(): List<PdfBookmark> = listOf(
        PdfBookmark("Chapter 1", 0, listOf(PdfBookmark("Section 1.1", 1)))
    )

    override fun close() {
        closeCalls++
    }
}

class FakeEngine(
    private val pageCount: Int = 3
) : PdfEngine {

    var openCount: Int = 0
        private set

    var lastHandle: FakeDocumentHandle? = null
        private set

    override fun open(source: DocumentSource, password: String?): PdfDocumentHandle {
        openCount++
        return FakeDocumentHandle(pageCount).also { lastHandle = it }
    }
}

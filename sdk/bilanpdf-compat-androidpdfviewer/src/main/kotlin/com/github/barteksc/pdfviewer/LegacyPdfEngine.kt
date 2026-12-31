package com.github.barteksc.pdfviewer

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.bilandesign.bilanpdf.BilanPdfException
import com.bilandesign.bilanpdf.DocumentPasswordException
import com.bilandesign.bilanpdf.engine.BitmapRenderResult
import com.bilandesign.bilanpdf.engine.PdfBookmark
import com.bilandesign.bilanpdf.engine.PdfDocumentHandle
import com.bilandesign.bilanpdf.engine.PdfEngine
import com.bilandesign.bilanpdf.engine.PdfLink
import com.bilandesign.bilanpdf.engine.PdfMetadata
import com.bilandesign.bilanpdf.engine.PdfPageInfo
import com.bilandesign.bilanpdf.engine.RenderOptions
import com.bilandesign.bilanpdf.engine.RenderResult
import com.bilandesign.bilanpdf.engine.pdfium.PdfiumNativeCompatibility
import com.bilandesign.bilanpdf.source.DocumentSource as BilanSource
import com.github.barteksc.pdfviewer.source.DocumentSource as LegacySource
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfPasswordException
import com.shockwave.pdfium.PdfiumCore

/**
 * Adapts a third-party legacy [LegacySource] to the BilanPDF engine contract.
 *
 * A legacy source creates a pdfium [PdfDocument] through the public
 * [PdfiumCore] API. The returned handle renders and queries that document with
 * the same public pdfium API, so custom sources work without depending on
 * pdfium-android internals. The legacy source owns any file descriptors it
 * opened; this adapter owns the returned document and closes it with
 * [PdfiumCore.closeDocument].
 */
internal class LegacyPdfEngine(
    context: Context,
    private val legacySource: LegacySource
) : PdfEngine {

    private val appContext = context.applicationContext

    override fun open(source: BilanSource, password: String?): PdfDocumentHandle {
        PdfiumNativeCompatibility.ensure(appContext)
        val core = PdfiumCore(appContext)
        val document = try {
            legacySource.createDocument(appContext, core, password)
        } catch (t: Throwable) {
            throw translateOpenError(t)
        }
        return LegacyPdfDocumentHandle(core, document)
    }

    private fun translateOpenError(t: Throwable): BilanPdfException {
        if (t is BilanPdfException) return t
        if (t.isPasswordFailure()) {
            return DocumentPasswordException(
                "The document from the legacy DocumentSource requires a password",
                t
            )
        }
        return BilanPdfException("Failed to open document from legacy DocumentSource", t)
    }

    private fun Throwable.isPasswordFailure(): Boolean =
        generateSequence(this) { it.cause }.any { it is PdfPasswordException }
}

/**
 * [PdfDocumentHandle] over a pdfium document created by a legacy source.
 *
 * Mirrors the engine's own pdfium handle: pages are opened once per handle
 * (pdfium-android keeps every loaded page until the document is closed, and
 * opening a page again replaces its pointer without closing the previous one).
 */
private class LegacyPdfDocumentHandle(
    private val core: PdfiumCore,
    private val document: PdfDocument
) : PdfDocumentHandle {

    private var closed = false
    private val openedPages = HashSet<Int>()

    override val pageCount: Int
        get() = core.getPageCount(document)

    override fun pageInfo(pageIndex: Int): PdfPageInfo {
        openPageOnce(pageIndex)
        val width = core.getPageWidthPoint(document, pageIndex).toFloat()
        val height = core.getPageHeightPoint(document, pageIndex).toFloat()
        if (width <= 0f || height <= 0f) {
            throw BilanPdfException("Invalid geometry for page $pageIndex: ${width}x$height")
        }
        return PdfPageInfo(
            index = pageIndex,
            widthPoints = width,
            heightPoints = height
        )
    }

    override fun renderPage(pageIndex: Int, options: RenderOptions): RenderResult {
        openPageOnce(pageIndex)

        val region = options.region
        val bitmapWidth = region?.width ?: options.width
        val bitmapHeight = region?.height ?: options.height

        val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(options.backgroundColor)

            val started = SystemClock.elapsedRealtime()
            // Negative offsets pan the full-size page inside the tile, matching
            // the BilanPDF pdfium handle and RenderOptions.region.
            core.renderPageBitmap(
                document,
                bitmap,
                pageIndex,
                -(region?.left ?: 0),
                -(region?.top ?: 0),
                options.width,
                options.height,
                options.renderAnnotations
            )
            val elapsed = SystemClock.elapsedRealtime() - started
            return BitmapRenderResult(bitmap, elapsed)
        } catch (t: Throwable) {
            bitmap.recycle()
            throw t
        }
    }

    private fun openPageOnce(pageIndex: Int) {
        if (!openedPages.add(pageIndex)) return
        val page = core.openPage(document, pageIndex)
        if (page == 0L) {
            openedPages.remove(pageIndex)
            throw BilanPdfException("Cannot open page $pageIndex")
        }
    }

    override fun metadata(): PdfMetadata {
        val meta = core.getDocumentMeta(document)
        return PdfMetadata(
            title = meta?.title?.takeIf { it.isNotBlank() },
            author = meta?.author?.takeIf { it.isNotBlank() },
            subject = meta?.subject?.takeIf { it.isNotBlank() },
            keywords = meta?.keywords?.takeIf { it.isNotBlank() },
            creator = meta?.creator?.takeIf { it.isNotBlank() },
            producer = meta?.producer?.takeIf { it.isNotBlank() },
            creationDate = meta?.creationDate?.takeIf { it.isNotBlank() },
            modificationDate = meta?.modDate?.takeIf { it.isNotBlank() }
        )
    }

    override fun links(pageIndex: Int): List<PdfLink> {
        openPageOnce(pageIndex)

        val width = core.getPageWidthPoint(document, pageIndex)
        val height = core.getPageHeightPoint(document, pageIndex)
        if (width <= 0 || height <= 0) return emptyList()

        val w = width.toFloat()
        val h = height.toFloat()

        return core.getPageLinks(document, pageIndex).mapNotNull { link ->
            val bounds = link.bounds ?: return@mapNotNull null
            val mapped = core.mapRectToDevice(
                document,
                pageIndex,
                0,
                0,
                width,
                height,
                0,
                bounds
            )

            val left = (mapped.left / w).coerceIn(0f, 1f)
            val top = (mapped.top / h).coerceIn(0f, 1f)
            val right = (mapped.right / w).coerceIn(0f, 1f)
            val bottom = (mapped.bottom / h).coerceIn(0f, 1f)

            if (right <= left || bottom <= top) {
                null
            } else {
                PdfLink(
                    left = left,
                    top = top,
                    right = right,
                    bottom = bottom,
                    pageIndex = link.destPageIdx,
                    uri = link.uri
                )
            }
        }
    }

    override fun tableOfContents(): List<PdfBookmark> =
        core.getTableOfContents(document).map { it.toPdfBookmark() }

    private fun PdfDocument.Bookmark.toPdfBookmark(): PdfBookmark {
        val nested = children ?: emptyList()
        return PdfBookmark(
            title = title,
            pageIndex = pageIdx.toInt(),
            children = nested.map { it.toPdfBookmark() }
        )
    }

    override fun close() {
        if (closed) return
        closed = true
        openedPages.clear()
        core.closeDocument(document)
    }
}

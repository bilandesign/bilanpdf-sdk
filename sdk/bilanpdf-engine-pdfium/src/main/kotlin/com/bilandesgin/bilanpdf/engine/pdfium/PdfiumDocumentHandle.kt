package com.bilandesgin.bilanpdf.engine.pdfium

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import com.bilandesgin.bilanpdf.BilanPdfException
import com.bilandesgin.bilanpdf.engine.BitmapRenderResult
import com.bilandesgin.bilanpdf.engine.PdfBookmark
import com.bilandesgin.bilanpdf.engine.PdfDocumentHandle
import com.bilandesgin.bilanpdf.engine.PdfLink
import com.bilandesgin.bilanpdf.engine.PdfMetadata
import com.bilandesgin.bilanpdf.engine.PdfPageInfo
import com.bilandesgin.bilanpdf.engine.RenderOptions
import com.bilandesgin.bilanpdf.engine.RenderResult
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfiumCore
import java.io.File
import java.io.IOException

/**
 * PDFium handle. Not thread-safe by itself; [com.bilandesgin.bilanpdf.BilanPdfDocument]
 * serializes every call.
 *
 * Note: pdfium-android keeps opened pages in native memory until the document is
 * closed, so a long session grows with the number of distinct pages visited.
 */
internal class PdfiumDocumentHandle(
    private val core: PdfiumCore,
    private val document: PdfDocument,
    private val descriptor: ParcelFileDescriptor?,
    private val tempFile: File?
) : PdfDocumentHandle {

    private var closed = false

    /**
     * pdfium-android keeps every loaded page in a map until the document is
     * closed, and [PdfiumCore.openPage] reloads a page unconditionally,
     * replacing the previous pointer without closing it. Opening each index
     * once per handle avoids that leak and the duplicate work.
     */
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
            // Negative offsets pan the full-size page inside the tile: pdfium
            // maps the page into [startX, startX + width], so the requested
            // region lands at (0, 0) of the bitmap with the same scale.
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
        if (!openedPages.add(pageIndex)) {
            return
        }
        val page = core.openPage(document, pageIndex)
        if (page == 0L) {
            openedPages.remove(pageIndex)
            throw BilanPdfException("Cannot open page $pageIndex")
        }
    }

    override fun metadata(): PdfMetadata {
        val meta = core.getDocumentMeta(document)
        return PdfMetadata(
            title = meta.title?.takeIf { it.isNotBlank() },
            author = meta.author?.takeIf { it.isNotBlank() },
            subject = meta.subject?.takeIf { it.isNotBlank() },
            keywords = meta.keywords?.takeIf { it.isNotBlank() },
            creator = meta.creator?.takeIf { it.isNotBlank() },
            producer = meta.producer?.takeIf { it.isNotBlank() },
            creationDate = meta.creationDate?.takeIf { it.isNotBlank() },
            modificationDate = meta.modDate?.takeIf { it.isNotBlank() }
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
                    pageIndex = link.destPageIdx?.toInt(),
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
        if (closed) {
            return
        }
        closed = true
        openedPages.clear()

        try {
            core.closeDocument(document)
        } finally {
            try {
                descriptor?.close()
            } catch (_: IOException) {
            }
            tempFile?.delete()
        }
    }
}

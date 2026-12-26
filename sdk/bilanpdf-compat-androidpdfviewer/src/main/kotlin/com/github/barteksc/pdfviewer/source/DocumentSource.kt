package com.github.barteksc.pdfviewer.source

import android.content.Context
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfiumCore
import java.io.IOException

/**
 * Legacy AndroidPdfViewer document source.
 *
 * The built-in implementations ([AssetSource], [FileSource], [UriSource],
 * [ByteArraySource], [InputStreamSource]) map directly to BilanPDF sources.
 * Custom implementations that build a pdfium `PdfDocument` are also supported
 * by `PDFView.fromSource`: they are called with the module's `PdfiumCore` and
 * the returned document is rendered through the legacy pdfium handle.
 */
interface DocumentSource {
    @Throws(IOException::class)
    fun createDocument(context: Context, core: PdfiumCore, password: String?): PdfDocument
}

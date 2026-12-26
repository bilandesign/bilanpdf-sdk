package com.github.barteksc.pdfviewer.source

import android.content.Context
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfiumCore
import java.io.IOException

/**
 * Legacy AndroidPdfViewer document source.
 *
 * The built-in implementations ([AssetSource], [FileSource], [UriSource],
 * [ByteArraySource], [InputStreamSource]) are bridged to BilanPDF and work with
 * `PDFView.fromSource`. Custom implementations that build a raw pdfium
 * `PdfDocument` are declared for source compatibility but are not bridged.
 */
interface DocumentSource {
    @Throws(IOException::class)
    fun createDocument(context: Context, core: PdfiumCore, password: String?): PdfDocument
}

package com.github.barteksc.pdfviewer.source

import android.content.Context
import com.bilandesign.bilanpdf.source.DocumentSource as BilanSource
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfiumCore
import java.io.IOException
import java.io.InputStream

/**
 * Legacy stream source. The stream is read once (on a worker thread when used
 * with `PDFView.fromSource`) and closed.
 */
open class InputStreamSource(private val inputStream: InputStream) : DocumentSource, BilanBackedSource {

    override fun toBilanSource(context: Context): BilanSource =
        BilanSource.Bytes(inputStream.use { it.readBytes() })

    @Throws(IOException::class)
    override fun createDocument(
        context: Context,
        core: PdfiumCore,
        password: String?
    ): PdfDocument = core.newDocument(toBilanSource(context).let { (it as BilanSource.Bytes).data }, password)
}

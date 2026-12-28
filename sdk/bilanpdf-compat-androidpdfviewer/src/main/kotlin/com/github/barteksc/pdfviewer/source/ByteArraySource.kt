package com.github.barteksc.pdfviewer.source

import android.content.Context
import com.bilandesign.bilanpdf.source.DocumentSource as BilanSource
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfiumCore
import java.io.IOException

/** Legacy byte-array source, backed by [BilanSource.Bytes] when used with `PDFView.fromSource`. */
open class ByteArraySource(data: ByteArray) : DocumentSource, BilanBackedSource {

    private val data: ByteArray = data.copyOf()

    override fun toBilanSource(context: Context): BilanSource = BilanSource.Bytes(data)

    @Throws(IOException::class)
    override fun createDocument(
        context: Context,
        core: PdfiumCore,
        password: String?
    ): PdfDocument = core.newDocument(data, password)
}

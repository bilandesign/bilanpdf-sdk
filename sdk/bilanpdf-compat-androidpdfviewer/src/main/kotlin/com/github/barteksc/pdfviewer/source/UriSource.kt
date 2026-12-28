package com.github.barteksc.pdfviewer.source

import android.content.Context
import android.net.Uri
import com.bilandesgin.bilanpdf.source.DocumentSource as BilanSource
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfiumCore
import java.io.IOException

/** Legacy content-URI source, backed by [BilanSource.ContentUri] in `PDFView.fromSource`. */
open class UriSource(private val uri: Uri) : DocumentSource, BilanBackedSource {

    override fun toBilanSource(context: Context): BilanSource = BilanSource.ContentUri(uri)

    @Throws(IOException::class)
    override fun createDocument(
        context: Context,
        core: PdfiumCore,
        password: String?
    ): PdfDocument {
        val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IOException("Content provider returned no descriptor for $uri")
        return try {
            core.newDocument(descriptor, password)
        } catch (t: Throwable) {
            runCatching { descriptor.close() }
            throw t
        }
    }
}

package com.github.barteksc.pdfviewer.source

import android.content.Context
import com.bilandesgin.bilanpdf.source.DocumentSource as BilanSource
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfiumCore
import java.io.File
import java.io.IOException

/** Legacy file source, backed by [BilanSource.LocalFile] when used with `PDFView.fromSource`. */
open class FileSource(private val file: File) : DocumentSource, BilanBackedSource {

    override fun toBilanSource(context: Context): BilanSource = BilanSource.LocalFile(file)

    @Throws(IOException::class)
    override fun createDocument(
        context: Context,
        core: PdfiumCore,
        password: String?
    ): PdfDocument {
        val descriptor = android.os.ParcelFileDescriptor.open(
            file,
            android.os.ParcelFileDescriptor.MODE_READ_ONLY
        )
        return try {
            core.newDocument(descriptor, password)
        } catch (t: Throwable) {
            runCatching { descriptor.close() }
            throw t
        }
    }
}

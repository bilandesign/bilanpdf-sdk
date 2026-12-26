package com.github.barteksc.pdfviewer.source

import android.content.Context
import com.bilandesgin.bilanpdf.source.DocumentSource as BilanSource

/** Internal bridge implemented by the built-in legacy sources. */
internal interface BilanBackedSource {
    /** Resolves the BilanPDF source; called on a worker thread. */
    @Throws(java.io.IOException::class)
    fun toBilanSource(context: Context): BilanSource
}

package com.github.barteksc.pdfviewer.listener

/** Legacy AndroidPdfViewer listener for per-page rendering errors. */
interface OnPageErrorListener {
    fun onPageError(page: Int, t: Throwable)
}

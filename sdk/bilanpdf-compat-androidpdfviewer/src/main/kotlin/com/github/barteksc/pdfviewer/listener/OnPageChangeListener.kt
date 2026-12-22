package com.github.barteksc.pdfviewer.listener

/** Legacy AndroidPdfViewer listener, kept for source compatibility. */
interface OnPageChangeListener {
    fun onPageChanged(page: Int, pageCount: Int)
}

package com.github.barteksc.pdfviewer.listener

/** Legacy AndroidPdfViewer listener called after the first page is shown. */
interface OnRenderListener {
    fun onInitiallyRendered(nbPages: Int)
}

package com.github.barteksc.pdfviewer.scroll

import com.github.barteksc.pdfviewer.PDFView

/** Legacy AndroidPdfViewer scroll handle. */
interface ScrollHandle {
    fun setScroll(position: Float)
    fun setupLayout(pdfView: PDFView)
    fun destroyLayout()
    fun setPageNum(pageNum: Int)
    fun shown(): Boolean
    fun show()
    fun hide()
    fun hideDelayed()
}

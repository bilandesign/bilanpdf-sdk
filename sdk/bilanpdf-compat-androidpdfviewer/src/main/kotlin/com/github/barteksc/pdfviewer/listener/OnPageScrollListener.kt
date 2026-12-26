package com.github.barteksc.pdfviewer.listener

/** Legacy AndroidPdfViewer scroll listener. */
interface OnPageScrollListener {
    /**
     * @param page current zero-based page
     * @param positionOffset document progress from 0 to 1
     */
    fun onPageScrolled(page: Int, positionOffset: Float)
}

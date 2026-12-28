package com.github.barteksc.pdfviewer.exception

/** Legacy AndroidPdfViewer exception for a page that failed to render. */
class PageRenderingException(
    @get:JvmName("pageValue") val page: Int,
    cause: Throwable?
) : Exception(cause) {
    open fun getPage(): Int = page
}

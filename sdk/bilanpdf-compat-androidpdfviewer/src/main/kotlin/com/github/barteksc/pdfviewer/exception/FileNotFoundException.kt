package com.github.barteksc.pdfviewer.exception

/** Legacy AndroidPdfViewer exception, kept for source compatibility. */
class FileNotFoundException : RuntimeException {
    constructor(detailMessage: String?) : super(detailMessage)
    constructor(detailMessage: String?, throwable: Throwable?) : super(detailMessage, throwable)
}

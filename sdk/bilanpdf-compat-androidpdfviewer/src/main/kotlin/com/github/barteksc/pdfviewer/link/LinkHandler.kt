package com.github.barteksc.pdfviewer.link

import com.github.barteksc.pdfviewer.model.LinkTapEvent

/** Legacy AndroidPdfViewer link handler. */
interface LinkHandler {
    fun handleLinkEvent(event: LinkTapEvent)
}

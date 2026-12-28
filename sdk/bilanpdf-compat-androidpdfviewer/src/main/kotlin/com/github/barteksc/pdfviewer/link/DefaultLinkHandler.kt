package com.github.barteksc.pdfviewer.link

import android.content.Intent
import android.net.Uri
import com.github.barteksc.pdfviewer.PDFView
import com.github.barteksc.pdfviewer.model.LinkTapEvent

/**
 * Default legacy link handler: opens external URIs with an ACTION_VIEW intent
 * and jumps to internal destination pages.
 */
open class DefaultLinkHandler(private val pdfView: PDFView) : LinkHandler {

    override fun handleLinkEvent(event: LinkTapEvent) {
        val uri = event.link.uri
        if (!uri.isNullOrBlank()) {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                pdfView.context.startActivity(intent)
            }
            return
        }
        event.link.destPageIdx?.let { destination ->
            val displayPage = pdfView.displayPageForDocumentPage(destination)
            if (displayPage >= 0) {
                pdfView.jumpTo(displayPage, false)
            }
        }
    }
}

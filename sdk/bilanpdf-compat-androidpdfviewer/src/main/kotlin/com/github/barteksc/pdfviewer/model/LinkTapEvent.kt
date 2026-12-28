package com.github.barteksc.pdfviewer.model

import android.graphics.RectF
import com.shockwave.pdfium.PdfDocument

/**
 * Legacy AndroidPdfViewer link-tap event.
 *
 * [originalX] and [originalY] are the tap in view coordinates. [documentX] and
 * [documentY] are the tap mapped into document coordinates
 * (`-currentOffset + tap`), and [mappedLinkRect] is the tapped link's bounds
 * in that same document coordinate space, as in AndroidPdfViewer.
 */
open class LinkTapEvent(
    @get:JvmName("originalXValue") val originalX: Float,
    @get:JvmName("originalYValue") val originalY: Float,
    @get:JvmName("documentXValue") val documentX: Float,
    @get:JvmName("documentYValue") val documentY: Float,
    @get:JvmName("mappedLinkRectValue") val mappedLinkRect: RectF,
    @get:JvmName("linkValue") val link: PdfDocument.Link
) {
    fun getOriginalX(): Float = originalX
    fun getOriginalY(): Float = originalY
    fun getDocumentX(): Float = documentX
    fun getDocumentY(): Float = documentY
    fun getMappedLinkRect(): RectF = mappedLinkRect
    fun getLink(): PdfDocument.Link = link
}

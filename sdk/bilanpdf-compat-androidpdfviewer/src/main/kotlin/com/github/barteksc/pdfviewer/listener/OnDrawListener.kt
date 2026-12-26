package com.github.barteksc.pdfviewer.listener

import android.graphics.Canvas

/** Legacy AndroidPdfViewer listener for drawing over pages. */
interface OnDrawListener {
    fun onLayerDrawn(canvas: Canvas, pageWidth: Float, pageHeight: Float, displayedPage: Int)
}

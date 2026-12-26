package com.github.barteksc.pdfviewer.listener

import android.view.MotionEvent

/** Legacy AndroidPdfViewer tap listener. */
interface OnTapListener {
    fun onTap(e: MotionEvent): Boolean
}

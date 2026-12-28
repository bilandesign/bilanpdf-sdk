package com.github.barteksc.pdfviewer.listener

import android.view.MotionEvent
import com.github.barteksc.pdfviewer.link.LinkHandler
import com.github.barteksc.pdfviewer.model.LinkTapEvent

/**
 * Legacy AndroidPdfViewer callbacks container.
 *
 * The compatibility `PDFView` wires its listeners to the underlying viewer;
 * this type is kept for source/binary compatibility with code that refers to
 * `com.github.barteksc.pdfviewer.listener.Callbacks`.
 */
open class Callbacks {
    @get:JvmName("onErrorValue")
    @set:JvmName("onErrorSetValue")
    var onError: OnErrorListener? = null

    @get:JvmName("onDrawValue")
    @set:JvmName("onDrawSetValue")
    var onDraw: OnDrawListener? = null

    @get:JvmName("onDrawAllValue")
    @set:JvmName("onDrawAllSetValue")
    var onDrawAll: OnDrawListener? = null

    private var onLoadCompleteListener: OnLoadCompleteListener? = null
    private var onPageErrorListener: OnPageErrorListener? = null
    private var onRenderListener: OnRenderListener? = null
    private var onPageChangeListener: OnPageChangeListener? = null
    private var onPageScrollListener: OnPageScrollListener? = null
    private var onTapListener: OnTapListener? = null
    private var onLongPressListener: OnLongPressListener? = null
    private var linkHandler: LinkHandler? = null

    fun setOnLoadComplete(onLoadCompleteListener: OnLoadCompleteListener?) {
        this.onLoadCompleteListener = onLoadCompleteListener
    }

    fun callOnLoadComplete(pagesCount: Int) {
        onLoadCompleteListener?.loadComplete(pagesCount)
    }

    fun setOnError(onErrorListener: OnErrorListener?) {
        this.onError = onErrorListener
    }

    fun getOnError(): OnErrorListener? = onError

    fun setOnPageError(onPageErrorListener: OnPageErrorListener?) {
        this.onPageErrorListener = onPageErrorListener
    }

    fun callOnPageError(page: Int, error: Throwable): Boolean {
        val listener = onPageErrorListener ?: return false
        listener.onPageError(page, error)
        return true
    }

    fun setOnRender(onRenderListener: OnRenderListener?) {
        this.onRenderListener = onRenderListener
    }

    fun callOnRender(pagesCount: Int) {
        onRenderListener?.onInitiallyRendered(pagesCount)
    }

    fun setOnPageChange(onPageChangeListener: OnPageChangeListener?) {
        this.onPageChangeListener = onPageChangeListener
    }

    fun callOnPageChange(page: Int, pagesCount: Int) {
        onPageChangeListener?.onPageChanged(page, pagesCount)
    }

    fun setOnPageScroll(onPageScrollListener: OnPageScrollListener?) {
        this.onPageScrollListener = onPageScrollListener
    }

    fun callOnPageScroll(currentPage: Int, offset: Float) {
        onPageScrollListener?.onPageScrolled(currentPage, offset)
    }

    fun setOnDraw(onDrawListener: OnDrawListener?) {
        this.onDraw = onDrawListener
    }

    fun getOnDraw(): OnDrawListener? = onDraw

    fun setOnDrawAll(onDrawAllListener: OnDrawListener?) {
        this.onDrawAll = onDrawAllListener
    }

    fun getOnDrawAll(): OnDrawListener? = onDrawAll

    fun setOnTap(onTapListener: OnTapListener?) {
        this.onTapListener = onTapListener
    }

    fun callOnTap(event: MotionEvent): Boolean {
        val listener = onTapListener ?: return false
        return listener.onTap(event)
    }

    fun setOnLongPress(onLongPressListener: OnLongPressListener?) {
        this.onLongPressListener = onLongPressListener
    }

    fun callOnLongPress(event: MotionEvent) {
        onLongPressListener?.onLongPress(event)
    }

    fun setLinkHandler(linkHandler: LinkHandler?) {
        this.linkHandler = linkHandler
    }

    fun callLinkHandler(event: LinkTapEvent) {
        linkHandler?.handleLinkEvent(event)
    }
}

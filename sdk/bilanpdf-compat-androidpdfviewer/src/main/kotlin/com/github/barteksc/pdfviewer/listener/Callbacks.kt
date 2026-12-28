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

    open fun setOnLoadComplete(onLoadCompleteListener: OnLoadCompleteListener?) {
        this.onLoadCompleteListener = onLoadCompleteListener
    }

    open fun callOnLoadComplete(pagesCount: Int) {
        onLoadCompleteListener?.loadComplete(pagesCount)
    }

    open fun setOnError(onErrorListener: OnErrorListener?) {
        this.onError = onErrorListener
    }

    open fun getOnError(): OnErrorListener? = onError

    open fun setOnPageError(onPageErrorListener: OnPageErrorListener?) {
        this.onPageErrorListener = onPageErrorListener
    }

    open fun callOnPageError(page: Int, error: Throwable): Boolean {
        val listener = onPageErrorListener ?: return false
        listener.onPageError(page, error)
        return true
    }

    open fun setOnRender(onRenderListener: OnRenderListener?) {
        this.onRenderListener = onRenderListener
    }

    open fun callOnRender(pagesCount: Int) {
        onRenderListener?.onInitiallyRendered(pagesCount)
    }

    open fun setOnPageChange(onPageChangeListener: OnPageChangeListener?) {
        this.onPageChangeListener = onPageChangeListener
    }

    open fun callOnPageChange(page: Int, pagesCount: Int) {
        onPageChangeListener?.onPageChanged(page, pagesCount)
    }

    open fun setOnPageScroll(onPageScrollListener: OnPageScrollListener?) {
        this.onPageScrollListener = onPageScrollListener
    }

    open fun callOnPageScroll(currentPage: Int, offset: Float) {
        onPageScrollListener?.onPageScrolled(currentPage, offset)
    }

    open fun setOnDraw(onDrawListener: OnDrawListener?) {
        this.onDraw = onDrawListener
    }

    open fun getOnDraw(): OnDrawListener? = onDraw

    open fun setOnDrawAll(onDrawAllListener: OnDrawListener?) {
        this.onDrawAll = onDrawAllListener
    }

    open fun getOnDrawAll(): OnDrawListener? = onDrawAll

    open fun setOnTap(onTapListener: OnTapListener?) {
        this.onTapListener = onTapListener
    }

    open fun callOnTap(event: MotionEvent): Boolean {
        val listener = onTapListener ?: return false
        return listener.onTap(event)
    }

    open fun setOnLongPress(onLongPressListener: OnLongPressListener?) {
        this.onLongPressListener = onLongPressListener
    }

    open fun callOnLongPress(event: MotionEvent) {
        onLongPressListener?.onLongPress(event)
    }

    open fun setLinkHandler(linkHandler: LinkHandler?) {
        this.linkHandler = linkHandler
    }

    open fun callLinkHandler(event: LinkTapEvent) {
        linkHandler?.handleLinkEvent(event)
    }
}

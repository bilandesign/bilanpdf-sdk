package com.github.barteksc.pdfviewer.model

import android.graphics.Bitmap
import android.graphics.RectF

/**
 * Legacy AndroidPdfViewer rendered page part.
 *
 * BilanPDF renders and caches pages inside `BilanPdfPageView`; this class is
 * kept for source/binary compatibility with applications that reference the
 * legacy `PagePart` type. Kotlin callers can use either the property syntax
 * (`part.page`) or the original Java-style methods (`part.getPage()`).
 */
open class PagePart(
    @get:JvmName("pageValue") val page: Int,
    @get:JvmName("renderedBitmapValue") val renderedBitmap: Bitmap?,
    @get:JvmName("pageRelativeBoundsValue") val pageRelativeBounds: RectF?,
    @get:JvmName("thumbnailValue") val isThumbnail: Boolean,
    @get:JvmName("cacheOrderValue")
    @set:JvmName("cacheOrderSetValue")
    var cacheOrder: Int
) {
    open fun getCacheOrder(): Int = cacheOrder

    open fun getPage(): Int = page

    open fun getRenderedBitmap(): Bitmap? = renderedBitmap

    open fun getPageRelativeBounds(): RectF? = pageRelativeBounds

    open fun isThumbnail(): Boolean = isThumbnail

    open fun setCacheOrder(cacheOrder: Int) {
        this.cacheOrder = cacheOrder
    }

    override fun equals(other: Any?): Boolean {
        if (other !is PagePart) return false
        val otherBounds = other.pageRelativeBounds ?: return pageRelativeBounds == null
        val bounds = pageRelativeBounds ?: return false
        return other.page == page &&
            otherBounds.left == bounds.left &&
            otherBounds.right == bounds.right &&
            otherBounds.top == bounds.top &&
            otherBounds.bottom == bounds.bottom
    }

    override fun hashCode(): Int {
        val bounds = pageRelativeBounds
        var result = page
        result = 31 * result + (bounds?.left?.hashCode() ?: 0)
        result = 31 * result + (bounds?.top?.hashCode() ?: 0)
        result = 31 * result + (bounds?.right?.hashCode() ?: 0)
        result = 31 * result + (bounds?.bottom?.hashCode() ?: 0)
        return result
    }
}

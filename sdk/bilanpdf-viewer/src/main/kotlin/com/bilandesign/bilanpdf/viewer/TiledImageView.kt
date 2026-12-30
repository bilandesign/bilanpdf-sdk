package com.bilandesign.bilanpdf.viewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView

/** One rendered tile drawn at ([left], [top]) in full-page coordinates. */
internal data class TilePlacement(
    val bitmap: Bitmap,
    val left: Int,
    val top: Int
)

/**
 * ImageView that either shows one bitmap (ordinary pages) or composes a large
 * page from tiles.
 *
 * In tiled mode the drawable is a virtual, empty drawable reporting the full
 * page size, and the image matrix is the identity. Overlays that map normalized
 * page rectangles through [ImageView.getImageMatrix] therefore keep working
 * without knowing about tiles, while the actual pixels are drawn from the tile
 * list on top.
 */
internal class TiledImageView(context: Context) : ImageView(context) {

    private val tilePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val virtual = VirtualDrawable()
    private val tiles = ArrayList<TilePlacement>()

    @Volatile
    private var antialiasingEnabled = true

    /**
     * Mirrors `PDFView.enableAntialiasing`: when false bitmap filtering is
     * disabled both for tiled pages and for ordinary BitmapDrawables.
     */
    fun setAntialiasing(enabled: Boolean) {
        antialiasingEnabled = enabled
        tilePaint.isFilterBitmap = enabled
        (drawable as? BitmapDrawable)?.setFilterBitmap(enabled)
        invalidate()
    }

    internal fun isAntialiasingEnabledForTest(): Boolean = antialiasingEnabled

    /** Shows a whole-page bitmap and leaves tiled mode. */
    fun showBitmap(bitmap: Bitmap?) {
        tiles.clear()
        virtual.setSize(0, 0)
        scaleType = ScaleType.FIT_CENTER
        setImageBitmap(bitmap)
    }

    /**
     * Switches to tiled mode for a page of [pageWidth]×[pageHeight] pixels.
     * The page size is the full render size, not the bitmap size.
     */
    fun showTiles(pageWidth: Int, pageHeight: Int) {
        tiles.clear()
        scaleType = ScaleType.MATRIX
        virtual.setSize(pageWidth, pageHeight)
        setImageDrawable(virtual)
        imageMatrix = Matrix()
    }

    /** Replaces the drawn tiles; usually the tiles currently in the cache. */
    fun setTiles(value: List<TilePlacement>) {
        tiles.clear()
        tiles.addAll(value)
        invalidate()
    }

    fun clearTiles() {
        if (tiles.isEmpty()) return
        tiles.clear()
        invalidate()
    }

    /** True when [bitmap] is currently referenced by this view's drawable or tiles. */
    internal fun isShowingBitmap(bitmap: Bitmap): Boolean {
        val current = drawable
        if (current is BitmapDrawable && current.bitmap === bitmap) return true
        return tiles.any { it.bitmap === bitmap }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (tiles.isEmpty()) return

        tilePaint.colorFilter = colorFilter
        val save = canvas.save()
        canvas.concat(imageMatrix)
        for (tile in tiles) {
            canvas.drawBitmap(tile.bitmap, tile.left.toFloat(), tile.top.toFloat(), tilePaint)
        }
        canvas.restoreToCount(save)
    }

    /** Empty drawable that only reports the full page size. */
    private class VirtualDrawable : Drawable() {

        private var width = 0
        private var height = 0

        fun setSize(width: Int, height: Int) {
            this.width = width
            this.height = height
            setBounds(0, 0, width, height)
            invalidateSelf()
        }

        override fun getIntrinsicWidth(): Int = width

        override fun getIntrinsicHeight(): Int = height

        override fun draw(canvas: Canvas) = Unit

        override fun setAlpha(alpha: Int) = Unit

        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Drawable")
        override fun getOpacity(): Int = PixelFormat.TRANSPARENT
    }
}

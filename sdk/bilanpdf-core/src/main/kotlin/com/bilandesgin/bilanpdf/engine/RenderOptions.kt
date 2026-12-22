package com.bilandesgin.bilanpdf.engine

/**
 * Options for rendering a page into a bitmap.
 *
 * [width] and [height] are the target bitmap dimensions in pixels; callers are
 * responsible for choosing them from [PdfPageInfo] and the desired scale.
 */
data class RenderOptions @JvmOverloads constructor(
    val width: Int,
    val height: Int,
    val renderAnnotations: Boolean = true,
    val backgroundColor: Int = WHITE,
    /** Renders only this part of the page, keeping the scale of [width]×[height]. */
    val region: RenderRegion? = null
) {
    init {
        require(width > 0) { "width must be positive" }
        require(height > 0) { "height must be positive" }
        region?.let {
            require(it.left + it.width <= width) {
                "region must fit inside the page render width ($width)"
            }
            require(it.top + it.height <= height) {
                "region must fit inside the page render height ($height)"
            }
        }
    }

    companion object {
        /** Opaque white in ARGB. */
        const val WHITE: Int = -1
    }
}

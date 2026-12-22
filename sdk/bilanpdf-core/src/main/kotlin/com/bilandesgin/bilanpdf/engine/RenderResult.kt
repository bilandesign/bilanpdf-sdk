package com.bilandesgin.bilanpdf.engine

import android.graphics.Bitmap

/**
 * Result of rendering one page.
 *
 * The interface keeps the engine contract independent from [Bitmap], so the
 * core can be tested on the JVM with a fake result.
 */
interface RenderResult {
    val width: Int
    val height: Int
    val timeMillis: Long
}

/** Render result backed by an Android [Bitmap]. */
class BitmapRenderResult(
    val bitmap: Bitmap,
    override val timeMillis: Long
) : RenderResult {
    override val width: Int get() = bitmap.width
    override val height: Int get() = bitmap.height
}

package com.bilandesgin.bilanpdf.viewer

import kotlin.math.sqrt

/**
 * Computes the bitmap size for one rendered page.
 *
 * The page aspect is clamped so a malformed PDF cannot request an enormous
 * bitmap, and the result is scaled down to [pixelBudget] pixels when needed.
 *
 * The `*Full` variants return the same size without the budget clamp; the
 * viewer uses them to decide when a page must be composed from tiles.
 * Kept free of Android types so it is unit-testable on the JVM.
 */
internal object PageBitmapSize {

    const val MIN_ASPECT = 0.1f
    const val MAX_ASPECT = 10f

    fun calculate(
        widthPoints: Float,
        heightPoints: Float,
        targetWidth: Int,
        zoom: Float,
        pixelBudget: Long,
        fallbackAspect: Float
    ): Pair<Int, Int> = scaleToBudget(
        calculateFull(widthPoints, heightPoints, targetWidth, zoom, fallbackAspect),
        pixelBudget
    )

    /** Fits the page inside a viewport, used by the horizontal page mode. */
    fun calculateFit(
        widthPoints: Float,
        heightPoints: Float,
        viewportWidth: Int,
        viewportHeight: Int,
        zoom: Float,
        pixelBudget: Long,
        fallbackAspect: Float
    ): Pair<Int, Int> = scaleToBudget(
        calculateFitFull(widthPoints, heightPoints, viewportWidth, viewportHeight, zoom, fallbackAspect),
        pixelBudget
    )

    /** Height-driven variant used by [PageFitMode.HEIGHT]. */
    fun calculateHeight(
        widthPoints: Float,
        heightPoints: Float,
        targetHeight: Int,
        zoom: Float,
        pixelBudget: Long,
        fallbackAspect: Float
    ): Pair<Int, Int> = scaleToBudget(
        calculateHeightFull(widthPoints, heightPoints, targetHeight, zoom, fallbackAspect),
        pixelBudget
    )

    /** [calculate] without the pixel-budget clamp. */
    fun calculateFull(
        widthPoints: Float,
        heightPoints: Float,
        targetWidth: Int,
        zoom: Float,
        fallbackAspect: Float
    ): Pair<Int, Int> {
        val aspect = aspectOf(widthPoints, heightPoints, fallbackAspect)
        val width = (targetWidth * zoom).toInt().coerceAtLeast(1)
        return width to (width * aspect).toInt().coerceAtLeast(1)
    }

    /** [calculateFit] without the pixel-budget clamp. */
    fun calculateFitFull(
        widthPoints: Float,
        heightPoints: Float,
        viewportWidth: Int,
        viewportHeight: Int,
        zoom: Float,
        fallbackAspect: Float
    ): Pair<Int, Int> {
        val aspect = aspectOf(widthPoints, heightPoints, fallbackAspect)
        val vw = viewportWidth.coerceAtLeast(1)
        val vh = viewportHeight.coerceAtLeast(1)

        var width = vw
        var height = (width * aspect).toInt().coerceAtLeast(1)
        if (height > vh) {
            height = vh
            width = (height / aspect).toInt().coerceAtLeast(1)
        }

        width = (width * zoom).toInt().coerceAtLeast(1)
        height = (height * zoom).toInt().coerceAtLeast(1)
        return width to height
    }

    /** [calculateHeight] without the pixel-budget clamp. */
    fun calculateHeightFull(
        widthPoints: Float,
        heightPoints: Float,
        targetHeight: Int,
        zoom: Float,
        fallbackAspect: Float
    ): Pair<Int, Int> {
        val aspect = aspectOf(widthPoints, heightPoints, fallbackAspect)
        val height = (targetHeight * zoom).toInt().coerceAtLeast(1)
        return (height / aspect).toInt().coerceAtLeast(1) to height
    }

    private fun aspectOf(widthPoints: Float, heightPoints: Float, fallbackAspect: Float): Float =
        if (widthPoints > 0f && heightPoints > 0f) {
            (heightPoints / widthPoints).coerceIn(MIN_ASPECT, MAX_ASPECT)
        } else {
            fallbackAspect
        }

    /** Scales an explicit bitmap size down to [pixelBudget] pixels when needed. */
    fun scaleToBudget(size: Pair<Int, Int>, pixelBudget: Long): Pair<Int, Int> {
        val (width, height) = size
        val pixels = width.toLong() * height.toLong()
        if (pixelBudget <= 0 || pixels <= pixelBudget) return width to height

        val scale = sqrt(pixelBudget.toDouble() / pixels.toDouble()).toFloat()
        return (width * scale).toInt().coerceAtLeast(1) to
            (height * scale).toInt().coerceAtLeast(1)
    }
}

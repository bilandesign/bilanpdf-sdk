package com.bilandesgin.bilanpdf.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageBitmapSizeTest {

    private val fallback = 1.414f

    @Test
    fun `keeps the page aspect for a normal page`() {
        val (width, height) = PageBitmapSize.calculate(
            widthPoints = 595f,
            heightPoints = 842f,
            targetWidth = 1080,
            zoom = 1f,
            pixelBudget = Long.MAX_VALUE,
            fallbackAspect = fallback
        )

        assertEquals(1080, width)
        assertEquals((1080 * (842f / 595f)).toInt(), height)
    }

    @Test
    fun `scales down to the pixel budget`() {
        val budget = 1_000_000L
        val (width, height) = PageBitmapSize.calculate(
            widthPoints = 595f,
            heightPoints = 842f,
            targetWidth = 1080,
            zoom = 4f,
            pixelBudget = budget,
            fallbackAspect = fallback
        )

        assertTrue(width > 0)
        assertTrue(height > 0)
        assertTrue(width.toLong() * height <= budget)
    }

    @Test
    fun `clamps a pathological page aspect`() {
        val (width, height) = PageBitmapSize.calculate(
            widthPoints = 1f,
            heightPoints = 1_000_000f,
            targetWidth = 1000,
            zoom = 1f,
            pixelBudget = Long.MAX_VALUE,
            fallbackAspect = fallback
        )

        assertEquals(1000, width)
        assertEquals((1000 * PageBitmapSize.MAX_ASPECT).toInt(), height)
    }

    @Test
    fun `uses the fallback when page points are invalid`() {
        val (width, height) = PageBitmapSize.calculate(
            widthPoints = 0f,
            heightPoints = 0f,
            targetWidth = 1000,
            zoom = 1f,
            pixelBudget = Long.MAX_VALUE,
            fallbackAspect = 1.5f
        )

        assertEquals(1000, width)
        assertEquals(1500, height)
    }

    @Test
    fun `height fit derives the width from the aspect`() {
        val (width, height) = PageBitmapSize.calculateHeight(
            widthPoints = 595f,
            heightPoints = 842f,
            targetHeight = 1000,
            zoom = 1f,
            pixelBudget = Long.MAX_VALUE,
            fallbackAspect = fallback
        )

        assertEquals(1000, height)
        assertEquals((1000 / (842f / 595f)).toInt(), width)
    }

    @Test
    fun `height fit respects the pixel budget`() {
        val budget = 1_000_000L
        val (width, height) = PageBitmapSize.calculateHeight(
            widthPoints = 595f,
            heightPoints = 842f,
            targetHeight = 2000,
            zoom = 4f,
            pixelBudget = budget,
            fallbackAspect = fallback
        )

        assertTrue(width > 0)
        assertTrue(height > 0)
        assertTrue(width.toLong() * height <= budget)
    }

    @Test
    fun `fit mode stays inside the viewport`() {
        val (width, height) = PageBitmapSize.calculateFit(
            widthPoints = 595f,
            heightPoints = 842f,
            viewportWidth = 1000,
            viewportHeight = 800,
            zoom = 1f,
            pixelBudget = Long.MAX_VALUE,
            fallbackAspect = fallback
        )

        assertTrue(width <= 1000)
        assertTrue(height <= 800)
        assertTrue(kotlin.math.abs(width - (height * (595f / 842f)).toInt()) <= 1)
    }

    @Test
    fun `fit mode respects the pixel budget`() {
        val budget = 500_000L
        val (width, height) = PageBitmapSize.calculateFit(
            widthPoints = 595f,
            heightPoints = 842f,
            viewportWidth = 2000,
            viewportHeight = 2000,
            zoom = 3f,
            pixelBudget = budget,
            fallbackAspect = fallback
        )

        assertTrue(width.toLong() * height <= budget)
    }

    @Test
    fun `full sizes are not clamped by the pixel budget`() {
        val budget = 1_000_000L
        val full = PageBitmapSize.calculateFull(
            widthPoints = 595f,
            heightPoints = 842f,
            targetWidth = 1080,
            zoom = 4f,
            fallbackAspect = fallback
        )

        assertEquals(4320, full.first)
        assertEquals((4320 * (842f / 595f)).toInt(), full.second)
        assertTrue(full.first.toLong() * full.second > budget)

        val clamped = PageBitmapSize.calculate(
            widthPoints = 595f,
            heightPoints = 842f,
            targetWidth = 1080,
            zoom = 4f,
            pixelBudget = budget,
            fallbackAspect = fallback
        )
        assertTrue(clamped.first < full.first)
    }

    @Test
    fun `full fit and height sizes match their clamped variants under budget`() {
        val fit = PageBitmapSize.calculateFit(
            widthPoints = 595f,
            heightPoints = 842f,
            viewportWidth = 1000,
            viewportHeight = 800,
            zoom = 1f,
            pixelBudget = Long.MAX_VALUE,
            fallbackAspect = fallback
        )
        assertEquals(
            fit,
            PageBitmapSize.calculateFitFull(
                widthPoints = 595f,
                heightPoints = 842f,
                viewportWidth = 1000,
                viewportHeight = 800,
                zoom = 1f,
                fallbackAspect = fallback
            )
        )

        val height = PageBitmapSize.calculateHeight(
            widthPoints = 595f,
            heightPoints = 842f,
            targetHeight = 1000,
            zoom = 1f,
            pixelBudget = Long.MAX_VALUE,
            fallbackAspect = fallback
        )
        assertEquals(
            height,
            PageBitmapSize.calculateHeightFull(
                widthPoints = 595f,
                heightPoints = 842f,
                targetHeight = 1000,
                zoom = 1f,
                fallbackAspect = fallback
            )
        )
    }

    @Test
    fun `never returns a zero dimension`() {
        val (width, height) = PageBitmapSize.calculate(
            widthPoints = 595f,
            heightPoints = 842f,
            targetWidth = 1080,
            zoom = 4f,
            pixelBudget = 1L,
            fallbackAspect = fallback
        )

        assertEquals(1, width)
        assertEquals(1, height)
    }
}

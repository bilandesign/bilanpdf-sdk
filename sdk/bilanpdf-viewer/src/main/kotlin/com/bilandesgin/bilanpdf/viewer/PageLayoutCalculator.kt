package com.bilandesgin.bilanpdf.viewer

import kotlin.math.floor
import kotlin.math.max

/**
 * Pure page layout math for the continuous vertical and one-page horizontal
 * modes. It follows AndroidPdfViewer's [fitEachPage], fit policy, spacing and
 * auto-spacing rules, and is kept free of Android types so it is JVM-testable.
 *
 * All sizes are pixels at zoom 1. Callers multiply sizes, offsets and margins
 * by the zoom factor.
 */
internal object PageLayoutCalculator {

    data class PageSpec(val width: Float, val height: Float)

    data class PageGeometry(
        /** Display size along the cross axis (width in vertical mode). */
        val width: Float,
        /** Display size along the primary axis (height in vertical mode). */
        val height: Float,
        /** Primary-axis offset of the page start from the document start. */
        val offset: Float,
        /** Cross-axis centering offset relative to the widest/tallest page. */
        val secondaryOffset: Float,
        /** Gap used when mapping a content offset to a page. */
        val spacing: Float,
        /** Primary-axis leading margin used to realise [offset]. */
        val leadingMargin: Float,
        /** Primary-axis trailing margin (only the last page can have one). */
        val trailingMargin: Float
    )

    data class Layout(
        val pages: List<PageGeometry>,
        val documentLength: Float,
        val maxWidth: Float,
        val maxHeight: Float
    )

    fun calculate(
        sizes: List<PageSpec>,
        viewportWidth: Float,
        viewportHeight: Float,
        fitMode: PageFitMode,
        fitEachPage: Boolean,
        autoSpacing: Boolean,
        spacingPx: Float,
        vertical: Boolean
    ): Layout {
        if (sizes.isEmpty()) return Layout(emptyList(), 0f, 0f, 0f)
        val vw = viewportWidth.coerceAtLeast(1f)
        val vh = viewportHeight.coerceAtLeast(1f)
        val spacing = spacingPx.coerceAtLeast(0f)

        var maxWidthPage = sizes.first()
        var maxHeightPage = sizes.first()
        for (size in sizes) {
            if (size.width > maxWidthPage.width) maxWidthPage = size
            if (size.height > maxHeightPage.height) maxHeightPage = size
        }

        var widthRatio = 0f
        var heightRatio = 0f
        val optimalMaxWidth: PageSpec
        val optimalMaxHeight: PageSpec
        when (fitMode) {
            PageFitMode.HEIGHT -> {
                optimalMaxHeight = fitHeight(maxHeightPage, vh)
                heightRatio = optimalMaxHeight.height / maxHeightPage.height
                optimalMaxWidth = fitHeight(maxWidthPage, maxWidthPage.height * heightRatio)
            }
            PageFitMode.BOTH -> {
                val localOptimalMaxWidth = fitBoth(maxWidthPage, vw, vh)
                val localWidthRatio = localOptimalMaxWidth.width / maxWidthPage.width
                optimalMaxHeight = fitBoth(
                    maxHeightPage,
                    maxHeightPage.width * localWidthRatio,
                    vh
                )
                heightRatio = optimalMaxHeight.height / maxHeightPage.height
                optimalMaxWidth = fitBoth(
                    maxWidthPage,
                    vw,
                    maxWidthPage.height * heightRatio
                )
                widthRatio = optimalMaxWidth.width / maxWidthPage.width
            }
            PageFitMode.WIDTH -> {
                optimalMaxWidth = fitWidth(maxWidthPage, vw)
                widthRatio = optimalMaxWidth.width / maxWidthPage.width
                optimalMaxHeight = fitWidth(maxHeightPage, maxHeightPage.width * widthRatio)
            }
        }

        val displaySizes = sizes.map { page ->
            if (page.width <= 0f || page.height <= 0f) {
                PageSpec(0f, 0f)
            } else {
                val maxWidth = if (fitEachPage) vw else page.width * widthRatio
                val maxHeight = if (fitEachPage) vh else page.height * heightRatio
                when (fitMode) {
                    PageFitMode.WIDTH -> fitWidth(page, maxWidth)
                    PageFitMode.HEIGHT -> fitHeight(page, maxHeight)
                    PageFitMode.BOTH -> fitBoth(page, maxWidth, maxHeight)
                }
            }
        }

        val count = sizes.size
        val viewportPrimary = if (vertical) vh else vw
        val pageSpacings = FloatArray(count)
        for (i in 0 until count) {
            val primary = if (vertical) displaySizes[i].height else displaySizes[i].width
            pageSpacings[i] = if (autoSpacing) {
                max(0f, viewportPrimary - primary) + if (i < count - 1) spacing else 0f
            } else {
                spacing
            }
        }

        var documentLength = 0f
        for (i in 0 until count) {
            val primary = if (vertical) displaySizes[i].height else displaySizes[i].width
            documentLength += primary
            if (autoSpacing) {
                documentLength += pageSpacings[i]
            } else if (i < count - 1) {
                documentLength += spacing
            }
        }

        val offsets = FloatArray(count)
        var offset = 0f
        for (i in 0 until count) {
            val primary = if (vertical) displaySizes[i].height else displaySizes[i].width
            if (autoSpacing) {
                offset += pageSpacings[i] / 2f
                if (i == 0) {
                    offset -= spacing / 2f
                } else if (i == count - 1) {
                    offset += spacing / 2f
                }
                offsets[i] = offset
                offset += primary + pageSpacings[i] / 2f
            } else {
                offsets[i] = offset
                offset += primary + spacing
            }
        }

        val maxWidth = optimalMaxWidth.width
        val maxHeight = optimalMaxHeight.height
        val pages = ArrayList<PageGeometry>(count)
        var previousEnd = 0f
        for (i in 0 until count) {
            val size = displaySizes[i]
            val primary = if (vertical) size.height else size.width
            val leadingMargin: Float
            val trailingMargin: Float
            if (autoSpacing) {
                leadingMargin = (offsets[i] - previousEnd).coerceAtLeast(0f)
                trailingMargin = if (i == count - 1) {
                    (documentLength - offsets[i] - primary).coerceAtLeast(0f)
                } else {
                    0f
                }
            } else {
                leadingMargin = if (i == 0) 0f else spacing
                trailingMargin = 0f
            }
            previousEnd = offsets[i] + primary
            val secondary = if (vertical) {
                (maxWidth - size.width) / 2f
            } else {
                (maxHeight - size.height) / 2f
            }
            pages.add(
                PageGeometry(
                    width = size.width,
                    height = size.height,
                    offset = offsets[i],
                    secondaryOffset = secondary,
                    spacing = pageSpacings[i],
                    leadingMargin = leadingMargin,
                    trailingMargin = trailingMargin
                )
            )
        }
        return Layout(pages, documentLength, maxWidth, maxHeight)
    }

    /** Maps a primary-axis content offset to a page index, as AndroidPdfViewer does. */
    fun pageAtOffset(layout: Layout, offsetPx: Float, zoom: Float): Int {
        val pages = layout.pages
        if (pages.isEmpty()) return 0
        var current = 0
        for (page in pages) {
            val off = page.offset * zoom - page.spacing * zoom / 2f
            if (off >= offsetPx) break
            current++
        }
        return (current - 1).coerceIn(0, pages.lastIndex)
    }

    private fun fitWidth(page: PageSpec, maxWidth: Float): PageSpec {
        val ratio = page.width / page.height
        return PageSpec(maxWidth, floor(maxWidth / ratio))
    }

    private fun fitHeight(page: PageSpec, maxHeight: Float): PageSpec {
        val ratio = page.height / page.width
        return PageSpec(floor(maxHeight / ratio), maxHeight)
    }

    private fun fitBoth(page: PageSpec, maxWidth: Float, maxHeight: Float): PageSpec {
        val ratio = page.width / page.height
        var width = maxWidth
        var height = floor(maxWidth / ratio)
        if (height > maxHeight) {
            height = maxHeight
            width = floor(maxHeight * ratio)
        }
        return PageSpec(width, height)
    }
}

package com.bilandesign.bilanpdf.viewer

import org.junit.Assert.assertEquals
import org.junit.Test

class PageLayoutCalculatorTest {

    private val sizes = listOf(
        PageLayoutCalculator.PageSpec(100f, 200f),
        PageLayoutCalculator.PageSpec(200f, 100f),
        PageLayoutCalculator.PageSpec(100f, 100f)
    )

    @Test
    fun `fitEachPage true fits every page independently`() {
        val layout = PageLayoutCalculator.calculate(
            sizes = sizes,
            viewportWidth = 360f,
            viewportHeight = 640f,
            fitMode = PageFitMode.WIDTH,
            fitEachPage = true,
            autoSpacing = false,
            spacingPx = 0f,
            vertical = true
        )

        assertEquals(3, layout.pages.size)
        assertEquals(360f, layout.pages[0].width, 0.01f)
        assertEquals(720f, layout.pages[0].height, 0.01f)
        assertEquals(360f, layout.pages[1].width, 0.01f)
        assertEquals(180f, layout.pages[1].height, 0.01f)
        assertEquals(360f, layout.pages[2].width, 0.01f)
        assertEquals(360f, layout.pages[2].height, 0.01f)
        assertEquals(0f, layout.pages[0].offset, 0.01f)
        assertEquals(720f, layout.pages[1].offset, 0.01f)
        assertEquals(900f, layout.pages[2].offset, 0.01f)
        assertEquals(1260f, layout.documentLength, 0.01f)
        assertEquals(360f, layout.maxWidth, 0.01f)
        // The max-height page (100x200) is fit at the max-width ratio 1.8 -> 180x360.
        assertEquals(360f, layout.maxHeight, 0.01f)
        assertEquals(0f, layout.pages[0].secondaryOffset, 0.01f)
    }

    @Test
    fun `fitEachPage false scales pages relative to the largest page`() {
        val layout = PageLayoutCalculator.calculate(
            sizes = sizes,
            viewportWidth = 360f,
            viewportHeight = 640f,
            fitMode = PageFitMode.WIDTH,
            fitEachPage = false,
            autoSpacing = false,
            spacingPx = 0f,
            vertical = true
        )

        assertEquals(180f, layout.pages[0].width, 0.01f)
        assertEquals(360f, layout.pages[0].height, 0.01f)
        assertEquals(360f, layout.pages[1].width, 0.01f)
        assertEquals(180f, layout.pages[1].height, 0.01f)
        assertEquals(180f, layout.pages[2].width, 0.01f)
        assertEquals(180f, layout.pages[2].height, 0.01f)
        assertEquals(360f, layout.maxWidth, 0.01f)
        assertEquals(360f, layout.maxHeight, 0.01f)
        assertEquals(90f, layout.pages[0].secondaryOffset, 0.01f)
        assertEquals(0f, layout.pages[1].secondaryOffset, 0.01f)
        assertEquals(90f, layout.pages[2].secondaryOffset, 0.01f)
        assertEquals(720f, layout.documentLength, 0.01f)
        assertEquals(360f, layout.pages[1].offset, 0.01f)
        assertEquals(540f, layout.pages[2].offset, 0.01f)
    }

    @Test
    fun `fitEachPage false uses the height ratio in HEIGHT mode`() {
        val layout = PageLayoutCalculator.calculate(
            sizes = sizes,
            viewportWidth = 360f,
            viewportHeight = 640f,
            fitMode = PageFitMode.HEIGHT,
            fitEachPage = false,
            autoSpacing = false,
            spacingPx = 0f,
            vertical = true
        )

        // Largest height is 200 points, ratio 640 / 200 = 3.2.
        assertEquals(320f, layout.pages[0].width, 0.01f)
        assertEquals(640f, layout.pages[0].height, 0.01f)
        assertEquals(640f, layout.pages[1].width, 0.01f)
        assertEquals(320f, layout.pages[1].height, 0.01f)
        assertEquals(320f, layout.pages[2].width, 0.01f)
        assertEquals(320f, layout.pages[2].height, 0.01f)
        // Upstream reports the optimal max width from the widest page.
        assertEquals(640f, layout.maxWidth, 0.01f)
        assertEquals(640f, layout.maxHeight, 0.01f)
        assertEquals(1280f, layout.documentLength, 0.01f)
    }

    @Test
    fun `fitEachPage false BOTH fits the largest page and scales the rest`() {
        val layout = PageLayoutCalculator.calculate(
            sizes = sizes,
            viewportWidth = 360f,
            viewportHeight = 360f,
            fitMode = PageFitMode.BOTH,
            fitEachPage = false,
            autoSpacing = false,
            spacingPx = 0f,
            vertical = true
        )

        // Largest width page is 200x100, fitted in 360x360 -> 360x180.
        // Largest height page is 100x200, width ratio 1.8 -> 180x360.
        assertEquals(180f, layout.pages[0].width, 0.01f)
        assertEquals(360f, layout.pages[0].height, 0.01f)
        assertEquals(360f, layout.pages[1].width, 0.01f)
        assertEquals(180f, layout.pages[1].height, 0.01f)
        assertEquals(180f, layout.pages[2].width, 0.01f)
        assertEquals(180f, layout.pages[2].height, 0.01f)
        assertEquals(360f, layout.maxWidth, 0.01f)
        assertEquals(360f, layout.maxHeight, 0.01f)
        assertEquals(90f, layout.pages[0].secondaryOffset, 0.01f)
    }

    @Test
    fun `non-auto spacing separates pages with fixed gaps`() {
        val layout = PageLayoutCalculator.calculate(
            sizes = sizes,
            viewportWidth = 360f,
            viewportHeight = 640f,
            fitMode = PageFitMode.WIDTH,
            fitEachPage = true,
            autoSpacing = false,
            spacingPx = 20f,
            vertical = true
        )

        assertEquals(0f, layout.pages[0].offset, 0.01f)
        assertEquals(740f, layout.pages[1].offset, 0.01f)
        assertEquals(940f, layout.pages[2].offset, 0.01f)
        // 720 + 20 + 180 + 20 + 360
        assertEquals(1300f, layout.documentLength, 0.01f)
        assertEquals(0f, layout.pages[0].leadingMargin, 0.01f)
        assertEquals(20f, layout.pages[1].leadingMargin, 0.01f)
        assertEquals(20f, layout.pages[2].leadingMargin, 0.01f)
        assertEquals(0f, layout.pages[2].trailingMargin, 0.01f)
        assertEquals(20f, layout.pages[0].spacing, 0.01f)
        assertEquals(20f, layout.pages[2].spacing, 0.01f)
    }

    @Test
    fun `autoSpacing centers short pages and matches upstream offsets and margins`() {
        val layout = PageLayoutCalculator.calculate(
            sizes = sizes,
            viewportWidth = 360f,
            viewportHeight = 640f,
            fitMode = PageFitMode.WIDTH,
            fitEachPage = true,
            autoSpacing = true,
            spacingPx = 20f,
            vertical = true
        )

        // Pages: 720, 180, 360 high. Gaps: 20 (page 0 + spacing),
        // (640-180)+20 = 480 (page 1), 640-360 = 280 (last).
        assertEquals(20f, layout.pages[0].spacing, 0.01f)
        assertEquals(480f, layout.pages[1].spacing, 0.01f)
        assertEquals(280f, layout.pages[2].spacing, 0.01f)
        // 720+20 + 180+480 + 360+280
        assertEquals(2040f, layout.documentLength, 0.01f)
        assertEquals(0f, layout.pages[0].offset, 0.01f)
        // offset after page 0 = 720 + 20/2 = 730; page 1 offset = 730 + 480/2 = 970.
        assertEquals(970f, layout.pages[1].offset, 0.01f)
        // after page 1 = 970 + 180 + 240 = 1390; page 2 offset = 1390 + 140 + 10 = 1540.
        assertEquals(1540f, layout.pages[2].offset, 0.01f)
        assertEquals(0f, layout.pages[0].leadingMargin, 0.01f)
        // page1: offset 970 - previous end 720 = 250
        assertEquals(250f, layout.pages[1].leadingMargin, 0.01f)
        // page2: offset 1540 - previous end (970 + 180) = 390
        assertEquals(390f, layout.pages[2].leadingMargin, 0.01f)
        // last page: docLen 2040 - offset 1540 - height 360 = 140
        assertEquals(140f, layout.pages[2].trailingMargin, 0.01f)
    }

    @Test
    fun `pageAtOffset follows AndroidPdfViewer lookup with spacing`() {
        val layout = PageLayoutCalculator.calculate(
            sizes = sizes,
            viewportWidth = 360f,
            viewportHeight = 640f,
            fitMode = PageFitMode.WIDTH,
            fitEachPage = true,
            autoSpacing = false,
            spacingPx = 20f,
            vertical = true
        )

        assertEquals(0, PageLayoutCalculator.pageAtOffset(layout, 0f, 1f))
        assertEquals(0, PageLayoutCalculator.pageAtOffset(layout, 100f, 1f))
        assertEquals(0, PageLayoutCalculator.pageAtOffset(layout, 700f, 1f))
        assertEquals(1, PageLayoutCalculator.pageAtOffset(layout, 740f, 1f))
        assertEquals(1, PageLayoutCalculator.pageAtOffset(layout, 900f, 1f))
        assertEquals(2, PageLayoutCalculator.pageAtOffset(layout, 1000f, 1f))
        assertEquals(2, PageLayoutCalculator.pageAtOffset(layout, 5000f, 1f))
        // Offsets and spacing scale with zoom.
        assertEquals(0, PageLayoutCalculator.pageAtOffset(layout, 1300f, 2f))
        assertEquals(1, PageLayoutCalculator.pageAtOffset(layout, 1500f, 2f))
        assertEquals(2, PageLayoutCalculator.pageAtOffset(layout, 2000f, 2f))
    }

    @Test
    fun `horizontal layout uses primary axis widths and secondary heights`() {
        val layout = PageLayoutCalculator.calculate(
            sizes = sizes,
            viewportWidth = 360f,
            viewportHeight = 640f,
            fitMode = PageFitMode.WIDTH,
            fitEachPage = false,
            autoSpacing = false,
            spacingPx = 0f,
            vertical = false
        )

        // Cross-axis (height) maps use the same relative sizing; widths are
        // fit to the viewport width for the largest width page.
        assertEquals(360f, layout.pages[1].width, 0.01f)
        assertEquals(180f, layout.pages[1].height, 0.01f)
        assertEquals(0f, layout.pages[0].secondaryOffset, 0.01f)
        // Page 0 is 180x360; page 1 360x180; page 2 180x180.
        assertEquals(0f, layout.pages[0].offset, 0.01f)
        assertEquals(180f, layout.pages[1].offset, 0.01f)
        assertEquals(540f, layout.pages[2].offset, 0.01f)
        assertEquals(720f, layout.documentLength, 0.01f)
    }

    @Test
    fun `horizontal fitEachPage true fits every page width and centers heights`() {
        val layout = PageLayoutCalculator.calculate(
            sizes = sizes,
            viewportWidth = 360f,
            viewportHeight = 640f,
            fitMode = PageFitMode.WIDTH,
            fitEachPage = true,
            autoSpacing = false,
            spacingPx = 0f,
            vertical = false
        )

        assertEquals(360f, layout.pages[0].width, 0.01f)
        assertEquals(720f, layout.pages[0].height, 0.01f)
        assertEquals(360f, layout.pages[1].width, 0.01f)
        assertEquals(180f, layout.pages[1].height, 0.01f)
        assertEquals(360f, layout.pages[2].width, 0.01f)
        assertEquals(360f, layout.pages[2].height, 0.01f)
        assertEquals(0f, layout.pages[0].offset, 0.01f)
        assertEquals(360f, layout.pages[1].offset, 0.01f)
        assertEquals(720f, layout.pages[2].offset, 0.01f)
        assertEquals(1080f, layout.documentLength, 0.01f)
        // Optimal max height is 360 px, so taller pages get a negative offset
        // and shorter pages are centered like AndroidPdfViewer's PdfFile.
        assertEquals(-180f, layout.pages[0].secondaryOffset, 0.01f)
        assertEquals(90f, layout.pages[1].secondaryOffset, 0.01f)
        assertEquals(0f, layout.pages[2].secondaryOffset, 0.01f)
    }

    @Test
    fun `horizontal autoSpacing adds slack between pages`() {
        val layout = PageLayoutCalculator.calculate(
            sizes = sizes,
            viewportWidth = 360f,
            viewportHeight = 640f,
            fitMode = PageFitMode.WIDTH,
            fitEachPage = true,
            autoSpacing = true,
            spacingPx = 40f,
            vertical = false
        )

        assertEquals(1160f, layout.documentLength, 0.01f)
        assertEquals(0f, layout.pages[0].offset, 0.01f)
        assertEquals(400f, layout.pages[1].offset, 0.01f)
        assertEquals(800f, layout.pages[2].offset, 0.01f)
        assertEquals(0f, layout.pages[0].leadingMargin, 0.01f)
        assertEquals(40f, layout.pages[1].leadingMargin, 0.01f)
        assertEquals(40f, layout.pages[2].leadingMargin, 0.01f)
        assertEquals(0f, layout.pages[2].trailingMargin, 0.01f)
    }

    @Test
    fun `invalid page sizes produce zero-sized geometry without crashing`() {
        val layout = PageLayoutCalculator.calculate(
            sizes = listOf(
                PageLayoutCalculator.PageSpec(0f, 0f),
                PageLayoutCalculator.PageSpec(100f, 200f)
            ),
            viewportWidth = 360f,
            viewportHeight = 640f,
            fitMode = PageFitMode.WIDTH,
            fitEachPage = true,
            autoSpacing = false,
            spacingPx = 0f,
            vertical = true
        )

        assertEquals(0f, layout.pages[0].width, 0.01f)
        assertEquals(0f, layout.pages[0].height, 0.01f)
        assertEquals(360f, layout.pages[1].width, 0.01f)
    }
}

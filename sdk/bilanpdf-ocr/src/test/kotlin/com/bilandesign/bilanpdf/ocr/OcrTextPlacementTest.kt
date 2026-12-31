package com.bilandesign.bilanpdf.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrTextPlacementTest {

    private fun word(text: String, left: Int, top: Int, right: Int, bottom: Int) =
        OcrWord(text, OcrRect(left, top, right, bottom), 0.9f)

    @Test
    fun `maps bitmap pixels to page points with a flipped y axis`() {
        val placed = OcrTextPlacement.place(
            words = listOf(word("Hello", left = 100, top = 200, right = 300, bottom = 260)),
            bitmapWidth = 1000,
            bitmapHeight = 1400,
            pageWidth = 500f,
            pageHeight = 700f
        ).single()

        assertEquals("Hello", placed.text)
        assertEquals(50f, placed.x, 0.001f)
        assertEquals(700f - 260f * 0.5f, placed.y, 0.001f)
        assertEquals(30f, placed.fontSize, 0.001f)
    }

    @Test
    fun `drops blank words and empty boxes`() {
        val placed = OcrTextPlacement.place(
            words = listOf(
                word("   ", 0, 0, 10, 10),
                word("ok", 10, 10, 10, 20),
                word("fine", 0, 0, 10, 10)
            ),
            bitmapWidth = 100,
            bitmapHeight = 100,
            pageWidth = 100f,
            pageHeight = 100f
        )

        assertEquals(listOf("fine"), placed.map { it.text })
    }

    @Test
    fun `font size never drops below one point`() {
        val placed = OcrTextPlacement.place(
            words = listOf(word("tiny", 0, 0, 10, 1)),
            bitmapWidth = 1000,
            bitmapHeight = 1000,
            pageWidth = 10f,
            pageHeight = 10f
        ).single()

        assertTrue(placed.fontSize >= 1f)
    }

    @Test
    fun `maps rotated page words back into unrotated page space`() {
        val input = listOf(word("Hello", left = 100, top = 200, right = 300, bottom = 260))

        val r180 = OcrTextPlacement.place(
            words = input,
            bitmapWidth = 1000,
            bitmapHeight = 1400,
            pageWidth = 500f,
            pageHeight = 700f,
            rotation = 180
        ).single()
        assertEquals(450f, r180.x, 0.001f)
        assertEquals(130f, r180.y, 0.001f)
        assertEquals(30f, r180.fontSize, 0.001f)
        assertEquals(180f, r180.rotationDegrees, 0.001f)

        // Display bitmap for 90/270 is 700x500 in PDF points for the 1000x1400
        // render, so the X/Y scales are swapped relative to rotation 0.
        val r90 = OcrTextPlacement.place(
            words = input,
            bitmapWidth = 1000,
            bitmapHeight = 1400,
            pageWidth = 500f,
            pageHeight = 700f,
            rotation = 90
        ).single()
        assertEquals(260f * (500f / 1400f), r90.x, 0.001f)
        assertEquals(100f * (700f / 1000f), r90.y, 0.001f)
        assertEquals(60f * (500f / 1400f), r90.fontSize, 0.001f)
        assertEquals(90f, r90.rotationDegrees, 0.001f)

        val r270 = OcrTextPlacement.place(
            words = input,
            bitmapWidth = 1000,
            bitmapHeight = 1400,
            pageWidth = 500f,
            pageHeight = 700f,
            rotation = 270
        ).single()
        assertEquals(500f - 260f * (500f / 1400f), r270.x, 0.001f)
        assertEquals(700f - 100f * (700f / 1000f), r270.y, 0.001f)
        assertEquals(270f, r270.rotationDegrees, 0.001f)
    }

    @Test
    fun `normalizes negative and full-turn rotations`() {
        val input = listOf(word("A", left = 0, top = 0, right = 10, bottom = 10))
        val base = OcrTextPlacement.place(input, 100, 100, 100f, 100f)
        val fullTurn = OcrTextPlacement.place(input, 100, 100, 100f, 100f, rotation = 360)
        val negativeFullTurn =
            OcrTextPlacement.place(input, 100, 100, 100f, 100f, rotation = -360)

        assertEquals(base, fullTurn)
        assertEquals(base, negativeFullTurn)
    }
}

package com.bilandesgin.bilanpdf.ocr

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
}

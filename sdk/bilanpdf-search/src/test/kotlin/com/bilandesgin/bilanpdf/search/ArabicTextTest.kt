package com.bilandesgin.bilanpdf.search

import org.junit.Assert.assertEquals
import org.junit.Test

class ArabicTextTest {

    @Test
    fun `reverses a pure Arabic word`() {
        assertEquals("العربية", ArabicText.toLogical("ةيبرعلا"))
    }

    @Test
    fun `keeps Latin text in order`() {
        assertEquals("BilanPDF", ArabicText.toLogical("BilanPDF"))
    }

    @Test
    fun `puts an Arabic run before a Latin run`() {
        assertEquals("اختبار BilanPDF", ArabicText.toLogical("BilanPDF رابتخا"))
    }

    @Test
    fun `keeps numbers readable`() {
        assertEquals("العربية 123", ArabicText.toLogical("123 ةيبرعلا"))
    }

    @Test
    fun `removes diacritics before reordering`() {
        assertEquals("العربية", ArabicText.toLogical("ةَيبرعلا"))
    }

    @Test
    fun `maps presentation forms`() {
        assertEquals("العربية", ArabicText.toLogical("ﺔﻴﺑﺮﻌﻟﺍ"))
    }
}

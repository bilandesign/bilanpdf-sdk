package com.bilandesign.bilanpdf.search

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

    @Test
    fun `shared corpus matches documented visual to logical cases`() {
        val corpus = listOf(
            "ةيبرعلا" to "العربية",
            "ةيبرعلا ةغللا" to "اللغة العربية",
            "ةغللا ةيبرعلا" to "العربية اللغة",
            "ةَيبرعلا" to "العربية",
            "بـــاتك" to "كتاب",
            "ﺔﻴﺑﺮﻌﻟﺍ" to "العربية",
            "ابحرم" to "مرحبا",
            "BilanPDF" to "BilanPDF",
            "  BilanPDF  " to "  BilanPDF  ",
            "BilanPDF رابتخا" to "اختبار BilanPDF",
            "رابتخا BilanPDF" to "BilanPDF اختبار",
            "ةيبرعلا BilanPDF" to "BilanPDF العربية",
            "BilanPDF ةيبرعلا" to "العربية BilanPDF",
            "hello world ةيبرعلا" to "العربية hello world",
            "ةيبرعلا hello world" to "hello world العربية",
            "123 ةيبرعلا" to "العربية 123",
            "ةيبرعلا 123" to "123 العربية",
            "١٢٣ ةيبرعلا" to "العربية ١٢٣",
            "ةيبرعلا ١٢٣" to "١٢٣ العربية",
            "۱۲۳ ةيبرعلا" to "العربية ۱۲۳",
            "ةيبرعلا 12.34" to "12.34 العربية",
            "١٢٣٫٤٥" to "١٢٣٫٤٥",
            "ةيبرعلا 50%" to "50% العربية",
            "\u202Bةيبرعلا\u202C" to "العربية",
            "\u200Fةيبرعلا\u200F" to "العربية",
            "\t ةيبرعلا \n" to "العربية",
            "" to "",
            "   " to "   ",
            "abc 123 xyz" to "abc 123 xyz"
        )
        for ((input, expected) in corpus) {
            assertEquals("input='$input'", expected, ArabicText.toLogical(input))
        }
    }

    @Test
    fun `known limitation - neutral punctuation is not mirrored`() {
        // UAX #9 would resolve and mirror the parentheses for RTL; this
        // heuristic reverses the whole RTL run instead.
        assertEquals(")العربية(", ArabicText.toLogical("(ةيبرعلا)"))
    }

    @Test
    fun `known limitation - ltr base paragraphs are treated as rtl base`() {
        // Any RTL character makes the heuristic reorder the whole line as RTL,
        // so the surrounding English runs swap order.
        assertEquals(
            "world مرحبا hello",
            ArabicText.toLogical("hello ابحرم world")
        )
    }
}

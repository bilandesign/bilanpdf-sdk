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
    fun `neutral punctuation is mirrored in rtl runs`() {
        // UAX #9 rule L4 mirrors paired characters on RTL levels.
        assertEquals("(العربية)", ArabicText.toLogical("(ةيبرعلا)"))
        assertEquals("[العربية]", ArabicText.toLogical("[ةيبرعلا]"))
        assertEquals("{العربية}", ArabicText.toLogical("{ةيبرعلا}"))
        assertEquals("<العربية>", ArabicText.toLogical("<ةيبرعلا>"))
        assertEquals("«العربية»", ArabicText.toLogical("«ةيبرعلا»"))
    }

    @Test
    fun `removes explicit isolates after reordering`() {
        assertEquals("العربية", ArabicText.toLogical("\u2067ةيبرعلا\u2069"))
        assertEquals("اختبار BilanPDF", ArabicText.toLogical("\u2067BilanPDF رابتخا\u2069"))
    }

    @Test
    fun `handles hebrew persian and supplementary rtl scripts`() {
        assertEquals("שלום", ArabicText.toLogical("םולש"))
        assertEquals("ایران", ArabicText.toLogical("ناریا"))
        // Adlam letters are outside the BMP (U+1E900..) and must be handled
        // by code point just like the Rust core.
        assertEquals("\uD83A\uDD00\uD83A\uDD01\uD83A\uDD02", ArabicText.toLogical("\uD83A\uDD02\uD83A\uDD01\uD83A\uDD00"))
    }

    @Test
    fun `known limitation - ltr base paragraphs are treated as rtl base`() {
        // Extracted visual text has no paragraph context: any strong RTL
        // character selects the RTL paragraph convention, so the surrounding
        // English runs swap order.
        assertEquals(
            "world مرحبا hello",
            ArabicText.toLogical("hello ابحرم world")
        )
    }
}

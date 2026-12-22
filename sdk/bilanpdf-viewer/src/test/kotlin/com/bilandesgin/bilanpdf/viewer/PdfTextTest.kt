package com.bilandesgin.bilanpdf.viewer

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfTextTest {

    @Test
    fun `joins fragments with single spaces`() {
        assertEquals("hello world", PdfText.join(listOf("hello", "world")))
    }

    @Test
    fun `drops blank fragments and trims edges`() {
        assertEquals("a b c", PdfText.join(listOf("  a ", "", " b", "   ", "c  ")))
    }

    @Test
    fun `keeps arabic fragments in the given order`() {
        assertEquals("بسم الله الرحمن", PdfText.join(listOf("بسم", "الله", "الرحمن")))
    }

    @Test
    fun `returns empty for an empty selection`() {
        assertEquals("", PdfText.join(emptyList()))
        assertEquals("", PdfText.join(listOf(" ", "")))
    }
}

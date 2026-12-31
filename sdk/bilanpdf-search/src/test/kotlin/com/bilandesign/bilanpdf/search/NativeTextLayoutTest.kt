package com.bilandesign.bilanpdf.search

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeTextLayoutTest {

    @Test
    fun `uses native text when normalized text matches PDFBox`() {
        val pdfBox = "العلمُ نورٌ والجهلُ ظلامٌ"
        val native = "العلم نور والجهل ظلام"
        assertEquals(native, NativeTextLayout.chooseText(native, pdfBox))
    }

    @Test
    fun `falls back to PDFBox when PDFium drops ActualText glyphs`() {
        val pdfBox = "العلم نور والجهل ظلام"
        val lossyNative = "اف ا ا"
        assertEquals(pdfBox, NativeTextLayout.chooseText(lossyNative, pdfBox))
    }

    @Test
    fun `uses native text when PDFBox has no text`() {
        val native = "نص أصلي"
        assertEquals(native, NativeTextLayout.chooseText(native, "   "))
    }

    @Test
    fun `falls back to PDFBox when native text is missing`() {
        val pdfBox = "BilanPDF نص عربي"
        assertEquals(pdfBox, NativeTextLayout.chooseText(null, pdfBox))
    }

    @Test
    fun `uses native layer only when its text matches PDFBox`() {
        val pdfBox = PageTextLayer(
            595f,
            842f,
            listOf(PageTextRun("العلم", 0.1f, 0.1f, 0.3f, 0.2f))
        )
        val matchingNative = PageTextLayer(
            595f,
            842f,
            listOf(PageTextRun("العلمُ", 0.12f, 0.11f, 0.29f, 0.19f))
        )
        val partialNative = PageTextLayer(
            595f,
            842f,
            listOf(PageTextRun("اف", 0.12f, 0.11f, 0.2f, 0.19f))
        )

        assertEquals(
            matchingNative,
            NativeTextLayout.chooseLayer(matchingNative, pdfBox)
        )
        assertEquals(
            pdfBox,
            NativeTextLayout.chooseLayer(partialNative, pdfBox)
        )
    }

    @Test
    fun `uses native layer when the PDFBox layer is empty`() {
        val nativeLayer = PageTextLayer(
            595f,
            842f,
            listOf(PageTextRun("نص أصلي", 0.1f, 0.1f, 0.4f, 0.2f))
        )
        val emptyPdfBox = PageTextLayer(595f, 842f, emptyList())

        assertEquals(
            nativeLayer,
            NativeTextLayout.chooseLayer(nativeLayer, emptyPdfBox)
        )
    }
}

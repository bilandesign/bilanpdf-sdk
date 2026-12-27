package com.bilandesgin.bilanpdf.tools

import org.junit.Assert.assertEquals
import org.junit.Test

class ArabicWatermarkTest {

    @Test
    fun shapesArabicLettersIntoContextualForms() {
        // Seen initial, lam medial, alef final, meem isolated (no lam-alef ligature).
        assertEquals("\uFEB3\uFEE0\uFE8E\uFEE1", ArabicWatermark.shape("سلام"))
    }

    @Test
    fun keepsLatinTextUnchangedWhenShaping() {
        assertEquals("BILANPDF 123", ArabicWatermark.shape("BILANPDF 123"))
    }

    @Test
    fun placesAnArabicRunInVisualOrder() {
        assertEquals("\uFEE1\uFE8E\uFEE0\uFEB3", ArabicWatermark.visual("سلام"))
        assertEquals("BILANPDF", ArabicWatermark.visual("BILANPDF"))
    }
}

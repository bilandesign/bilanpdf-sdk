package com.bilandesgin.bilanpdf.tools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Test

class PdfAModelsTest {

    @Test
    fun profilesHaveDocumentedCodes() {
        assertEquals("PDF/A-1b", PdfAProfile.PDF_A_1B.code)
        assertEquals("PDF/A-2b", PdfAProfile.PDF_A_2B.code)
        assertEquals("PDF/A-3b", PdfAProfile.PDF_A_3B.code)
    }

    @Test
    fun preparationDoesNotClaimConformance() {
        val result = PdfAPreparationResult(PdfAProfile.PDF_A_2B, xmpWritten = true)
        assertFalse(result.conformanceClaimed)
    }
}
